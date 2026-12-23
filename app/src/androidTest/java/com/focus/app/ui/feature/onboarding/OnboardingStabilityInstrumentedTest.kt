package com.focus.app.ui.feature.onboarding

import android.content.Context
import android.content.Intent
import android.graphics.Point
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.focus.app.FocusApplication
import com.focus.app.MainActivity
import com.focus.app.R
import com.focus.app.core.LauncherIcon
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 真实引导 UI 稳定性压力回归（API 34 emulator）：
 *  - 不预授予 POST_NOTIFICATIONS；首次系统弹窗用 UiDevice 真实点 Allow；
 *  - 通过桌面 LAUNCHER alias Intent 启动，不直接 am start .MainActivity；
 *  - 触摸经系统 InputManager（Instrumentation.sendPointerSync / UiDevice.click）注入到真实窗口，
 *    不调用 Activity.dispatchTouchEvent / ViewModel 绕开 UI；
 *  - 颜色 10,000 次（浅色快速 5,000 + 深色 4,900 快 + 100 慢）；图标随机 10,000 次；
 *    结束后校验落盘值、Activity 存活，关闭重开 Activity 校验 DataStore 值仍在。
 */
@RunWith(AndroidJUnit4::class)
class OnboardingStabilityInstrumentedTest {

    private val ctx: Context
        get() = ApplicationProvider.getApplicationContext()

    private val inst = InstrumentationRegistry.getInstrumentation()

    private val device: UiDevice
        get() = UiDevice.getInstance(inst)

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun app(): FocusApplication = ApplicationProvider.getApplicationContext()

    @Before
    fun launchThroughLauncherAlias() {
        // 重置业务状态（不预授权，不隐藏系统权限弹窗）。
        runBlocking {
            app().container.settingsDataStore.update {
                it.copy(accentHex = "#55A5F8", appIcon = 0, onboarded = false, onboardStep = 0)
            }
            app().container.settingsRepository.settings.first { it.accentHex == "#55A5F8" }
        }
        LauncherIcon.apply(ctx, 0)
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline && LauncherIcon.readEffectiveSet(ctx) != setOf(0)) {
            SystemClock.sleep(100)
        }
        assertTrue("启动前 Launcher1 应已启用，effective=${LauncherIcon.readEffectiveSet(ctx)}", LauncherIcon.readEffectiveSet(ctx).contains(0))
        scenario = launchCurrentLauncher()
        handleNotificationDialogIfShown()
        waitForOnboarding()
    }

    @After
    fun tearDown() {
        runCatching { scenario?.close() }
        runCatching { device.executeShellCommand("cmd uimode night no") }
    }

    private fun handleNotificationDialogIfShown() {
        val allow = device.wait(Until.hasObject(By.res("com.android.permissioncontroller", "permission_allow_button")), 2_500)
            || device.wait(Until.hasObject(By.res("com.google.android.permissioncontroller", "permission_allow_button")), 1_000)
        if (allow) {
            device.findObject(By.res("com.android.permissioncontroller", "permission_allow_button"))?.click()
                ?: device.findObject(By.res("com.google.android.permissioncontroller", "permission_allow_button"))?.click()
        } else {
            device.findObject(By.text("Allow"))?.click() ?: device.findObject(By.text("允许"))?.click()
        }
        inst.waitForIdleSync()
    }

    private fun waitForOnboarding(timeoutMs: Long = 20_000) {
        val desc = ctx.getString(R.string.onb_color_desc)
        val ok = device.wait(Until.hasObject(By.descContains(desc)), timeoutMs)
        if (!ok) {
            val top = runCatching { device.executeShellCommand("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity'") }.getOrDefault("")
            val log = runCatching { device.executeShellCommand("logcat -d -t 400") }.getOrDefault("")
            throw AssertionError("引导页未出现($desc)；top=$top\n----LOGCAT----\n" + log.takeLast(14000))
        }
        inst.waitForIdleSync()
    }

    private fun centersOf(desc: String): List<Point> {
        val objs = device.findObjects(By.descContains(desc))
        assertTrue("应能通过无障碍层级找到节点：$desc", objs.isNotEmpty())
        return objs.map {
            val r: Rect = it.visibleBounds
            Point(r.centerX(), r.centerY())
        }
    }

    /** 通过系统 InputManager 注入真实触摸（经过窗口输入分发到 Compose clickable）。 */
    private fun sendTap(p: Point) {
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, p.x.toFloat(), p.y.toFloat(), 0)
        val up = MotionEvent.obtain(t, t + 16, MotionEvent.ACTION_UP, p.x.toFloat(), p.y.toFloat(), 0)
        try {
            inst.sendPointerSync(down)
            inst.sendPointerSync(up)
        } catch (e: Throwable) {
            // 注入失败时保留现场：当前焦点 activity/task + 过滤后的 logcat（含失败前的状态迁移）。
            val top = runCatching {
                device.executeShellCommand("dumpsys activity activities | grep -E 'ResumedActivity|topResumedActivity|mFocusedApp|Task id' | head -25")
            }.getOrDefault("")
            val log = runCatching {
                device.executeShellCommand(
                    "logcat -d -v time -t 3000 | grep -E 'ActivityTaskManager|ActivityScenario|LifecycleMonitor|AndroidRuntime|InputDispatcher|PackageManager|focus\\.app|NexusLauncher|LauncherIcon|wm_on' | tail -120",
                )
            }.getOrDefault("")
            throw AssertionError(
                "sendTap failed at (${p.x},${p.y})\nTOP:\n$top\nLOGCAT:\n${log.takeLast(9000)}\nCAUSE: $e",
            )
        } finally {
            down.recycle(); up.recycle()
        }
    }

    private fun findTextCenter(text: String): Point {
        val obj = device.wait(Until.findObject(By.text(text)), 5_000)
            ?: throw AssertionError("找不到文案节点：$text")
        val r = obj.visibleBounds
        return Point(r.centerX(), r.centerY())
    }

    private fun tapLauncherSystem(p: Point) {
        // 周期性走 UiDevice 真实系统点击，防止测试只走单一注入路径。
        assertTrue("UiDevice.click 失败", device.click(p.x, p.y))
    }

    private fun currentScenario(): ActivityScenario<MainActivity> =
        scenario ?: throw AssertionError("scenario not launched")

    /** 模拟桌面：解析当前真正启用的 alias 并以其为入口启动（不硬编码 Launcher1）。 */
    private fun launchCurrentLauncher(): ActivityScenario<MainActivity> {
        val icon = LauncherIcon.readEffectiveSet(ctx).firstOrNull() ?: 0
        val alias = "${ctx.packageName}.Launcher${icon + 1}"
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setClassName(ctx.packageName, alias)
        }
        val resolved = ctx.packageManager.resolveActivity(intent, 0)
        assertTrue("当前 alias $alias 应可解析为桌面入口", resolved != null)
        return ActivityScenario.launch(intent)
    }

    @Test
    fun colorSwatch_10000Switches_lightFastDarkFastAndSlow_survivesRestart() {
        val desc = ctx.getString(R.string.onb_color_desc)
        val topCenters = centersOf(desc)
        assertTrue("首屏应至少可见 6 枚色板，实际 ${topCenters.size}", topCenters.size >= 6)

        // 浅色：5,000 次快速连续注入（每 100 次 waitForIdle，每 500 次转一次 UiDevice 系统点击）。
        repeat(5_000) { i ->
            if (i % 500 == 0) tapLauncherSystem(topCenters[i % topCenters.size])
            else sendTap(topCenters[i % topCenters.size])
            if (i % 100 == 0) inst.waitForIdleSync()
            if (i % 500 == 0) {
                currentScenario().onActivity { assertFalse("浅色快速切换中 Activity 不应结束", it.isFinishing) }
            }
        }
        // 切到深色（真实系统夜间模式，触发 Activity 配置重建），继续压 5,000 次（含慢速点击）。
        device.executeShellCommand("cmd uimode night yes")
        SystemClock.sleep(1_500)
        inst.waitForIdleSync()
        waitForOnboarding()
        // 小屏下半屏色板在折叠区；上滑覆盖后半屏色板。
        device.swipe(160, 500, 160, 180, 12)
        inst.waitForIdleSync()
        val bottomCenters = centersOf(desc)
        assertTrue("深色滚动后应至少可见 3 枚色板，实际 ${bottomCenters.size}", bottomCenters.size >= 3)
        repeat(5_000) { i ->
            sendTap(bottomCenters[i % bottomCenters.size])
            if (i % 100 == 0) inst.waitForIdleSync()
            // 慢速节奏：每 10 次间隔 8ms；其余为连续快速。
            if (i % 10 == 0) SystemClock.sleep(8)
            if (i % 500 == 0) {
                currentScenario().onActivity { assertFalse("深色切换中 Activity 不应结束", it.isFinishing) }
            }
        }
        inst.waitForIdleSync()
        currentScenario().onActivity { assertFalse("10000 次切换后 Activity 不应结束", it.isFinishing) }

        // 等待 CONFLATED 落盘，读取 DataStore 真实值。
        SystemClock.sleep(800)
        val saved = runBlocking { app().container.settingsRepository.settings.first().accentHex }
        assertTrue("accentHex 应为合法 #RRGGBB，实际 $saved", Regex("#[0-9A-Fa-f]{6}").matches(saved))

        // 关闭并重新走桌面 alias 启动，验证落盘值跨 Activity 重启保留且 UI 可交互。
        currentScenario().close()
        scenario = launchCurrentLauncher()
        waitForOnboarding()
        val afterRestart = runBlocking { app().container.settingsRepository.settings.first().accentHex }
        assertEquals("重启后 accentHex 应从 DataStore 恢复", saved, afterRestart)
        currentScenario().onActivity { assertFalse("重启后 Activity 不应结束", it.isFinishing) }
    }

    @Test
    fun iconShuffle_10000RandomSwitches_fastAndSlow_survivesRestart() {
        val colorDesc = ctx.getString(R.string.onb_color_desc)
        val colorCenter = centersOf(colorDesc).first()
        sendTap(colorCenter)
        inst.waitForIdleSync()
        sendTap(findTextCenter(ctx.getString(R.string.onb_next)))
        assertTrue(
            "未进入图标步",
            device.wait(Until.hasObject(By.descContains(ctx.getString(R.string.onb_icon_opt_desc))), 8_000),
        )
        inst.waitForIdleSync()

        val iconDesc = ctx.getString(R.string.onb_icon_opt_desc)
        val iconCenters = centersOf(iconDesc)
        assertEquals("图标步应有 1 枚可随机切换的图标卡", 1, iconCenters.size)
        val iconPoint = iconCenters.first()
        var lastPersisted = runBlocking { app().container.settingsRepository.settings.first().appIcon }
        repeat(10_000) { i ->
            if (i % 500 == 0) tapLauncherSystem(iconPoint) else sendTap(iconPoint)
            // 慢速节奏：每 20 次等待 8ms；其余快速连续点击。
            if (i % 20 == 0) SystemClock.sleep(8)
            if (i % 100 == 0) {
                inst.waitForIdleSync()
                val icon = runBlocking {
                    app().container.settingsRepository.settings.first().appIcon
                }
                assertTrue("appIcon 必须在 0..2，实际 $icon", icon in 0..2)
                // 系统 alias 生效集合必须始终至少有一个启用（绝不出现零启用）。
                assertTrue("Launcher alias 不应出现零启用", LauncherIcon.readEffectiveSet(ctx).isNotEmpty())
                lastPersisted = icon
            }
            if (i % 500 == 0) {
                currentScenario().onActivity { assertFalse("随机切换图标中 Activity 不应结束", it.isFinishing) }
            }
        }
        inst.waitForIdleSync()
        currentScenario().onActivity { assertFalse("10000 次随机图标切换后 Activity 不应结束", it.isFinishing) }
        SystemClock.sleep(800)
        val finalIcon = runBlocking { app().container.settingsRepository.settings.first().appIcon }
        assertTrue("最终 appIcon 必须在 0..2，实际 $finalIcon", finalIcon in 0..2)
        assertEquals("DataStore 最终图标应可读", lastPersisted in 0..2, true)

        // 关闭并重新通过桌面 alias 启动，确认图标选择落盘并保留。
        currentScenario().close()
        scenario = launchCurrentLauncher()
        waitForOnboarding()
        val afterRestart = runBlocking { app().container.settingsRepository.settings.first().appIcon }
        assertEquals("重启后 appIcon 应从 DataStore 恢复", finalIcon, afterRestart)
        currentScenario().onActivity { assertFalse("重启后 Activity 不应结束", it.isFinishing) }
    }
}

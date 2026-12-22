package com.focus.app.ui.feature.onboarding

import android.content.Context
import android.graphics.Point
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.focus.app.FocusApplication
import com.focus.app.MainActivity
import com.focus.app.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 引导页稳定性压力回归（API 34 emulator，UIAutomator + 主线程直接注入触摸事件）：
 *  - 颜色步快速切换 10,000 次：无崩溃 / 无 ANR / Activity 保持前台；
 *  - 图标步随机切换 10,000 次：合法下标、进程不崩。
 */
@RunWith(AndroidJUnit4::class)
class OnboardingStabilityInstrumentedTest {

    @get:Rule
    val scenarioRule = ActivityScenarioRule(MainActivity::class.java)

    private val ctx: Context
        get() = ApplicationProvider.getApplicationContext()

    private val device: UiDevice
        get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    companion object {
        /** 预先授予通知权限，避免首次启动的系统授权弹窗遮挡引导页导致测试看不到首帧。 */
        @JvmStatic
        @BeforeClass
        fun grantNotificationPermission() {
            val inst = InstrumentationRegistry.getInstrumentation()
            val pfd = inst.uiAutomation.executeShellCommand(
                "pm grant ${inst.targetContext.packageName} android.permission.POST_NOTIFICATIONS",
            )
            pfd.close()
        }
    }

    @Before
    fun waitForFirstFrame() {
        val desc = ctx.getString(R.string.onb_color_desc)
        val ok = device.wait(Until.hasObject(By.descContains(desc)), 20_000)
        if (!ok) {
            val top = runCatching { device.executeShellCommand("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity'") }.getOrDefault("")
            val log = runCatching { device.executeShellCommand("logcat -d -t 300") }.getOrDefault("")
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            throw AssertionError("引导页未在 20s 内出现($desc)；top=$top\n----LOGCAT----\n" + log.takeLast(12000))
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    private fun centersOf(desc: String): List<Point> {
        val objs = device.findObjects(By.descContains(desc))
        assertTrue("应能通过无障碍层级找到节点：$desc", objs.isNotEmpty())
        return objs.map {
            val r: Rect = it.visibleBounds
            Point(r.centerX(), r.centerY())
        }
    }

    /** 直接向当前 Activity 注入 DOWN/UP 触摸事件，真实走 Compose pointerInput/clickable。 */
    private fun tap(scenario: ActivityScenario<MainActivity>, p: Point) {
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, p.x.toFloat(), p.y.toFloat(), 0)
        val up = MotionEvent.obtain(t, t + 12, MotionEvent.ACTION_UP, p.x.toFloat(), p.y.toFloat(), 0)
        scenario.onActivity {
            it.dispatchTouchEvent(down)
            it.dispatchTouchEvent(up)
        }
        down.recycle()
        up.recycle()
    }

    @Test
    fun colorSwatch_10000Switches_doesNotCrash() {
        val desc = ctx.getString(R.string.onb_color_desc)
        val topCenters = centersOf(desc)
        assertTrue("首屏应至少可见 6 枚色板，实际 ${topCenters.size}", topCenters.size >= 6)
        val scenario = scenarioRule.scenario
        val inst = InstrumentationRegistry.getInstrumentation()
        repeat(5_000) { i ->
            tap(scenario, topCenters[i % topCenters.size])
            if (i % 100 == 0) inst.waitForIdleSync()
            if (i % 500 == 0) {
                scenario.onActivity { assertFalse("Activity 不应在切换色板时结束", it.isFinishing) }
            }
        }
        // 小屏（320dp 宽）下半屏色板在折叠区；上滑后再压 5000 次覆盖剩余色板。
        device.swipe(160, 500, 160, 180, 12)
        inst.waitForIdleSync()
        val bottomCenters = centersOf(desc)
        assertTrue("滚动后应至少可见 3 枚色板，实际 ${bottomCenters.size}", bottomCenters.size >= 3)
        repeat(5_000) { i ->
            tap(scenario, bottomCenters[i % bottomCenters.size])
            if (i % 100 == 0) inst.waitForIdleSync()
            if (i % 500 == 0) {
                scenario.onActivity { assertFalse("Activity 不应在切换色板时结束", it.isFinishing) }
            }
        }
        inst.waitForIdleSync()
        scenario.onActivity { assertFalse("Activity 不应在 10000 次切换后结束", it.isFinishing) }
        val saved = runBlocking {
            ApplicationProvider.getApplicationContext<FocusApplication>()
                .container.settingsRepository.settings.first().accentHex
        }
        assertTrue("accentHex 应为合法 #RRGGBB，实际 $saved", Regex("#[0-9A-Fa-f]{6}").matches(saved))
    }

    @Test
    fun iconShuffle_10000RandomSwitches_doesNotCrash() {
        val scenario = scenarioRule.scenario
        val inst = InstrumentationRegistry.getInstrumentation()
        val colorCenter = centersOf(ctx.getString(R.string.onb_color_desc)).first()
        tap(scenario, colorCenter)
        inst.waitForIdleSync()
        val nextText = ctx.getString(R.string.onb_next)
        assertTrue("未找到下一步按钮：$nextText", device.wait(Until.hasObject(By.text(nextText)), 5_000))
        device.findObject(By.text(nextText)).click()
        assertTrue("未进入图标步", device.wait(Until.hasObject(By.descContains(ctx.getString(R.string.onb_icon_opt_desc))), 5_000))
        inst.waitForIdleSync()

        val iconCenters = centersOf(ctx.getString(R.string.onb_icon_opt_desc))
        assertEquals("图标步应有 1 枚可随机切换的图标卡", 1, iconCenters.size)
        repeat(10_000) { i ->
            tap(scenario, iconCenters.first())
            if (i % 100 == 0) inst.waitForIdleSync()
            if (i % 500 == 0) {
                scenario.onActivity { assertFalse("Activity 不应在随机切换图标时结束", it.isFinishing) }
                val icon = runBlocking {
                    ApplicationProvider.getApplicationContext<FocusApplication>()
                        .container.settingsRepository.settings.first().appIcon
                }
                assertTrue("appIcon 必须在 0..2，实际 $icon", icon in 0..2)
            }
        }
        inst.waitForIdleSync()
        scenario.onActivity { assertFalse("Activity 不应在 10000 次随机图标切换后结束", it.isFinishing) }
        val finalIcon = runBlocking {
            ApplicationProvider.getApplicationContext<FocusApplication>()
                .container.settingsRepository.settings.first().appIcon
        }
        assertTrue("最终 appIcon 必须在 0..2，实际 $finalIcon", finalIcon in 0..2)
    }
}

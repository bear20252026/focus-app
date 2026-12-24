package com.focus.app.ui.feature.onboarding

import android.content.Context
import android.content.Intent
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
import com.focus.app.core.CrashLog
import com.focus.app.core.LauncherIcon
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * R35 Finish 真机链路验收（走桌面 LAUNCHER alias 启动，不经 MainActivity 直启）：
 *
 * 用例 1（非默认图标 → 先启用新 alias 原地进 Dashboard → 退后台退役旧 alias）：
 *  - 图标步随机预览期间桌面 alias 保持 {0} 不变；
 *  - 点「打开 Focus / Open Focus」Finish 后：落盘 onboarded=true 与 appIcon=非默认目标，目标 alias 立即启用，
 *    App 原地进入 Dashboard 并连续 3 秒保持前台（不被禁用旧 alias 连带回收任务）、无 FATAL；
 *  - 用户按 Home 回桌面后：旧 alias 被安全退役，系统生效集合收敛为仅 {目标}；
 *  - 经新桌面 alias 重新进入直达 Dashboard，图标与落盘值仍一致。
 *  注：进程级 am force-stop 冷启由宿主侧 tools/diag_scenarios.sh 在 runner 进程外执行（同进程强杀会杀掉测试 runner）。
 *
 * 用例 2（未改图标 / Skip）：
 *  - 不改图标点 Skip 完成引导：alias 保持 {0}，原地进入 Dashboard，onboarded=true。
 */
@RunWith(AndroidJUnit4::class)
class OnboardingFinishInstrumentedTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice get() = UiDevice.getInstance(inst)

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun app(): FocusApplication = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        device.executeShellCommand("pm grant ${ctx.packageName} android.permission.POST_NOTIFICATIONS")
        runCatching { CrashLog.file(ctx).delete() }
        runBlocking {
            app().container.settingsDataStore.update {
                it.copy(accentHex = "#55A5F8", appIcon = 0, onboarded = false, onboardStep = 0)
            }
            withTimeout(5_000) {
                app().container.settingsRepository.settings.first { !it.onboarded && it.appIcon == 0 }
            }
            LauncherIcon.applyNow(ctx, 0)
        }
        assertEquals("前置桌面 alias 应仅 {0} 生效", setOf(0), LauncherIcon.readEffectiveSet(ctx))
        launchViaAlias(0)
        waitForOnboarding()
    }

    @After
    fun tearDown() {
        runCatching { scenario?.close() }
        scenario = null
        runCatching {
            runBlocking {
                app().container.settingsDataStore.update {
                    it.copy(onboarded = false, appIcon = 0, onboardStep = 0)
                }
                LauncherIcon.applyNow(ctx, 0)
            }
        }
        runCatching { device.executeShellCommand("cmd uimode night no") }
    }

    @Test
    fun finishAfterIconShuffle_enablesTargetInPlace_retiresOldAliasOnHome_andRelaunchesOnDashboard() {
        // 先主动点一次色板启用颜色步 Next，再进入图标步。
        device.clickOnDesc(ctx.getString(R.string.onb_color_desc))
        sleepMs(200)
        device.clickOnText(ctx.getString(R.string.onb_next))
        assertTrue(
            "未进入图标步",
            device.wait(Until.hasObject(By.descContains(ctx.getString(R.string.onb_icon_opt_desc))), 8_000),
        )
        inst.waitForIdleSync()

        // 先快速随机预览连点：预览期间桌面 alias 绝不能被切走。
        repeat(10) {
            device.clickOnDesc(ctx.getString(R.string.onb_icon_opt_desc))
            sleepMs(40)
        }
        inst.waitForIdleSync()
        sleepMs(500)
        assertEquals("预览连点期间不得切换桌面 alias", setOf(0), LauncherIcon.readEffectiveSet(ctx))

        // 确保最终所选图标为非默认（非 0），真正验证一次切换非默认图标。
        var chosen = app().container.settingsRepository.settings.value.appIcon
        repeat(6) {
            if (chosen != 0) return@repeat
            device.clickOnDesc(ctx.getString(R.string.onb_icon_opt_desc))
            sleepMs(300)
            chosen = app().container.settingsRepository.settings.value.appIcon
        }
        assertTrue("最终预览图标应为非默认（1 或 2），实际 $chosen", chosen in 1..2)

        // 图标步点「下一步」进入完成页（DoneStep），再真实点 Finish（Open Focus / 打开 Focus）。
        device.clickOnText(ctx.getString(R.string.onb_next))
        assertTrue(
            "未进入完成页（未找到打开 Focus 按钮）",
            device.wait(Until.hasObject(By.text(ctx.getString(R.string.onb_open))), 8_000),
        )
        inst.waitForIdleSync()
        val crashedBefore = crashLogCount()
        device.clickOnText(ctx.getString(R.string.onb_open))

        // Finish 完成后原地进入 Dashboard，且连续 3 秒保持前台（不被切图标连带退回桌面）。
        val dashTitle = ctx.getString(R.string.dash_title)
        val sawDash = device.wait(Until.hasObject(By.text(dashTitle)), 20_000)
        assertTrue("Finish 后未出现 Dashboard；现场=${foregroundSummary()}", sawDash)
        assertFalse("Finish 后不应再有引导页色板", device.hasObject(By.descContains(ctx.getString(R.string.onb_color_desc))))
        repeat(6) {
            sleepMs(500)
            val topNow = topResumedLine()
            assertTrue("Finish 后未稳定保持前台（第 $it 次，${(it + 1) * 500}ms）：$topNow", topNow.contains(ctx.packageName))
        }

        // 当下目标 alias 已启用（允许旧 alias 在用户离开前暂时并存，绝不出现零启用）；落盘值与目标一致。
        val effectiveOnFinish = LauncherIcon.readEffectiveSet(ctx)
        assertTrue("Finish 后目标 alias $chosen 应立即启用，当前生效=$effectiveOnFinish", chosen in effectiveOnFinish)
        assertTrue("Finish 后必须至少有一个 alias 启用", effectiveOnFinish.isNotEmpty())
        val persistedIcon = runBlocking {
            withTimeout(5_000) { app().container.settingsRepository.settings.first { it.onboarded }.appIcon }
        }
        assertEquals(chosen, persistedIcon)
        assertCrashFreeSince(crashedBefore, "Finish 后")

        // 用户按 Home 回桌面 → onStop 安全退役旧 alias，桌面生效集合必须收敛为仅 {chosen}。
        assertTrue("UiDevice.pressHome 应成功", device.pressHome())
        val deadline = android.os.SystemClock.uptimeMillis() + 10_000
        while (android.os.SystemClock.uptimeMillis() < deadline &&
            LauncherIcon.readEffectiveSet(ctx) != setOf(chosen)
        ) {
            sleepMs(250)
        }
        assertEquals(
            "退后台后旧 alias 应退役、仅剩新图标集合 {${chosen}}",
            setOf(chosen),
            LauncherIcon.readEffectiveSet(ctx),
        )

        // 用户从桌面点击新图标进入：直达 Dashboard。
        runCatching { scenario?.close() }
        scenario = null
        sleepMs(300)
        launchViaAlias(chosen)
        val relaunchedDash = device.wait(Until.hasObject(By.text(dashTitle)), 20_000)
        assertTrue("经新桌面 alias 重进未出现 Dashboard；现场=${foregroundSummary()}", relaunchedDash)
        assertFalse(
            "已完成引导用户经新 alias 重进不得回到 Onboarding",
            device.hasObject(By.descContains(ctx.getString(R.string.onb_color_desc))),
        )
        assertEquals("重进后生效 alias 集合不变", setOf(chosen), LauncherIcon.readEffectiveSet(ctx))
        val afterRebootIcon = runBlocking { app().container.settingsRepository.settings.first().appIcon }
        assertEquals(persistedIcon, afterRebootIcon)
        assertNotNull("重进后进程应存活", pidOfApp())
        scenario?.onActivity { assertFalse("重进后 Activity 不应正在结束", it.isFinishing) }
    }

    @Test
    fun skipWithoutChangingIcon_keepsDefaultAlias_andNavigatesInPlaceToDashboard() {
        device.clickOnText(ctx.getString(R.string.onb_skip))
        val dashTitle = ctx.getString(R.string.dash_title)
        assertTrue("Skip 后未出现 Dashboard；现场=${foregroundSummary()}", device.wait(Until.hasObject(By.text(dashTitle)), 15_000))
        assertEquals(setOf(0), LauncherIcon.readEffectiveSet(ctx))
        val settings = runBlocking {
            withTimeout(5_000) { app().container.settingsRepository.settings.first { it.onboarded } }
        }
        assertEquals(0, settings.appIcon)
        assertTrue(device.executeShellCommand("pidof com.focus.app").trim().isNotEmpty())
    }

    private fun launchViaAlias(iconIndex: Int) {
        val alias = "${ctx.packageName}.Launcher${iconIndex + 1}"
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setClassName(ctx.packageName, alias)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        val resolved = ctx.packageManager.resolveActivity(intent, 0)
        assertNotNull("桌面入口 $alias 必须可解析", resolved)
        scenario = ActivityScenario.launch(intent)
    }

    private fun waitForOnboarding() {
        val desc = ctx.getString(R.string.onb_color_desc)
        val ok = device.wait(Until.hasObject(By.descContains(desc)), 20_000)
        if (!ok) throw AssertionError("引导页未出现($desc)；现场=${foregroundSummary()}")
        inst.waitForIdleSync()
    }

    private fun topResumedLine(): String =
        device.executeShellCommand("dumpsys activity activities")
            .lineSequence()
            .firstOrNull { it.contains("topResumedActivity") }
            ?: ""

    private fun pidOfApp(): String? =
        device.executeShellCommand("pidof com.focus.app").trim().takeIf { it.isNotEmpty() }

    private fun crashLogCount(): Int =
        device.executeShellCommand("logcat -b crash -d | grep -c 'FATAL EXCEPTION' || true").trim().toIntOrNull() ?: 0

    private fun assertCrashFreeSince(before: Int, stage: String) {
        val now = crashLogCount()
        assertTrue("$stage crash buffer 新增 FATAL（before=$before, now=$now）", now <= before)
    }

    private fun foregroundSummary(): String {
        val top = runCatching {
            device.executeShellCommand("dumpsys activity activities")
                .lineSequence()
                .filter { it.contains("ResumedActivity") || it.contains("mFocusedApp") }
                .take(5)
                .joinToString("\n")
        }.getOrDefault("")
        val pid = runCatching { device.executeShellCommand("pidof com.focus.app") }.getOrDefault("")
        val crashes = runCatching { device.executeShellCommand("logcat -b crash -d -t 80") }.getOrDefault("")
        return "pid=$pid\ntop=$top\ncrash=${crashes.takeLast(2500)}"
    }

    private fun sleepMs(ms: Long) = android.os.SystemClock.sleep(ms)

    private fun UiDevice.clickOnText(text: String) {
        val obj = wait(Until.findObject(By.text(text)), 8_000)
            ?: throw AssertionError("找不到文本节点：$text；现场=${foregroundSummary()}")
        val b = obj.visibleBounds
        click(b.centerX(), b.centerY())
        inst.waitForIdleSync()
    }

    private fun UiDevice.clickOnDesc(desc: String) {
        val obj = wait(Until.findObject(By.descContains(desc)), 8_000)
            ?: throw AssertionError("找不到 desc 节点：$desc；现场=${foregroundSummary()}")
        val b = obj.visibleBounds
        click(b.centerX(), b.centerY())
        inst.waitForIdleSync()
    }
}

package com.focus.app

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.focus.app.core.CrashLog
import com.focus.app.core.LauncherIcon
import com.focus.app.data.local.ActivityRecordEntity
import com.focus.app.data.local.TaskEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * PR1 验收 #2：返回用户（`onboarded = true` + Room 中已有任务与活动记录）冷启动直达 Dashboard，
 * 不执行 `pm clear`（不清空应用数据），不出现 Onboarding，不崩溃。
 *
 * 额外回归覆盖：
 * - DataStore 持久化 `appIcon = 1`（Launcher2）但当前系统启用 alias 为 Launcher1 时，
 *   冷启动绝不自动改 alias（旧版 `LauncherIcon.reconcile` 会在部分 ROM 上禁用当前 alias 杀进程）；
 * - 关闭 Activity 后再次冷启动仍直达 Dashboard，不重建回 Onboarding。
 */
@RunWith(AndroidJUnit4::class)
class ReturningUserLaunchInstrumentedTest {

    private val ctx: Context
        get() = ApplicationProvider.getApplicationContext()

    private val inst = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice
        get() = UiDevice.getInstance(inst)

    private fun app(): FocusApplication = ApplicationProvider.getApplicationContext()

    private var scenario: ActivityScenario<MainActivity>? = null
    private var seededTaskId: String = ""
    private var seededRecordId: String = ""
    private var aliasSetBefore: Set<Int> = emptySet()

    @Before
    fun seedReturningUserWithoutClearingData() {
        // 预授予通知权限，避免权限系统弹窗遮挡 Dashboard 首帧断言。
        device.executeShellCommand("pm grant ${ctx.packageName} android.permission.POST_NOTIFICATIONS")
        runCatching { CrashLog.file(ctx).delete() }

        runBlocking {
            val store = app().container.settingsDataStore
            // 等容器启动时的首次 v3 迁移结束，避免并发迁移写回覆盖本用例的 onboarded。
            withTimeoutOrNull(15_000) { store.migratedV3().first { it } }
            app().container.legacyMigrator.migrate()
            store.setMigratedV3(true)

            // 写入返回用户设置：已完成引导，偏好图标 = 1（Launcher2）。
            store.update {
                it.copy(onboarded = true, onboardStep = 2, appIcon = 1)
            }
            // 确认进程级共享 StateFlow 已发出新设置值。
            app().container.settingsRepository.settings.first { it.onboarded && it.appIcon == 1 }

            // 在 Room 中预置一条任务与一条活动记录（直接经 DAO 写入，不受重叠闸门历史数据影响）。
            seededTaskId = "returning-task-${System.nanoTime()}"
            seededRecordId = "returning-rec-${System.nanoTime()}"
            val now = System.currentTimeMillis()
            app().container.database.taskDao().upsert(
                TaskEntity(
                    id = seededTaskId,
                    title = "PR1 returning user seeded task",
                    note = "",
                    due = null,
                    slot = null,
                    segments = 2,
                    minutes = 25,
                    plannedMinutes = 50,
                    done = false,
                    deleted = false,
                    color = null,
                    orderIndex = 0,
                ),
            )
            app().container.database.activityDao().upsert(
                ActivityRecordEntity(
                    id = seededRecordId,
                    kind = "focus",
                    label = null,
                    taskId = seededTaskId,
                    startMs = now - 2 * 3_600_000L,
                    endMs = now - 2 * 3_600_000L + 25 * 60_000L,
                    sec = 25 * 60,
                    detail = null,
                ),
            )
            // 校验领域流已能读到预置数据。
            assertTrue(
                app().container.taskRepository.observeActiveTasks().first { list ->
                    list.any { it.id == seededTaskId }
                }.isNotEmpty(),
            )
        }

        // 固定当前桌面入口为 Launcher1（下标 0），与存储的 appIcon=1 故意不一致。
        LauncherIcon.apply(ctx, 0)
        val deadline = android.os.SystemClock.uptimeMillis() + 8_000
        while (android.os.SystemClock.uptimeMillis() < deadline && LauncherIcon.readEffectiveSet(ctx) != setOf(0)) {
            android.os.SystemClock.sleep(100)
        }
        aliasSetBefore = LauncherIcon.readEffectiveSet(ctx)
        assertTrue("Launcher1 应处于启用态", 0 in aliasSetBefore)
    }

    @After
    fun cleanUp() {
        runCatching { scenario?.close() }
        runBlocking {
            runCatching { app().container.database.taskDao().deleteActive(seededTaskId) }
            runCatching { app().container.database.activityDao().delete(seededRecordId) }
            runCatching {
                app().container.settingsDataStore.update {
                    it.copy(onboarded = false, appIcon = 0, onboardStep = 0)
                }
            }
        }
        LauncherIcon.apply(ctx, 0)
    }

    @Test
    fun returningUser_coldLaunchWithoutPmClear_opensDashboardDirectly() {
        // 第一次冷启动（不 pm clear）。
        launchAndAssertDashboard(timeoutMs = 20_000)

        // 关闭 Activity 再冷启动一次，验证持久化返回用户身份稳定直达 Dashboard。
        scenario?.close()
        launchAndAssertDashboard(timeoutMs = 15_000)
    }

    private fun launchAndAssertDashboard(timeoutMs: Long) {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val s = ActivityScenario.launch<MainActivity>(intent)
        scenario = s

        val dashTitle = ctx.getString(R.string.dash_title)
        val onbColorDesc = ctx.getString(R.string.onb_color_desc)
        val onbNext = ctx.getString(R.string.onb_next)

        val sawDashboard = device.wait(Until.hasObject(By.text(dashTitle)), timeoutMs)
        if (!sawDashboard) {
            val top = runCatching {
                device.executeShellCommand("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity'")
            }.getOrDefault("")
            val log = runCatching { device.executeShellCommand("logcat -d -t 300") }.getOrDefault("")
            throw AssertionError("返回用户冷启动未出现 Dashboard 标题($dashTitle)；top=$top\nLOG:\n" + log.takeLast(12000))
        }

        assertFalse("返回用户冷启动不得出现引导页色板", device.hasObject(By.descContains(onbColorDesc)))
        assertFalse("返回用户冷启动不得出现引导页下一步按钮", device.hasObject(By.text(onbNext)))
        s.onActivity { assertFalse("Dashboard 显示后 Activity 不应崩溃退出", it.isFinishing) }

        // 数据未被破坏：预置任务仍在 Room 可读。
        val tasks = runBlocking {
            app().container.database.taskDao().getActive()
        }
        assertTrue("Room 中预置任务不得因冷启动丢失", tasks.any { it.id == seededTaskId })

        // 冷启动绝不对账切换桌面 alias：生效集合保持启动前一致。
        assertEquals("冷启动不得修改当前生效的 Launcher alias", aliasSetBefore, LauncherIcon.readEffectiveSet(ctx))
    }
}

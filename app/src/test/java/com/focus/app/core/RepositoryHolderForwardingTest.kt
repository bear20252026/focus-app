package com.focus.app.core
import com.focus.app.domain.model.TaskKind

import com.focus.app.domain.repository.FakeActivityRepository
import com.focus.app.domain.repository.FakeSettingsRepository
import com.focus.app.domain.repository.FakeTaskRepository
import com.focus.app.domain.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * core 内存持有者 ↔ 领域假仓库的转发 / 乐观更新回归（替代旧 MemoryStore 仓库口径）。
 *
 * 每个用例：注入 Unconfined 作用域 + 对应领域假仓库，先断言本地 Compose 列表即时可见，
 * 再断言变更已同步转发到假仓库；不触达磁盘，不依赖 Android 框架。
 */
class RepositoryHolderForwardingTest {

    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val clock = FixedClock(epoch("2026-12-14T10:00:00"))

    // ---------- 任务持有者 ----------

    @Test
    fun addTask_updatesLocalAndForwardsToFake() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "写报告"))

        assertEquals(1, tasks.tasks.size)
        assertEquals("t1", fake.observeActiveTasks().first().first().id)
    }

    @Test
    fun create_trimsTitleAndReturnsTask() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        val created = tasks.create("  复盘  ", estMin = 25)

        assertEquals("复盘", created.title)
        assertEquals(25, created.minutes)
        assertEquals(created.id, fake.observeActiveTasks().first().first().id)
    }

    @Test
    fun toggleTaskDone_flipsLocalAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "A"))

        tasks.toggleTaskDone("t1")
        assertTrue(tasks.tasks.first().done)
        assertTrue(fake.observeActiveTasks().first().first().done)
    }

    @Test
    fun complete_marksDoneAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "A"))

        tasks.complete("t1")
        assertTrue(tasks.tasks.first().done)
        assertTrue(fake.observeActiveTasks().first().first().done)
    }

    @Test
    fun softDelete_movesToDeletedAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "A"))

        tasks.softDeleteTask("t1")
        assertEquals(0, tasks.tasks.size)
        assertEquals(1, tasks.deleted.size)
        assertEquals("t1", fake.observeDeletedTasks().first().first().id)
    }

    @Test
    fun restore_backToActiveAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "A"))
        tasks.softDeleteTask("t1")

        tasks.restoreTask("t1")
        assertEquals(1, tasks.tasks.size)
        assertEquals(0, tasks.deleted.size)
        assertEquals("t1", fake.observeActiveTasks().first().first().id)
    }

    @Test
    fun purge_removesDeletedAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "A"))
        tasks.softDeleteTask("t1")

        tasks.purgeTask("t1")
        assertEquals(0, tasks.deleted.size)
        assertEquals(0, fake.observeDeletedTasks().first().size)
    }

    @Test
    fun updateTask_replacesAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "A"))

        tasks.updateTask("t1", Task(id = "t1", title = "B", minutes = 40))
        assertEquals("B", tasks.tasks.first().title)
        assertEquals(40, fake.observeActiveTasks().first().first().minutes)
    }

    @Test
    fun updateTitle_changesTitleAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "A"))

        tasks.updateTitle("t1", "  新标题  ")
        assertEquals("新标题", tasks.tasks.first().title)
        assertEquals("新标题", fake.observeActiveTasks().first().first().title)
    }

    @Test
    fun move_reordersAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "a", title = "A"))
        tasks.addTask(Task(id = "b", title = "B"))
        tasks.addTask(Task(id = "c", title = "C"))

        tasks.move("a", 2)
        val ids = tasks.tasks.map { it.id }
        assertEquals(listOf("b", "c", "a"), ids)
        assertEquals(ids, fake.observeActiveTasks().first().map { it.id })
    }

    @Test
    fun bumpSegments_incrementsAndForwards() = runTest {
        val fake = FakeTaskRepository()
        val tasks = TaskRepository(clock = clock, scope = scope(), domain = fake)
        tasks.addTask(Task(id = "t1", title = "A", minutes = 25))

        tasks.bumpSegments("t1")
        assertEquals(1, tasks.tasks.first().segments)
        assertEquals(1, fake.observeActiveTasks().first().first().segments)
    }

    @Test
    fun filter_todayDueOrOverdue() {
        val tasks = TaskRepository(clock = clock)
        tasks.addTask(Task(id = "overdue", title = "O", due = "2026-12-01"))
        tasks.addTask(Task(id = "future", title = "F", due = "2026-12-31"))
        tasks.addTask(Task(id = "done", title = "D", due = "2026-12-01", done = true))

        val today = tasks.filter(TaskKind.TODAY).map { it.id }
        assertTrue("overdue 应在今日/逾期", "overdue" in today)
        assertFalse("future 不应在今日", "future" in today)
        assertFalse("已完成不应在今日", "done" in today)
    }

    // ---------- 活动记录持有者 ----------

    @Test
    fun addRecord_acceptedLocalAndForwards() = runTest {
        val fake = FakeActivityRepository()
        val activities = ActivityRepository(clock = clock, scope = scope(), domain = fake)
        val r = Record("r1", Record.KIND_FOCUS, null, "t1", 1_000, 61_000, 60)

        assertEquals(RecordResult.Accepted, activities.addRecord(r))
        assertEquals(1, activities.records.size)
        assertEquals(1, fake.all().size)
    }

    @Test
    fun addRecord_overlapRejectedNoLocalNoForward() = runTest {
        val fake = FakeActivityRepository()
        val activities = ActivityRepository(clock = clock, scope = scope(), domain = fake)
        activities.addRecord(Record("r1", Record.KIND_FOCUS, null, null, 1_000, 61_000, 60))

        val overlap = Record("r2", Record.KIND_FOCUS, null, null, 30_000, 90_000, 60)
        val result = activities.addRecord(overlap)

        assertTrue(result is RecordResult.Rejected)
        assertEquals(RecordGateReason.OVERLAP, (result as RecordResult.Rejected).reason)
        assertEquals(1, activities.records.size)
        assertEquals(1, fake.all().size)
    }

    @Test
    fun addRecord_invalidRejected() = runTest {
        val fake = FakeActivityRepository()
        val activities = ActivityRepository(clock = clock, scope = scope(), domain = fake)
        val bad = Record("r0", Record.KIND_FOCUS, null, null, 90_000, 30_000, 60)

        val result = activities.addRecord(bad)
        assertTrue(result is RecordResult.Rejected)
        assertEquals(0, activities.records.size)
        assertEquals(0, fake.all().size)
    }

    @Test
    fun addReadingActivity_recordsReading() = runTest {
        val fake = FakeActivityRepository()
        val activities = ActivityRepository(clock = clock, scope = scope(), domain = fake)

        assertEquals(RecordResult.Accepted, activities.addReadingActivity("读书", 20))
        assertEquals(Record.KIND_READING, activities.records.first().kind)
        assertEquals("读书", activities.records.first().label)
        assertEquals(1, fake.all().size)
    }

    @Test
    fun addManualRecord_focusLinksTaskAndForwards() = runTest {
        val fake = FakeActivityRepository()
        val activities = ActivityRepository(clock = clock, scope = scope(), domain = fake)

        val result = activities.addManualRecord(
            kind = Record.KIND_FOCUS,
            startMs = 1_000,
            endMs = 61_000,
            taskId = "t1",
            detail = "复核数据",
        )
        assertEquals(RecordResult.Accepted, result)
        assertEquals("t1", activities.records.first().taskId)
        assertEquals("复核数据", activities.records.first().detail)
        assertEquals(1, fake.all().size)
    }

    @Test
    fun recordsVersionIncrementsOnAdd() {
        val activities = ActivityRepository(clock = clock)
        val before = activities.recordsVersion
        activities.addRecord(Record("r1", Record.KIND_FOCUS, null, null, 1_000, 61_000, 60))
        assertTrue(activities.recordsVersion > before)
    }

    // ---------- 设置持有者 ----------

    @Test
    fun setShortBreakMin_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setShortBreakMin(8)

        assertEquals(8, settings.shortBreakMin)
        assertEquals(8, fake.settings.value.shortBreakMin)
    }

    @Test
    fun setLongBreakMin_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setLongBreakMin(25)

        assertEquals(25, settings.longBreakMin)
        assertEquals(25, fake.settings.value.longBreakMin)
    }

    @Test
    fun setThemeMode_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setThemeMode(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, settings.themeMode)
        assertEquals(com.focus.app.domain.model.ThemeMode.DARK, fake.settings.value.themeMode)
    }

    @Test
    fun setGoal_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setGoal(6)

        assertEquals(6, settings.goal)
        assertEquals(6, fake.settings.value.dailyGoal)
    }

    @Test
    fun setLang_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setLang(Lang.ZH)

        assertEquals(Lang.ZH, settings.lang)
        assertEquals(com.focus.app.domain.model.Lang.ZH, fake.settings.value.lang)
    }

    @Test
    fun setNotifications_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setNotifications(false)

        assertFalse(settings.notifications)
        assertFalse(fake.settings.value.notifications)
    }

    @Test
    fun setPreventSleep_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setPreventSleep(true)

        assertTrue(settings.preventSleep)
        assertTrue(fake.settings.value.preventSleep)
    }

    @Test
    fun setAppIcon_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setAppIcon(2)

        assertEquals(2, settings.appIcon)
        assertEquals(2, fake.settings.value.appIcon)
    }

    @Test
    fun setWeekStart_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setWeekStart(1)

        assertEquals(1, settings.weekStart)
        assertEquals(1, fake.settings.value.weekStart)
    }

    @Test
    fun setActCompareWeek_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setActCompareWeek(false)

        assertFalse(settings.actCompareWeek)
        assertFalse(fake.settings.value.compareFlags.week)
    }

    @Test
    fun setDashOrder_forwardsToFake() = runTest {
        val fake = FakeSettingsRepository()
        val settings = SettingsRepository(scope = scope(), domain = fake)
        settings.setDashOrder(listOf("timeline", "overview"))

        assertEquals(listOf("timeline", "overview"), settings.dashOrder)
        assertEquals(listOf("timeline", "overview"), fake.settings.value.dashOrder)
    }
}

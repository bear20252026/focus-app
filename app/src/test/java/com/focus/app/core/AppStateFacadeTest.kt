package com.focus.app.core
import com.focus.app.domain.model.TaskKind

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AppState 外壳门面的纯内存行为回归（注入 FixedClock，无领域仓库 / 无磁盘）。
 * 锁定任务 CRUD、记录落库、设置回读与计时开关的即时可见性。
 */
class AppStateFacadeTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun create_addsActiveTask() {
        val st = SessionHarness(clock())
        st.create("写报告", estMin = 25)
        assertEquals(1, st.tasks.size)
        assertEquals("写报告", st.tasks.first().title)
    }

    @Test
    fun toggleTaskDone_completesTask() {
        val st = SessionHarness(clock())
        st.create("A", estMin = 25)
        val id = st.tasks.first().id

        st.toggleTaskDone(id)
        assertTrue(st.tasks.first().done)
        assertEquals(1, st.count(TaskKind.DONE))
    }

    @Test
    fun uncomplete_reopensTask() {
        val st = SessionHarness(clock())
        st.create("A", estMin = 25)
        val id = st.tasks.first().id
        st.complete(id)
        st.uncomplete(id)

        assertFalse(st.tasks.first().done)
        assertEquals(1, st.count(TaskKind.ALL))
    }

    @Test
    fun softDelete_movesToDeletedList() {
        val st = SessionHarness(clock())
        st.create("A", estMin = 25)
        val id = st.tasks.first().id

        st.softDeleteTask(id)
        assertEquals(0, st.tasks.size)
        assertEquals(1, st.deleted.size)
    }

    @Test
    fun restoreTask_backToActive() {
        val st = SessionHarness(clock())
        st.create("A", estMin = 25)
        val id = st.tasks.first().id
        st.softDeleteTask(id)

        st.restoreTask(id)
        assertEquals(1, st.tasks.size)
        assertEquals(0, st.deleted.size)
    }

    @Test
    fun purgeTask_removesDeleted() {
        val st = SessionHarness(clock())
        st.create("A", estMin = 25)
        val id = st.tasks.first().id
        st.softDeleteTask(id)

        st.purgeTask(id)
        assertEquals(0, st.deleted.size)
    }

    @Test
    fun countAll_reflectsActiveTasks() {
        val st = SessionHarness(clock())
        st.create("A", estMin = 25)
        st.create("B", estMin = 25)
        assertEquals(2, st.count(TaskKind.ALL))
    }

    @Test
    fun sortedForToday_filtersDueOrOverdue() {
        val st = SessionHarness(clock())
        st.create("逾期", dueMs = epochMs("2026-12-01T09:00:00"), estMin = 25)
        st.create("未来", dueMs = epochMs("2026-12-31T09:00:00"), estMin = 25)

        val today = st.sortedFor(TaskKind.TODAY).map { it.title }
        assertTrue("逾期应在今日/逾期", "逾期" in today)
        assertFalse("未来不应在今日", "未来" in today)
    }

    @Test
    fun addManualRecord_persistsFocusRecord() {
        val st = SessionHarness(clock())
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.addManualRecord(
            kind = Record.KIND_FOCUS,
            startMs = epochMs("2026-12-13T10:00:00"),
            endMs = epochMs("2026-12-13T10:25:00"),
            taskId = "t1",
            detail = "复核",
        )

        assertEquals(1, st.records.size)
        assertEquals(Record.KIND_FOCUS, st.records.first().kind)
        assertEquals(1500, st.records.first().sec)
        assertEquals("复核", st.records.first().detail)
    }

    @Test
    fun addReadingActivity_persistsReading() {
        val st = SessionHarness(clock())
        st.addReadingActivity("读书", 20)

        assertEquals(1, st.records.size)
        assertEquals(Record.KIND_READING, st.records.first().kind)
        assertEquals("读书", st.records.first().label)
    }

    @Test
    fun minutesToday_sumsFocusSeconds() {
        val st = SessionHarness(clock())
        st.addManualRecord(
            kind = Record.KIND_FOCUS,
            startMs = epochMs("2026-12-13T10:00:00"),
            endMs = epochMs("2026-12-13T10:25:00"),
        )
        st.addManualRecord(
            kind = Record.KIND_READING,
            startMs = epochMs("2026-12-13T11:00:00"),
            endMs = epochMs("2026-12-13T11:20:00"),
        )

        assertEquals(25, st.minutes(DateRange.TODAY))
    }

    @Test
    fun goalSetter_reflectsOnState() {
        val st = SessionHarness(clock())
        st.setGoal(6)
        assertEquals(6, st.goal)
    }

    @Test
    fun notificationsSetter_reflectsOnState() {
        val st = SessionHarness(clock())
        st.setNotifications(false)
        assertFalse(st.notifications)
    }

    @Test
    fun shortBreakMinSetter_reflectsOnState() {
        val st = SessionHarness(clock())
        st.setShortBreakMin(8)
        assertEquals(8, st.shortBreakMin)
    }

    @Test
    fun setPhase_movesPhase() {
        val st = SessionHarness(clock())
        st.setPhase(2)
        assertEquals(2, st.timerPhase)
    }

    @Test
    fun toggleTimer_startsRunning() {
        val st = SessionHarness(clock())
        st.setPhase(1)
        st.toggleTimer()
        assertTrue(st.timerRunning)
    }

    private fun epochMs(iso: String): Long = epoch(iso)
}

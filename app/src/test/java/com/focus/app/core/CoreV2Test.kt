package com.focus.app.core

import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** CORE_V2 验收：休息 / 读书落库、分 kind 汇总、任务 CRUD 全流程、设置往返、空态工厂。 */
class CoreV2Test {

    @JvmField
    @Rule
    val tz = FixedTimezoneRule()

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    private fun rec(
        kind: String,
        date: String,
        min: Int,
        sec: Int,
        taskId: String? = null,
        label: String? = null,
    ): Record {
        val zone = TEST_ZONE
        val start = isoToMs(date, zone) + min * 60_000L
        return Record(
            id = "r-$date-$min", kind = kind, label = label, taskId = taskId,
            startMs = start, endMs = start + sec * 1000L, sec = sec,
        )
    }

    @Test
    fun emptyStateHasZeroTasksRecordsAndDefaultSettings() {
        val store = MemoryStore()
        val st = AppState.empty(store, clock())
        assertTrue(st.tasks.isEmpty())
        assertTrue(st.records.isEmpty())
        assertTrue(st.deleted.isEmpty())
        assertEquals(Repo.GOAL_DEFAULT, st.goal)
        assertEquals(0, st.weekStart)
        assertTrue(st.notifications)
        assertEquals(5, st.shortBreakMin)
        assertEquals(20, st.longBreakMin)
    }

    @Test
    fun shortBreakPhaseFinishesAndPersistsShortRecord() {
        val c = clock()
        val st = AppState(c)
        st.setPhase(2) // short 5 分钟
        st.toggleTimer()
        c.ms += 5 * 60_000L
        st.tick()

        assertEquals(1, st.records.size)
        val r = st.records.first()
        assertEquals(Record.KIND_SHORT, r.kind)
        assertEquals(300, r.sec)
        assertNull(r.taskId)
        assertEquals(st.today, Repo.recordDate(r, c.zone()))
    }

    @Test
    fun longBreakPhaseFinishesAndPersistsLongRecord() {
        val c = clock()
        val st = AppState(c)
        st.setPhase(3) // long 20 分钟
        st.toggleTimer()
        c.ms += 20 * 60_000L
        st.tick()

        assertEquals(1, st.records.size)
        val r = st.records.first()
        assertEquals(Record.KIND_LONG, r.kind)
        assertEquals(20 * 60, r.sec)
    }

    @Test
    fun readingActivityPersistsWithLabel() {
        val st = AppState(clock())
        st.addReadingActivity("读书", 30)

        assertEquals(1, st.records.size)
        val r = st.records.first()
        assertEquals(Record.KIND_READING, r.kind)
        assertEquals("读书", r.label)
        assertEquals(1800, r.sec)
        assertEquals(1, st.rangeSummary(DateRange.ALL).reading.count)
        assertEquals(1800, st.rangeSummary(DateRange.ALL).reading.sec)
    }

    @Test
    fun summaryAggregatesByKindForDayAndRange() {
        val st = AppState(clock())
        val today = st.today
        st.addRecord(rec(Record.KIND_FOCUS, today, 600, 1500, taskId = "t1"))
        st.addRecord(rec(Record.KIND_FOCUS, today, 630, 600, taskId = "t1"))
        st.addRecord(rec(Record.KIND_SHORT, today, 650, 300))
        st.addRecord(rec(Record.KIND_LONG, today, 665, 1200))
        st.addRecord(rec(Record.KIND_READING, today, 695, 1800, label = "读书"))

        val day = st.summaryOf(st.nowDate)
        assertEquals(2, day.focus.count)
        assertEquals(2100, day.focus.sec)
        assertEquals(1, day.short.count)
        assertEquals(300, day.short.sec)
        assertEquals(1, day.long.count)
        assertEquals(1200, day.long.sec)
        assertEquals(1, day.reading.count)
        assertEquals(1800, day.reading.sec)

        val all = st.rangeSummary(DateRange.ALL)
        assertEquals(day.focus.count, all.focus.count)
        assertEquals(day.reading.sec, all.reading.sec)
    }

    @Test
    fun crudFullFlowCreateCompleteDeleteRestorePurgeRename() {
        val c = clock()
        val st = AppState(c)
        val dueMs = epoch("2026-12-13T10:00:00")

        val t = st.create("写报告", "备注", dueMs = dueMs, slot = "morning", estMin = 30)
        assertEquals(1, st.count(TaskKind.ALL))
        assertEquals(1, st.count(TaskKind.TODAY))
        val existing = checkNotNull(st.taskById(t.id))
        assertEquals(st.today, existing.due)
        assertEquals("morning", existing.slot)
        assertEquals(30, existing.minutes)

        st.complete(t.id)
        assertEquals(0, st.count(TaskKind.TODAY))
        assertEquals(1, st.count(TaskKind.DONE))

        st.uncomplete(t.id)
        assertEquals(1, st.count(TaskKind.TODAY))
        assertEquals(0, st.count(TaskKind.DONE))

        st.updateTitle(t.id, "写周报")
        assertEquals("写周报", checkNotNull(st.taskById(t.id)).title)

        st.softDeleteTask(t.id)
        assertEquals(1, st.deleted.size)
        assertFalse(st.tasks.any { it.id == t.id })

        st.restoreTask(t.id)
        assertTrue(st.tasks.any { it.id == t.id })
        assertEquals(0, st.deleted.size)

        st.softDeleteTask(t.id)
        st.purgeTask(t.id)
        assertEquals(0, st.deleted.size)
        assertEquals(0, st.tasks.size)
    }

    @Test
    fun taskFiltersAndSortFollowClockAndMode() {
        val st = AppState(clock())
        st.create("今天的事", dueMs = epoch("2026-12-13T09:00:00"))
        st.create("明天的事", dueMs = epoch("2026-12-14T09:00:00"))

        assertEquals(1, st.filter(TaskKind.TODAY).size)
        assertEquals(1, st.filter(TaskKind.DUE).size)
        assertEquals(2, st.filter(TaskKind.ALL).size)

        val byName = Repo.sort(st.filter(TaskKind.ALL), SortMode.NAME)
        assertEquals("今天的事", byName.first().title)
    }

    @Test
    fun settingsRoundTripAcrossColdStart() {
        val store = MemoryStore()
        val a = AppState(store, clock())
        a.setWeekStart(3)
        a.setNotifications(true)
        a.setShortBreakMin(8)
        a.setLongBreakMin(25)
        a.setLang(Lang.EN)
        a.setGoal(7)

        val b = AppState(store, clock())
        assertEquals(3, b.weekStart)
        assertTrue(b.notifications)
        assertEquals(8, b.shortBreakMin)
        assertEquals(25, b.longBreakMin)
        assertEquals(Lang.EN, b.lang)
        assertEquals(7, b.goal)

        // 休息时长设置生效到相位总时长。
        b.setPhase(2)
        assertEquals(8 * 60, b.timerTotalSec)
        b.setPhase(3)
        assertEquals(25 * 60, b.timerTotalSec)
    }
}

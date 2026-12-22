package com.focus.app.core
import com.focus.app.domain.model.TaskKind

import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 日期 / 区间全部由注入时钟推导：跨天、跨月、跨年任务分组与统计区间跟随变化。 */
class TimeTransitionTest {

    @JvmField
    @Rule
    val tz = FixedTimezoneRule()

    @Test
    fun crossYearDateDerivation() {
        val clock = FixedClock(epoch("2026-12-31T23:59:00"))
        val st = SessionHarness(clock)
        assertEquals("2026-12-31", st.today)
        assertEquals(2026, st.nowDate.year)
        assertEquals(12, st.nowDate.month)
        assertEquals(4, st.weekdayIndex) // Thursday → 4（周日 = 0）
        assertEquals("2026-12-01", st.monthStart)

        clock.ms = epoch("2027-01-01T00:01:00")
        assertEquals("2027-01-01", st.today)
        assertEquals(2027, st.nowDate.year)
        assertEquals(1, st.nowDate.month)
        assertEquals(5, st.weekdayIndex) // Friday → 5
        assertEquals("2027-01-01", st.monthStart)
    }

    @Test
    fun crossMonthWithoutYear() {
        val clock = FixedClock(epoch("2026-03-31T23:59:00"))
        val st = SessionHarness(clock)
        assertEquals(3, st.nowDate.month)
        clock.ms = epoch("2026-04-01T00:01:00")
        assertEquals(4, st.nowDate.month)
        assertEquals(2026, st.nowDate.year)
    }

    @Test
    fun taskGroupingFollowsToday() {
        val clock = FixedClock(epoch("2026-12-31T23:59:00"))
        val st = SessionHarness(clock)
        st.addTask(Task(id = "a", title = "A", due = "2026-12-31"))
        st.addTask(Task(id = "b", title = "B", due = "2027-01-02"))
        assertEquals(1, st.count(TaskKind.TODAY))
        assertEquals(1, st.count(TaskKind.DUE))

        clock.ms = epoch("2027-01-01T00:01:00")
        // R30 #7：TODAY 口径 = 今天到期或已逾期，a 已逾期仍计入 TODAY；b 仍为即将到期。
        assertEquals(1, st.count(TaskKind.TODAY))
        assertEquals(1, st.count(TaskKind.DUE))
    }

    @Test
    fun activityRangesFollowToday() {
        val clock = FixedClock(epoch("2026-12-31T23:59:00"))
        val st = SessionHarness(clock)
        st.addRecord(Record("x", 700, 710, 600, "2026-12-31"))
        assertEquals(1, st.rangeStats(DateRange.MONTH).sessions)
        assertEquals(1, st.rangeStats(DateRange.TODAY).sessions)

        clock.ms = epoch("2027-01-01T00:01:00")
        assertEquals(0, st.rangeStats(DateRange.MONTH).sessions)
        assertEquals(0, st.rangeStats(DateRange.TODAY).sessions)
        st.addRecord(Record("y", 300, 310, 300, "2027-01-01"))
        assertEquals(1, st.rangeStats(DateRange.MONTH).sessions)
        assertEquals(1, st.rangeStats(DateRange.TODAY).sessions)
    }

    @Test
    fun weekBarsAggregateRealRecordsTodayFirst() {
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val st = SessionHarness(clock)
        st.addRecord(Record("x", 700, 725, 1500, "2026-12-13"))
        st.addRecord(Record("y", 100, 110, 600, "2026-12-12"))
        val week = st.weekBars()
        assertEquals(7, week.size)
        assertEquals(1, week[0]) // 今天
        assertEquals(1, week[1]) // 昨天
        assertEquals(0, week[2])
    }

    @Test
    fun yearMonthsAggregateRealRecords() {
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val st = SessionHarness(clock)
        st.addRecord(Record("x", 700, 725, 1500, "2026-12-31")) // 25 min
        st.addRecord(Record("y", 100, 110, 600, "2026-11-30")) // 10 min
        val months2026 = st.yearMonths(2026)
        assertEquals(10, months2026[10])
        assertEquals(25, months2026[11])
        assertEquals(0, months2026[0])
    }
}

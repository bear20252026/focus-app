package com.focus.app.core

import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * R30 C 线回归：活动统计口径 / 趋势差值 / 只读列表失效。
 * - yearMonths 先汇总秒再除 60，可信记录过滤；
 * - 周期差值对比上一等长周期：up/down/flat/无基线隐藏；
 * - 记录写入自增 recordsVersion，只读包装身份稳定。
 */
class R30StatsTrendTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val today = "2026-12-16"

    private fun clock() = FixedClock(epoch("2026-12-16T10:00:00"))

    private fun rec(id: String, date: String, sec: Int, kind: String = Record.KIND_FOCUS): Record {
        val start = LocalDate.parse(date).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        return Record(id, kind, null, null, start, start + sec * 1000L, sec)
    }

    @Test
    fun yearMonths_sumsSecondsFirst_thenDividesBySixty() {
        // 两条各 40 秒：逐记录截断会得 0+0=0；先求和 80 秒 → 1 分钟。
        val records = listOf(
            rec("a", today, 40),
            rec("b", today, 40),
        )
        val months = Repo.yearMonths(records, 2026, zone)
        assertEquals(1, months[11])
    }

    @Test
    fun yearMonths_excludesImplausibleAndNonFocus() {
        val records = listOf(
            rec("bad", today, 0),
            rec("short", today, 300, Record.KIND_SHORT),
        )
        val months = Repo.yearMonths(records, 2026, zone)
        assertEquals(0, months[11])
    }

    @Test
    fun periodCountDelta_todayUp_hasBaseline() {
        val records = listOf(
            rec("a", today, 300),
            rec("b", today, 300),
            rec("c", "2026-12-15", 300),
        )
        val delta = Repo.periodCountDelta(records, DateRange.TODAY, today, zone, weekStart = 0)
        assertEquals(2, delta.current)
        assertEquals(1, delta.previous)
        assertEquals(1, delta.trend)
        assertTrue(delta.hasBaseline)
    }

    @Test
    fun periodSecDelta_downward() {
        val records = listOf(
            rec("a", today, 300),
            rec("b", "2026-12-15", 900),
        )
        val delta = Repo.periodSecDelta(records, DateRange.TODAY, today, zone, weekStart = 0)
        assertEquals(300, delta.current)
        assertEquals(900, delta.previous)
        assertEquals(-1, delta.trend)
        assertTrue(delta.hasBaseline)
    }

    @Test
    fun periodDelta_flatAndNoBaseline_hidesBadge() {
        val flat = Repo.periodCountDelta(
            listOf(rec("a", today, 300), rec("b", "2026-12-15", 300)),
            DateRange.TODAY, today, zone, 0,
        )
        assertEquals(0, flat.trend)
        assertTrue(flat.hasBaseline)

        val empty = Repo.periodCountDelta(emptyList(), DateRange.TODAY, today, zone, 0)
        assertFalse(empty.hasBaseline)
        assertEquals(0, empty.trend)
    }

    @Test
    fun monthSessionDelta_comparesPreviousMonth() {
        val records = listOf(
            rec("a", "2026-12-16", 300),
            rec("b", "2026-12-16", 300),
            rec("c", "2026-11-20", 300),
        )
        val delta = Repo.monthSessionDelta(records, 2026, 12, zone)
        assertEquals(2, delta.current)
        assertEquals(1, delta.previous)
        assertEquals(1, delta.trend)
    }

    @Test
    fun recordsFlow_emitsUpdatedImmutableListOnWrite() = kotlinx.coroutines.runBlocking {
        val repo = com.focus.app.domain.repository.FakeActivityRepository()
        val view: List<com.focus.app.domain.model.ActivityRecord> =
            repo.observeRecords(0L, Long.MAX_VALUE).first { true }
        assertEquals(0, view.size)
        repo.addValidated(
            com.focus.app.domain.model.ActivityRecord(
                id = "r-x", kind = com.focus.app.domain.model.ActivityRecord.KIND_FOCUS,
                startMs = 0L, endMs = 60_000L, sec = 60,
            ),
        )
        val after = repo.observeRecords(0L, Long.MAX_VALUE).first { true }
        assertEquals(1, after.size)
        // 领域 Flow 快照为不可变列表：旧引用保持空快照，不被原地改写。
        assertEquals(0, view.size)
    }

    @Test
    fun inRange_excludesFutureToday() {
        val records = listOf(
            rec("a", today, 300),
            rec("future", "2026-12-20", 300),
        )
        val stats = Repo.rangeStats(records, DateRange.WEEK, today, zone)
        assertEquals(1, stats.sessions)
    }
}

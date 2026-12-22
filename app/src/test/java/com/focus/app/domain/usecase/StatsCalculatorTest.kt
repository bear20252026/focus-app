package com.focus.app.domain.usecase

import com.focus.app.domain.model.ActivityRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** [StatsCalculator] 月度聚合纯 JVM 回归。 */
class StatsCalculatorTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun epoch(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()

    private fun focus(id: String, start: Long, end: Long, sec: Int) = ActivityRecord(
        id = id,
        kind = ActivityRecord.KIND_FOCUS,
        startMs = start,
        endMs = end,
        sec = sec,
    )

    @Test
    fun monthTotalsAggregatesMinutesSessionsActiveDays() {
        val records = listOf(
            focus("r1", epoch(2026, 6, 15, 10, 0), epoch(2026, 6, 15, 10, 25), 25 * 60),
            focus("r2", epoch(2026, 6, 15, 11, 0), epoch(2026, 6, 15, 11, 25), 25 * 60),
            focus("r3", epoch(2026, 7, 2, 9, 0), epoch(2026, 7, 2, 9, 10), 10 * 60),
        )

        val totals = StatsCalculator.monthTotals(records, 2026, zone)

        val june = totals.first { it.month == 6 }
        assertEquals(50, june.focusMinutes)
        assertEquals(2, june.sessions)
        assertEquals(1, june.activeDays)

        val july = totals.first { it.month == 7 }
        assertEquals(10, july.focusMinutes)
        assertEquals(1, july.sessions)
        assertEquals(1, july.activeDays)

        val jan = totals.first { it.month == 1 }
        assertEquals(0, jan.focusMinutes)
        assertEquals(0, jan.sessions)
        assertEquals(0, jan.activeDays)
    }

    @Test
    fun outOfYearRecordsAreExcluded() {
        val records = listOf(
            focus("r1", epoch(2025, 12, 31, 23, 0), epoch(2025, 12, 31, 23, 25), 25 * 60),
        )
        val totals = StatsCalculator.monthTotals(records, 2026, zone)
        assertTrue(totals.all { it.sessions == 0 })
    }
}

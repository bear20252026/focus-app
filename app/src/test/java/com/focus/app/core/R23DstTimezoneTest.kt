package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * R23-P2 DST 时区边界回归锁（纯 JVM，注入显式时区，不依赖系统默认时区）。
 *
 * 覆盖 America/New_York 两个 2024 切换日：
 * - 2024-03-10 春令开始（本地日 23h，02:00 → 03:00 跳时）；
 * - 2024-11-03 夏令结束（本地日 25h，02:00 → 01:00 回拨）；
 * 校验当天记录归属日、墙钟分钟切分不跳错；另锁闰年 / 平年 2 月天数与跨 DST 日的日历偏移。
 */
class R23DstTimezoneTest {

    private val ny: ZoneId = ZoneId.of("America/New_York")

    private fun ms(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, ny).toInstant().toEpochMilli()

    private fun rec(startMs: Long) = Record(
        id = "dst", kind = Record.KIND_FOCUS, label = null, taskId = null,
        startMs = startMs, endMs = startMs + 60_000L, sec = 60,
    )

    @Test
    fun springForward_recordBelongsToTransitionDate() {
        // 跳时前 01:30 与跳时后 03:30 都归属 2024-03-10。
        assertEquals("2024-03-10", Repo.recordDate(rec(ms(2024, 3, 10, 1, 30)), ny))
        assertEquals("2024-03-10", Repo.recordDate(rec(ms(2024, 3, 10, 3, 30)), ny))
        // 跳时后墙钟分钟按 03:30 折算，不回退到消失的 02:30。
        assertEquals(210, minuteOfDay(ms(2024, 3, 10, 3, 30), ny))
        assertEquals(90, minuteOfDay(ms(2024, 3, 10, 1, 30), ny))
    }

    @Test
    fun fallBack_recordBelongsToTransitionDate() {
        // 回拨日凌晨与深夜都归属 2024-11-03（25h 日不产生跨日错分）。
        assertEquals("2024-11-03", Repo.recordDate(rec(ms(2024, 11, 3, 0, 30)), ny))
        assertEquals("2024-11-03", Repo.recordDate(rec(ms(2024, 11, 3, 23, 30)), ny))
        assertEquals(30, minuteOfDay(ms(2024, 11, 3, 0, 30), ny))
        assertEquals(23 * 60 + 30, minuteOfDay(ms(2024, 11, 3, 23, 30), ny))
    }

    @Test
    fun daysInMonth_leapAndNonLeapFebruaryAndMarch() {
        assertEquals(29, Repo.daysInMonth("2024-02-10")) // 闰年 2 月
        assertEquals(28, Repo.daysInMonth("2026-02-10")) // 平年 2 月
        assertEquals(31, Repo.daysInMonth("2024-03-10"))
    }

    @Test
    fun shiftDay_acrossDSTBoundary_keepsCalendarDate() {
        assertEquals("2024-03-11", shiftDay("2024-03-10", 1, ny))
        assertEquals("2024-11-02", shiftDay("2024-11-03", -1, ny))
    }
}

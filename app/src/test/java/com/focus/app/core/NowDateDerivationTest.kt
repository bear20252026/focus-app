package com.focus.app.core

import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * `AppState.nowDate` 派生一致性：ms / iso / 年 / 月 / 日 / 星期必须取自同一次
 * 时钟读取，避免跨午夜两次取 now 导致字段不一致。
 */
class NowDateDerivationTest {

    @JvmField
    @Rule
    val tz = FixedTimezoneRule()

    @Test fun fields_share_single_timestamp() {
        val clock = FixedClock(epoch("2026-12-17T08:30:00"))
        val st = SessionHarness(clock)
        val day = st.nowDate

        assertEquals(epoch("2026-12-17T08:30:00"), day.ms)
        assertEquals("2026-12-17", day.iso)
        assertEquals(2026, day.year)
        assertEquals(12, day.month)
        assertEquals(17, day.dayOfMonth)

        val cal = Calendar.getInstance(TimeZone.getTimeZone(TEST_ZONE))
        cal.timeInMillis = day.ms
        assertEquals(cal.get(Calendar.DAY_OF_WEEK) - 1, day.weekdayIndex)
    }

    @Test fun midnight_rollover_keeps_fields_consistent() {
        val clock = FixedClock(epoch("2026-12-31T23:59:59"))
        val st = SessionHarness(clock)
        val before = st.nowDate
        assertEquals("2026-12-31", before.iso)
        assertEquals(2026, before.year)
        assertEquals(12, before.month)

        clock.ms = epoch("2027-01-01T00:00:01")
        val after = st.nowDate
        // 跨天后整组字段一起翻到新年，不出现 ms 属次日而 iso 仍是前一日的混用。
        assertEquals("2027-01-01", after.iso)
        assertEquals(2027, after.year)
        assertEquals(1, after.month)
        assertEquals(1, after.dayOfMonth)
        assertEquals(after.ms, epoch("2027-01-01T00:00:01"))
    }
}

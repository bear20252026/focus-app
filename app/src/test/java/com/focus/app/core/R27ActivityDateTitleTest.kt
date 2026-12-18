package com.focus.app.core

import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test

/** R27 活动页大标题日期规则（偏移 0/-1/-2/更早，中英双语）。 */
class R27ActivityDateTitleTest {

    @JvmField
    @Rule
    val tz = FixedTimezoneRule()

    private val ms14 = 1_766_000_000_000L

    private fun zh(offset: Int, ms: Long) = ActivityDateTitle.label(
        Lang.ZH, offset, ms, "今天", "昨天", "前天",
    )

    private fun en(offset: Int, ms: Long) = ActivityDateTitle.label(
        Lang.EN, offset, ms, "Today", "Yesterday", "2 days ago",
    )

    @Test fun zh_today_yesterday_day_before() {
        assertEquals("今天", zh(0, ms14))
        assertEquals("昨天", zh(-1, ms14))
        assertEquals("前天", zh(-2, ms14))
    }

    @Test fun zh_earlier_uses_full_ymd() {
        val dec14 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
            clear(); set(2026, java.util.Calendar.DECEMBER, 14, 12, 0, 0)
        }.timeInMillis
        assertEquals("2026年12月14日", zh(-3, dec14))
    }

    @Test fun en_today_yesterday_and_earlier() {
        val dec14 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
            clear(); set(2026, java.util.Calendar.DECEMBER, 14, 12, 0, 0)
        }.timeInMillis
        assertEquals("Today", en(0, dec14))
        assertEquals("Yesterday", en(-1, dec14))
        assertEquals("2 days ago", en(-2, dec14))
        assertEquals("Dec 14, 2026", en(-3, dec14))
    }

    @Test fun offset_days_and_kind() {
        assertEquals(0, ActivityDateTitle.offsetDays("2026-12-17", "2026-12-17"))
        assertEquals(-1, ActivityDateTitle.offsetDays("2026-12-17", "2026-12-16"))
        assertEquals(-2, ActivityDateTitle.offsetDays("2026-12-17", "2026-12-15"))
        assertEquals(-4, ActivityDateTitle.offsetDays("2026-12-17", "2026-12-13"))
        assertEquals(1, ActivityDateTitle.offsetDays("2026-12-17", "2026-12-18"))
        assertEquals(ActivityDateKind.TODAY, ActivityDateTitle.kind(0))
        assertEquals(ActivityDateKind.YESTERDAY, ActivityDateTitle.kind(-1))
        assertEquals(ActivityDateKind.DAY_BEFORE, ActivityDateTitle.kind(-2))
        assertEquals(ActivityDateKind.FULL, ActivityDateTitle.kind(-3))
    }
}

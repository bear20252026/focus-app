package com.focus.app

import com.focus.app.ui.feature.activity.ShareCardKind
import com.focus.app.ui.feature.activity.shareCardSpecFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class R27ShareCardSpecTest {
    @Test fun pageOrderMapsToFourKinds() {
        assertEquals(ShareCardKind.QUOTE, shareCardSpecFor(0, "2026年12月14日", 1, 25, 4, 2026, 12, 8, 30).kind)
        assertEquals(ShareCardKind.LAMP_RING, shareCardSpecFor(1, "2026年12月14日", 1, 25, 4, 2026, 12, 8, 30).kind)
        assertEquals(ShareCardKind.PROGRESS, shareCardSpecFor(2, "2026年12月14日", 1, 25, 4, 2026, 12, 8, 30).kind)
        assertEquals(ShareCardKind.MONTH, shareCardSpecFor(3, "2026年12月14日", 1, 85, 4, 2026, 12, 8, 30).kind)
    }

    @Test fun exportSpecCarriesRealDataNotTemplate() {
        val a = shareCardSpecFor(0, "2026年12月14日", 1, 25, 4, 2026, 12, 8, 30)
        val b = shareCardSpecFor(0, "2026年12月16日", 3, 85, 4, 2026, 12, 8, 30)
        assertEquals("2026年12月14日", a.dateText)
        assertEquals(1, a.sessions)
        assertEquals(25, a.minutes)
        assertEquals(85, b.minutes)
        assertNotEquals(a, b)
    }

    @Test fun monthCardUsesMonthAggregateFields() {
        val m = shareCardSpecFor(2, "2026年12月14日", 1, 25, 4, 2026, 11, 5, 42)
        assertEquals(11, m.month)
        assertEquals(5, m.monthSessions)
        assertEquals(42, m.monthMinutes)
    }
}

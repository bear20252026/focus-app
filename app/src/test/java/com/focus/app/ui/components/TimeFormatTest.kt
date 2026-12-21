package com.focus.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * UI 层分钟-of-day 格式化（[clockMinOfDay]）回归锁：Locale.ROOT 两位补零，负值归一到 0。
 */
class TimeFormatTest {

    @Test fun midnight_isZeroZero() {
        assertEquals("00:00", clockMinOfDay(0))
    }

    @Test fun underOneHour_padsHour() {
        assertEquals("00:59", clockMinOfDay(59))
    }

    @Test fun oneHour() {
        assertEquals("01:00", clockMinOfDay(60))
    }

    @Test fun endOfDay() {
        assertEquals("23:59", clockMinOfDay(1439))
    }

    @Test fun negativeClampsToZero() {
        assertEquals("00:00", clockMinOfDay(-4))
    }
}

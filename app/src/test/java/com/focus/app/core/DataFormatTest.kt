package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 核心侧纯格式化（[formatClockSec] / [formatMinutesSec]）回归锁：
 * 与 Repo 委托出口口径一致；Locale.ROOT 两位补零，分钟向下取整、负值按 0。
 */
class DataFormatTest {

    @Test fun clock_fiveMinutes() {
        assertEquals("05:00", formatClockSec(300))
    }

    @Test fun clock_underTenSecondsPads() {
        assertEquals("00:07", formatClockSec(7))
    }

    @Test fun clock_negativeClampsToZero() {
        assertEquals("00:00", formatClockSec(-4))
    }

    @Test fun minutes_floorUnderMinute() {
        assertEquals(0, formatMinutesSec(59))
    }

    @Test fun minutes_oneMinuteBoundary() {
        assertEquals(1, formatMinutesSec(60))
    }

    @Test fun minutes_underHour() {
        assertEquals(59, formatMinutesSec(3599))
    }

    @Test fun minutes_hourBoundary() {
        assertEquals(60, formatMinutesSec(3600))
    }

    @Test fun minutes_negativeClampsToZero() {
        assertEquals(0, formatMinutesSec(-4))
    }
}

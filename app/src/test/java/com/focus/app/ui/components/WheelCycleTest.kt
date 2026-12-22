package com.focus.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时间数值滚轮闭环映射（R25）锁定：小时 24 项、分钟 60 项；锚点落在列表中部且可无限接续。
 */
class WheelCycleTest {

    @Test fun hour_23_next_is_00() {
        val next = WheelCycle.anchor(24, 23) + 1
        assertEquals(0, WheelCycle.valueAt(next, 24))
    }

    @Test fun hour_00_prev_is_23() {
        val prev = WheelCycle.anchor(24, 0) - 1
        assertEquals(23, WheelCycle.valueAt(prev, 24))
    }

    @Test fun minute_59_next_is_00() {
        val next = WheelCycle.anchor(60, 59) + 1
        assertEquals(0, WheelCycle.valueAt(next, 60))
    }

    @Test fun minute_00_prev_is_59() {
        val prev = WheelCycle.anchor(60, 0) - 1
        assertEquals(59, WheelCycle.valueAt(prev, 60))
    }

    @Test fun anchor_round_trips_current_value() {
        for (count in listOf(24, 60)) for (v in 0 until count) {
            val a = WheelCycle.anchor(count, v)
            assertEquals(v, WheelCycle.valueAt(a, count))
            assertTrue("anchor 应落在列表中部：$a", a > 0 && a < WheelCycle.total(count))
        }
    }

    @Test fun negative_index_floor_mod_is_non_negative() {
        assertEquals(23, WheelCycle.valueAt(-1, 24))
        assertEquals(59, WheelCycle.valueAt(-1, 60))
        assertEquals(0, WheelCycle.valueAt(-24, 24))
    }

    @Test fun full_loop_returns_same_value() {
        val a = WheelCycle.anchor(24, 7)
        assertEquals(7, WheelCycle.valueAt(a + 1000 * 24, 24))
        assertEquals(7, WheelCycle.valueAt(a - 1000 * 24, 24))
    }
}

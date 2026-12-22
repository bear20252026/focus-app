package com.focus.app.ui.screens

import org.junit.Test
import com.focus.app.core.epoch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.focus.app.ui.feature.activity.actualDurationMinutes
import com.focus.app.ui.feature.activity.accumulateMinutes
import com.focus.app.ui.feature.activity.DragMove

/**
 * R30 P1-D 线「添加活动」纯逻辑回归锁（不依赖 Compose / Android）。
 * - 实际时长按真实起止墙钟差计算，不足一分钟按一分钟计；
 * - 时间线横向拖拽：浮点残差累积，小位移不被取整吞掉；方向为负时整分钟向下取整。
 */
class AddActivityLogicTest {

    @Test
    fun actualDurationMinutes_usesRealStartEnd() {
        val start = epoch("2026-12-14T11:56:00")
        val end = epoch("2026-12-14T12:21:00")
        assertEquals(25, actualDurationMinutes(start, end))
    }

    @Test
    fun actualDurationMinutes_underOneMinuteClampsToOne() {
        val start = epoch("2026-12-14T11:56:00")
        val end = start + 30_000L
        assertEquals(1, actualDurationMinutes(start, end))
    }

    @Test
    fun accumulateMinutes_fullPixelPerMinute() {
        val move = accumulateMinutes(0f, 44f)
        assertEquals(1, move.minutes)
        assertEquals(0f, move.remainder, 1e-6f)
    }

    @Test
    fun accumulateMinutes_residualCarriesToNextDrag() {
        val first = accumulateMinutes(0f, 10f)
        assertEquals(0, first.minutes)
        val second = accumulateMinutes(first.remainder, 34f)
        assertEquals(1, second.minutes)
        assertEquals(0f, second.remainder, 1e-6f)
    }

    @Test
    fun accumulateMinutes_negativeDragFloorsToWholeMinutes() {
        val move = accumulateMinutes(0f, -44f)
        assertEquals(-1, move.minutes)
        assertTrue(move.remainder >= 0f)
    }
}

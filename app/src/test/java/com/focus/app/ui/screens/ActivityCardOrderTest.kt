package com.focus.app.ui.screens

import com.focus.app.ui.feature.activity.actMove
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 活动卡片编排顺序移动（R24-D3 补轮）纯函数锁定：上移 / 下移交换相邻卡片，
 * 越界钳制不动；空表原样返回。不依赖 Compose 运行时。
 */
class ActivityCardOrderTest {

    private val order = listOf("goal", "summary", "recent", "task", "timeline")

    @Test
    fun moveUp_swapsWithPrevious() {
        assertEquals(
            listOf("summary", "goal", "recent", "task", "timeline"),
            actMove(order, index = 1, dir = -1),
        )
    }

    @Test
    fun moveDown_swapsWithNext() {
        assertEquals(
            listOf("goal", "summary", "task", "recent", "timeline"),
            actMove(order, index = 2, dir = 1),
        )
    }

    @Test
    fun moveUp_atFirstBoundary_staysPut() {
        assertEquals(order, actMove(order, index = 0, dir = -1))
    }

    @Test
    fun moveDown_atLastBoundary_staysPut() {
        assertEquals(order, actMove(order, index = order.lastIndex, dir = 1))
    }

    @Test
    fun emptyOrder_returnsUnchanged() {
        assertEquals(emptyList<String>(), actMove(emptyList(), index = 0, dir = 1))
    }
}

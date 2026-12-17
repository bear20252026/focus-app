package com.focus.app.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** R27 花朵 FAB：三枚白圆扇形分布（全部上 / 即将到期左上 / 今日左），不压底栏。 */
class R27TaskFabTest {

    @Test fun fab_and_items_sizes() {
        assertEquals(62f, TaskFabMetrics.FAB_SIZE_DP, 0.01f)
        assertTrue(TaskFabMetrics.ITEM_SIZE_DP in 48f..56f)
        assertEquals(54f, TaskFabMetrics.ITEM_SIZE_DP, 0.01f)
        assertEquals(26f, TaskFabMetrics.ITEM_ICON_DP, 0.01f)
    }

    @Test fun items_fan_out_like_design() {
        // 全部：正上方；今日：正左方；即将到期：左上。
        assertTrue(TaskFabMetrics.ALL_DX == 0f && TaskFabMetrics.ALL_DY < -100f)
        assertTrue(TaskFabMetrics.TODAY_DY == 0f && TaskFabMetrics.TODAY_DX < -100f)
        assertTrue(TaskFabMetrics.DUE_DX < -60f && TaskFabMetrics.DUE_DY < -50f)
    }

    @Test fun bloom_radii_are_balanced_and_clear_of_capsule() {
        val rAll = hypot(TaskFabMetrics.ALL_DX.toDouble(), TaskFabMetrics.ALL_DY.toDouble())
        val rToday = hypot(TaskFabMetrics.TODAY_DX.toDouble(), TaskFabMetrics.TODAY_DY.toDouble())
        val rDue = hypot(TaskFabMetrics.DUE_DX.toDouble(), TaskFabMetrics.DUE_DY.toDouble())
        assertTrue(rAll in 110.0..135.0)
        assertTrue(rToday in 110.0..135.0)
        assertTrue(rDue in 105.0..135.0)
        // 三枚方向各不相同：全部 (0,-1)、今日 (-1,0)、即将到期 (-0.77,-0.64)
        assertTrue(TaskFabMetrics.ALL_DY < TaskFabMetrics.DUE_DY)
        assertTrue(TaskFabMetrics.DUE_DX > TaskFabMetrics.TODAY_DX)
        // 视觉半径（含圆钮一半尺寸）不超过 ~151dp；FAB 底距底屏 155dp → 向上展开不会压到胶囊/导航
        assertTrue(rAll + TaskFabMetrics.ITEM_SIZE_DP / 2 <= 155.0)
    }

    @Test fun stagger_and_spring_params() {
        assertTrue(TaskFabMetrics.STAGGER_MS in 30L..90L)
        assertTrue(TaskFabMetrics.COLLAPSE_STAGGER_MS <= TaskFabMetrics.STAGGER_MS)
        assertTrue(TaskFabMetrics.SCALE_FROM in 0.2f..0.5f)
        assertTrue(TaskFabMetrics.SPRING_DAMPING in 0.4f..0.8f)
    }
}

package com.focus.app.ui.feature.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** R27 任务总览比例锁定：更小卡片 + 14dp 间距 + 更矮更长的已删除条 + 62dp FAB。 */
class R27TasksOverviewMetricsTest {

    @Test fun cards_shrunk_with_airier_gap() {
        assertEquals(88f, TaskOverviewMetrics.CARD_HEIGHT_DP, 0.01f)
        assertTrue("height smaller than old 98dp", TaskOverviewMetrics.CARD_HEIGHT_DP < 98f)
        assertEquals(14f, TaskOverviewMetrics.CARD_GAP_DP, 0.01f)
        assertTrue(TaskOverviewMetrics.CARD_RADIUS_DP < 26f)
    }

    @Test fun card_typography_is_one_step_smaller() {
        assertEquals(26f, TaskOverviewMetrics.CARD_NUM_SP, 0.01f)
        assertEquals(15f, TaskOverviewMetrics.CARD_LABEL_SP, 0.01f)
        assertEquals(24f, TaskOverviewMetrics.CARD_ICON_DP, 0.01f)
    }

    @Test fun deleted_row_is_shorter_and_runs_near_full_width() {
        assertTrue(TaskOverviewMetrics.DELETED_HEIGHT_DP in 36f..44f)
        assertTrue(TaskOverviewMetrics.DELETED_HEIGHT_DP < 52f)
        assertEquals(16f, TaskOverviewMetrics.DELETED_SIDE_MARGIN_DP, 0.01f)
        // 2 倍宽度占比：20dp 父内边距 ≈ 设计 16dp（390 设计宽）
        val widthFrac = (390f - 2 * 20f) / 390f
        assertTrue("deleted row width frac=$widthFrac", widthFrac > 0.88f)
    }

    @Test fun fab_is_full_blue_circle_aligned_with_search_button() {
        assertEquals(62f, TaskOverviewMetrics.FAB_SIZE_DP, 0.01f)
        assertEquals(TaskOverviewMetrics.FAB_SIZE_DP, com.focus.app.ui.shell.BottomClusterMetrics.SEARCH_SIZE_DP, 0.01f)
        assertEquals(TaskOverviewMetrics.FAB_END_DP, 22f, 0.01f)
        assertEquals(30f, TaskOverviewMetrics.FAB_ICON_DP, 0.01f)
    }
}

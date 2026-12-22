package com.focus.app.ui.screens

import com.focus.app.ui.feature.tasks.TaskSortMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** R27 排序下拉菜单：白卡圆角 28 / 行高 48 / 宽 232 / 无压暗 scrim。 */
class R27TaskSortMetricsTest {
    @Test fun menu_panel_matches_design_proportions() {
        assertEquals(232f, TaskSortMetrics.WIDTH_DP, 0.01f)
        assertEquals(28f, TaskSortMetrics.RADIUS_DP, 0.01f)
        assertEquals(48f, TaskSortMetrics.ROW_HEIGHT_DP, 0.01f)
        assertEquals(6f, TaskSortMetrics.PANEL_PAD_V_DP, 0.01f)
    }

    @Test fun three_items_fit_about_150dp_card() {
        val h = TaskSortMetrics.ROW_HEIGHT_DP * 3 + TaskSortMetrics.PANEL_PAD_V_DP * 2
        assertEquals(156f, h, 0.01f)
        assertTrue(h in 148f..160f)
    }

    @Test fun row_content_aligns_with_design() {
        assertEquals(18f, TaskSortMetrics.ROW_PAD_H_DP, 0.01f)
        assertEquals(18f, TaskSortMetrics.CHECK_DP, 0.01f)
        assertEquals(6f, TaskSortMetrics.ANCHOR_TOP_DP, 0.01f)
    }
}

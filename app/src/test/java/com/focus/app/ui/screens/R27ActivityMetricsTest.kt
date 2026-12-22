package com.focus.app.ui.screens

import com.focus.app.ui.feature.activity.ActivityMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** R27 活动页：圆环约屏宽 38%（146dp/390）、更细环带；日期列 7 列恰好铺满 354dp。 */
class R27ActivityMetricsTest {
    @Test fun goal_ring_is_about_38_percent_of_screen_width() {
        val ratio = ActivityMetrics.RING_DP / 390f
        assertTrue("ratio=$ratio", ratio in 0.36f..0.40f)
        assertTrue(ActivityMetrics.RING_DP <= 150f)
        assertTrue(ActivityMetrics.RING_STROKE_DP < 14f)
        assertTrue(ActivityMetrics.RING_NUM_SP < 44f)
    }

    @Test fun week_columns_fit_seven_across() {
        val total = ActivityMetrics.WEEK_COL_W_DP * 7 + ActivityMetrics.WEEK_GAP_DP * 6
        assertEquals(354f, total, 0.01f)
        assertEquals(42f, ActivityMetrics.WEEK_COL_W_DP, 0.01f)
        assertEquals(76f, ActivityMetrics.WEEK_COL_H_DP, 0.01f)
        // 初始今天为左起第 5 列（4 个过去日 + 今天），与设计稿 13–19 一致
        assertEquals(4, ActivityMetrics.INITIAL_SHOW_PAST)
    }
}

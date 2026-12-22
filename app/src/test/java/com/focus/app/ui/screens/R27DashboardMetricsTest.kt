package com.focus.app.ui.screens

import com.focus.app.ui.feature.dashboard.DashboardMetrics
import com.focus.app.ui.shell.BottomClusterMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R27 仪表板比例锁定（对齐设计稿 1170×2532 @3x）：
 * 标题 30sp、引言正文 16.5sp（最多 4 行）且总侧边距 ≥36dp、大引号 108sp 实心灰、
 * 「星期四」24sp、圆环 88dp/描边 10dp、底栏贴近屏底 26dp。
 */
class R27DashboardMetricsTest {

    @Test fun title_is_30sp_like_design() {
        assertEquals(30f, DashboardMetrics.TITLE_SP, 0.01f)
        assertTrue(DashboardMetrics.TITLE_LINE_SP >= DashboardMetrics.TITLE_SP)
    }

    @Test fun quote_typography_matches_compact_footer_scale() {
        // R30 P1：引言收为紧凑 editorial 页脚卡——14sp 正文、最多 2 行、36sp 引号、12sp 署名。
        assertEquals(14f, DashboardMetrics.QUOTE_BODY_SP, 0.01f)
        assertEquals(20f, DashboardMetrics.QUOTE_BODY_LINE_SP, 0.01f)
        assertEquals(2, DashboardMetrics.QUOTE_BODY_MAX_LINES)
        assertEquals(36f, DashboardMetrics.QUOTE_MARK_SP, 0.01f)
        assertEquals(12f, DashboardMetrics.QUOTE_BYLINE_SP, 0.01f)
    }

    @Test fun quote_side_margin_matches_card_grid() {
        // 页脚卡内额外侧边距 8dp，与卡片网格对齐（不再占用首屏 40% 视口）。
        val totalMargin = 20f + DashboardMetrics.QUOTE_SIDE_EXTRA_DP
        assertEquals(28f, totalMargin, 0.01f)
        assertTrue(totalMargin >= 24f)
    }

    @Test fun weekday_and_ring_shrunk_to_design_weight() {
        assertTrue(DashboardMetrics.WEEKDAY_SP in 24f..26f)
        assertTrue("ring 84..96dp", DashboardMetrics.RING_DP in 84f..96f)
        assertEquals(88f, DashboardMetrics.RING_DP, 0.01f)
        assertEquals(10f, DashboardMetrics.RING_STROKE_DP, 0.01f)
        assertTrue(DashboardMetrics.RING_NUM_SP <= 22f)
        assertTrue("ring height fits above capsule", DashboardMetrics.RING_DP <= 96f)
    }

    @Test fun top_buttons_are_44_to_48dp() {
        assertTrue(DashboardMetrics.TOP_BTN_DP in 44f..48f)
        assertEquals(24f, DashboardMetrics.TOP_BTN_ICON_DP, 0.01f)
    }

    @Test fun bottom_nav_sits_near_screen_bottom_like_design() {
        assertEquals(26f, BottomClusterMetrics.NAV_BOTTOM_DP, 0.01f)
        assertTrue(BottomClusterMetrics.NAV_BOTTOM_DP in 24f..30f)
        assertEquals(62f, BottomClusterMetrics.NAV_HEIGHT_DP, 0.01f)
        assertEquals(62f, BottomClusterMetrics.SEARCH_SIZE_DP, 0.01f)
        assertEquals(92f, BottomClusterMetrics.CAPSULE_BOTTOM_DP, 0.01f)
        // R30：展开胶囊 47 → 55dp（54–56 口径），给 24sp 时钟 + 11sp 副文案留呼吸空间。
        assertEquals(55f, BottomClusterMetrics.CAPSULE_HEIGHT_DP, 0.01f)
        assertTrue(BottomClusterMetrics.CAPSULE_HEIGHT_DP in 54f..56f)
        assertTrue(BottomClusterMetrics.CAPSULE_HEIGHT_COMPACT_DP in 54f..58f)
    }
}

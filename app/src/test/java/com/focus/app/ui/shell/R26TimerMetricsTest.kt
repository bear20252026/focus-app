package com.focus.app.ui.shell

import com.focus.app.ui.feature.timer.TimerMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R26 计时器面板度量锁定：底部三键 56/80dp（参考图比例），延长浮层为紧凑小卡
 * （216dp 宽、44dp 行高、20dp 圆角、15sp 字）；防止再次退回「小圆 36dp」或「铺满半屏大卡」。
 */
class R26TimerMetricsTest {

    @Test fun controls_side_56_center_80() {
        assertEquals(56f, TimerMetrics.CONTROL_SIDE_DP, 0.01f)
        assertEquals(80f, TimerMetrics.CONTROL_CENTER_DP, 0.01f)
        assertTrue(TimerMetrics.CONTROL_CENTER_DP > TimerMetrics.CONTROL_SIDE_DP)
    }

    @Test fun controls_center_side_ratio_matches_reference() {
        val ratio = TimerMetrics.CONTROL_CENTER_DP / TimerMetrics.CONTROL_SIDE_DP
        assertTrue("ratio=$ratio should be ~1.3..1.6", ratio in 1.3f..1.6f)
    }

    @Test fun extent_card_is_compact() {
        assertEquals(216f, TimerMetrics.EXTEND_CARD_WIDTH_DP, 0.01f)
        assertEquals(44f, TimerMetrics.EXTEND_ROW_HEIGHT_DP, 0.01f)
        assertEquals(20f, TimerMetrics.EXTEND_CORNER_DP, 0.01f)
        assertEquals(15f, TimerMetrics.EXTEND_FONT_SP, 0.01f)
        val cardHeight = 5 * TimerMetrics.EXTEND_ROW_HEIGHT_DP + 8f + 9f // 5 行 + 上下 padding + 分隔
        assertTrue("cardHeight=$cardHeight", cardHeight <= TimerMetrics.EXTEND_CARD_MAX_HEIGHT_DP)
        // 顶部偏移必须在沙漏钮（status 24dp + 顶栏 52dp + 44dp）下方，不能盖住沙漏/标题
        assertTrue(TimerMetrics.EXTEND_TOP_OFFSET_DP >= 84f)
    }

    @Test fun icons_keep_proportion() {
        assertTrue(TimerMetrics.CONTROL_ICON_SIDE_DP <= TimerMetrics.CONTROL_SIDE_DP * 0.5f)
        assertTrue(TimerMetrics.CONTROL_ICON_CENTER_DP <= TimerMetrics.CONTROL_CENTER_DP * 0.5f)
    }
}

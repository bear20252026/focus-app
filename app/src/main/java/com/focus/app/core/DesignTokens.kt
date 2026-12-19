package com.focus.app.core

/**
 * R27 统一设计尺寸令牌（遗留过渡层）。
 *
 * issue #10： competing 尺寸体系正在收口到 [Tok] / 设计系统快照；本对象只保留仍被
 * 屏幕 / 浮层引用的常量，未引用的重复 metrics（顶栏 / 胶囊 / 标题字号 / 第三套 nav 高度 /
 * 图标尺寸档位）已删除。剩余引用点随各屏幕主线迁移后一并移除本文件。
 */
object DesignDimens {
    // 卡片圆角 / 内边距（引用点迁移到 Tok.cardRadius / 间距令牌后删除）
    const val CARD_RADIUS_DP = 22f
    const val CARD_PAD_H_DP = 14f
    const val CARD_PAD_V_DP = 11f
    // 活动目标环（设计稿约 138–150dp）
    const val GOAL_RING_DP = 146f
    const val GOAL_RING_STROKE_DP = 10f
    const val GOAL_RING_NUM_SP = 32f
    // FAB（主体 62dp 含展开花钮 54dp，设计稿实测）
    const val FAB_DP = 62f
    const val FAB_ICON_DP = 30f
    const val FAB_END_DP = 22f
    // 分享卡（设计稿 296×274dp、圆角 32）
    const val SHARE_CARD_W_DP = 296f
    const val SHARE_CARD_H_DP = 274f
    const val SHARE_CARD_RADIUS_DP = 32f
    const val SHARE_PAGE_SPACING_DP = 16f
    const val SHARE_SHEET_MIN_H_DP = 506f
    const val SHARE_DOT_DP = 6f
    const val SHARE_BUTTON_H_DP = 50f
    const val SHARE_SUB_CARD_H_DP = 86f
}

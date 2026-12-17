package com.focus.app.core

/**
 * R27 统一设计尺寸令牌：来源均为设计稿 1170×2532 @3x（≈390×844dp）实测比例。
 * 新增/调整 UI 一律引用此处，避免各屏各自写 dp 字面量造成「大一圈小一圈」漂移。
 */
object DesignDimens {
    // 顶栏 / 头像入口（设计稿 44–48dp 圆钮）
    const val TOP_HEADER_DP = 46f
    const val TOP_AVATAR_DP = 46f
    const val TOP_TOOL_BTN_DP = 44f
    const val TOP_TOOL_GAP_DP = 2f
    const val TOP_TOOL_PAD_DP = 4f
    const val EDIT_CAPSULE_W_DP = 190f
    const val EDIT_CAPSULE_H_DP = 46f
    // 标题字号
    const val TITLE_HERO_SP = 30f
    const val TITLE_SECTION_SP = 22f
    const val TITLE_SHEET_SP = 20f
    const val TITLE_CARD_SP = 15f
    // 卡片圆角 / 内边距
    const val CARD_RADIUS_DP = 22f
    const val CARD_PAD_H_DP = 14f
    const val CARD_PAD_V_DP = 11f
    const val SHEET_RADIUS_DP = 30f
    // 活动目标环（设计稿约 138–150dp）
    const val GOAL_RING_DP = 146f
    const val GOAL_RING_STROKE_DP = 10f
    const val GOAL_RING_NUM_SP = 32f
    // 底栏
    const val NAV_HEIGHT_DP = 54f
    const val NAV_BOTTOM_GAP_DP = 24f
    // FAB（主体 62dp 含展开花钮 54dp，设计稿实测）
    const val FAB_DP = 62f
    const val FAB_ICON_DP = 30f
    const val FAB_END_DP = 22f
    const val FAB_ITEM_DP = 54f
    // 分享卡（设计稿 296×274dp、圆角 32）
    const val SHARE_CARD_W_DP = 296f
    const val SHARE_CARD_H_DP = 274f
    const val SHARE_CARD_RADIUS_DP = 32f
    const val SHARE_PAGE_SPACING_DP = 16f
    const val SHARE_SHEET_MIN_H_DP = 506f
    const val SHARE_DOT_DP = 6f
    const val SHARE_BUTTON_H_DP = 50f
    const val SHARE_SUB_CARD_H_DP = 86f
    // 图标
    const val ICON_SM_DP = 18f
    const val ICON_MD_DP = 20f
    const val ICON_LG_DP = 24f
}

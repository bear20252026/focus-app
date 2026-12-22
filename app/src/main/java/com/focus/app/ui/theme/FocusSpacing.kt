package com.focus.app.ui.theme

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 间距 / 尺寸 / 字号令牌快照（#13 §1.6 单一设计令牌树）。
 * 静态常量唯一来源：尺寸 / 字号聚合进同一不可变快照；非组合作用域可直接构造。
 */
internal data class FocusDimensTokens(
    val screenPadTop: Dp,
    val screenPadH: Dp,
    val screenPadBottom: Dp,
    val screenPadBottomNoNav: Dp,
    val cardRadius: Dp,
    val sheetRadius: Dp,
    val sheetShadowElevation: Dp,
    val sqBtnRadius: Dp,
    val btnSize: Dp,
    val topActionInset: Dp,
    val capExpandedStart: Dp,
    val capExpandedEnd: Dp,
    val capExpandedBottom: Dp,
    val capExpandedHeight: Dp,
    val capCompactStart: Dp,
    val capCompactEnd: Dp,
    val capCompactBottom: Dp,
    val capCompactHeight: Dp,
    val capRing: Dp,
    val capInner: Dp,
    val navBottom: Dp,
    val navHeight: Dp,
    val navItemIcon: Dp,
    val navItemLabel: TextUnit,
    val navItemGap: Dp,
    val navItemGapEn: Dp,
    val taskCardHeight: Dp,
    val taskGap: Dp,
    val taskCardRadius: Dp,
    val h1: TextUnit,
    val h2: TextUnit,
    val cardTitle: TextUnit,
    val body: TextUnit,
    val fsSub: TextUnit,
    val capsuleTime: TextUnit,
    val dayTtl: TextUnit,
    val setTtl: TextUnit,
    val tsTime: TextUnit,
    val tsTitle: TextUnit,
    val scNum: TextUnit,
    val quote: TextUnit,
    val promoTitle: TextUnit,
    val onbH1: TextUnit,
    val dHeadTitle: TextUnit,
    val taskTtl: TextUnit,
    val statVal: TextUnit,
    val zeroNum: TextUnit,
    val w900: FontWeight,
    val w800: FontWeight,
    val w700: FontWeight,
    val w600: FontWeight,
    val w500: FontWeight,
    val w400: FontWeight,
) {
    companion object {
        fun fromStatic(): FocusDimensTokens = FocusDimensTokens(
            screenPadTop = 46.dp,
            screenPadH = 18.dp,
            // §5.2：空闲态快捷启动折叠进底栏，展开计时胶囊仅在会话 active/paused 出现，
            // 屏幕底部预留由 196dp 收紧到 ~112dp。
            screenPadBottom = 112.dp,
            screenPadBottomNoNav = 40.dp,
            cardRadius = 26.dp,
            sheetRadius = 30.dp,
            sheetShadowElevation = 26.dp,
            sqBtnRadius = 16.dp,
            btnSize = 46.dp,
            topActionInset = 12.dp,
            capExpandedStart = 22.3.dp,
            capExpandedEnd = 22.3.dp,
            capExpandedBottom = 92.dp,
            capExpandedHeight = 55.dp,
            capCompactStart = 86.dp,
            capCompactEnd = 92.dp,
            capCompactBottom = 14.dp,
            capCompactHeight = 64.dp,
            capRing = 58.dp,
            capInner = 48.dp,
            navBottom = 14.dp,
            navHeight = 64.dp,
            navItemIcon = 22.dp,
            navItemLabel = 11.sp,
            navItemGap = 4.dp,
            navItemGapEn = 2.dp,
            taskCardHeight = 98.dp,
            taskGap = 8.dp,
            taskCardRadius = 26.dp,
            h1 = 34.sp,
            h2 = 22.sp,
            cardTitle = 19.sp,
            body = 15.sp,
            fsSub = 14.sp,
            capsuleTime = 24.sp,
            dayTtl = 30.sp,
            setTtl = 34.sp,
            tsTime = 58.sp,
            tsTitle = 28.sp,
            scNum = 25.sp,
            quote = 17.5.sp,
            promoTitle = 24.sp,
            onbH1 = 34.sp,
            dHeadTitle = 20.sp,
            taskTtl = 16.sp,
            statVal = 20.sp,
            zeroNum = 34.sp,
            w900 = FontWeight(900), w800 = FontWeight(800), w700 = FontWeight(700),
            w600 = FontWeight(600), w500 = FontWeight(500), w400 = FontWeight(400),
        )
    }
}

/**
 * 遗留过渡尺寸令牌（原 core/DesignTokens.kt）：卡片 / 目标环 / FAB / 分享卡等
 * 设计稿固定数值。新代码优先取 [FocusDimensTokens] 快照；本对象保留仍被引用的常量。
 */
object FocusSpacing {
    // 卡片圆角 / 内边距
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

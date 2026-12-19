package com.focus.app.core

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * R31 设计系统（issue #10 收尾）：单一不可变主题令牌树，经 CompositionLocal 下传。
 *
 * 与旧全局单例 `Tok` 的区别：
 * - 令牌在 [FocusTheme] 组合期一次性解析为不可变快照，不写任何全局可变状态；
 * - 明 / 暗 / 预览 / 离屏分享卡各自组合提供自己的快照，可并存渲染、切换无旧色帧；
 * - 新组件直接读 [LocalFocusColors] / [LocalFocusGlass] / [LocalFocusDimens] / [LocalFocusMotion]；
 *   旧屏幕经 [Tok] 门面读取同一套 CompositionLocal 快照（门面为组合期只读 getter，无全局可变字段）。
 *
 * 数值来源：[ThemeTokens]（明/暗双端色板）与静态尺寸 / 字号 / 动效常量。
 */

/** 主题相关中性 / 强调派生色快照（明暗解析后的不可变结果）。 */
internal data class FocusColorTokens(
    val bg: Color,
    val card: Color,
    val ink: Color,
    val sub: Color,
    val line: Color,
    val stroke: Color,
    val chipBg: Color,
    val danger: Color,
    val navCircle: Color,
    val faint: Color,
    val faintStrong: Color,
    val muted: Color,
    val panel: Color,
    val panelDeep: Color,
    val up: Color,
    val hair: Color,
    val quoteMark: Color,
    val quoteText: Color,
    val iconCheck: Color,
    val trashFill: Color,
    val chev: Color,
    val goalRing: Color,
    val goalTrack: Color,
    val goalInner: Color,
    val goalArc: Color,
    val goalFill: Color,
    val goalNum: Color,
    val addSheetBg: Color,
    val previewTagBg: Color,
    val weekPillPast: Color,
    val shareSheetTint: Color,
    val sheetHandle: Color,
    val actCompareTrack: Color,
)

/** 液态玻璃派生快照（E1 光学配方数值保持不变，仅改为不可变、随组合下传）。 */
internal data class FocusGlassTokens(
    val dark: Boolean,
    val tint: Color,
    val base: Color,
    val indicatorRest: Color,
    val indicatorBorder: Color,
    val navInactive: Color,
    val pulseOverlay: Color,
    val rimWhite: Color,
    val shadow: Color,
    val shadowRadius: Dp,
    val shadowY: Dp,
    val shadowAlpha: Float,
    val rimAlpha: Float,
    val rimAlphaLow: Float,
) {
    companion object {
        /** 按明暗标志解析玻璃派生令牌；配方 alpha / 颜色沿用 R30 E1 光学数值。 */
        fun from(dark: Boolean): FocusGlassTokens = FocusGlassTokens(
            dark = dark,
            tint = if (dark) Color(0xFF1C1C1E) else Color.White,
            base = if (dark) Color(0x991C1C1E) else Color(0x73FFFFFF),
            indicatorRest = if (dark) Color(0x26FFFFFF) else Color(0x66FFFFFF),
            indicatorBorder = if (dark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.78f),
            navInactive = if (dark) Color(0xFFA0A2A8) else Color(0xFF6B7280),
            pulseOverlay = if (dark) Color(0x33FFFFFF) else Color.White,
            rimWhite = Color.White,
            shadow = Color.Black,
            shadowRadius = 18.dp,
            shadowY = 6.dp,
            shadowAlpha = if (dark) 0.13f else 0.10f,
            rimAlpha = if (dark) 0.20f else 0.85f,
            rimAlphaLow = if (dark) 0.12f else 0.30f,
        )
    }
}

/** 排版 / 间距 / 圆角 / 图标尺寸快照（静态常量，不随明暗变化，聚合进同一不可变令牌树）。 */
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
        /** 静态常量唯一来源：尺寸 / 字号 / 字重快照（非组合作用域可直接构造，不读 Composable Local）。 */
        fun fromStatic(): FocusDimensTokens = FocusDimensTokens(
            screenPadTop = 46.dp,
            screenPadH = 18.dp,
            screenPadBottom = 196.dp,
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
            w900 = FontWeight(900),
            w800 = FontWeight(800),
            w700 = FontWeight(700),
            w600 = FontWeight(600),
            w500 = FontWeight(500),
            w400 = FontWeight(400),
        )
    }
}

/** 字距（letter-spacing）静态快照（原型 CSS letter-spacing，px=sp）。 */
internal data class FocusTypeTokens(
    val lsH1: TextUnit,
    val lsH2: TextUnit,
    val lsCardTitle: TextUnit,
    val lsDayTtl: TextUnit,
    val lsSetTtl: TextUnit,
    val lsTsTime: TextUnit,
    val lsScNum: TextUnit,
    val lsPromo: TextUnit,
    val lsTsTitle: TextUnit,
    val lsClock: TextUnit,
    val lsQuoteMark: TextUnit,
    val lsQuoteBody: TextUnit,
    val lsStatLabel: TextUnit,
) {
    companion object {
        fun fromStatic(): FocusTypeTokens = FocusTypeTokens(
            lsH1 = 0.sp,
            lsH2 = 0.sp,
            lsCardTitle = 0.sp,
            lsDayTtl = 0.sp,
            lsSetTtl = 0.sp,
            lsTsTime = (-0.5).sp,
            lsScNum = (-0.3).sp,
            lsPromo = 0.sp,
            lsTsTitle = 0.sp,
            lsClock = (-0.3).sp,
            lsQuoteMark = (-4).sp,
            lsQuoteBody = 0.1.sp,
            lsStatLabel = 0.4.sp,
        )
    }
}

/** 不随明暗变化的固定配色（任务卡渐变端点 / 分享卡渐变 / 固定图标色）。 */
internal data class FocusFixedTokens(
    val iconCheck: Color,
    val trashFill: Color,
    val cardToday: Color,
    val cardDue: Color,
    val cardAll: Color,
    val cardDone: Color,
    val cardTodayTop: Color,
    val cardTodayBottom: Color,
    val cardDueTop: Color,
    val cardDueBottom: Color,
    val cardAllTop: Color,
    val cardAllBottom: Color,
    val cardDoneTop: Color,
    val cardDoneBottom: Color,
    val shareCardTop: Color,
    val shareCardBottom: Color,
    val fabBlue: Color,
) {
    companion object {
        fun fromStatic(): FocusFixedTokens = FocusFixedTokens(
            iconCheck = Color(0xFFADADAD),
            trashFill = Color(0xFFEE7B7B),
            cardToday = Color(0xFFF6D27F),
            cardDue = Color(0xFFCE6BE9),
            cardAll = Color(0xFFF3B381),
            cardDone = Color(0xFFB2B2B2),
            cardTodayTop = Color(0xFFF5CE75),
            cardTodayBottom = Color(0xFFF7D589),
            cardDueTop = Color(0xFFCC6BE9),
            cardDueBottom = Color(0xFFD078EB),
            cardAllTop = Color(0xFFF0AD72),
            cardAllBottom = Color(0xFFF3BB88),
            cardDoneTop = Color(0xFFAEAEAE),
            cardDoneBottom = Color(0xFFB7B7B7),
            shareCardTop = Color(0xFF67B1F9),
            shareCardBottom = Color(0xFF84C1FA),
            fabBlue = Color(0xFF54A4F8),
        )
    }
}

/** 动效曲线 / 时长快照（唯一来源为 [Motion]）。 */
internal data class FocusMotionTokens(
    val morphMs: Int,
    val sheetInMs: Int,
    val tabInMs: Int,
    val pressScale: Float,
    val pressMs: Int,
    val pushInMs: Int,
    val pushOutMs: Int,
    val navWidthMs: Int,
    val overlayInMs: Int,
    val overlayOutMs: Int,
) {
    companion object {
        fun fromStatic(): FocusMotionTokens = FocusMotionTokens(
            morphMs = Motion.morphMs,
            sheetInMs = Motion.sheetInMs,
            tabInMs = Motion.tabInMs,
            pressScale = Motion.pressScale,
            pressMs = Motion.pressMs,
            pushInMs = Motion.pushInMs,
            pushOutMs = Motion.pushOutMs,
            navWidthMs = Motion.navWidthMs,
            overlayInMs = Motion.overlayInMs,
            overlayOutMs = Motion.overlayOutMs,
        )
    }
}

/**
 * 整套不可变主题令牌聚合根。分组子快照供只订阅一类令牌的组件使用；
 * 扁平委托 getter 保留给旧 `Tok.xxx` 门面，避免逐屏改写调用点。
 */
internal data class FocusThemeTokens(
    val colors: FocusColorTokens,
    val glass: FocusGlassTokens,
    val dimens: FocusDimensTokens,
    val motion: FocusMotionTokens,
    val type: FocusTypeTokens,
    val fixed: FocusFixedTokens,
) {
    // ---- 扁平委托：主题中性 / 派生色（group: colors） ----
    val bg get() = colors.bg
    val card get() = colors.card
    val ink get() = colors.ink
    val sub get() = colors.sub
    val line get() = colors.line
    val stroke get() = colors.stroke
    val chipBg get() = colors.chipBg
    val danger get() = colors.danger
    val navCircle get() = colors.navCircle
    val faint get() = colors.faint
    val faintStrong get() = colors.faintStrong
    val muted get() = colors.muted
    val panel get() = colors.panel
    val panelDeep get() = colors.panelDeep
    val up get() = colors.up
    val hair get() = colors.hair
    val quoteMark get() = colors.quoteMark
    val quoteText get() = colors.quoteText
    val chev get() = colors.chev
    val goalRing get() = colors.goalRing
    val goalTrack get() = colors.goalTrack
    val goalInner get() = colors.goalInner
    val goalArc get() = colors.goalArc
    val goalFill get() = colors.goalFill
    val goalNum get() = colors.goalNum
    val addSheetBg get() = colors.addSheetBg
    val previewTagBg get() = colors.previewTagBg
    val weekPillPast get() = colors.weekPillPast
    val shareSheetTint get() = colors.shareSheetTint
    val sheetHandle get() = colors.sheetHandle
    val actCompareTrack get() = colors.actCompareTrack

    // ---- 扁平委托：玻璃（group: glass） ----
    val isDark get() = glass.dark
    val glassTint get() = glass.tint
    val glassBase get() = glass.base
    val glassIndicatorRest get() = glass.indicatorRest
    val glassIndicatorBorder get() = glass.indicatorBorder
    val navInactive get() = glass.navInactive
    val glassPulseOverlay get() = glass.pulseOverlay
    val glassRimWhite get() = glass.rimWhite
    val glassShadow get() = glass.shadow
    val glassShadowRadius get() = glass.shadowRadius
    val glassShadowY get() = glass.shadowY
    val glassShadowAlpha get() = glass.shadowAlpha
    val glassRimAlpha get() = glass.rimAlpha
    val glassRimAlphaLow get() = glass.rimAlphaLow

    // ---- 扁平委托：尺寸 / 字号 / 字重（group: dimens） ----
    val screenPadTop get() = dimens.screenPadTop
    val screenPadH get() = dimens.screenPadH
    val screenPadBottom get() = dimens.screenPadBottom
    val screenPadBottomNoNav get() = dimens.screenPadBottomNoNav
    val cardRadius get() = dimens.cardRadius
    val sheetRadius get() = dimens.sheetRadius
    val sheetShadowElevation get() = dimens.sheetShadowElevation
    val sqBtnRadius get() = dimens.sqBtnRadius
    val btnSize get() = dimens.btnSize
    val topActionInset get() = dimens.topActionInset
    val capExpandedStart get() = dimens.capExpandedStart
    val capExpandedEnd get() = dimens.capExpandedEnd
    val capExpandedBottom get() = dimens.capExpandedBottom
    val capExpandedHeight get() = dimens.capExpandedHeight
    val capCompactStart get() = dimens.capCompactStart
    val capCompactEnd get() = dimens.capCompactEnd
    val capCompactBottom get() = dimens.capCompactBottom
    val capCompactHeight get() = dimens.capCompactHeight
    val capRing get() = dimens.capRing
    val capInner get() = dimens.capInner
    val navBottom get() = dimens.navBottom
    val navHeight get() = dimens.navHeight
    val navItemIcon get() = dimens.navItemIcon
    val navItemLabel get() = dimens.navItemLabel
    val navItemGap get() = dimens.navItemGap
    val navItemGapEn get() = dimens.navItemGapEn
    val taskCardHeight get() = dimens.taskCardHeight
    val taskGap get() = dimens.taskGap
    val taskCardRadius get() = dimens.taskCardRadius
    val h1 get() = dimens.h1
    val h2 get() = dimens.h2
    val cardTitle get() = dimens.cardTitle
    val body get() = dimens.body
    val fsSub get() = dimens.fsSub
    val capsuleTime get() = dimens.capsuleTime
    val dayTtl get() = dimens.dayTtl
    val setTtl get() = dimens.setTtl
    val tsTime get() = dimens.tsTime
    val tsTitle get() = dimens.tsTitle
    val scNum get() = dimens.scNum
    val quote get() = dimens.quote
    val promoTitle get() = dimens.promoTitle
    val onbH1 get() = dimens.onbH1
    val dHeadTitle get() = dimens.dHeadTitle
    val taskTtl get() = dimens.taskTtl
    val statVal get() = dimens.statVal
    val zeroNum get() = dimens.zeroNum
    val w900 get() = dimens.w900
    val w800 get() = dimens.w800
    val w700 get() = dimens.w700
    val w600 get() = dimens.w600
    val w500 get() = dimens.w500
    val w400 get() = dimens.w400

    // ---- 扁平委托：字距（group: type） ----
    val lsH1 get() = type.lsH1
    val lsH2 get() = type.lsH2
    val lsCardTitle get() = type.lsCardTitle
    val lsDayTtl get() = type.lsDayTtl
    val lsSetTtl get() = type.lsSetTtl
    val lsTsTime get() = type.lsTsTime
    val lsScNum get() = type.lsScNum
    val lsPromo get() = type.lsPromo
    val lsTsTitle get() = type.lsTsTitle
    val lsClock get() = type.lsClock
    val lsQuoteMark get() = type.lsQuoteMark
    val lsQuoteBody get() = type.lsQuoteBody
    val lsStatLabel get() = type.lsStatLabel

    // ---- 扁平委托：固定配色（group: fixed） ----
    val iconCheck get() = fixed.iconCheck
    val trashFill get() = fixed.trashFill
    val cardToday get() = fixed.cardToday
    val cardDue get() = fixed.cardDue
    val cardAll get() = fixed.cardAll
    val cardDone get() = fixed.cardDone
    val cardTodayTop get() = fixed.cardTodayTop
    val cardTodayBottom get() = fixed.cardTodayBottom
    val cardDueTop get() = fixed.cardDueTop
    val cardDueBottom get() = fixed.cardDueBottom
    val cardAllTop get() = fixed.cardAllTop
    val cardAllBottom get() = fixed.cardAllBottom
    val cardDoneTop get() = fixed.cardDoneTop
    val cardDoneBottom get() = fixed.cardDoneBottom
    val shareCardTop get() = fixed.shareCardTop
    val shareCardBottom get() = fixed.shareCardBottom
    val fabBlue get() = fixed.fabBlue
}

/** 整套主题令牌聚合入口：一次取整套快照。 */
internal val LocalFocusTheme = staticCompositionLocalOf<FocusThemeTokens> { defaultLightTheme }

/** 单一读取入口别名（issue #10）：与 [LocalFocusTheme] 指向同一聚合根。 */
internal val LocalFocusTokens = LocalFocusTheme

/** 主题色板快照入口；单类组件可只订阅对应子 Local。 */
internal val LocalFocusColors = staticCompositionLocalOf<FocusColorTokens> { defaultLightTheme.colors }
internal val LocalFocusGlass = staticCompositionLocalOf<FocusGlassTokens> { defaultLightTheme.glass }
internal val LocalFocusDimens = staticCompositionLocalOf<FocusDimensTokens> { defaultLightTheme.dimens }
internal val LocalFocusMotion = staticCompositionLocalOf<FocusMotionTokens> { defaultLightTheme.motion }

// ---- 明色兜底快照（未挂载 FocusTheme 的预览 / 单测 / 离屏组合默认值） ----

internal val defaultLightTheme: FocusThemeTokens by lazy {
    buildThemeTokens(ThemeTokens.light())
}

/** 纯函数：把解析后的 [ThemeTokens] 装配为整套不可变快照（离屏 / 单测可复用，不读组合态）。 */
internal fun buildThemeTokens(theme: ThemeTokens): FocusThemeTokens = FocusThemeTokens(
    colors = theme.toFocusColors(),
    glass = FocusGlassTokens.from(dark = theme.dark),
    dimens = FocusDimensTokens.fromStatic(),
    motion = FocusMotionTokens.fromStatic(),
    type = FocusTypeTokens.fromStatic(),
    fixed = FocusFixedTokens.fromStatic(),
)

/** [ThemeTokens] → 不可变色快照（只搬运字段，不写新的 hex 字面量）。 */
internal fun ThemeTokens.toFocusColors(): FocusColorTokens = FocusColorTokens(
    bg = bg, card = card, ink = ink, sub = sub, line = line, stroke = stroke,
    chipBg = chipBg, danger = danger, navCircle = navCircle, faint = faint,
    faintStrong = faintStrong, muted = muted, panel = panel, panelDeep = panelDeep,
    up = up, hair = hair, quoteMark = quoteMark, quoteText = quoteText,
    iconCheck = iconCheck, trashFill = trashFill, chev = chev,
    goalRing = goalRing, goalTrack = goalTrack, goalInner = goalInner, goalArc = goalArc,
    goalFill = goalFill, goalNum = goalNum,
    addSheetBg = addSheetBg, previewTagBg = previewTagBg, weekPillPast = weekPillPast,
    shareSheetTint = shareSheetTint, sheetHandle = sheetHandle, actCompareTrack = actCompareTrack,
)

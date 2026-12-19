package com.focus.app.core

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/**
 * R30 设计系统（issue #10 · 核心线 I）：单一不可变主题令牌体系，经 CompositionLocal 下传。
 *
 * 与旧全局单例 `Tok` 的区别：
 * - 令牌在 `FocusTheme` 组合期一次性解析为不可变快照，不再写任何全局可变状态；
 * - 明 / 暗 / 预览 / 离屏分享卡各自组合提供自己的快照，可并存渲染、切换无旧色帧；
 * - 新组件直接读 [LocalFocusColors] / [LocalFocusGlass] / [LocalFocusDimens] / [LocalFocusMotion]；
 *   未迁移屏幕仍经 `Tok` 兼容门面间接读取同一套 CompositionLocal。
 *
 * 数值来源：[ThemeTokens]（明/暗双端色板）与 [Tok] 的静态尺寸 / 字号 / 动效常量。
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
    val sqBtnRadius: Dp,
    val btnSize: Dp,
    val topActionInset: Dp,
    val navBottom: Dp,
    val navHeight: Dp,
    val navItemIcon: Dp,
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
        /** 从 [Tok] 静态常量聚合一份不可变尺寸 / 排版快照。 */
        fun fromStatic(): FocusDimensTokens = FocusDimensTokens(
            screenPadTop = Tok.screenPadTop,
            screenPadH = Tok.screenPadH,
            screenPadBottom = Tok.screenPadBottom,
            screenPadBottomNoNav = Tok.screenPadBottomNoNav,
            cardRadius = Tok.cardRadius,
            sheetRadius = Tok.sheetRadius,
            sqBtnRadius = Tok.sqBtnRadius,
            btnSize = Tok.btnSize,
            topActionInset = Tok.topActionInset,
            navBottom = Tok.navBottom,
            navHeight = Tok.navHeight,
            navItemIcon = Tok.navItemIcon,
            taskCardHeight = Tok.taskCardHeight,
            taskGap = Tok.taskGap,
            taskCardRadius = Tok.taskCardRadius,
            h1 = Tok.h1,
            h2 = Tok.h2,
            cardTitle = Tok.cardTitle,
            body = Tok.body,
            fsSub = Tok.fsSub,
            capsuleTime = Tok.capsuleTime,
            dayTtl = Tok.dayTtl,
            setTtl = Tok.setTtl,
            tsTime = Tok.tsTime,
            tsTitle = Tok.tsTitle,
            scNum = Tok.scNum,
            quote = Tok.quote,
            promoTitle = Tok.promoTitle,
            onbH1 = Tok.onbH1,
            dHeadTitle = Tok.dHeadTitle,
            taskTtl = Tok.taskTtl,
            statVal = Tok.statVal,
            zeroNum = Tok.zeroNum,
            w900 = Tok.w900,
            w800 = Tok.w800,
            w700 = Tok.w700,
            w600 = Tok.w600,
            w500 = Tok.w500,
            w400 = Tok.w400,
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

/** 整套不可变主题令牌聚合根。 */
internal data class FocusThemeTokens(
    val colors: FocusColorTokens,
    val glass: FocusGlassTokens,
    val dimens: FocusDimensTokens,
    val motion: FocusMotionTokens,
)

/** 主题色板快照入口；单类组件可只订阅对应子 Local。 */
internal val LocalFocusColors = staticCompositionLocalOf<FocusColorTokens> { defaultLightColors }
internal val LocalFocusGlass = staticCompositionLocalOf<FocusGlassTokens> { defaultLightGlass }
internal val LocalFocusDimens = staticCompositionLocalOf<FocusDimensTokens> { defaultLightDimens }
internal val LocalFocusMotion = staticCompositionLocalOf<FocusMotionTokens> { defaultLightMotion }

/** 聚合根入口：一次性取整套令牌。 */
internal val LocalFocusTheme = staticCompositionLocalOf<FocusThemeTokens> { defaultLightTheme }

// ---- 明色兜底快照（未挂载 FocusTheme 的预览 / 单测 / 离屏组合默认值） ----

internal val defaultLightColors: FocusColorTokens by lazy { ThemeTokens.light().toFocusColors() }
internal val defaultLightGlass: FocusGlassTokens by lazy { FocusGlassTokens.from(dark = false) }
internal val defaultLightDimens: FocusDimensTokens by lazy { FocusDimensTokens.fromStatic() }
internal val defaultLightMotion: FocusMotionTokens by lazy { FocusMotionTokens.fromStatic() }
internal val defaultLightTheme: FocusThemeTokens by lazy {
    FocusThemeTokens(defaultLightColors, defaultLightGlass, defaultLightDimens, defaultLightMotion)
}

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

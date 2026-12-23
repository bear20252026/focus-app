package com.focus.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.focus.app.domain.model.ThemeMode

/**
 * 整套不可变主题令牌聚合根（#13 §1.6 单一设计令牌树）。
 * 分组子快照供只订阅一类令牌的组件使用；扁平委托 getter 供旧 `focusTokens.xxx` 门面读取。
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

/** 单一读取入口别名：与 [LocalFocusTheme] 指向同一聚合根。 */
internal val LocalFocusTokens = LocalFocusTheme

/** 主题色板快照入口；单类组件可只订阅对应子 Local。 */
internal val LocalFocusColors = staticCompositionLocalOf<FocusColorTokens> { defaultLightTheme.colors }
internal val LocalFocusGlass = staticCompositionLocalOf<FocusGlassTokens> { defaultLightTheme.glass }
internal val LocalFocusDimens = staticCompositionLocalOf<FocusDimensTokens> { defaultLightTheme.dimens }
internal val LocalFocusMotion = staticCompositionLocalOf<FocusMotionTokens> { defaultLightTheme.motion }

// ---- 明色兜底快照（未挂载 FocusTheme 的预览 / 单测 / 离屏组合默认值） ----

internal val defaultLightTheme: FocusThemeTokens by lazy { buildThemeTokens(ThemeTokens.light()) }

/** 纯函数：把解析后的 [ThemeTokens] 装配为整套不可变快照（离屏 / 单测可复用，不读组合态）。 */
internal fun buildThemeTokens(theme: ThemeTokens): FocusThemeTokens = FocusThemeTokens(
    colors = theme.toFocusColors(),
    glass = FocusGlassTokens.from(dark = theme.dark),
    dimens = FocusDimensTokens.fromStatic(),
    motion = FocusMotionTokens.fromStatic(),
    type = FocusTypeTokens.fromStatic(),
    fixed = FocusFixedTokens.fromStatic(),
)

/**
 * 主题挂载：解析明/暗令牌 → 构建不可变快照 → 经各 Local 下传，同时提供 [LocalPalette] 与
 * MaterialTheme 包装。
 *
 * #13 §5.2：强调色板只在本组合期按 [accentHex] + 当前 dark 标志经 [Palette.of] 构建；
 * 不再接受外部传入的恒浅色板。不写任何全局可变令牌状态，明 / 暗 / 预览 / 离屏可并存。
 */
@Composable
fun FocusTheme(
    mode: ThemeMode = ThemeMode.LIGHT,
    systemDark: Boolean = false,
    accentHex: String = "",
    content: @Composable () -> Unit,
) {
    val tokens = resolveThemeTokens(mode, systemDark)
    val theme = buildThemeTokens(tokens)
    val dark = tokens.dark

    // 深色下按 dark 标志重建强调色板：mid/ring/light 混向 #1C1C1E；无 hex 时回退默认蓝。
    val resolvedPalette = Palette.of(
        AccentColors.normalizeLegacyHex(accentHex) ?: AccentColors.DEFAULT.hex,
        dark = dark,
    )

    val scheme = if (dark) {
        darkColorScheme(
            primary = resolvedPalette.accent, onPrimary = resolvedPalette.onAccent,
            primaryContainer = resolvedPalette.accentDark, onPrimaryContainer = resolvedPalette.onAccent,
            background = tokens.bg, onBackground = tokens.ink,
            surface = tokens.card, onSurface = tokens.ink, onSurfaceVariant = tokens.sub, outline = tokens.stroke,
        )
    } else {
        lightColorScheme(
            primary = resolvedPalette.accent, onPrimary = resolvedPalette.onAccent,
            primaryContainer = resolvedPalette.accentLight, onPrimaryContainer = resolvedPalette.accent,
            secondary = resolvedPalette.accentDark, background = tokens.bg, onBackground = tokens.ink,
            surface = tokens.card, onSurface = tokens.ink, onSurfaceVariant = tokens.sub, outline = tokens.stroke,
        )
    }
    CompositionLocalProvider(
        LocalFocusColors provides theme.colors,
        LocalFocusGlass provides theme.glass,
        LocalFocusDimens provides theme.dimens,
        LocalFocusMotion provides theme.motion,
        LocalFocusTheme provides theme,
        LocalPalette provides resolvedPalette,
    ) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = scheme, typography = focusTypography(), content = content,
        )
    }
}

/**
 * 组合期只读令牌门面：旧 `focusTokens.xxx` 扁平读取同一套 CompositionLocal 快照。
 * 非组合作用域（Canvas / drawBehind / ViewModel / 纯函数 / 静态常量）无法读取本 getter，
 * 必须显式传入快照参数，不得经全局可变变量兜底。
 */
internal val focusTokens: FocusThemeTokens
    @Composable
    @ReadOnlyComposable
    get() = LocalFocusTheme.current

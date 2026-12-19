package com.focus.app.core

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** 当前主题色板，六项由 [Palette.of] 从主题色推导，界面不得自行算色。 */
data class Palette(
    val accent: Color, val accentDark: Color, val accentMid: Color,
    val accentRing: Color, val accentLight: Color, val onAccent: Color, val accentShadow: Color,
) {
    companion object {
        /**
         * WCAG 相对亮度（sRGB → 线性空间）。用于替代旧 YIQ 0.62 阈值选 onAccent 墨色。
         */
        fun relativeLuminance(r: Int, g: Int, b: Int): Double {
            fun lin(c: Int): Double {
                val v = c / 255.0
                return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
        }

        /** WCAG 对比度比值（两端相对亮度 + 0.05 归一化）。 */
        fun contrastRatio(l1: Double, l2: Double): Double {
            val hi = max(l1, l2)
            val lo = if (l1 > l2) l2 else l1
            return (hi + 0.05) / (lo + 0.05)
        }

        /**
         * 算法照原型 hex2rgb / mixHex / applyTheme：accentDark 混黑 0.18；
         * accentMid / Ring / Light 混向目标表面——浅色主题混白(255)，深色主题混向暗卡 #1C1C1E，
         * 不再一律向白(255) 抬升。onAccent 用 WCAG 相对亮度在白墨 / 深墨(#141414) 间取对比度更高者。
         */
        fun of(hex: String, dark: Boolean = false): Palette {
            val h = hex.removePrefix("#")
            val r = h.substring(0, 2).toInt(16)
            val g = h.substring(2, 4).toInt(16)
            val b = h.substring(4, 6).toInt(16)
            // 深色暗卡表面 #1C1C1E；浅色白 255。
            val tr = if (dark) 0x1C else 255
            val tg = if (dark) 0x1C else 255
            val tb = if (dark) 0x1E else 255
            fun mix(v: Int, t: Double, target: Int) = (v + (target - v) * t).roundToInt()
            val lum = relativeLuminance(r, g, b)
            val whiteLum = 1.0
            val darkLum = relativeLuminance(0x14, 0x14, 0x14)
            val on = if (contrastRatio(lum, darkLum) >= contrastRatio(lum, whiteLum)) Color(0xFF141414) else Color.White
            return Palette(
                accent = Color(r, g, b),
                accentDark = Color(mix(r, 0.18, 0), mix(g, 0.18, 0), mix(b, 0.18, 0)),
                accentMid = Color(mix(r, 0.72, tr), mix(g, 0.72, tg), mix(b, 0.72, tb)),
                accentRing = Color(mix(r, 0.80, tr), mix(g, 0.80, tg), mix(b, 0.80, tb)),
                accentLight = Color(mix(r, 0.90, tr), mix(g, 0.90, tg), mix(b, 0.90, tb)),
                onAccent = on, accentShadow = Color(r, g, b).copy(alpha = 0.35f),
            )
        }
    }
}

/** 取色唯一入口；任何界面强调色必须走 LocalPalette.current。 */
val LocalPalette = staticCompositionLocalOf<Palette> { error("Palette not provided via FocusTheme") }

/**
 * App 正文字体族：系统 sans + 系统 CJK 回退（离线安全，不再打包静态 TTF）。
 * 400/500/600/700/800 五档字重由系统族就近映射；引语卡例外，用 [QuoteFamily]。
 */
val AppSans = FontFamily.Default

/** 兼容别名：旧调用点引用 `NotoSc`，保留指向系统族，语义等同 [AppSans]。 */
val NotoSc = AppSans

/** 引语卡专用：衬线斜体（原型 Georgia, serif, italic），不要套 AppSans。 */
val QuoteFamily = FontFamily.Serif

/** 颜色 / 尺寸 / 圆角 / 字号 / 字重 / 字距令牌，唯一视觉数值来源。 */
object Tok {
    // ---- 基础色（§3c 设计稿实测，两端 5×5 均值） ----
    var bg by mutableStateOf(Color(0xFFF7F7FA)); private set
    var card by mutableStateOf(Color(0xFFFFFFFF)); private set
    var ink by mutableStateOf(Color(0xFF000000)); private set
    var sub by mutableStateOf(Color(0xFF87878B)); private set
    var line by mutableStateOf(Color(0xFFE7E7E8)); private set
    var stroke by mutableStateOf(Color(0xFFEDEFF2)); private set
    var chipBg by mutableStateOf(Color(0xFFEBEBEC)); private set
    var danger by mutableStateOf(Color(0xFFDF433D)); private set
    var navCircle by mutableStateOf(Color(0xFFFFFFFF)); private set

    // ---- 中性灰阶（相近色归并，禁止各屏自造灰） ----
    var faint by mutableStateOf(Color(0xFFB4B9C0)); private set
    var faintStrong by mutableStateOf(Color(0xFFA9AEB6)); private set
    var muted by mutableStateOf(Color(0xFFC4C8CE)); private set
    var panel by mutableStateOf(Color(0xFFF3F4F6)); private set
    var panelDeep by mutableStateOf(Color(0xFFF0F1F4)); private set
    var up by mutableStateOf(Color(0xFF65C466)); private set
    var hair by mutableStateOf(Color(0xFFE6E8EC)); private set

    // ---- 引语卡辅助灰（中性灰阶未覆盖的取色点） ----
    var quoteMark by mutableStateOf(Color(0xFF8E9095)); private set
    var quoteText by mutableStateOf(Color(0xFF54585E)); private set

    // ---- 图标专用固定色 ----
    var iconCheck by mutableStateOf(Color(0xFFADADAD)); private set
    var trashFill by mutableStateOf(Color(0xFFEE7B7B)); private set
    var chev by mutableStateOf(Color(0xFFC3C7CD)); private set

    // ---- 液态玻璃 R30（Apple Liquid Glass 光学配方：真 tint + 背景模糊 + 边缘折射 + 方向高光；
    // 不再 pre-blur 乳白 washout，也不再用 95% 实心罩盖住 blur） ----
    /** 玻璃描边高光用白（高 alpha 细线，随形状圆角）。 */
    val glassRimWhite = Color.White
    /** 柔和环境 / 接触阴影用中性黑；边缘不堆灰边。 */
    val glassShadow = Color.Black
    /** 外投影半径：16–20dp 柔和接地。 */
    val glassShadowRadius = 18.dp
    /** 外投影纵向偏移：6dp。 */
    val glassShadowY = 6.dp
    /** 外投影 alpha：浅色 0.08–0.12，深色接触阴影略深。 */
    val glassShadowAlpha: Float get() = if (isDark) 0.13f else 0.10f
    /** 常态描边高光 alpha（顶/左亮边）：浅色 0.75–0.90，深色 0.16–0.24（去掉旧 0.9f 刺眼白边）。 */
    val glassRimAlpha: Float get() = if (isDark) 0.20f else 0.85f
    /** 描边低光边（底/右）：浅色 0.25–0.35，深色压到极弱内反光。 */
    val glassRimAlphaLow: Float get() = if (isDark) 0.12f else 0.30f

    // ---- 深色主题派生玻璃令牌（由当前 bg 明度推导） ----
    /** 当前是否深色主题：bg 亮度 < 0.5。 */
    val isDark: Boolean get() = bg.luminance() < 0.5f
    /** 玻璃罩染色：浅色 White，深色 obsidian #1C1C1E；alpha 由 [GlassRole] 配方给出。 */
    val glassTint: Color get() = if (isDark) Color(0xFF1C1C1E) else Color.White
    /**
     * 配方基底（保留旧字段名供既有调用点读取）：已是低 alpha 真玻璃 tint，不再是 95% 实心罩；
     * 近实心中性底在 [GlassSurface] 内部还会再做透明化 / 忽略策略。
     */
    val glassBase: Color get() = if (isDark) Color(0x991C1C1E) else Color(0x73FFFFFF)
    /** 底栏选中片常态底色：浅色半透明白，深色低透明白。 */
    val glassIndicatorRest: Color get() = if (isDark) Color(0x26FFFFFF) else Color(0x66FFFFFF)
    /** 底栏选中片描边：浅色白高光，深色低透明白。 */
    val glassIndicatorBorder: Color get() = if (isDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.78f)
    /** 底栏未选中图标/文字：浅色 #6B7280，深色 #A0A2A8。 */
    val navInactive: Color get() = if (isDark) Color(0xFFA0A2A8) else Color(0xFF6B7280)
    /** 底栏切换水光 overlay：浅色纯白，深色低透明避免整片发亮。 */
    val glassPulseOverlay: Color get() = if (isDark) Color(0x33FFFFFF) else Color.White

    // ---- 每日目标环：原型固定琥珀色，不跟随主题 ----
    var goalRing by mutableStateOf(Color(0xFFF5A83C)); private set
    var goalTrack by mutableStateOf(Color(0xFFFBE7CE)); private set
    var goalInner by mutableStateOf(Color(0xFFFDF8F1)); private set
    // 真机录屏采样的弧 / 环心填充 / 中心数字色（t22.png 同帧取色）；与原型目标环口径待设计复核。
    var goalArc by mutableStateOf(Color(0xFFE8823C)); private set
    var goalFill by mutableStateOf(Color(0xFFFBEADB)); private set
    var goalNum by mutableStateOf(Color(0xFFE8823C)); private set

    // ---- R28：R27 活动/任务 Sheet 与比较条浅色硬编码迁入主题令牌（light=原 hex，dark 中性深色） ----
    var addSheetBg by mutableStateOf(Color(0xFFF3F4F6)); private set
    var previewTagBg by mutableStateOf(Color(0xFFFFE7D1)); private set
    var weekPillPast by mutableStateOf(Color(0xD9FFFFFF)); private set
    var shareSheetTint by mutableStateOf(Color(0xFFF4F8FF)); private set
    var sheetHandle by mutableStateOf(Color(0xFFDDE1E7)); private set
    var actCompareTrack by mutableStateOf(Color(0xFFDDE3EA)); private set

    // ---- 任务卡四种固定配色（不随主题） ----
    // 极轻 135° 渐变（左上→右下，色停 0f/1f，无中间色）；旧单色字段保留为渐变中点，
    // 应用层改渐变时改取下面的 *Top / *Bottom 端点对（§3c）。
    val cardToday = Color(0xFFF6D27F)
    val cardDue = Color(0xFFCE6BE9)
    val cardAll = Color(0xFFF3B381)
    val cardDone = Color(0xFFB2B2B2)

    val cardTodayTop = Color(0xFFF5CE75)
    val cardTodayBottom = Color(0xFFF7D589)
    val cardDueTop = Color(0xFFCC6BE9)
    val cardDueBottom = Color(0xFFD078EB)
    val cardAllTop = Color(0xFFF0AD72)
    val cardAllBottom = Color(0xFFF3BB88)
    val cardDoneTop = Color(0xFFAEAEAE)
    val cardDoneBottom = Color(0xFFB7B7B7)

    // ---- 分享活动大卡浅蓝渐变（135° 左上→右下） ----
    val shareCardTop = Color(0xFF67B1F9)
    val shareCardBottom = Color(0xFF84C1FA)

    // ---- FAB / 主按钮实心蓝（§3c 实测 #54A4F8） ----
    val fabBlue = Color(0xFF54A4F8)

    // ---- 页面与卡片尺寸 ----
    // 量自设计稿：状态栏区在 58 内，但顶栏圆钮实际顶边 47 → 内容顶距 46
    val screenPadTop = 46.dp
    val screenPadH = 18.dp
    val screenPadBottom = 196.dp
    val screenPadBottomNoNav = 40.dp
    val cardRadius = 26.dp
    val sheetRadius = 30.dp
    /** 大面积底部 Sheet / 计时面板纯白底板的轻柔外部投影高度（R24 去玻璃背板）。 */
    val sheetShadowElevation = 26.dp
    val sqBtnRadius = 16.dp
    val btnSize = 46.dp
    /** 顶栏操作圆钮行距状态栏顶边的内边距（TopActionsOverlay 各屏统一取此值）。 */
    val topActionInset = 12.dp

    // ---- 计时胶囊（展开 / 收起，VISUAL_SPEC §3b 实测） ----
    val capExpandedStart = 22.3.dp
    val capExpandedEnd = 22.3.dp
    val capExpandedBottom = 92.dp
    val capExpandedHeight = 55.dp
    val capCompactStart = 86.dp
    val capCompactEnd = 92.dp
    val capCompactBottom = 14.dp
    val capCompactHeight = 64.dp
    val capRing = 58.dp
    val capInner = 48.dp

    // ---- 底部导航 ----
    val navBottom = 14.dp
    val navHeight = 64.dp
    val navItemIcon = 22.dp
    val navItemLabel = 11.sp
    val navItemGap = 4.dp
    val navItemGapEn = 2.dp

    // ---- 任务总览网格 ----
    val taskCardHeight = 98.dp
    val taskGap = 8.dp
    val taskCardRadius = 26.dp

    // ---- 字号（逐条对原型 CSS） ----
    // 设计稿实测「任务」字形高 29.7dp、墨宽 61.7dp → 约 34sp（旧 CSS 的 40px 偏大）
    val h1 = 34.sp
    val h2 = 22.sp
    val cardTitle = 19.sp
    val body = 15.sp
    val fsSub = 14.sp
    val capsuleTime = 24.sp
    val dayTtl = 30.sp
    /** 顶栏英雄标题：与 [h1] 对齐（旧值 40sp 偏大），统一各屏标题字号。 */
    val setTtl = 34.sp
    val tsTime = 58.sp
    val tsTitle = 28.sp
    val scNum = 25.sp
    val quote = 17.5.sp
    val promoTitle = 24.sp
    val onbH1 = 34.sp
    val dHeadTitle = 20.sp
    val taskTtl = 16.sp
    val statVal = 20.sp
    val zeroNum = 34.sp

    // ---- 字重 ----
    val w900 = FontWeight(900)
    val w800 = FontWeight(800)
    val w700 = FontWeight(700)
    val w600 = FontWeight(600)
    val w500 = FontWeight(500)
    val w400 = FontWeight(400)

    // ---- 字距（原型 CSS letter-spacing，px=sp） ----
    // CJK 标题/正文一律 0.sp（旧全局 -1.0/-1.2sp 会挤紧中文字形）；
    // 仅拉丁计时数字 / 统计数值保留轻微紧排，配合等宽数字 tnum。
    val lsH1 = 0.sp
    val lsH2 = 0.sp
    val lsCardTitle = 0.sp
    val lsDayTtl = 0.sp
    val lsSetTtl = 0.sp
    val lsTsTime = (-0.5).sp
    val lsScNum = (-0.3).sp
    val lsPromo = 0.sp
    val lsTsTitle = 0.sp
    // ---- 既有角色补齐：计时数字 / 引语 / 统计标签 ----
    val lsClock = (-0.3).sp
    val lsQuoteMark = (-4).sp
    val lsQuoteBody = 0.1.sp
    val lsStatLabel = 0.4.sp
    /** 主题切换时把 ThemeTokens 写入动态令牌；界面通过 mutableState 自动刷新。 */
    fun applyTheme(t: ThemeTokens) {
        fun s(cur: Color, nv: Color) = if (cur != nv) nv else cur
        bg = s(bg, t.bg); card = s(card, t.card); ink = s(ink, t.ink); sub = s(sub, t.sub)
        line = s(line, t.line); stroke = s(stroke, t.stroke); chipBg = s(chipBg, t.chipBg)
        danger = s(danger, t.danger); navCircle = s(navCircle, t.navCircle); faint = s(faint, t.faint)
        faintStrong = s(faintStrong, t.faintStrong); muted = s(muted, t.muted); panel = s(panel, t.panel)
        panelDeep = s(panelDeep, t.panelDeep); up = s(up, t.up); hair = s(hair, t.hair)
        quoteMark = s(quoteMark, t.quoteMark); quoteText = s(quoteText, t.quoteText)
        iconCheck = s(iconCheck, t.iconCheck); trashFill = s(trashFill, t.trashFill); chev = s(chev, t.chev)
        goalRing = s(goalRing, t.goalRing); goalTrack = s(goalTrack, t.goalTrack); goalInner = s(goalInner, t.goalInner)
        goalArc = s(goalArc, t.goalArc); goalFill = s(goalFill, t.goalFill); goalNum = s(goalNum, t.goalNum)
        addSheetBg = s(addSheetBg, t.addSheetBg); previewTagBg = s(previewTagBg, t.previewTagBg)
        weekPillPast = s(weekPillPast, t.weekPillPast); shareSheetTint = s(shareSheetTint, t.shareSheetTint)
        sheetHandle = s(sheetHandle, t.sheetHandle); actCompareTrack = s(actCompareTrack, t.actCompareTrack)
    }

}

/** 排版字号/字距辅助；屏幕只准取这里的值，不得自写 letterSpacing。 */
object Type {
    /** 英文 -0.2sp，中文 0（DEV_SPEC §9.5）。 */
    fun letterSpacing(lang: Lang): TextUnit = if (lang == Lang.EN) (-0.2).sp else 0.sp

    /** 静态字距角色（原型 CSS letter-spacing）；屏幕经本入口取，不得直写字距字面量。 */
    fun spacing(role: LsRole): TextUnit = when (role) {
        LsRole.H1 -> Tok.lsH1
        LsRole.CardTitle -> Tok.lsCardTitle
        LsRole.DayTitle -> Tok.lsDayTtl
        LsRole.StatNum -> Tok.lsScNum
        LsRole.Clock -> Tok.lsClock
        LsRole.QuoteMark -> Tok.lsQuoteMark
        LsRole.QuoteBody -> Tok.lsQuoteBody
        LsRole.StatLabel -> Tok.lsStatLabel
    }
}

/** 静态字距角色枚举：与 [Type.spacing] 一一对应。 */
enum class LsRole { H1, CardTitle, DayTitle, StatNum, Clock, QuoteMark, QuoteBody, StatLabel }

/** 动效曲线与时长，唯一来源（DEV_SPEC §3.3）。 */
object Motion {
    val morph: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    const val morphMs = 420
    val sheetIn: Easing = CubicBezierEasing(0.16f, 1.02f, 0.28f, 1f)
    const val sheetInMs = 480
    val tabIn: Easing = EaseOut
    const val tabInMs = 220
    const val pressScale = 0.96f
    const val pressMs = 120
    /** 滚动超过该量后底栏合并收起。 */
    val mergeThreshold: Dp = 56.dp

    // ---- 导航推入 / 转场（AppShell 路由转场） ----
    val pushIn: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    const val pushInMs = 340
    val pushOut: Easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)
    const val pushOutMs = 260
    val tabInSlide: Easing = CubicBezierEasing(0.25f, 0.8f, 0.35f, 1f)
    val navWidth: Easing = CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)
    const val navWidthMs = 340
    // ---- 浮层胶囊进出场（放弃更改条） ----
    const val overlayInMs = 300
    const val overlayOutMs = 160
    // R27 活动页卡片编辑态：Apple 主屏式抖动 + 删除缩放退出
    const val actWigglePeriodMs = 360
    const val actWigglePhaseStepMs = 45
    const val actWiggleDeg = 1.2f
    const val actRemoveMs = 160
}

/** 主题挂载：提供 [LocalPalette] 与 MaterialTheme 包装、页面底色；Typography 全部走 [NotoSc]。 */
@Composable
fun FocusTheme(
    palette: Palette,
    mode: ThemeMode = ThemeMode.LIGHT,
    systemDark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val tokens = ThemeTokens.light().resolve(mode, systemDark)
    // 同步全局令牌：读写均为 Compose state，主题切换时所有读 Tok.* 的页面/Sheet/Canvas 自动换肤。
    SideEffect { Tok.applyTheme(tokens) }
    val scheme = if (tokens.dark) {
        androidx.compose.material3.darkColorScheme(
            primary = palette.accent, onPrimary = palette.onAccent,
            primaryContainer = palette.accentDark, onPrimaryContainer = palette.onAccent,
            background = tokens.bg, onBackground = tokens.ink,
            surface = tokens.card, onSurface = tokens.ink, onSurfaceVariant = tokens.sub, outline = tokens.stroke,
        )
    } else {
        lightColorScheme(
            primary = palette.accent, onPrimary = palette.onAccent,
            primaryContainer = palette.accentLight, onPrimaryContainer = palette.accent,
            secondary = palette.accentDark, background = tokens.bg, onBackground = tokens.ink,
            surface = tokens.card, onSurface = tokens.ink, onSurfaceVariant = tokens.sub, outline = tokens.stroke,
        )
    }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = focusTypography(), content = content)
    }
}

/** 整套 Material 排版角色映射到原型 CSS 字号 / 字重 / 字距；字体族固定 [AppSans]。 */
internal fun focusTypography(): Typography = Typography(
    displayLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.ExtraBold, fontSize = Tok.h1, lineHeight = 43.2.sp, letterSpacing = Tok.lsH1),
    displayMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.ExtraBold, fontSize = Tok.onbH1),
    displaySmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = Tok.dayTtl, letterSpacing = Tok.lsDayTtl),
    headlineLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = Tok.tsTitle, letterSpacing = Tok.lsTsTitle),
    headlineMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = Tok.h2, letterSpacing = Tok.lsH2),
    headlineSmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = Tok.dHeadTitle, letterSpacing = Tok.lsCardTitle),
    titleLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = Tok.cardTitle, letterSpacing = Tok.lsCardTitle),
    titleMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Medium, fontSize = 17.sp),
    titleSmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = Tok.taskTtl),
    bodyLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Normal, fontSize = Tok.body),
    bodyMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Normal, fontSize = Tok.fsSub),
    bodySmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Normal, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    labelMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Medium, fontSize = 14.5.sp),
    labelSmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

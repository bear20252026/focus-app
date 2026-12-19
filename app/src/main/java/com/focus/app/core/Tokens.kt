package com.focus.app.core

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
            return 0.2126 * lin(r) + 0.587 * lin(g) + 0.0722 * lin(b)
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

/**
 * 主题令牌门面（issue #10 收尾）：per-composition 的 CompositionLocal 只读入口。
 *
 * - 整套不可变快照在 [FocusTheme] 组合期经 [LocalFocusTheme] 下传；明 / 暗 / 预览 / 离屏
 *   各自组合提供自己的快照，互不串色，不写任何全局可变状态；
 * - 旧屏幕经 `Tok.xxx` 扁平读取同一套快照；新组件直接读 LocalFocus* 子 Local。
 * - 非组合作用域（Canvas / drawBehind / ViewModel / 纯函数 / 静态常量）无法读取本 getter，
 *   必须显式传入快照参数，不得经全局可变变量兜底。
 */
internal val Tok: FocusThemeTokens
    @get:Composable
    @get:ReadOnlyComposable
    get() = LocalFocusTheme.current

/** 排版字号/字距辅助；屏幕只准取这里的值，不得自写 letterSpacing。 */
object Type {
    /** 英文 -0.2sp，中文 0（DEV_SPEC §9.5）。 */
    fun letterSpacing(lang: Lang): TextUnit = if (lang == Lang.EN) (-0.2).sp else 0.sp

    /** 静态字距角色（原型 CSS letter-spacing）；屏幕经本入口取，不得直写字距字面量。 */
    fun spacing(role: LsRole): TextUnit = FocusTypeTokens.fromStatic().run {
        when (role) {
            LsRole.H1 -> lsH1
            LsRole.CardTitle -> lsCardTitle
            LsRole.DayTitle -> lsDayTtl
            LsRole.StatNum -> lsScNum
            LsRole.Clock -> lsClock
            LsRole.QuoteMark -> lsQuoteMark
            LsRole.QuoteBody -> lsQuoteBody
            LsRole.StatLabel -> lsStatLabel
        }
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

/**
 * 主题挂载：解析明/暗令牌 → 构建不可变 [FocusThemeTokens] → 经各 Local 下传，
 * 同时提供 [LocalPalette] 与 MaterialTheme 包装。
 *
 * 不写任何全局可变令牌状态：明 / 暗 / 预览 / 离屏分享卡可在各自组合内并存，切换无旧色帧。
 *
 * @param palette 强调色板兜底；传入 [accentHex] 时按当前 dark 标志重建暗混色板。
 * @param accentHex 强调色 hex；非空时深色下 accentMid/Ring/Light 混向暗卡 #1C1C1E。
 */
@Composable
fun FocusTheme(
    palette: Palette,
    mode: ThemeMode = ThemeMode.LIGHT,
    systemDark: Boolean = false,
    accentHex: String = "",
    content: @Composable () -> Unit,
) {
    // 纯函数解析：不先分配一次 light() 接收者再 resolve（issue #10 §1.4）。
    val tokens = resolveThemeTokens(mode, systemDark)
    val theme = buildThemeTokens(tokens)

    // 深色下按 dark 标志重建强调色板：mid/ring/light 混向 #1C1C1E；无 hex 时沿用传入板。
    val resolvedPalette = if (accentHex.isNotEmpty()) Palette.of(accentHex, dark = tokens.dark) else palette

    val scheme = if (tokens.dark) {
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

/** 整套 Material 排版角色映射到原型 CSS 字号 / 字重 / 字距；字体族固定 [AppSans]。 */
internal fun focusTypography(): Typography {
    val d = FocusDimensTokens.fromStatic()
    val t = FocusTypeTokens.fromStatic()
    return Typography(
        displayLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.ExtraBold, fontSize = d.h1, lineHeight = 43.2.sp, letterSpacing = t.lsH1),
        displayMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.ExtraBold, fontSize = d.onbH1),
        displaySmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = d.dayTtl, letterSpacing = t.lsDayTtl),
        headlineLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = d.tsTitle, letterSpacing = t.lsTsTitle),
        headlineMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = d.h2, letterSpacing = t.lsH2),
        headlineSmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = d.dHeadTitle, letterSpacing = t.lsCardTitle),
        titleLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = d.cardTitle, letterSpacing = t.lsCardTitle),
        titleMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Medium, fontSize = 17.sp),
        titleSmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = d.taskTtl),
        bodyLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Normal, fontSize = d.body),
        bodyMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Normal, fontSize = d.fsSub),
        bodySmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Normal, fontSize = 12.sp),
        labelLarge = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
        labelMedium = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Medium, fontSize = 14.5.sp),
        labelSmall = TextStyle(fontFamily = AppSans, fontWeight = FontWeight.Medium, fontSize = 11.sp),
    )
}

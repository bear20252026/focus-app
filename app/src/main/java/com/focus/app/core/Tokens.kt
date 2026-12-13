package com.focus.app.core

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** 当前主题色板，六项由 [Palette.of] 从主题色推导，界面不得自行算色。 */
data class Palette(
    val accent: Color,
    val accentDark: Color,
    val accentMid: Color,
    val accentRing: Color,
    val accentLight: Color,
    val onAccent: Color,
    val accentShadow: Color,
) {
    companion object {
        /** 12 色主题表，顺序固定（DEV_SPEC §3.1）。 */
        val HEXES: List<String> = listOf(
            "#5AA9F0", "#8A12E8", "#C21FDC", "#E0245E", "#EC6A5E", "#F08A2C",
            "#F0C13C", "#6FBF5A", "#0A0A0A", "#7FB8EF", "#7C6BF5", "#EF5A9C",
        )

        val THEMES: List<Palette> = HEXES.map { of(it) }

        /** 算法照原型 hex2rgb / mixHex / applyTheme：dark 混黑 0.18，其余混白 0.72/0.80/0.90。 */
        fun of(hex: String): Palette {
            val h = hex.removePrefix("#")
            val r = h.substring(0, 2).toInt(16)
            val g = h.substring(2, 4).toInt(16)
            val b = h.substring(4, 6).toInt(16)
            fun mix(v: Int, t: Double, target: Int) = (v + (target - v) * t).roundToInt()
            val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            val on = if (lum > 0.62) Color(0xFF141414) else Color.White
            return Palette(
                accent = Color(r, g, b),
                accentDark = Color(mix(r, 0.18, 0), mix(g, 0.18, 0), mix(b, 0.18, 0)),
                accentMid = Color(mix(r, 0.72, 255), mix(g, 0.72, 255), mix(b, 0.72, 255)),
                accentRing = Color(mix(r, 0.80, 255), mix(g, 0.80, 255), mix(b, 0.80, 255)),
                accentLight = Color(mix(r, 0.90, 255), mix(g, 0.90, 255), mix(b, 0.90, 255)),
                onAccent = on,
                accentShadow = Color(r, g, b).copy(alpha = 0.35f),
            )
        }
    }
}

/** 取色唯一入口；任何界面强调色必须走 LocalPalette.current。 */
val LocalPalette = staticCompositionLocalOf<Palette> { error("Palette not provided via FocusTheme") }

/** 颜色 / 尺寸 / 圆角 / 字号 / 字重 / 字距令牌，唯一视觉数值来源。 */
object Tok {
    // ---- 基础色（DEV_SPEC §3.1） ----
    val bg = Color(0xFFF6F7F9)
    val card = Color(0xFFFFFFFF)
    val ink = Color(0xFF111214)
    val sub = Color(0xFF8A8F98)
    val line = Color(0xFFF0F2F4)
    val stroke = Color(0xFFEDEFF2)
    val chipBg = Color(0xFFF1F3F6)
    val danger = Color(0xFFE5484D)
    val navCircle = Color(0xFFFFFFFF)

    // ---- 中性灰阶（相近色归并，禁止各屏自造灰） ----
    val faint = Color(0xFFB4B9C0)
    val faintStrong = Color(0xFFA9AEB6)
    val muted = Color(0xFFC4C8CE)
    val panel = Color(0xFFF3F4F6)
    val panelDeep = Color(0xFFF0F1F4)
    val up = Color(0xFF3FBF6A)
    val hair = Color(0xFFE6E8EC)

    // ---- 图标专用固定色 ----
    val iconCheck = Color(0xFFADADAD)
    val trashFill = Color(0xFFEE7B7B)
    val chev = Color(0xFFC3C7CD)

    // ---- 任务卡四种固定配色（不随主题） ----
    val cardToday = Color(0xFFF0CB70)
    val cardDue = Color(0xFFCC6BE9)
    val cardAll = Color(0xFFEBAB72)
    val cardDone = Color(0xFFADADAD)

    // ---- 页面与卡片尺寸 ----
    val screenPadTop = 58.dp
    val screenPadH = 18.dp
    val screenPadBottom = 196.dp
    val screenPadBottomNoNav = 40.dp
    val cardRadius = 26.dp
    val sheetRadius = 30.dp
    val sqBtnRadius = 16.dp
    val btnSize = 46.dp

    // ---- 计时胶囊（展开 / 收起） ----
    val capExpandedStart = 14.dp
    val capExpandedEnd = 14.dp
    val capExpandedBottom = 88.dp
    val capExpandedHeight = 72.dp
    val capCompactStart = 86.dp
    val capCompactEnd = 92.dp
    val capCompactBottom = 14.dp
    val capCompactHeight = 64.dp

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

    // ---- 字号 ----
    val h1 = 40.sp
    val h2 = 22.sp
    val cardTitle = 19.sp
    val body = 15.sp
    val fsSub = 14.sp
    val capsuleTime = 20.sp

    // ---- 字重 ----
    val w800 = FontWeight(800)
    val w700 = FontWeight(700)
    val w600 = FontWeight(600)
    val w500 = FontWeight(500)
    val w400 = FontWeight(400)
}

/** 排版字号/字距辅助；屏幕只准取这里的值，不得自写 letterSpacing。 */
object Type {
    /** 英文 -0.2sp，中文 0（DEV_SPEC §9.5）。 */
    fun letterSpacing(lang: Lang): TextUnit = if (lang == Lang.EN) (-0.2).sp else 0.sp
}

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
}

/** 主题挂载：提供 [LocalPalette] 与 MaterialTheme 包装、页面底色。 */
@Composable
fun FocusTheme(palette: Palette, content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accentLight,
        onPrimaryContainer = palette.accent,
        secondary = palette.accentDark,
        background = Tok.bg,
        onBackground = Tok.ink,
        surface = Tok.card,
        onSurface = Tok.ink,
        onSurfaceVariant = Tok.sub,
        outline = Tok.stroke,
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

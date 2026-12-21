package com.focus.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃派生快照（#13 §5.1 光学配方）：明暗解析后的不可变结果。
 *
 * 方向高光 / 环境边 / 投影口径：
 * - 浅色：顶/左高光 White α 0.85，底/右冷色细线 #0F172A α 0.08，软投影 y=6dp、半径 18dp、α 0.10；
 * - 深色：顶/左边 White α 0.24，底/右 White α 0.06，投影 α 0.35。
 */
internal data class FocusGlassTokens(
    val dark: Boolean,
    val tint: Color,
    /** STATIC 档（API 24–30）兜底罩色：浅色 White，深色 #1E1F24。 */
    val staticTint: Color,
    val base: Color,
    val indicatorRest: Color,
    val indicatorBorder: Color,
    val navInactive: Color,
    val pulseOverlay: Color,
    val rimWhite: Color,
    /** 顶/左方向高光色（浅色 White，深色 White）。 */
    val specularTopLeft: Color,
    /** 底/右环境边色（浅色 #0F172A，深色 White）。 */
    val rimBottomRight: Color,
    val shadow: Color,
    val shadowRadius: Dp,
    val shadowY: Dp,
    val shadowAlpha: Float,
    /** 顶/左高光 alpha（§5.1(5)：浅 0.85 / 深 0.24）。 */
    val rimAlpha: Float,
    /** 底/右环境边 alpha（§5.1(5)：浅 0.08 / 深 0.06）。 */
    val rimAlphaLow: Float,
) {
    companion object {
        /** 按明暗标志解析玻璃派生令牌；配方 alpha / 颜色锁定 #13 §5.1。 */
        fun from(dark: Boolean): FocusGlassTokens = FocusGlassTokens(
            dark = dark,
            tint = if (dark) Color(0xFF1C1C1E) else Color.White,
            staticTint = if (dark) Color(0xFF1E1F24) else Color.White,
            base = if (dark) Color(0x991C1C1E) else Color(0x73FFFFFF),
            indicatorRest = if (dark) Color(0x26FFFFFF) else Color(0x66FFFFFF),
            indicatorBorder = if (dark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.78f),
            navInactive = if (dark) Color(0xFFA0A2A8) else Color(0xFF6B7280),
            pulseOverlay = if (dark) Color(0x33FFFFFF) else Color.White,
            rimWhite = Color.White,
            specularTopLeft = Color.White,
            rimBottomRight = if (dark) Color.White else Color(0xFF0F172A),
            shadow = Color.Black,
            shadowRadius = 18.dp,
            shadowY = 6.dp,
            shadowAlpha = if (dark) 0.35f else 0.10f,
            rimAlpha = if (dark) 0.24f else 0.85f,
            rimAlphaLow = if (dark) 0.06f else 0.08f,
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

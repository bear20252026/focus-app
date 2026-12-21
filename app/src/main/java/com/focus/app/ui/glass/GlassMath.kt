package com.focus.app.ui.glass


import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * 玻璃绘制相关的纯函数 / 形状与颜色工具（自 [Glass.kt] 拆出）：
 * 效果序列计划、形状安全转换、tint alpha 配方、兜底基底与实心底降级判定。
 */

// ---------- effects 计划（纯函数，便于单测与防回退） ----------

/** 玻璃表面按顺序施加到身后采样画面的效果算子。 */
internal enum class GlassOp { COLOR_FILTER, BLUR, LENS }

/**
 * 档位 → 效果序列（纯函数，不依赖 Compose 运行时，可在 JVM 单测中断言顺序）。
 *
 * - AGSL / BLUR：先染色（tint），再背景模糊，最后透镜折射；顺序固定。
 * - STATIC（<31，无 RenderEffect / 运行时着色器）：只做染色 tint，不含 BLUR / LENS；
 *   层次由高光 / 阴影补足，基底透明仍透出身后内容。
 */
internal fun glassOps(tier: GlassTier): List<GlassOp> = when (tier) {
    GlassTier.AGSL, GlassTier.BLUR -> listOf(GlassOp.COLOR_FILTER, GlassOp.BLUR, GlassOp.LENS)
    GlassTier.STATIC -> listOf(GlassOp.COLOR_FILTER)
}

/**
 * 百分比角原型：`RoundedCornerShape(50)`（Int 实参走 percent 重载）的四角即百分比角。
 *
 * 当前 Compose 线（foundation 1.13.1）的百分比角实现为 internal（`PercentCornerSize`），
 * 外部包无法直接 `is` 引用；这里从公开工厂取一个原型角，后续按类身份（[Class] 同一性）比对，
 * 判断依据仍是真实类型，不按形状名 / 字符串猜测。
 */
private val percentCornerClass: Class<out CornerSize> =
    RoundedCornerShape(50).topStart.javaClass

/**
 * 全站唯一的形状安全转换点：把「按尺寸百分比换算」的圆角（[CircleShape] / 四角含百分比角的
 * [CornerBasedShape]）统一换成绝对圆角 999.dp。
 *
 * 背景：`CircleShape` 即 `RoundedCornerShape(percent = 50)`，半径 = 尺寸 × 百分比；在尺寸为 0 /
 * 无限约束的测量阶段（`Size.Unspecified` / `Size.Infinity`）换算会得到 NaN，Path / Shader 拿到
 * NaN 直接抛异常。传入 `drawBackdrop` 前必须在此收口，调用点不得各自重复判型。
 */
internal fun Shape.toBackdropSafe(): Shape = when {
    // CircleShape 是顶层单例 val（内部即 percent=50 的 RoundedCornerShape），用引用同一性判断。
    this === CircleShape -> RoundedCornerShape(999.dp)
    this is CornerBasedShape && listOf(topStart, topEnd, bottomEnd, bottomStart)
        .any { it.javaClass === percentCornerClass } -> RoundedCornerShape(999.dp)
    else -> this
}

/** 颜色相对亮度（0..1，Rec.601 加权；纯函数，不依赖 Compose 运行时，可在 JVM 单测中断言）。 */
internal fun colorLuminance(c: Color): Float =
    (0.299f * c.red + 0.587f * c.green + 0.114f * c.blue).coerceIn(0f, 1f)

// ---------- R30 真玻璃 tint 配方（不再 pre-blur 乳白 washout） ----------

/** 浅色 tint alpha 下界（含）：clear 档最透。 */
internal const val TINT_ALPHA_LIGHT_MIN: Float = 0.38f

/** 浅色 tint alpha 上界（含）：regular 档最实。 */
internal const val TINT_ALPHA_LIGHT_MAX: Float = 0.55f

/** 深色 obsidian tint alpha 下界（含）。 */
internal const val TINT_ALPHA_DARK_MIN: Float = 0.50f

/** 深色 obsidian tint alpha 上界（含）。 */
internal const val TINT_ALPHA_DARK_MAX: Float = 0.64f

/** STATIC 档（<31，无模糊 / 透镜）浅色自绘 tint 基准 alpha。 */
internal const val STATIC_TINT_LIGHT: Float = 0.55f

/** STATIC 档深色自绘 tint 基准 alpha。 */
internal const val STATIC_TINT_DARK: Float = 0.64f

/** 按压态在基准 tint 上的 alpha 补偿（封顶配方上界）。 */
internal const val PRESSED_TINT_BONUS: Float = 0.03f

/** 采样缺失兜底罩 alpha（低 alpha tint，不压暗身后内容）。 */
internal const val FALLBACK_TINT_ALPHA: Float = 0.22f

/**
 * tint alpha 纯函数（不依赖 Compose 运行时，可在 JVM 单测中断言）。
 *
 * 口径：
 * - AGSL / BLUR 档跟随用途档 [role] 的浅色 / 深色配方 alpha；
 * - STATIC 档无模糊 / 透镜，抬到 [STATIC_TINT_LIGHT] / [STATIC_TINT_DARK] 保证可读性；
 * - 按压态在基准上 +[PRESSED_TINT_BONUS]，结果钳制在对应主题配方区间内。
 */
internal fun glassTintAlpha(
    tier: GlassTier,
    state: GlassState,
    role: GlassRole,
    dark: Boolean,
): Float {
    val base = when {
        tier == GlassTier.STATIC -> if (dark) STATIC_TINT_DARK else STATIC_TINT_LIGHT
        dark -> role.tintAlphaDark
        else -> role.tintAlphaLight
    }
    val pressed = if (state == GlassState.Pressed) base + PRESSED_TINT_BONUS else base
    val (lo, hi) = if (dark) {
        TINT_ALPHA_DARK_MIN to TINT_ALPHA_DARK_MAX
    } else {
        TINT_ALPHA_LIGHT_MIN to TINT_ALPHA_LIGHT_MAX
    }
    return pressed.coerceIn(lo, hi)
}

/** 中性色判定：RGB 三通道极差 < 0.08（白 / 灰 / obsidian 算中性；饱和强调色不算）。 */
internal fun isNeutralColor(c: Color): Boolean {
    val channels = listOf(c.red, c.green, c.blue)
    return (channels.max() - channels.min()) < 0.08f
}

/**
 * 是否把传入的实心 base 降级为 tint（不画实心罩）。
 *
 * 近不透明（alpha ≥ 0.9）且为中性色 → 旧调用点误传的乳白 / 墨黑实心罩，按配方 tint 透出身后
 * 采样；饱和强调色（主按钮 / FAB / 选中对勾钮）保留实心，不被降级。
 */
internal fun glassDemoteBase(base: Color): Boolean =
    base.alpha >= 0.9f && isNeutralColor(base)

/**
 * 采样源不可用（[LocalBackdrop] 为 null / panic 熔断）时的兜底实心基底。
 *
 * 背景：真机 / 预览 / 单测下采样层缺失时，若仍把深色实心 base（如墨黑 [focusTokens.ink]）画上，
 * 无身后内容可透，整块就是一屏黑块。这里收口：**深色 / 降级基底绝不画黑**，一律降级为低 alpha
 * tint 罩；浅色 / 主题色基底保留但 alpha 压到 0.22 以内，避免实色块盖住身后内容。
 *
 * 纯函数：入参颜色、出参颜色均可在 JVM 单测中断言亮度 > 0.8。
 */
internal fun glassFallbackBase(base: Color, tint: Color): Color {
    if (base == Color.Transparent) return tint
    if (glassDemoteBase(base) || colorLuminance(base) < 0.5f) {
        return tint.copy(alpha = FALLBACK_TINT_ALPHA)
    }
    return base.copy(alpha = base.alpha.coerceAtMost(0.22f))
}

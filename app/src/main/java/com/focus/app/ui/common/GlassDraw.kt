package com.focus.app.ui.common

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * 玻璃绘制相关的纯函数 / 形状与颜色工具（自 [Glass.kt] 拆出，行为不变）：
 * 效果序列计划、形状安全转换、亮度与兜底基底。
 */

// ---------- effects 计划（纯函数，便于单测与防回退） ----------

/** 玻璃表面按顺序施加到身后采样画面的效果算子。 */
internal enum class GlassOp { COLOR_FILTER, BLUR, LENS }

/**
 * 档位 → 效果序列（纯函数，不依赖 Compose 运行时，可在 JVM 单测中断言顺序）。
 *
 * - AGSL / BLUR：先染色（白罩 / 主题染色），再背景模糊，最后透镜折射；顺序固定。
 * - STATIC（<31，无 RenderEffect / 运行时着色器）：只做染色白罩，不含 BLUR / LENS；
 *   层次由高光 / 内阴影补足，基底透明仍透出身后内容。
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

/** 采样不可用时深色基底降级罩的 alpha（低 alpha 白罩，不压暗身后内容）。 */
internal const val FALLBACK_VEIL_ALPHA: Float = 0.18f

// ---------- R24 白罩（veil）口径：去灰提白，底字不穿透打架 ----------

/** R24 白罩 alpha 下界（含）：底层色块柔和流动，但不被身后黑字打穿。 */
internal const val VEIL_ALPHA_MIN: Float = 0.65f

/** R24 白罩 alpha 上界（含）：封顶值，按压态补偿后不得超过。 */
internal const val VEIL_ALPHA_MAX: Float = 0.78f

/** STATIC 档（<31，无模糊 / 透镜）自绘白罩基准 alpha。 */
internal const val STATIC_VEIL_ALPHA: Float = 0.78f

/** 按压态在基准白罩上的 alpha 补偿（封顶 [VEIL_ALPHA_MAX]）。 */
internal const val PRESSED_VEIL_BONUS: Float = 0.04f

/**
 * R24 白罩 alpha 纯函数（不依赖 Compose 运行时，可在 JVM 单测中断言）。
 *
 * 口径：
 * - AGSL / BLUR 档取 [role] 的 `whiteAlpha`（各用途档落在 [VEIL_ALPHA_MIN, VEIL_ALPHA_MAX]）；
 * - STATIC 档无模糊 / 透镜，抬到 [STATIC_VEIL_ALPHA] 保证底层黑字不透穿；
 * - 按压态在基准上 +[PRESSED_VEIL_BONUS]，结果钳制在 [VEIL_ALPHA_MIN, VEIL_ALPHA_MAX]。
 */
internal fun glassVeilAlpha(tier: GlassTier, state: GlassState, role: GlassRole): Float {
    val base = if (tier == GlassTier.STATIC) STATIC_VEIL_ALPHA else role.whiteAlpha
    val pressed = if (state == GlassState.Pressed) base + PRESSED_VEIL_BONUS else base
    return pressed.coerceIn(VEIL_ALPHA_MIN, VEIL_ALPHA_MAX)
}

/**
 * 采样源不可用（[LocalBackdrop] 为 null / panic 熔断）时的兜底实心基底。
 *
 * 背景：真机 / 预览 / 单测下采样层缺失时，若仍把深色实心 base（如墨黑 [Tok.ink]）画上，
 * 无身后内容可透，整块就是一屏黑块。这里收口：**深色基底绝不画黑**，一律降级为低 alpha
 * 白罩；浅色 / 主题色基底保留但 alpha 压到 0.25 以内，避免实色块盖住身后内容。
 *
 * 纯函数：入参颜色、出参颜色均可在 JVM 单测中断言亮度 > 0.8。
 */
internal fun glassFallbackBase(base: Color, tint: Color): Color {
    if (base == Color.Transparent) return tint
    return if (colorLuminance(base) < 0.5f) {
        tint.copy(alpha = FALLBACK_VEIL_ALPHA)
    } else {
        base.copy(alpha = base.alpha.coerceAtMost(0.22f))
    }
}

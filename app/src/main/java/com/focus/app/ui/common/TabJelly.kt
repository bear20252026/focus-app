package com.focus.app.ui.common

import kotlin.math.PI
import kotlin.math.sin

/**
 * R27 底栏选中片「水滴 / 果冻」纯函数（无 Compose 依赖，JVM 单测直接锁定）。
 *
 * 运动分两层，均由 1 个 Animatable 驱动并在 graphicsLayer 里读取（布局/绘制阶段，不触发重组）：
 * - 位移：morph 0..1 由 spring 驱动，在旧/新槽位间滑动；
 * - 形变：行程中段横向拉伸（峰值 +14%）、纵向轻微压缩（-6%，体积守恒的果冻感），
 *   落位前 14% 做一次小幅回弹（-5%）；
 * - 水光脉冲：切换瞬间白色 overlay alpha 到峰值 [PULSE_PEAK_ALPHA]，约 [PULSE_MS]ms 回落 0，
 *   常态为灰白半透明药丸（底板不跟随变透明）。
 */
internal object TabJelly {
    const val STRETCH_X = 0.14f
    const val SQUASH_Y = 0.06f
    const val REBOUND = 0.05f
    const val PULSE_PEAK_ALPHA = 0.72f
    const val PULSE_MS = 360
    /** 常态灰白半透明药丸（叠在乳白玻璃底板上，约 #E8EAED）。 */
    const val INDICATOR_REST_ARGB: Long = 0xDCE4E6EA
    /** 底栏乳白玻璃底：白色 95% 不透明度（不是灰）。 */
    const val MILK_BASE_ARGB: Long = 0xF2FFFFFF

    fun scaleX(morph: Float): Float {
        val m = morph.coerceIn(0f, 1f)
        val stretch = sin(PI * m).toFloat() * STRETCH_X
        val rebound = if (m > 0.86f) -REBOUND * sin(PI * (m - 0.86f) / 0.14f).toFloat() else 0f
        return 1f + stretch + rebound
    }

    fun scaleY(morph: Float): Float {
        val m = morph.coerceIn(0f, 1f)
        return 1f - SQUASH_Y * sin(PI * m).toFloat()
    }

    /** 白色水光 overlay alpha：pulse 1→0 线性回落，峰值 [PULSE_PEAK_ALPHA]。 */
    fun pulseAlpha(pulse: Float): Float = PULSE_PEAK_ALPHA * pulse.coerceIn(0f, 1f)
}
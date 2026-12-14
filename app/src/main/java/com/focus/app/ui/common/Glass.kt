package com.focus.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

/**
 * 编译回退桩（占位）：玻璃材质由另一代理统一实现，本文件仅保留调用方依赖的公开 API
 * （[GlassSurface] / [GlassTabIndicator] / [GlassIntensity] / [GlassState]），
 * 白底 + 内容，不绘制高光 / 模糊 / 色散。完整液态玻璃实现见 .chk/wip/Glass.kt.wip。
 */

enum class GlassState { Idle, Pressed, Selected, Dragging }

enum class GlassIntensity { Light, Medium, Heavy }

enum class GlassTier { AGSL, BLUR, STATIC }

object GlassConfig {
    @Volatile var forceTier: GlassTier? = null
    @Volatile var shaderCreations: Int = 0
    fun resetShaderCount() { shaderCreations = 0 }
}

/** AGSL 缓存回退桩：完整实现见 .chk/wip；桩内不创建 shader，返回 null。 */
internal object GlassShaders {
    fun agsl(code: String): android.graphics.RuntimeShader? = null
}

/** 各强度档白罩透明度（回退桩仅用于编译出图，完整规格见 WIP）。 */
private object GlassSpec {
    fun whiteAlpha(intensity: GlassIntensity): Float = when (intensity) {
        GlassIntensity.Light -> 0.06f
        GlassIntensity.Medium -> 0.10f
        GlassIntensity.Heavy -> 0.14f
    }
}

@Composable
internal fun GlassSurface(
    mod: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(50),
    intensity: GlassIntensity = GlassIntensity.Medium,
    tint: Color = Color.White,
    base: Color = Color.Transparent,
    state: GlassState = GlassState.Idle,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        mod
            .clip(shape)
            .background(base)
            .background(tint.copy(alpha = GlassSpec.whiteAlpha(intensity).coerceAtMost(1f))),
        content = content,
    )
}

/** 底栏选中片回退：中性胶囊底，位置 / 液态形变由完整玻璃实现接管。 */
@Composable
internal fun GlassTabIndicator(
    count: Int,
    selected: Int,
    morph: Float,
    from: Int = selected,
    mod: Modifier = Modifier,
    intensity: GlassIntensity = GlassIntensity.Heavy,
) {
    Box(mod.background(Color(0xFFEEF0F3)))
}

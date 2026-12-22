package com.focus.app.ui.components


import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/**
 * 强调色色板（三屏共用：Onboarding 选色 / 外观主题色 / 设置弹层主题色）。
 *
 * 统一 22dp 圆角 + 填充色 + 选中双环（外环主题色 / 内环卡片色）；尺寸、文案、中心对勾由调用方
 * 通过 [modifier] 与 [check] 槽位传入，行为与原各屏实现保持一致。
 *
 * @param fill 色块填充色。
 * @param selected 是否选中。
 * @param onClick 点选回调。
 * @param swatchDescription 非空时挂语义节点。
 * @param haptics 点选是否轻震动。
 * @param selectedRingColor 外环色。
 * @param selectedRingWidth 外环宽（dp）。
 * @param innerRingColor 内环色。
 * @param innerRingWidth 内环宽（dp）。
 * @param innerPaddingDp 内外环之间留白（dp）；0 表示内环直接叠在外环上。
 * @param baseBorderWidth 常态描边宽（dp）；0 不描边。
 * @param baseBorderColor 常态描边色。
 * @param check 中心槽位（如对勾图标）；null 不绘制。
 */
@Composable
internal fun AccentSwatch(
    modifier: Modifier,
    fill: Color,
    selected: Boolean,
    onClick: () -> Unit,
    swatchDescription: String? = null,
    haptics: Boolean = true,
    selectedRingColor: Color = LocalPalette.current.accentDark,
    selectedRingWidth: Float = 6f,
    innerRingColor: Color = focusTokens.card,
    innerRingWidth: Float = 3f,
    innerPaddingDp: Float = 0f,
    baseBorderWidth: Float = 0f,
    baseBorderColor: Color = focusTokens.hair,
    check: @Composable (() -> Unit)? = null,
) {
    val swatchHaptics = rememberHaptics()
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .clip(shape)
            .background(fill)
            .then(
                if (baseBorderWidth > 0f) {
                    Modifier.border(baseBorderWidth.dp, baseBorderColor, shape)
                } else {
                    Modifier
                },
            )
            .then(
                if (selected) {
                    Modifier
                        .border(selectedRingWidth.dp, selectedRingColor, shape)
                        .then(if (innerPaddingDp > 0f) Modifier.padding(innerPaddingDp.dp) else Modifier)
                        .border(innerRingWidth.dp, innerRingColor, shape)
                } else {
                    Modifier
                },
            )
            .then(
                if (swatchDescription != null) {
                    Modifier.semantics { contentDescription = swatchDescription }
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (haptics) swatchHaptics.tick()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        check?.invoke()
    }
}

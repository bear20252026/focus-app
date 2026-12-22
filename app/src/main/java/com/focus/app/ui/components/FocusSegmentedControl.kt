package com.focus.app.ui.components


import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/** 分段控件外观变体：白底卡片选中 / 主题色实心选中。 */
internal enum class SegmentedVariant { WhiteCard, AccentFill }

/**
 * 分段选择器（三屏共用：任务弹层过滤、活动区间、语言切换）。
 *
 * - [SegmentedVariant.WhiteCard]：浅灰底槽、选中白底 + 轻投影，等宽 38dp 按钮；
 * - [SegmentedVariant.AccentFill]：浅灰底槽、选中主题色实心 + 反白文字，按钮按内容内边距包裹。
 *
 * @param options 选项文案（仅展示）。
 * @param selected 当前选中下标。
 * @param onSelect 点选回写下标。
 * @param variant 外观变体。
 * @param haptics 点选是否触发轻震动。
 * @param maxLines 文案行数。
 * @param unselectedContentColor 未选中文字色（WhiteCard 变体可用）。
 */
@Composable
internal fun FocusSegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    variant: SegmentedVariant = SegmentedVariant.WhiteCard,
    haptics: Boolean = true,
    maxLines: Int = 1,
    unselectedContentColor: Color = focusTokens.ink,
    spacingDp: Float = 0f,
) {
    val segHaptics = rememberHaptics()
    val palette = LocalPalette.current
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (variant == SegmentedVariant.AccentFill) focusTokens.chipBg else focusTokens.panelDeep)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacingDp.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val base = when (variant) {
                SegmentedVariant.WhiteCard -> Modifier
                    .height(38.dp)
                    .then(
                        if (on) Modifier.shadow(
                            elevation = 1.dp,
                            shape = RoundedCornerShape(999.dp),
                            ambientColor = hair(0.1f),
                            spotColor = hair(0.1f),
                        ) else Modifier,
                    )
                    .clip(RoundedCornerShape(50))
                    .background(if (on) focusTokens.card else Color.Transparent)
                SegmentedVariant.AccentFill -> Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) palette.accent else Color.Transparent)
                    .padding(horizontal = 9.dp, vertical = 9.dp)
            }
            Box(
                (if (variant == SegmentedVariant.WhiteCard) Modifier.weight(1f) else Modifier)
                    .then(base)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (haptics) segHaptics.tick()
                        onSelect(i)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = if (variant == SegmentedVariant.AccentFill) 12.sp else 15.sp,
                    fontWeight = when {
                        variant == SegmentedVariant.AccentFill && on -> focusTokens.w700
                        on -> focusTokens.w600
                        else -> focusTokens.w400
                    },
                    color = when {
                        variant == SegmentedVariant.AccentFill && on -> palette.onAccent
                        variant == SegmentedVariant.AccentFill -> focusTokens.sub
                        on -> focusTokens.ink
                        else -> unselectedContentColor
                    },
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

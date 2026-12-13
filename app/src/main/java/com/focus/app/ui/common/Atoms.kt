package com.focus.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.focus.app.core.Motion
import com.focus.app.core.Tok


/** 入场动画：首帧取 from，随后动画到 to。等价 `animate*AsState(initialValue=)` 且可重播。 */
@Composable
internal fun enterFloat(
    from: Float,
    to: Float,
    delayMs: Int = 0,
    durationMs: Int = Motion.tabInMs,
    easing: Easing = Motion.tabIn,
): Float {
    var target by remember { mutableStateOf(from) }
    LaunchedEffect(Unit) { target = to }
    val v by animateFloatAsState(target, tween(durationMs, delayMs, easing), label = "enterFloat")
    return v
}

/** Dp 版入场动画。 */
@Composable
internal fun enterDp(
    from: Dp,
    to: Dp,
    delayMs: Int = 0,
    durationMs: Int = Motion.tabInMs,
    easing: Easing = Motion.tabIn,
): Dp {
    var target by remember { mutableStateOf(from) }
    LaunchedEffect(Unit) { target = to }
    val v by animateDpAsState(target, tween(durationMs, delayMs, easing), label = "enterDp")
    return v
}


/** 无障碍标签：`stringResource` 必须在组合期取值，不能写进 semantics lambda。 */
@Composable
internal fun Modifier.a11y(id: Int): Modifier {
    val d = stringResource(id)
    return this.semantics { contentDescription = d }
}

/** 按压缩放：按钮 0.96，行内 0.98；统一走这里，屏幕不得自写反馈。 */
@Composable
private fun pressScale(interaction: MutableInteractionSource, down: Float): Float {
    val pressed by interaction.collectIsPressedAsState()
    val anim = remember { Animatable(1f) }
    val target = if (pressed) down else 1f
    androidx.compose.runtime.LaunchedEffect(target) { anim.animateTo(target, tween(Motion.pressMs)) }
    return anim.value
}

/** 白底卡片；radius/pad 默认值对齐原型 26dp / 18dp。 */
@Composable
internal fun Card(
    mod: Modifier = Modifier,
    radius: Dp = Tok.cardRadius,
    pad: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        mod.clip(RoundedCornerShape(radius)).background(Tok.card).padding(pad),
        content = content,
    )
}

/** 白色圆形按钮：1dp stroke 边框，按压 0.96；`desc` 为无障碍标签。 */
@Composable
internal fun CircleBtn(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    size: Dp = Tok.btnSize,
    desc: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, Motion.pressScale)
    Box(
        mod.size(size).scale(scale).clip(CircleShape).background(Tok.card)
            .border(1.dp, Tok.stroke, CircleShape)
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 白色圆角方钮，圆角 16；`desc` 为无障碍标签。 */
@Composable
internal fun SquareBtn(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    size: Dp = Tok.btnSize,
    desc: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, Motion.pressScale)
    Box(
        mod.size(size).scale(scale).clip(RoundedCornerShape(Tok.sqBtnRadius)).background(Tok.card)
            .border(1.dp, Tok.stroke, RoundedCornerShape(Tok.sqBtnRadius))
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 胶囊：50% 圆角，底色可覆盖；`onClick` 非空时挂统一按压反馈。 */
@Composable
internal fun Pill(
    mod: Modifier = Modifier,
    bg: Color = Color.White,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val action = onClick
    val interaction = remember { MutableInteractionSource() }
    val scale = if (action != null) pressScale(interaction, Motion.pressScale) else 1f
    val base = mod.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 14.dp, vertical = 8.dp)
    val body = if (action != null) base.scale(scale).clickable(interactionSource = interaction, indication = null, onClick = action) else base
    Row(body, content = content)
}

/** 卡片内标题行：图标槽 + 标题 + 可选尾部，下边框 1px line。 */
@Composable
internal fun SectionHead(
    icon: (@Composable () -> Unit)? = null,
    title: String,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.padding(bottom = 14.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) icon()
        Text(
            title,
            fontSize = Tok.cardTitle,
            fontWeight = Tok.w700,
            color = Tok.ink,
            modifier = Modifier.padding(end = 8.dp),
        )
        if (trailing != null) Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { trailing() }
    }
}

/** 右尖角；默认色 #C3C7CD，16dp。 */
@Composable
internal fun Chevron(color: Color = Tok.chev, size: Dp = 16.dp) {
    Glyph(size, color, Glyphs.parts.getValue("Next"))
}

/** 可点行：统一按压反馈（0.98 + 微底色），禁止各屏自己写 clickable 反馈；`desc` 为无障碍标签。 */
@Composable
internal fun PressableRow(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    desc: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, 0.98f)
    Row(
        mod.scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) Tok.chipBg else Color.Transparent)
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        content = content,
    )
}

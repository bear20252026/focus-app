package com.focus.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.core.LocalPalette
import com.focus.app.core.Motion
import com.focus.app.core.Tok


/** 原型 CSS 派生色（rgba(16,24,40,·)），集中在此，禁止各屏自造。 */
internal val HairShadow = Color(0xFF101828)
internal fun hair(alpha: Float) = HairShadow.copy(alpha = alpha)

/** 遮罩 / 投影 / 未选中灰派生色（core/Tokens 未收口，本轮集中在 ui 公共件，禁止各屏自造）。 */
/** 旧页压暗 / 弹层遮罩基底（纯黑，alpha 在使用处叠加）。 */
internal val ScrimDark = Color(0xFF000000)
/** 气泡 / Sheet 点按遮罩（深灰底 + 15% 透明度）。 */
internal val BubbleScrim = Color(0x29121418)
/** Sheet 底板投影色（深墨底，alpha 在使用处叠加）。 */
internal val SheetShadow = Color(0xFF0A0E16)
/** 未选中导航 / 次级灰。 */
internal val NavInactive = Color(0xFF6B7280)

/** 入场动画：快照首帧即终值，避免捕获入场第一帧导致整屏发灰。
 *  `from` 形参保留以兼容既有调用签名；真实设备的入场重播在首帧后另行接入。 */
@Composable
internal fun enterFloat(
    from: Float,
    to: Float,
    delayMs: Int = 0,
    durationMs: Int = Motion.tabInMs,
    easing: Easing = Motion.tabIn,
): Float = to

/** Dp 版入场动画：同样首帧即终值。 */
@Composable
internal fun enterDp(
    from: Dp,
    to: Dp,
    delayMs: Int = 0,
    durationMs: Int = Motion.tabInMs,
    easing: Easing = Motion.tabIn,
): Dp = to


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

/** 白底卡片；radius/pad 默认值对齐原型 26dp / 18dp，阴影 `0 1px 2px rgba(16,24,40,.03)`。 */
@Composable
internal fun Card(
    mod: Modifier = Modifier,
    radius: Dp = Tok.cardRadius,
    pad: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        mod.shadow(
            elevation = 1.dp,
            shape = RoundedCornerShape(radius),
            ambientColor = hair(0.03f),
            spotColor = hair(0.03f),
        ).clip(RoundedCornerShape(radius)).background(Tok.card).padding(pad),
        content = content,
    )
}

/** 白色圆形按钮（cbtn）：46×46、圆 50%，按压 0.96；玻璃轻档；`desc` 为无障碍标签。 */
@Composable
internal fun CircleBtn(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    size: Dp = Tok.btnSize,
    desc: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, Motion.pressScale)
    Box(
        mod.size(size).scale(scale).clip(CircleShape)
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(999.dp),
            role = GlassRole.SmallButton,
            base = Color.Transparent,
            state = if (pressed) GlassState.Pressed else GlassState.Idle,
        ) { content() }
    }
}

/** 白色圆角方钮（sqbtn）：46×46、圆角 16；玻璃轻档；`desc` 为无障碍标签。 */
@Composable
internal fun SquareBtn(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    size: Dp = Tok.btnSize,
    desc: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, Motion.pressScale)
    Box(
        mod.size(size).scale(scale).clip(RoundedCornerShape(Tok.sqBtnRadius))
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(Tok.sqBtnRadius),
            role = GlassRole.SmallButton,
            base = Color.Transparent,
            state = if (pressed) GlassState.Pressed else GlassState.Idle,
        ) { content() }
    }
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
    Glyph(size, color, GlyphRes.map.getValue("Next"))
}

/** 可点行：统一按压反馈；`pressedScale` 按压缩放，`pressedAccent` 按下时整行变 accent 底。
 *  `desc` 为无障碍标签；既有默认参数保持不变，老调用点不受影响。 */
@Composable
internal fun PressableRow(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    desc: String? = null,
    pressedScale: Float = 0.98f,
    pressedAccent: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val palette = LocalPalette.current
    val scale = pressScale(interaction, pressedScale)
    val bg = when {
        pressedAccent && pressed -> palette.accent
        pressed -> Tok.chipBg
        else -> Color.Transparent
    }
    Row(
        mod.scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        content = content,
    )
}

// ---------- 外壳新增共享组件（签名只许新增，不改动既有组件） ----------

/** 工具条（.toolbar）：白底、1dp #EDEFF2 边框、圆 999、padding 4、gap 2；内按钮 44×38。 */
@Composable
internal fun Toolbar(
    mod: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        mod.clip(RoundedCornerShape(50)).background(Tok.card)
            .border(1.dp, Tok.stroke, RoundedCornerShape(50))
            .padding(4.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 工具条内按钮（.toolbar button）：44×38、圆 999，按下底 #F1F3F6。 */
@Composable
internal fun ToolbarBtn(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        mod.width(44.dp).height(38.dp).clip(RoundedCornerShape(50))
            .background(if (pressed) Tok.chipBg else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 筛选胶囊（.chip）：高 42、圆 999、白底、边框 #EDEFF2、accent 文字、14.5sp。 */
@Composable
internal fun Chip(
    label: String,
    selected: Boolean,
    mod: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, Motion.pressScale)
    Box(
        mod.scale(scale).height(42.dp).clip(RoundedCornerShape(50))
            .background(if (selected) palette.accentLight else Tok.card)
            .border(1.dp, Tok.stroke, RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 14.5.sp,
            fontWeight = Tok.w500,
            color = if (selected) palette.accent else Tok.sub,
        )
    }
}

/** 主按钮（.pillbtn）：高 62、圆 999、18sp w600；实心底色保留，玻璃轻档叠高光；`ghost` 为浅底变体；`enabled=false` 置灰。 */
@Composable
internal fun PillBtn(
    text: String,
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    ghost: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = if (enabled) pressScale(interaction, Motion.pressScale) else 1f
    val bg = when {
        !enabled -> Tok.panelDeep
        ghost -> palette.accentLight
        else -> Tok.fabBlue
    }
    val fg = when {
        !enabled -> Tok.faintStrong
        ghost -> palette.accent
        else -> Color.White
    }
    Box(
        mod.scale(scale).height(62.dp).clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(999.dp),
            role = GlassRole.Capsule,
            base = bg,
            state = if (pressed && enabled) GlassState.Pressed else GlassState.Idle,
        ) {
            Box(Modifier.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                Text(text, fontSize = 18.sp, fontWeight = Tok.w600, color = fg)
            }
        }
    }
}

/** Sheet 头部图标钮（.xbtn / .okbtn）：44×44 圆，白底玻璃轻档，按压 0.96。 */
@Composable
internal fun SheetIconBtn(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    desc: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, Motion.pressScale)
    Box(
        mod.size(44.dp).scale(scale).clip(CircleShape)
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(999.dp),
            role = GlassRole.SmallButton,
            base = Color.Transparent,
            state = if (pressed) GlassState.Pressed else GlassState.Idle,
        ) { content() }
    }
}

/** Sheet 头部：标题居中 + 左侧关闭钮 / 右侧确认钮（44 圆）。 */
@Composable
internal fun SheetHead(
    title: String,
    onClose: () -> Unit,
    onOk: (() -> Unit)? = null,
    okContent: (@Composable BoxScope.() -> Unit)? = null,
) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SheetIconBtn(onClick = onClose) { Ico.X(tint = Tok.ink) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(title, fontSize = Tok.h2, fontWeight = Tok.w700, color = Tok.ink)
        }
        if (onOk != null && okContent != null) {
            SheetIconBtn(onClick = onOk) { okContent() }
        } else {
            Box(Modifier.size(44.dp))
        }
    }
}

/**
 * 全局唯一的悬浮新建按钮（FAB）。**任何屏幕都不许再自己画一个**。
 * 量自设计稿（390×844 @3x，px/3）：直径 62dp、圆心距右边 16dp、底边距胶囊顶 16dp，
 * accent 实心 + accent 投影 `0 10px 24px accent-shadow`，按压 0.95。
 * 位置由调用方给（原型 `.fab{right:22;bottom:190}` 是相对 .screen 的绝对值，不同屏幕不同），
 * 因此这里只管外观与按压，不含定位。
 */
@Composable
internal fun FocusFab(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    size: Dp = 62.dp,
    desc: String? = null,
) {
    val pal = LocalPalette.current
    val fabHaptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, 0.95f)
    Box(
        mod.size(size)
            .scale(scale)
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(999.dp),
                ambientColor = pal.accentShadow,
                spotColor = pal.accentShadow,
            )
            .clip(CircleShape)
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = {
                fabHaptics.click()
                onClick()
            }),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(999.dp),
            role = GlassRole.SmallButton,
            base = Tok.fabBlue,
            state = if (pressed) GlassState.Pressed else GlassState.Selected,
        ) {
            Ico.Plus(size = 28.dp, tint = Color.White)
        }
    }
}

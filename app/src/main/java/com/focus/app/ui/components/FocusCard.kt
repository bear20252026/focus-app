package com.focus.app.ui.components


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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassState
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.theme.focusTokens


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

/**
 * 入场动画闸口（仅供测试 / 出图通道置位）：false 时 [enterFloat] 首帧即终值，
 * 不创建 Animatable、不跑过渡动画，避免首帧截图捕获中间态；生产恒为 true。
 */
@Volatile
var enterAnimationsEnabled: Boolean = true

/** 入场浮点动画：from → to 按 [easing] 过渡；闸口关闭时首帧即终值。 */
@Composable
internal fun enterFloat(
    from: Float,
    to: Float,
    delayMs: Int = 0,
    durationMs: Int = Motion.tabInMs,
    easing: Easing = Motion.tabIn,
): Float {
    if (!enterAnimationsEnabled) return to
    val anim = remember { Animatable(from) }
    LaunchedEffect(from, to, delayMs, durationMs) {
        if (delayMs > 0) kotlinx.coroutines.delay(delayMs.toLong())
        anim.animateTo(to, tween(durationMs, easing = easing))
    }
    return anim.value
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

/** 白底卡片；radius/pad 默认值对齐原型 26dp / 18dp，阴影 `0 1px 2px rgba(16,24,40,.03)`。 */
@Composable
internal fun Card(
    mod: Modifier = Modifier,
    radius: Dp = focusTokens.cardRadius,
    pad: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        mod.shadow(
            elevation = 1.dp,
            shape = RoundedCornerShape(radius),
            ambientColor = hair(0.03f),
            spotColor = hair(0.03f),
        ).clip(RoundedCornerShape(radius)).background(focusTokens.card).padding(pad),
        content = content,
    )
}

/** 白色圆形按钮（cbtn）：48×48、圆 50%，按压 0.96；§5.2 恢复 GlassSurface，显式 [size]
 *  防止 wrap-content 把玻璃面量缩到图标尺寸；白底 + 1dp 细高光边 + 轻投影由玻璃面统一提供。
 *  `desc` 为无障碍标签。 */
@Composable
internal fun CircleBtn(
    onClick: () -> Unit,
    mod: Modifier = Modifier,
    size: Dp = 48.dp,
    desc: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = pressScale(interaction, Motion.pressScale)
    Box(
        mod.size(size).scale(scale)
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            mod = Modifier.fillMaxSize(),
            shape = CircleShape,
            role = GlassRole.SmallButton,
            base = focusTokens.card,
            state = if (pressed) GlassState.Pressed else GlassState.Idle,
        ) { content() }
    }
}

/** 胶囊：50% 圆角，底色可覆盖；`onClick` 非空时挂统一按压反馈。 */
@Composable
internal fun Pill(
    mod: Modifier = Modifier,
    bg: Color = focusTokens.chipBg,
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
            fontSize = focusTokens.cardTitle,
            fontWeight = focusTokens.w700,
            color = focusTokens.ink,
            modifier = Modifier.padding(end = 8.dp),
        )
        if (trailing != null) Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { trailing() }
    }
}

/** 右尖角；默认色 #C3C7CD，16dp。 */
@Composable
internal fun Chevron(color: Color = focusTokens.chev, size: Dp = 16.dp) {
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
        pressed -> focusTokens.chipBg
        else -> Color.Transparent
    }
    Row(
        mod.scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .semantics {
                role = Role.Button
                if (desc != null) contentDescription = desc
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        content = content,
    )
}

// ---------- 外壳新增共享组件（签名只许新增，不改动既有组件） ----------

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
    val scale = if (enabled) pressScale(interaction, Motion.pressScale) else 1f
    val bg = when {
        !enabled -> focusTokens.panelDeep
        ghost -> palette.accentLight
        else -> palette.accent
    }
    val fg = when {
        !enabled -> focusTokens.faintStrong
        ghost -> palette.accent
        else -> palette.onAccent
    }
    Box(
        mod.scale(scale).height(62.dp).clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 实心 CTA：干净 elevation + 顶部高光渐变，不再包 GlassSurface 浪费 backdrop 采样。
        Box(
            Modifier.matchParentSize().clip(RoundedCornerShape(50))
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(50),
                    clip = false,
                    ambientColor = palette.accentShadow,
                    spotColor = palette.accentShadow,
                )
                .background(bg),
        )
        Box(
            Modifier.matchParentSize().clip(RoundedCornerShape(50)).background(
                Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                    start = Offset(0f, 0f),
                    end = Offset.Infinite,
                ),
            ),
        )
        Box(Modifier.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 18.sp, fontWeight = focusTokens.w600, color = fg)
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
        mod.size(48.dp).scale(scale).clip(CircleShape)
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
    mod: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
) {
    Row(
        mod,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SheetIconBtn(onClick = onClose) { Ico.X(tint = focusTokens.ink) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(title, fontSize = focusTokens.h2, fontWeight = focusTokens.w700, color = focusTokens.ink)
        }
        if (onOk != null && okContent != null) {
            SheetIconBtn(onClick = onOk) { okContent() }
        } else {
            Box(Modifier.size(48.dp))
        }
    }
}

/**
 * 全局唯一的悬浮新建按钮（FAB）。**任何屏幕都不许再自己画一个**。
 * §5.2：恢复 GlassSurface 并显式 [size]，避免 wrap-content 把玻璃面量缩到加号图标尺寸；
 * 62dp 实心蓝圆，白色加号 30dp、玻璃面统一提供柔光投影 + 1dp 细高光边，按压 0.95；与搜索圆钮同轴对齐。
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
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = {
                fabHaptics.click()
                onClick()
            }),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            mod = Modifier.fillMaxSize(),
            shape = CircleShape,
            role = GlassRole.SmallButton,
            base = pal.accent,
            state = if (pressed) GlassState.Pressed else GlassState.Idle,
        ) {
            Ico.Plus(size = 30.dp, tint = pal.onAccent)
        }
    }
}

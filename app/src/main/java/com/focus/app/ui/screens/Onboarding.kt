package com.focus.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.RowScope
import android.widget.Toast
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LauncherIcon
import com.focus.app.core.LocalPalette
import com.focus.app.core.Palette
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.Pill

/** 引导页：三步——选主题色 / 选应用图标 / 完成态；可前进或跳过，完成后持久化标记并进仪表板。 */
@Composable
internal fun OnboardingScreen(
    st: AppState,
    mod: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.ScrollState(0),
) {
    Box(modifier = mod.fillMaxSize().background(Tok.card)) {
        OnbDeco(Modifier.fillMaxWidth().height(230.dp))
        Column(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 26.dp, end = 26.dp, top = 176.dp),
        ) {
            when (st.onboardStep) {
                0 -> ColorStep(st, scroll)
                1 -> IconStep(st, scroll)
                else -> DoneStep(st)
            }
        }
        if (st.onboardStep < 2) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .padding(top = Tok.screenPadTop, end = 26.dp),
            ) {
                SkipButton { finishOnboarding(st) }
            }
        }
    }
}

/** 完成引导：落持久化标记，回仪表板并复位步骤；再次启动不再进引导。 */
private fun finishOnboarding(st: AppState) {
    st.markOnboarded()
    st.setTab(Route.Dashboard)
    st.setOnboardStep(0)
}

/** 顶部波浪装饰：accent 主波 + accentMid 副波，纯装饰，不引图片资源。 */
@Composable
private fun OnbDeco(mod: Modifier = Modifier) {
    val palette = LocalPalette.current
    Canvas(mod) {
        drawRect(Tok.card)
        val xs = size.width / 390f
        val ys = size.height / 240f
        val main = Path().apply {
            moveTo(0f, 0f); lineTo(390f * xs, 0f); lineTo(390f * xs, 132f * ys)
            cubicTo(288f * xs, 176f * ys, 102f * xs, 176f * ys, 0f, 132f * ys); close()
        }
        drawPath(main, palette.accent)
        val upper = Path().apply {
            moveTo(0f, 0f); lineTo(390f * xs, 0f); lineTo(390f * xs, 58f * ys)
            cubicTo(288f * xs, 98f * ys, 102f * xs, 98f * ys, 0f, 58f * ys); close()
        }
        drawPath(upper, palette.accentMid)
    }
}

/** 步骤 0：12 色主题圆点，顺序取 Palette.HEXES，选中即全局联动。 */
@Composable
private fun ColorStep(st: AppState, scroll: androidx.compose.foundation.ScrollState) {
    val colorDesc = stringResource(R.string.onb_color_desc)
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            StepTitle(stringResource(R.string.onb_title_color))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                Palette.HEXES.chunked(3).forEachIndexed { row, rowColors ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                        rowColors.forEachIndexed { col, _ ->
                            val i = row * 3 + col
                            Swatch(Palette.THEMES[i].accent, st.themeIndex == i, colorDesc) { st.setTheme(i) }
                        }
                    }
                }
            }
        }
        OnbDots(st.onboardStep)
        OnbPill(stringResource(R.string.onb_next)) { st.setOnboardStep(1) }
    }
}

@Composable
private fun RowScope.Swatch(color: Color, selected: Boolean, desc: String, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.weight(1f).aspectRatio(1f).clip(shape).background(color)
            .then(
                if (selected) Modifier.border(6.dp, palette.accentDark, shape)
                    .border(3.dp, Tok.card, shape) else Modifier,
            )
            .semantics { contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    )
}

/** 步骤 1：三枚应用图标候选，选中写入全局 appIcon 并即时切换桌面图标。 */
@Composable
private fun IconStep(st: AppState, scroll: androidx.compose.foundation.ScrollState) {
    val iconDesc = stringResource(R.string.onb_icon_opt_desc)
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            StepTitle(stringResource(R.string.onb_title_icon))
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) { i ->
                    IconOption(st.appIcon == i, iconDesc, {
                        st.setAppIcon(i)
                        LauncherIcon.apply(context, i)
                        Toast.makeText(context, R.string.app_icon_switched, Toast.LENGTH_SHORT).show()
                    }) { AppIcon(i) }
                }
            }
            Text(
                stringResource(R.string.onb_icon_more),
                fontSize = Tok.fsSub, color = Tok.sub, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            )
        }
        OnbDots(st.onboardStep)
        OnbPill(stringResource(R.string.onb_next)) { st.setOnboardStep(2) }
    }
}

/**
 * 96dp 饱满正圆候选；选中态 = 圆外 3dp 白缝 + 3dp accentDark 环（不放大、不打勾）。
 * 环在 [drawBehind] 里按固定半径绘制：子项测量会把 102dp 环压回 96dp，故不走嵌套 Box。
 */
@Composable
private fun RowScope.IconOption(
    selected: Boolean, desc: String, onClick: () -> Unit, content: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(96.dp)
            .drawBehind {
                if (selected) {
                    val outerR = 102.dp.toPx() / 2
                    val gapR = 99.dp.toPx() / 2
                    drawCircle(palette.accentDark, radius = outerR, center = center)
                    drawCircle(Tok.card, radius = gapR, center = center)
                }
            }
            .semantics { contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 候选图标本体：0 渐变文字标 / 1 白底文字标 / 2 渐变 Lamp。 */
@Composable
private fun AppIcon(kind: Int) {
    val palette = LocalPalette.current
    val white = kind == 1
    Box(
        Modifier.size(96.dp).clip(CircleShape)
            .then(
                if (white) Modifier.background(Tok.card)
                else Modifier.background(Brush.linearGradient(listOf(palette.accent, palette.accentDark))),
            )
            .then(if (white) Modifier.border(1.dp, Tok.stroke, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (kind == 2) {
            Ico.Lamp(size = 30.dp, tint = palette.onAccent)
        } else {
            Text(
                stringResource(R.string.onb_app_icon_label),
                fontSize = 15.sp, fontWeight = Tok.w800,
                color = if (white) palette.accent else palette.onAccent,
            )
        }
    }
}

/** 步骤 2：完成态，落 Dashboard（tab 语义）。 */
@Composable
private fun DoneStep(st: AppState) {
    val palette = LocalPalette.current
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.Center).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.padding(bottom = 26.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(132.dp).clip(CircleShape).background(palette.accent),
                    contentAlignment = Alignment.Center,
                ) { Ico.Check(size = 62.dp, tint = palette.onAccent) }
            }
            Text(
                stringResource(R.string.onb_done_title), fontSize = 38.sp, fontWeight = Tok.w800,
                color = Tok.ink, textAlign = TextAlign.Center, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.onb_done_sub), fontSize = 17.sp, color = Tok.sub,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
        }
        OnbPill(
            stringResource(R.string.onb_open),
            Modifier.align(Alignment.BottomCenter),
        ) { finishOnboarding(st) }
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(
        text, fontSize = 34.sp, fontWeight = Tok.w800, color = Tok.ink,
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(bottom = 40.dp),
    )
}

/** 分页点：3 段，当前段 accent，其余浅灰；几何对齐计时器相位点。 */
@Composable
private fun OnbDots(step: Int) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(bottom = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            Box(
                Modifier.padding(horizontal = 4.5.dp).size(7.dp).clip(CircleShape)
                    .background(if (i == step) palette.accent else Tok.line),
            )
        }
    }
}

/** 右上角跳过：不强制走完三步，直接落持久化标记进仪表板。 */
@Composable
private fun SkipButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val desc = stringResource(R.string.onb_skip)
    Text(
        desc,
        fontSize = 15.sp, fontWeight = Tok.w500, color = Tok.sub,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .semantics { contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** 主胶囊按钮：accent 底、onAccent 字，高 62、999 圆角；按压反馈走 Pill 统一实现。 */
@Composable
private fun OnbPill(text: String, mod: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Pill(
        mod.fillMaxWidth().height(62.dp)
            .shadow(10.dp, RoundedCornerShape(50), ambientColor = palette.accentShadow, spotColor = palette.accentShadow),
        bg = palette.accent,
        onClick = onClick,
    ) {
        Text(
            text, fontSize = 18.sp, fontWeight = Tok.w600, color = palette.onAccent,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

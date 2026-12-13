package com.focus.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.RowScope
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.Palette
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.Pill

/** 引导页：三步——选主题色 / 选应用图标 / 完成态（原型 vOnboarding）。 */
@Composable
internal fun OnboardingScreen(st: AppState, mod: Modifier = Modifier) {
    Column(modifier = mod) {
        Box(Modifier.fillMaxSize()) {
            OnbDeco(Modifier.fillMaxWidth().height(230.dp))
            Column(
                Modifier.fillMaxSize().padding(
                    start = 26.dp, end = 26.dp, top = 176.dp,
                    bottom = Tok.screenPadBottomNoNav,
                ),
            ) {
                when (st.onboardStep) {
                    0 -> ColorStep(st)
                    1 -> IconStep(st)
                    else -> DoneStep(st)
                }
            }
        }
    }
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
private fun ColorStep(st: AppState) {
    val colorDesc = stringResource(R.string.onb_color_desc)
    Column(Modifier.fillMaxSize()) {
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
        Spacer(Modifier.weight(1f))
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

/** 步骤 1：三枚应用图标候选，选中写入全局 appIcon。 */
@Composable
private fun IconStep(st: AppState) {
    val iconDesc = stringResource(R.string.onb_icon_opt_desc)
    Column(Modifier.fillMaxSize()) {
        StepTitle(stringResource(R.string.onb_title_icon))
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
        ) {
            repeat(3) { i ->
                IconOption(st.appIcon == i, iconDesc, { st.setAppIcon(i) }) { AppIcon(i) }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.onb_icon_more),
            fontSize = Tok.fsSub, color = Tok.sub, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
        )
        OnbPill(stringResource(R.string.onb_next)) { st.setOnboardStep(2) }
    }
}

@Composable
private fun RowScope.IconOption(
    selected: Boolean, desc: String, onClick: () -> Unit, content: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Tok.cardRadius)
    Box(
        Modifier.weight(1f).padding(10.dp).clip(shape).background(Tok.card)
            .border(1.dp, Tok.stroke, shape)
            .then(if (selected) Modifier.border(2.5.dp, palette.accentDark, shape) else Modifier)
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
        Modifier.size(88.dp).clip(CircleShape)
            .then(
                if (white) Modifier.background(Tok.card)
                else Modifier.background(Brush.linearGradient(listOf(palette.accent, palette.accentDark))),
            )
            .then(if (white) Modifier.border(1.dp, Tok.stroke, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (kind == 2) {
            Ico.Lamp(tint = palette.onAccent)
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
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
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
        Spacer(Modifier.weight(1f))
        OnbPill(
            stringResource(R.string.onb_open),
            Modifier.padding(top = 20.dp),
        ) {
            st.markOnboarded()
            st.setTab(Route.Dashboard)
            st.setOnboardStep(0)
        }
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

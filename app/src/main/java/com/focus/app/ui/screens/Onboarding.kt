package com.focus.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.RowScope
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.ui.theme.AccentColors
import com.focus.app.core.LauncherIcon
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.core.Route
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.AccentSwatch
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.Pill
import kotlinx.coroutines.delay

/** 引导页：三步——选主题色 / 选应用图标 / 完成态；可前进或跳过，完成后持久化标记并进仪表板。 */
@Composable
internal fun OnboardingScreen(
    st: AppState,
    mod: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState(),
) {
    // 应用图标切换成功的 in-app 玻璃胶囊提示（替代已废弃的 Toast.setView()）。
    var toastIcon by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(toastIcon) {
        if (toastIcon != null) {
            delay(1800)
            toastIcon = null
        }
    }

    Box(modifier = mod.fillMaxSize().background(focusTokens.card)) {
        OnbDeco(Modifier.fillMaxWidth().height(230.dp))
        Column(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 26.dp, end = 26.dp, top = 176.dp),
        ) {
            when (st.onboardStep) {
                0 -> ColorStep(st, scroll)
                1 -> IconStep(st, scroll) { toastIcon = it }
                else -> DoneStep(st)
            }
        }
        // 顶部导航行：左上 Back（步骤 1–2）、右上干净玻璃胶囊 Skip。
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onbBackVisible(st.onboardStep)) {
                BackButton { st.setOnboardStep(st.onboardStep - 1) }
            } else {
                Box(Modifier.size(48.dp))
            }
            SkipButton { finishOnboarding(st) }
        }
        // in-app 胶囊提示：固定在顶部导航行下方，不依赖系统 Toast。
        toastIcon?.let { icon ->
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp),
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(999.dp),
                    role = GlassRole.Capsule,
                    base = focusTokens.card,
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(onboardingPreviewRes(icon)),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            stringResource(R.string.app_icon_switched),
                            fontSize = 15.sp, color = focusTokens.ink,
                        )
                    }
                }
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

/** 下一步是否可点：本步内已主动选择任一图标才启用，未选择保持灰色禁用。 */
internal fun onbNextEnabled(chosen: Int?): Boolean = chosen != null

/** 返回钮是否可见：步骤 0 为首页步不显示返回；步骤 1、2 可回退到上一步。纯逻辑，供 JVM 单测锁定。 */
internal fun onbBackVisible(step: Int): Boolean = step > 0

/** 下标 → launcher mipmap 资源名（与 Manifest 三个 activity-alias 一一对齐）。 */
internal fun launcherIconStem(index: Int): String =
    "ic_launcher_${index.coerceIn(0, LauncherIcon.COUNT - 1) + 1}"

/**
 * 下标 → 引导页预览用纯位图 drawable。
 * Compose painterResource 不支持 adaptive-icon XML（API26+ 下 mipmap-anydpi-v26
 * 会覆盖同名 PNG，解析即 IllegalArgumentException），预览一律走 drawable-nodpi 位图。
 */
internal fun onboardingPreviewRes(index: Int): Int = when (index.coerceIn(0, 2)) {
    0 -> R.drawable.ic_onb_1
    1 -> R.drawable.ic_onb_2
    else -> R.drawable.ic_onb_3
}

/** 顶部波浪装饰：accent 主波 + accentMid 副波，纯装饰，不引图片资源。 */
@Composable
private fun OnbDeco(mod: Modifier = Modifier) {
    val palette = LocalPalette.current
    // Canvas 绘制 lambda 为非组合态，所需色值在组合期捕获。
    val cardColor = focusTokens.card
    Canvas(mod) {
        drawRect(cardColor)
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

/** 步骤 0：精选 12 色主题圆点，按 hex 从 [AccentColors.ONBOARDING_SWATCHES] 派生，选中即全局联动。 */
@Composable
private fun ColorStep(st: AppState, scroll: androidx.compose.foundation.ScrollState) {
    val colorDesc = stringResource(R.string.onb_color_desc)
    // B-24：与图标步统一门禁口径——本步内主动选中任一色后「下一步」才启用；未选择保持禁用。
    var chosen by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            StepTitle(stringResource(R.string.onb_title_color))
            MiniColorPreview(chosen?.let { AccentColors.ONBOARDING_SWATCHES[it].accentColor }
                ?: LocalPalette.current.accent)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                AccentColors.ONBOARDING_SWATCHES.chunked(3).forEachIndexed { row, rowColors ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                        rowColors.forEachIndexed { col, color ->
                            val i = row * 3 + col
                            Swatch(
                                color.accentColor,
                                chosen == i || (chosen == null && AccentColors.ofHex(color.hex) == st.themeIndex),
                                colorDesc,
                            ) {
                                chosen = i
                                st.setTheme(color)
                            }
                        }
                    }
                }
            }
        }
        OnbDots(st.onboardStep)
        OnbPill(
            stringResource(R.string.onb_next),
            enabled = onbNextEnabled(chosen),
        ) { st.setOnboardStep(1) }
    }
}

@Composable
private fun RowScope.Swatch(color: Color, selected: Boolean, desc: String, onClick: () -> Unit) {
    AccentSwatch(
        modifier = Modifier.weight(1f).aspectRatio(1f),
        fill = color,
        selected = selected,
        onClick = onClick,
        swatchDescription = desc,
        haptics = false,
    )
}

/** 步骤 1：三枚应用图标候选，选中写入全局 appIcon 并即时切换桌面图标。 */
@Composable
private fun IconStep(
    st: AppState,
    scroll: androidx.compose.foundation.ScrollState,
    onSwitchToast: (Int) -> Unit,
) {
    val iconDesc = stringResource(R.string.onb_icon_opt_desc)
    val context = LocalContext.current
    // 本步内是否已主动选择；未选择时「下一步」保持灰色禁用且不可点。
    var chosen by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            StepTitle(stringResource(R.string.onb_title_icon))
            MiniIconPreview(chosen)
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) { i ->
                    IconCard(chosen == i, iconDesc, {
                        chosen = i
                        st.setAppIcon(i)
                        LauncherIcon.apply(context, i)
                        onSwitchToast(i)
                    }) { AppIcon(i) }
                }
            }
        }
        OnbDots(st.onboardStep)
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.onb_icon_more),
                fontSize = focusTokens.fsSub, color = focusTokens.sub, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            OnbPill(
                stringResource(R.string.onb_next),
                enabled = onbNextEnabled(chosen),
            ) { st.setOnboardStep(2) }
        }
    }
}

/**
 * 图标候选白圆角方卡（squircle）：卡内居中一枚正圆图标；卡片白底、轻描边与浅阴影。
 * 选中态 = 卡边换成 accentDark 描边（不放大、不打勾）。
 * 阴影先于 clip 绘制（clip=false），圆角不会把投影裁掉。
 */
@Composable
private fun RowScope.IconCard(
    selected: Boolean, desc: String, onClick: () -> Unit, content: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(focusTokens.cardRadius)
    Box(
        Modifier
            .weight(1f)
            .aspectRatio(1f)
            .shadow(8.dp, cardShape, clip = false, ambientColor = focusTokens.line, spotColor = focusTokens.line)
            .clip(cardShape)
            .background(focusTokens.card)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) palette.accentDark else focusTokens.stroke,
                cardShape,
            )
            .semantics { contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 候选图标本体（卡内完整方图）：渲染引导预览位图，等比 Fit，不裁圆角、不裁白边。 */
@Composable
private fun AppIcon(kind: Int) {
    Image(
        painter = painterResource(onboardingPreviewRes(kind)),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(76.dp),
    )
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
                stringResource(R.string.onb_done_title), fontSize = 38.sp, fontWeight = focusTokens.w800,
                color = focusTokens.ink, textAlign = TextAlign.Center, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.onb_done_sub), fontSize = 17.sp, color = focusTokens.sub,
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
        text, fontSize = 34.sp, fontWeight = focusTokens.w800, color = focusTokens.ink,
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(bottom = 40.dp),
    )
}

/** 颜色步迷你预览：随所选 accent 联动的专注时段小卡。 */
@Composable
private fun MiniColorPreview(accent: Color) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(width = 168.dp, height = 84.dp)
                .shadow(6.dp, RoundedCornerShape(22.dp), clip = false)
                .clip(RoundedCornerShape(22.dp))
                .background(focusTokens.card)
                .border(1.dp, focusTokens.hair, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(accent),
                    contentAlignment = Alignment.Center,
                ) { Ico.Lamp(size = 18.dp, tint = Color.White) }
                Column {
                    Text(stringResource(R.string.timer_focus), fontSize = 15.sp, fontWeight = focusTokens.w600, color = focusTokens.ink)
                    Text(stringResource(R.string.set_preview_time), fontSize = 13.sp, color = focusTokens.sub)
                }
            }
        }
    }
}

/** 图标步迷你预览：随所选图标候选联动的桌面图标小卡。 */
@Composable
private fun MiniIconPreview(chosen: Int?) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(width = 104.dp, height = 104.dp)
                .shadow(6.dp, RoundedCornerShape(26.dp), clip = false)
                .clip(RoundedCornerShape(26.dp))
                .background(focusTokens.card)
                .border(1.dp, focusTokens.hair, RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(chosen ?: 0)
        }
    }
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
                    .background(if (i == step) palette.accent else focusTokens.line),
            )
        }
    }
}

/** 顶部返回钮：48dp 热区，语义 Button。 */
@Composable
private fun BackButton(onClick: () -> Unit) {
    val desc = stringResource(R.string.onb_back)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { role = Role.Button; contentDescription = desc }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Ico.Prev(tint = focusTokens.ink) }
}

/** 右上跳过：干净玻璃胶囊，48dp 热区，不压在波浪主色带上。 */
@Composable
private fun SkipButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val desc = stringResource(R.string.onb_skip)
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(focusTokens.card)
            .border(1.dp, focusTokens.hair, RoundedCornerShape(999.dp))
            .semantics { role = Role.Button; contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            desc,
            fontSize = 15.sp, fontWeight = focusTokens.w500, color = focusTokens.sub,
            textAlign = TextAlign.Center,
        )
    }
}

/** 主胶囊按钮：可选态 accent 底、onAccent 字；禁用态浅灰底 + 灰字且不可点、去彩色投影。高 62、999 圆角。 */
@Composable
private fun OnbPill(text: String, mod: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val bg = if (enabled) palette.accent else focusTokens.panelDeep
    val fg = if (enabled) palette.onAccent else focusTokens.faintStrong
    val shape = RoundedCornerShape(50)
    Pill(
        mod
            .fillMaxWidth()
            .height(62.dp)
            .then(
                if (enabled) Modifier.shadow(
                    10.dp, shape, clip = false,
                    ambientColor = palette.accentShadow, spotColor = palette.accentShadow,
                ) else Modifier,
            ),
        bg = bg,
        onClick = if (enabled) onClick else null,
    ) {
        Text(
            text, fontSize = 18.sp, fontWeight = focusTokens.w600, color = fg,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

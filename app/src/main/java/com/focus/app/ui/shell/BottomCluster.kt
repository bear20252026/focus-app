package com.focus.app.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Lang
import com.focus.app.core.LsRole
import com.focus.app.core.LocalPalette
import com.focus.app.core.Motion
import com.focus.app.core.Route
import com.focus.app.core.Tab
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassState
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.GlassTabIndicator
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.UiMotion
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.tnumStyle
import com.focus.app.core.tab
import com.focus.app.ui.common.hair
import com.focus.app.ui.common.a11y

/** 底栏未选中态灰（§3b 实测 #6B7280；Tok 灰阶未覆盖此明度，待 Tok 补对应令牌后回收）。 */
private val NavInactiveTint = Color(0xFF6B7280)

/**
 * 底栏两态互斥决策（纯函数，不依赖 Compose 运行时，供 JVM 单测锁定）：
 * - [compact] = 滚动超过 [Motion.mergeThreshold] 的合并态；
 * - 合并态：单圆钮（当前 tab）+ 计时胶囊 + 搜索钮；
 * - 展开态：导航 pill（三 tab + 选中片）+ 计时胶囊 + 搜索钮。
 * 任一帧导航 pill 与合并圆钮只允许出现一个，不允许两套几何同时绘制。
 */
internal fun clusterNavPillVisible(compact: Boolean): Boolean = !compact

internal fun clusterCompactButtonVisible(compact: Boolean): Boolean = compact

/**
 * 底部导航 + 计时胶囊合并簇（唯一实现处）。
 * 几何取自 VISUAL_SPEC §3b 实测值（设计稿 1170×2532 = 390×844dp@3x，PIL 逐像素量出）：
 * - 胶囊：左右 22、bottom 92、高 47；左侧 58 圆环 + 内 48 白圆；时间 24sp w700 tabular；
 *   省略号 34×40；播放 44×44。
 * - 导航 pill：左右 22、bottom 21、高 62、展开态 weight(1f) 弹性让位；3 tab 各约 92；选中底 #EEF0F3 / 文字 #111 w600 / 图标 accent。
 * - 搜索圆钮：62×62、right 22、与 pill 间隙 8、同阴影。
 * 滚动超过 [Motion.mergeThreshold] 进入合并态（.compactbar）。
 */
@Composable
internal fun BottomCluster(st: AppState, scroll: ScrollState) {
    val palette = LocalPalette.current
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val compact = scroll.value > with(density) { Motion.mergeThreshold.toPx() }

    // 液态选中片：morph 0=旧 tab → 1=落新 tab，spring(damping 0.76 / stiffness 350) 平滑滑入，
    // 位置插值 + 中段拉伸 + 落位回弹，禁止淡入淡出跨位。
    val selectedIdx = st.route.tab()?.ordinal ?: 0
    var prevIdx by remember { mutableStateOf(selectedIdx) }
    val morphAnim = remember { Animatable(1f) }
    LaunchedEffect(selectedIdx) {
        if (selectedIdx != prevIdx) {
            morphAnim.snapTo(0f)
            morphAnim.animateTo(
                1f,
                spring(
                    dampingRatio = UiMotion.tabDampingRatio,
                    stiffness = UiMotion.tabStiffness,
                ),
            )
            prevIdx = selectedIdx
        }
    }

    // 展开 ↔ 合并态几何：弹簧插值（不用默认线性 tween）。
    val compactSpring = androidx.compose.animation.core.spring<Dp>(
        dampingRatio = UiMotion.tabDampingRatio,
        stiffness = UiMotion.tabStiffness,
    )

    // ---- 胶囊几何（展开 / 合并） ----
    val capStart by animateDpAsState(if (compact) 86.dp else 22.dp, compactSpring)
    val capEnd by animateDpAsState(if (compact) 92.dp else 22.dp, compactSpring)
    val capBottom by animateDpAsState(if (compact) 14.dp else 92.dp, compactSpring)
    val capHeight by animateDpAsState(if (compact) 64.dp else 47.dp, compactSpring)
    val padH by animateDpAsState(if (compact) 10.dp else 14.dp, compactSpring)
    val padV by animateDpAsState(if (compact) 4.dp else 6.dp, compactSpring)
    val iconSize by animateDpAsState(if (compact) 52.dp else Tok.capRing, compactSpring)
    val innerSize by animateDpAsState(if (compact) 44.dp else Tok.capInner, compactSpring)
    val playSize by animateDpAsState(if (compact) 40.dp else 44.dp, compactSpring)

    val barsBottom = WindowInsets.navigationBars.getBottom(density)
    // R18：计时相关状态（timerLeftSec / timerProgress / timerRunning / timerMode / timerTaskId）
    // 全部下沉到胶囊内部的叶子组件读取，顶部不再读取；整秒跳动时仅重绘时间文字与圆环。

    val clusterShadow = hair(0.1f)
    val clusterBorder = hair(0.03f)

    Box(Modifier.fillMaxSize()) {
        // ---- 导航条：bottom 21、左右 22、gap 8、高 62 ----
        // 两态互斥：合并态只画单圆钮，展开态只画导航 pill，不在同一帧叠加两套几何。
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = 22.dp,
                    end = 22.dp,
                    bottom = 21.dp + with(density) { barsBottom.toDp() },
                )
                .height(62.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (compact) {
                // 合并态：当前 tab 单圆钮 + 弹性空隙把搜索钮推到右缘。
                Box(
                    Modifier
                        .size(62.dp)
                        .shadow(8.dp, RoundedCornerShape(50), ambientColor = clusterShadow, spotColor = clusterShadow)
                        .clip(RoundedCornerShape(50)),
                ) {
                    GlassSurface(
                        Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(999.dp),
                        role = GlassRole.Bar,
                        base = Color.Transparent,
                    ) {}
                    CompactNavButton(st, selectedIdx)
                }
                Spacer(Modifier.weight(1f))
            } else {
                // 展开态：导航 pill 外壳 + 液态选中片 + 三个 tab。
                Box(
                    Modifier
                        .weight(1f)
                        .shadow(8.dp, RoundedCornerShape(50), ambientColor = clusterShadow, spotColor = clusterShadow)
                        .clip(RoundedCornerShape(50)),
                ) {
                    // 导航 pill 外壳：Bar 档（blur 8 / lens 24），白底保留。
                    GlassSurface(
                        Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(999.dp),
                        role = GlassRole.Bar,
                        base = Color.Transparent,
                    ) {}
                    GlassTabIndicator(
                        count = 3,
                        selected = selectedIdx,
                        morph = morphAnim.value,
                        from = prevIdx,
                        mod = Modifier.fillMaxSize(),
                    )
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NavItem(st, Tab.DASHBOARD, Route.Dashboard, R.string.nav_dashboard)
                        NavItem(st, Tab.TASKS, Route.Tasks, R.string.nav_tasks)
                        NavItem(st, Tab.ACTIVITY, Route.Activity, R.string.nav_activity)
                    }
                }
            }
            // 搜索圆钮：62×62，同阴影。
            NavCircleBtn(onClick = { st.push(Route.Search) }, size = 62.dp, shadow = clusterShadow, border = clusterBorder) {
                Ico.Search(tint = Tok.ink)
            }
        }

        // ---- 计时胶囊：外层不裁剪，58 圆环可在 47 高的胶囊上下溢出 ----
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = capStart,
                    end = capEnd,
                    bottom = capBottom + with(density) { barsBottom.toDp() },
                )
                .height(capHeight),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .shadow(8.dp, RoundedCornerShape(50), ambientColor = clusterShadow, spotColor = clusterShadow)
                    .clip(RoundedCornerShape(50)),
            ) {
                GlassSurface(
                    Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(999.dp),
                    role = GlassRole.Capsule,
                    base = Color.Transparent,
                ) {}
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = padH, top = padV, bottom = padV),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                // 左侧留出圆环宽度（圆环叠加在下层 Box）。
                Box(Modifier.width(iconSize))
                Column(
                    Modifier
                        .weight(1f)
                        .widthIn(min = 56.dp)
                        .padding(start = if (compact) 2.dp else 12.dp),
                    horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    CapsuleClockText(st)
                    if (!compact) CapsuleTitle(st)
                }

                if (!compact) {
                    Box(
                        Modifier.width(34.dp).height(40.dp)
                            .a11y(R.string.timer_dots_desc)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.openTimer() },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Dots(tint = Tok.ink) }
                }
                Box(
                    Modifier.size(playSize).clickable { haptics.click(); st.toggleTimer() },
                    contentAlignment = Alignment.Center,
                ) {
                    CapsulePlayIcon(st)
                }
                }
            }

            // 58 圆环 + 48 白圆，垂直居中、上下溢出胶囊边界。
            CapsuleRing(
                st = st,
                iconSize = iconSize,
                innerSize = innerSize,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp),
            )
        }
    }
}

/** 胶囊时间文字（最小叶子）：只有这里读取 st.timerLeftSec；整秒跳动仅重组本节点。 */
@Composable
private fun CapsuleClockText(st: AppState) {
    Text(
        text = LocaleHelper.clock(st.timerLeftSec),
        style = tnumStyle,
        fontSize = Tok.capsuleTime,
        fontWeight = Tok.w700,
        letterSpacing = Type.spacing(LsRole.Clock),
        color = Tok.ink,
        maxLines = 1,
        softWrap = false,
    )
}

/** 胶囊任务名 / Focus 标签（仅此处读 timerMode / timerTaskId）。 */
@Composable
private fun CapsuleTitle(st: AppState) {
    if (st.timerMode == "focus") {
        val title = st.taskById(st.timerTaskId)?.title.orEmpty()
        Text(
            text = if (title.isBlank()) stringResource(R.string.timer_focus) else title,
            fontSize = Tok.navItemLabel,
            color = Tok.sub,
            maxLines = 1,
        )
    }
}

/** 胶囊播放/暂停图标（最小叶子）：只读 timerRunning。 */
@Composable
private fun CapsulePlayIcon(st: AppState) {
    if (st.timerRunning) Ico.Pause(tint = Tok.ink) else Ico.Play(tint = Tok.ink)
}

/** 胶囊左侧进度圆环 + 白圆（最小叶子）：只在此读取 timerLeftSec / timerMode。 */
@Composable
private fun CapsuleRing(st: AppState, iconSize: Dp, innerSize: Dp, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val total = st.timerTotalSec.coerceAtLeast(1)
    val progress = minOf(1f, (total - st.timerLeftSec).toFloat() / total)
    val isFocus = st.timerMode == "focus"
    Box(modifier.size(iconSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(iconSize)) {
            val stroke = 6.dp.toPx()
            val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
            val topLeft = Offset(
                (size.width - arcSize.width) / 2f,
                (size.height - arcSize.height) / 2f,
            )
            drawArc(
                color = palette.accentRing,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            if (progress > 0f) {
                drawArc(
                    color = palette.accent,
                    startAngle = -90f,
                    sweepAngle = progress * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Box(
            Modifier.size(innerSize).clip(CircleShape)
                .clickable { st.toggleMode() },
            contentAlignment = Alignment.Center,
        ) {
            GlassSurface(
                shape = RoundedCornerShape(999.dp),
                role = GlassRole.SmallButton,
                base = Color.Transparent,
            ) {
                if (isFocus) Ico.Lamp(tint = Tok.ink) else Ico.Coffee(tint = Tok.ink)
            }
        }
    }
}

/** 62 圆搜索钮：中档玻璃 + 同胶囊大阴影，按压 0.96。 */
@Composable
private fun NavCircleBtn(
    onClick: () -> Unit,
    size: Dp,
    shadow: Color,
    border: Color,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = androidx.compose.animation.core.Animatable(1f)
    androidx.compose.runtime.LaunchedEffect(pressed) {
        scale.animateTo(if (pressed) Motion.pressScale else 1f, tween(Motion.pressMs))
    }
    Box(
        Modifier.size(size).scale(scale.value)
            .shadow(8.dp, CircleShape, ambientColor = shadow, spotColor = shadow)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 搜索圆钮（≤62dp 小圆钮档）：SmallButton 档玻璃 + 白底。
        GlassSurface(
            shape = RoundedCornerShape(999.dp),
            role = GlassRole.SmallButton,
            base = Color.Transparent,
            state = if (pressed) GlassState.Pressed else GlassState.Idle,
        ) { content() }
    }
}

/** 合并态单圆钮：只画当前 tab 图标，不画标签、不画其余 tab。 */
@Composable
private fun CompactNavButton(st: AppState, selectedIdx: Int) {
    val activeTab = Tab.values().getOrElse(selectedIdx) { Tab.DASHBOARD }
    val palette = LocalPalette.current
    val iconTint = palette.accent
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (activeTab) {
            Tab.DASHBOARD -> Ico.Home(tint = iconTint)
            Tab.TASKS -> Ico.Tasks(tint = iconTint)
            Tab.ACTIVITY -> Ico.Bars(tint = iconTint)
        }
    }
}

/** 展开态单个底部 tab：图标 + 标签；选中图标取 accent，未选中 #6B7280；选中底由 GlassTabIndicator 统一绘制。 */
@Composable
private fun NavItem(
    st: AppState,
    tab: Tab,
    target: Route,
    labelRes: Int,
) {
    val palette = LocalPalette.current
    val active = st.route.tab() == tab
    val navHaptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = androidx.compose.animation.core.Animatable(1f)
    androidx.compose.runtime.LaunchedEffect(pressed) {
        // navitem 按压 0.94（原型 .navitem:active）。
        scale.animateTo(if (pressed) 0.94f else 1f, tween(Motion.pressMs))
    }

    // 选中图标取 accent；未选中 #6B7280；选中底由 GlassTabIndicator 统一绘制。
    val iconTint = if (active) palette.accent else NavInactiveTint
    val gap = if (st.lang == Lang.EN) Tok.navItemGapEn else Tok.navItemGap

    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = {
                navHaptics.tick()
                st.setTab(target)
            })
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.padding(bottom = gap)) {
                when (tab) {
                    Tab.DASHBOARD -> Ico.Home(tint = iconTint)
                    Tab.TASKS -> Ico.Tasks(tint = iconTint)
                    Tab.ACTIVITY -> Ico.Bars(tint = iconTint)
                }
            }
            Text(
                text = stringResource(labelRes),
                fontSize = Tok.navItemLabel,
                color = if (active) Tok.ink else NavInactiveTint,
                fontWeight = if (active) Tok.w600 else Tok.w400,
                maxLines = 1,
            )
        }
    }
}

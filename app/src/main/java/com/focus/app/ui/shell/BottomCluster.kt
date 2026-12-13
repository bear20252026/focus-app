package com.focus.app.ui.shell

import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Lang
import com.focus.app.core.LocalPalette
import com.focus.app.core.Motion
import com.focus.app.core.Route
import com.focus.app.core.Tab
import com.focus.app.core.Tok
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.core.tab
import androidx.compose.animation.core.tween

/**
 * 底部导航 + 计时胶囊合并簇（唯一实现处）。
 * 滚动超过 [Motion.mergeThreshold] 后收起：胶囊收成窄条，导航收成左侧单图标圆钮。
 * 胶囊 start / end / bottom / height 四个量由同一条 morph 动画驱动，正反向完全可逆。
 */
@Composable
internal fun BottomCluster(st: AppState, scroll: ScrollState) {
    val palette = LocalPalette.current
    val density = LocalDensity.current
    val compact = scroll.value > with(density) { Motion.mergeThreshold.toPx() }

    val morphSpec = TweenSpec<Dp>(durationMillis = Motion.morphMs, easing = Motion.morph)
    val morphSpecF = TweenSpec<Float>(durationMillis = Motion.morphMs, easing = Motion.morph)

    val capStart by animateDpAsState(
        targetValue = if (compact) Tok.capCompactStart else Tok.capExpandedStart,
        animationSpec = morphSpec,
    )
    val capEnd by animateDpAsState(
        targetValue = if (compact) Tok.capCompactEnd else Tok.capExpandedEnd,
        animationSpec = morphSpec,
    )
    val capBottom by animateDpAsState(
        targetValue = if (compact) Tok.capCompactBottom else Tok.capExpandedBottom,
        animationSpec = morphSpec,
    )
    val capHeight by animateDpAsState(
        targetValue = if (compact) Tok.capCompactHeight else Tok.capExpandedHeight,
        animationSpec = morphSpec,
    )
    val iconSize by animateDpAsState(if (compact) 52.dp else 58.dp, morphSpec)
    val innerSize by animateDpAsState(if (compact) 44.dp else 48.dp, morphSpec)
    val playSize by animateDpAsState(if (compact) 40.dp else 44.dp, morphSpec)

    val barsBottom = WindowInsets.navigationBars.getBottom(density)
    val total = st.timerTotalSec.coerceAtLeast(1)
    val progress = minOf(1f, (total - st.timerLeftSec).toFloat() / total)
    val isFocus = st.timerMode == "focus"

    Box(Modifier.fillMaxSize()) {
        // 导航条：胶囊之下，bottom 14，消费手势条 insets。
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = Tok.screenPadH,
                    end = Tok.screenPadH,
                    bottom = Tok.navBottom + with(density) { barsBottom.toDp() },
                )
                .height(Tok.navHeight),
            horizontalArrangement = Arrangement.spacedBy(Tok.navItemGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .then(if (compact) Modifier.size(Tok.navHeight) else Modifier.weight(1f))
                    .clip(RoundedCornerShape(50))
                    .background(Tok.card),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavItem(st, Tab.DASHBOARD, Route.Dashboard, R.string.nav_dashboard, compact, morphSpec)
                NavItem(st, Tab.TASKS, Route.Tasks, R.string.nav_tasks, compact, morphSpec)
                NavItem(st, Tab.ACTIVITY, Route.Activity, R.string.nav_activity, compact, morphSpec)
            }
            // 搜索圆钮：本轮仅视觉按压，不绑定跳转（§8.2）。
            CircleBtn(onClick = {}, size = Tok.navHeight) {
                Ico.Search(tint = Tok.ink)
            }
        }

        // 计时胶囊：覆盖在导航条上方。
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = capStart, end = capEnd, bottom = capBottom + with(density) { barsBottom.toDp() })
                .height(capHeight)
                .clip(RoundedCornerShape(50))
                .background(Tok.card),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧进度圆钮：点击在 focus / break 间切换。
            Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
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
                CircleBtn(onClick = { st.toggleMode() }, size = innerSize) {
                    if (isFocus) Ico.Lamp(tint = Tok.ink) else Ico.Coffee(tint = Tok.ink)
                }
            }
            // 中间时间 + 副标题（副标题仅 focus 展开态显示任务名）。
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Text(
                    text = LocaleHelper.clock(st.timerLeftSec),
                    fontSize = if (compact) 20.sp else 24.sp,
                    fontWeight = Tok.w700,
                    color = Tok.ink,
                    maxLines = 1,
                )
                if (isFocus && !compact) {
                    val title = st.taskById(st.timerTaskId)?.title.orEmpty()
                    Text(
                        text = if (title.isBlank()) stringResource(R.string.timer_focus) else title,
                        fontSize = Tok.navItemLabel,
                        color = Tok.sub,
                        maxLines = 1,
                    )
                }
            }

            // 收起态隐藏省略号；播放键 40dp。
            if (!compact) {
                CircleBtn(onClick = {}, size = Tok.btnSize) {
                    Ico.Dots(tint = Tok.ink)
                }
            }
            CircleBtn(onClick = { st.toggleTimer() }, size = playSize) {
                if (st.timerRunning) Ico.Pause(tint = Tok.ink) else Ico.Play(tint = Tok.ink)
            }
        }
    }
}

/** 单个底部 tab；收起态其余 tab 宽度与 alpha 归零，仅当前 tab 保留图标。 */
@Composable
private fun NavItem(
    st: AppState,
    tab: Tab,
    target: Route,
    labelRes: Int,
    compact: Boolean,
    morphSpec: TweenSpec<Dp>,
) {
    val palette = LocalPalette.current
    val active = st.route.tab() == tab
    val itemWidth by animateDpAsState(
        targetValue = when { compact && active -> 52.dp; compact -> 0.dp; else -> 96.dp },
        animationSpec = morphSpec,
    )
    val alpha by animateFloatAsState(
        targetValue = if (compact && !active) 0f else 1f,
        animationSpec = tween(Motion.morphMs, easing = Motion.morph),
    )
    val iconTint = when {
        compact && active -> palette.accent
        active -> Tok.ink
        else -> Tok.sub
    }
    val gap = if (st.lang == Lang.EN) Tok.navItemGapEn else Tok.navItemGap

    PressableRow(
        onClick = { st.setTab(target) },
        mod = Modifier
            .width(itemWidth)
            .alpha(alpha)
            .background(if (active && !compact) Tok.chipBg else Color.Transparent),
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
            if (!compact) {
                Text(
                    text = stringResource(labelRes),
                    fontSize = Tok.navItemLabel,
                    color = if (active) Tok.ink else Tok.sub,
                    fontWeight = if (active) Tok.w600 else Tok.w400,
                    maxLines = 1,
                )
            }
        }
    }
}

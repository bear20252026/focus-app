package com.focus.app.ui.feature.timer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.components.ExitDecision
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.ScrimDark
import com.focus.app.ui.components.SheetShadow
import com.focus.app.ui.components.UiMotion
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.launch

/**
 * 全屏计时器面板：弹簧滑入 + scrim 淡入淡出 + 下拉跟手关闭；只读 [TimerUiState]，
 * 操作走 [TimerAction] 上交 VM / 协调器。
 *
 * 入场 / 回弹弹簧在本文件自实现；拖拽位移在事件里同步累积，不再每事件 `scope.launch` 写 Animatable 产生竞态。
 */
@Composable
internal fun TimerScreen(
    state: TimerUiState,
    onAction: (TimerAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    val snapshot = state.snapshot
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    var extOpen by remember { mutableStateOf(false) }
    var customOpen by remember { mutableStateOf(false) }
    var customMin by remember { mutableStateOf(10) }

    var panelHeightPx by remember { mutableFloatStateOf(1f) }

    // 入场：遮罩淡入 + 面板从底部弹簧滑入。
    val scrim = remember { Animatable(0f) }
    val enter = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { scrim.animateTo(1f, UiMotion.sheetSpring) }
        launch { enter.animateTo(0f, UiMotion.sheetSpring) }
    }

    // 跟手拖拽关闭：offsetY 同步累积；rebound 仅在松手回弹 / 复位时驱动弹簧。
    val offsetY = remember { mutableFloatStateOf(0f) }
    val rebound = remember { Animatable(0f) }

    // Back 优先收二级浮层：先自定义时长卡，再快选延长卡，最后才关整个计时页。
    BackHandler(enabled = extOpen || customOpen) {
        when {
            customOpen -> customOpen = false
            extOpen -> extOpen = false
        }
    }

    // 相位边界触觉隔离到独立叶子，主体不订阅相位。
    SheetPhaseHaptics(snapshot.phaseIndex, snapshot.running)

    val sheetDragState = rememberDraggableState { delta ->
        offsetY.floatValue = (offsetY.floatValue + delta).coerceAtLeast(0f)
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .background(ScrimDark.copy(alpha = 0.32f * scrim.value))
                .pointerInput(Unit) { detectTapGestures { onAction(TimerAction.CloseSheet) } },
        )

        Box(
            Modifier
                .matchParentSize()
                .statusBarsPadding()
                .shadow(
                    elevation = focusTokens.sheetShadowElevation,
                    shape = RoundedCornerShape(topStart = focusTokens.sheetRadius, topEnd = focusTokens.sheetRadius),
                    clip = false,
                    ambientColor = SheetShadow.copy(alpha = 0.26f),
                    spotColor = SheetShadow.copy(alpha = 0.08f),
                )
                .clip(RoundedCornerShape(topStart = focusTokens.sheetRadius, topEnd = focusTokens.sheetRadius))
                .onGloballyPositioned { panelHeightPx = it.size.height.toFloat().coerceAtLeast(1f) }
                .graphicsLayer {
                    val dragY = if (rebound.isRunning) rebound.value else offsetY.floatValue
                    translationY = dragY + enter.value * panelHeightPx
                }
                .draggable(
                    state = sheetDragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocityPx ->
                        val velocityDp = velocityPx / density.density
                        val commit = ExitDecision.commitSheet(
                            offsetY.floatValue, panelHeightPx, UiMotion.sheetCloseHeightFraction,
                            velocityDp, UiMotion.sheetCloseVelocityDp,
                        )
                        if (commit) {
                            offsetY.floatValue = 0f
                            scope.launch { rebound.snapTo(0f) }
                            onAction(TimerAction.CloseSheet)
                        } else {
                            scope.launch {
                                rebound.snapTo(offsetY.floatValue)
                                rebound.animateTo(0f, UiMotion.sheetSpring)
                            }
                        }
                    },
                ),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = focusTokens.sheetRadius, topEnd = focusTokens.sheetRadius))
                    .background(focusTokens.card),
            )

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 12.dp),
            ) {
                Box(
                    Modifier
                        .padding(top = 9.dp)
                        .align(Alignment.CenterHorizontally)
                        .size(width = 40.dp, height = 5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(focusTokens.sheetHandle),
                )

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.timer_title),
                        modifier = Modifier.weight(1f),
                        fontSize = 28.sp,
                        fontWeight = focusTokens.w800,
                        color = focusTokens.ink,
                        maxLines = 1,
                    )
                    CircleBtn(
                        onClick = { extOpen = !extOpen },
                        size = 44.dp,
                        desc = stringResource(R.string.timer_extend_desc),
                    ) {
                        Ico.HourglassPlus(tint = focusTokens.ink)
                    }
                }

                Box(
                    Modifier
                        .padding(top = 48.dp)
                        .size(316.dp)
                        .align(Alignment.CenterHorizontally),
                    contentAlignment = Alignment.Center,
                ) {
                    SheetRing(snapshot.progress, palette, Modifier.matchParentSize())
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SheetClockText(snapshot.leftSec)
                        SheetSubtitle(state.phaseKind, state.nextPhaseKind, snapshot.running)
                    }
                }

                SheetPhaseDots(
                    snapshot.phaseIndex,
                    palette,
                    Modifier.padding(top = 30.dp).align(Alignment.CenterHorizontally),
                )

                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 34.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(34.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlBtn(
                        onClick = { onAction(TimerAction.PrevPhase) },
                        size = TimerMetrics.CONTROL_SIDE_DP.dp,
                        bg = palette.accent,
                        desc = stringResource(R.string.timer_prev_desc),
                    ) { Ico.SkipPrev(size = TimerMetrics.CONTROL_ICON_SIDE_DP.dp, tint = palette.onAccent) }
                    ControlBtn(
                        onClick = { haptics.click(); onAction(TimerAction.ToggleStartPause) },
                        size = TimerMetrics.CONTROL_CENTER_DP.dp,
                        bg = palette.accent,
                        desc = stringResource(R.string.timer_play_desc),
                    ) {
                        SheetPlayIcon(snapshot.running, palette.onAccent)
                    }
                    ControlBtn(
                        onClick = { onAction(TimerAction.FinishEarly) },
                        size = TimerMetrics.CONTROL_SIDE_DP.dp,
                        bg = palette.accent,
                        desc = stringResource(R.string.timer_next_desc),
                    ) { Ico.SkipNext(size = TimerMetrics.CONTROL_ICON_SIDE_DP.dp, tint = palette.onAccent) }
                }
            }
        }

        // 延长浮层卡片：叠在面板右上、沙漏钮正下方，不挤占页面布局。
        if (extOpen) {
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(Unit) { detectTapGestures { extOpen = false } },
            )
            ExtendCard(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = TimerMetrics.EXTEND_TOP_OFFSET_DP.dp, end = 14.dp),
                onPick = { mins -> onAction(TimerAction.AddMinutes(mins)); extOpen = false },
                onCustom = { extOpen = false; customMin = 10; customOpen = true },
            )
        }
        // 自定义延长时间：底部小卡（±1 分钟步进，1..180 分钟），确定后 addMinutes；避让键盘。
        if (customOpen) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(ScrimDark.copy(alpha = 0.24f))
                    .pointerInput(Unit) { detectTapGestures { customOpen = false } },
            )
            CustomExtendCard(
                minutes = customMin,
                onMinus = { customMin = (customMin - 1).coerceAtLeast(1) },
                onPlus = { customMin = (customMin + 1).coerceAtMost(180) },
                onCancel = { customOpen = false },
                onConfirm = { onAction(TimerAction.AddMinutes(customMin)); customOpen = false },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            )
        }
    }
}

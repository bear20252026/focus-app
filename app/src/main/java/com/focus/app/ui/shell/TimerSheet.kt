package com.focus.app.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocaleHelper
import com.focus.app.core.LocalPalette
import com.focus.app.core.Motion
import com.focus.app.core.Palette
import com.focus.app.core.Tok
import com.focus.app.ui.common.enterDp
import com.focus.app.ui.common.enterFloat
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.ExitDecision
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.UiMotion
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.tnumStyle
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch

private const val PHASE_COUNT = 4

/** 全屏计时器面板：上滑进入、下拉关闭；只读 st.timer*，操作走已冻结方法。 */
@Composable
internal fun TimerSheet(st: AppState) {
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var extOpen by remember { mutableStateOf(false) }

    val scrimAlpha = enterFloat(0f, 1f, durationMs = Motion.sheetInMs, easing = Motion.sheetIn)
    val sheetY = enterDp(320.dp, 0.dp, durationMs = Motion.sheetInMs, easing = Motion.sheetIn)

    // B3 跟手偏移：Animatable 承载，未达阈值 spring 回弹（禁止 dragY=0 硬跳）。
    val offsetY = remember { Animatable(0f) }
    var panelHeightPx by remember { mutableFloatStateOf(1f) }
    val reboundSpec = spring<Float>(
        dampingRatio = UiMotion.sheetReboundDamping,
        stiffness = UiMotion.sheetReboundStiffness,
    )
    val density = LocalDensity.current
    val sheetDragState = rememberDraggableState { delta ->
        scope.launch {
            offsetY.snapTo((offsetY.value + delta).coerceAtLeast(0f))
        }
    }

    val total = st.timerTotalSec.coerceAtLeast(1)
    val progress = minOf(1f, (total - st.timerLeftSec).toFloat() / total)
    val nextKind = st.phaseKind((st.timerPhase + 1) % PHASE_COUNT)
    val currentLabel = stringResource(phaseRes(st.phaseKind(st.timerPhase)))
    val nextLabel = stringResource(phaseRes(nextKind))
    val sub = if (st.timerRunning) currentLabel else stringResource(R.string.timer_sub_next, nextLabel)

    // 相位完成触觉：相位边界跳变且计时仍在运行时给一次轻 tick（初始相位不触发）。
    var prevPhase by remember { mutableStateOf(st.timerPhase) }
    LaunchedEffect(st.timerPhase) {
        if (st.timerPhase != prevPhase) {
            if (st.timerRunning) haptics.tick()
            prevPhase = st.timerPhase
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .pointerInput(Unit) { detectTapGestures { st.closeTimer() } },
        )

        Box(
            Modifier
                .matchParentSize()
                .statusBarsPadding()
                .clip(RoundedCornerShape(topStart = Tok.sheetRadius, topEnd = Tok.sheetRadius))
                .onGloballyPositioned { panelHeightPx = it.size.height.toFloat().coerceAtLeast(1f) }
                .graphicsLayer { translationY = sheetY.toPx() + offsetY.value }
                .draggable(
                    state = sheetDragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocityPx ->
                        // onDragStopped 的 velocity 单位 px/s；除以 density（px/dp）得 dp/s，再比阈值。
                        val velocityDp = velocityPx / density.density
                        val commit = ExitDecision.commitSheet(
                            offsetY.value, panelHeightPx, UiMotion.sheetCloseHeightFraction,
                            velocityDp, UiMotion.sheetCloseVelocityDp,
                        )
                        if (commit) st.closeTimer()
                        else scope.launch { offsetY.animateTo(0f, reboundSpec) }
                    },
                ),
        ) {
            // 面板本体：中档玻璃 + 卡片白底，圆角裁在面板形状内。
            GlassSurface(
                Modifier.fillMaxSize(),
                shape = RoundedCornerShape(topStart = Tok.sheetRadius, topEnd = Tok.sheetRadius),
                role = GlassRole.Capsule,
                base = Tok.bg.copy(alpha = 0.25f),
            ) {}

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp),
            ) {
            // 顶部把手：SmallButton 档玻璃小圆角条。
            GlassSurface(
                Modifier
                    .padding(top = 9.dp)
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 5.dp),
                shape = RoundedCornerShape(999.dp),
                role = GlassRole.SmallButton,
                base = Tok.line,
            ) {}

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.timer_title),
                    modifier = Modifier.weight(1f),
                    fontSize = 28.sp,
                    fontWeight = Tok.w800,
                    color = Tok.ink,
                    maxLines = 1,
                )
                CircleBtn(onClick = { extOpen = !extOpen }, size = 44.dp) {
                    Ico.HourglassPlus(tint = Tok.ink)
                }
            }

            if (extOpen) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(5, 10, 15, 20).forEach { mins ->
                        PressableRow(
                            onClick = { st.addMinutes(mins); extOpen = false },
                            mod = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.timer_extend, mins),
                                fontSize = Tok.body,
                                color = palette.accent,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }

            Box(
                Modifier
                    .padding(top = 132.dp)
                    .size(316.dp)
                    .align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center,
            ) {
                TimerRing(progress, palette, Modifier.matchParentSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = LocaleHelper.clock(st.timerLeftSec),
                        style = tnumStyle,
                        fontSize = 58.sp,
                        fontWeight = Tok.w800,
                        color = palette.accent,
                        maxLines = 1,
                    )
                    Text(
                        text = sub,
                        fontSize = 17.sp,
                        fontWeight = Tok.w500,
                        color = Tok.sub,
                        maxLines = 2,
                    )
                }
            }

            Row(
                Modifier.padding(top = 30.dp).align(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                repeat(PHASE_COUNT) { i ->
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (i == st.timerPhase) palette.accent else Tok.line),
                    )
                }
            }

            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 34.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 左右跳段钮 46dp 主蓝实心 + 白图标；中央播放 / 暂停钮 80dp 主蓝实心 + 白图标。
                ControlBtn(
                    onClick = { st.prev() },
                    size = 46.dp,
                    bg = palette.accent,
                ) { Ico.SkipPrev(size = 20.dp, tint = palette.onAccent) }
                ControlBtn(
                    onClick = { haptics.click(); st.toggleTimer() },
                    size = 80.dp,
                    bg = palette.accent,
                ) {
                    if (st.timerRunning) Ico.Pause(size = 30.dp, tint = palette.onAccent)
                    else Ico.Play(size = 30.dp, tint = palette.onAccent)
                }
                ControlBtn(
                    onClick = { st.next() },
                    size = 46.dp,
                    bg = palette.accent,
                ) { Ico.SkipNext(size = 20.dp, tint = palette.onAccent) }
            }
            }
        }
    }
}

/** 进度圆环：底色环 + accent 进度弧，12 点方向起笔。 */
@Composable
private fun TimerRing(progress: Float, palette: Palette, modifier: Modifier) {
    Canvas(modifier) {
        val stroke = 9.dp.toPx()
        val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
        val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
        val ringStyle = Stroke(stroke, cap = StrokeCap.Round)
        drawArc(palette.accentRing, 0f, 360f, false, topLeft, arcSize, style = ringStyle)
        if (progress > 0f) {
            drawArc(palette.accent, -90f, progress * 360f, false, topLeft, arcSize, style = ringStyle)
        }
    }
}

/** 阶段 kind → 资源键。 */
private fun phaseRes(kind: String): Int = when (kind) {
    "focus" -> R.string.timer_phase_focus
    "break" -> R.string.timer_phase_break
    "short" -> R.string.timer_phase_short
    else -> R.string.timer_phase_long
}

/** 圆形控制钮：主蓝实心圆底覆盖在玻璃按钮之上，保留统一按压缩放；尺寸由调用点按基准图给定。 */
@Composable
private fun ControlBtn(
    onClick: () -> Unit,
    size: Dp,
    bg: Color,
    icon: @Composable () -> Unit,
) {
    CircleBtn(onClick = onClick, size = size) {
        Box(Modifier.matchParentSize().clip(CircleShape).background(bg))
        icon()
    }
}

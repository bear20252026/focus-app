package com.focus.app.ui.shell

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.shadow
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
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.SheetShadow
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
    var customOpen by remember { mutableStateOf(false) }
    var customMin by remember { mutableStateOf(10) }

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

    // R19：计时态（timerLeftSec / timerRunning / timerPhase / timerTotalSec / timerProgress）
    // 全部下沉到下列最小叶子读取；整秒跳动只重组叶子，根作用域不再直读计时状态。
    // 相位边界触觉也隔离到独立叶子，主体不订阅 timerPhase。
    SheetPhaseHaptics(st)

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
                .shadow(
                    elevation = Tok.sheetShadowElevation,
                    shape = RoundedCornerShape(topStart = Tok.sheetRadius, topEnd = Tok.sheetRadius),
                    clip = false,
                    ambientColor = SheetShadow.copy(alpha = 0.26f),
                    spotColor = SheetShadow.copy(alpha = 0.08f),
                )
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
            // 面板本体：不透明纯白 Tok.card，圆角裁在面板形状内；轻柔外部投影挂在外壳。
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = Tok.sheetRadius, topEnd = Tok.sheetRadius))
                    .background(Tok.card),
            )

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp),
            ) {
            // 顶部把手：浅色圆角条。
            Box(
                Modifier
                    .padding(top = 9.dp)
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Tok.line),
            )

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
                CircleBtn(
                    onClick = { extOpen = !extOpen },
                    size = 44.dp,
                    desc = stringResource(R.string.timer_extend_desc),
                ) {
                    Ico.HourglassPlus(tint = Tok.ink)
                }
            }

            Box(
                Modifier
                    .padding(top = 132.dp)
                    .size(316.dp)
                    .align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center,
            ) {
                SheetRing(st, palette, Modifier.matchParentSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SheetClockText(st)
                    SheetSubtitle(st)
                }
            }

            SheetPhaseDots(
                st,
                palette,
                Modifier.padding(top = 30.dp).align(Alignment.CenterHorizontally),
            )

            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 34.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(34.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // R25：按用户基准图恢复三键比例 —— 左右跳段钮 56dp、中央播放 / 暂停钮 80dp，
                // 主蓝实心 + 白图标；三者中心同高、居中排布，与手势条保留底部留白。
                ControlBtn(
                    onClick = { st.prev() },
                    size = 56.dp,
                    bg = palette.accent,
                ) { Ico.SkipPrev(size = 24.dp, tint = palette.onAccent) }
                ControlBtn(
                    onClick = { haptics.click(); st.toggleTimer() },
                    size = 80.dp,
                    bg = palette.accent,
                ) {
                    SheetPlayIcon(st, palette.onAccent)
                }
                // 右侧跳过钮 = 提前结束当前段：按实际已过秒数落库后复位同段并暂停（finishEarly）；
                // 相位自然走完仍会自动进下一段。next() 保留在 core/State 供程序化调用，面板不再直连。
                ControlBtn(
                    onClick = { st.finishEarly() },
                    size = 56.dp,
                    bg = palette.accent,
                ) { Ico.SkipNext(size = 24.dp, tint = palette.onAccent) }
            }
            }
        }

        // ---- 延长浮层卡片（R25）：叠在面板右上、沙漏钮正下方，不挤占页面布局 ----
        // 条件组合：extOpen=false 即整体卸载（无残留遮罩/触点层）；点外部或选中后关闭。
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
                    .padding(top = 52.dp, end = 18.dp),
                onPick = { mins -> st.addMinutes(mins); extOpen = false },
                onCustom = { extOpen = false; customMin = 10; customOpen = true },
            )
        }
        // 自定义延长时间：底部小卡（±1 分钟步进，1..180 分钟），确定后 addMinutes。
        if (customOpen) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.24f))
                    .pointerInput(Unit) { detectTapGestures { customOpen = false } },
            )
            CustomExtendCard(
                minutes = customMin,
                onMinus = { customMin = (customMin - 1).coerceAtLeast(1) },
                onPlus = { customMin = (customMin + 1).coerceAtMost(180) },
                onCancel = { customOpen = false },
                onConfirm = { st.addMinutes(customMin); customOpen = false },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            )
        }
    }
}

/** 延长时长浮层小卡（R25）：白底圆角 + 轻投影；4 档快选 + 分隔线 + 自定义入口。 */
@Composable
private fun ExtendCard(
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit,
    onCustom: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .width(262.dp)
            .shadow(
                elevation = 18.dp, shape = shape, clip = false,
                ambientColor = SheetShadow.copy(alpha = 0.22f),
                spotColor = SheetShadow.copy(alpha = 0.10f),
            )
            .clip(shape)
            .background(Tok.card)
            .padding(vertical = 8.dp),
    ) {
        listOf(5, 10, 15, 20).forEach { mins ->
            PressableRow(
                onClick = { onPick(mins) },
                mod = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.timer_extend, mins),
                    modifier = Modifier.padding(start = 22.dp, top = 12.dp, bottom = 12.dp),
                    fontSize = Tok.body,
                    fontWeight = Tok.w500,
                    color = Tok.ink,
                    maxLines = 1,
                )
            }
        }
        Box(
            Modifier
                .padding(horizontal = 22.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(Tok.line),
        )
        PressableRow(onClick = onCustom, mod = Modifier.fillMaxWidth()) {
            Text(
                text = "±",
                modifier = Modifier.padding(start = 22.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                fontSize = 19.sp,
                fontWeight = Tok.w600,
                color = Tok.ink,
            )
            Text(
                text = stringResource(R.string.timer_extend_custom),
                fontSize = Tok.body,
                fontWeight = Tok.w500,
                color = Tok.ink,
                maxLines = 1,
            )
        }
    }
}

/** 自定义延长时间小卡：− / + 1 分钟步进 + 取消 / 确定。 */
@Composable
private fun CustomExtendCard(
    minutes: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(26.dp)
    val palette = LocalPalette.current
    Column(
        modifier
            .width(300.dp)
            .shadow(
                elevation = 18.dp, shape = shape, clip = false,
                ambientColor = SheetShadow.copy(alpha = 0.22f),
                spotColor = SheetShadow.copy(alpha = 0.10f),
            )
            .clip(shape)
            .background(Tok.card)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.timer_extend_custom),
            fontSize = 15.sp,
            fontWeight = Tok.w600,
            color = Tok.sub,
        )
        Row(
            Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            CircleBtn(onClick = onMinus, size = 44.dp, desc = stringResource(R.string.timer_extend_less)) {
                Text("−", fontSize = 22.sp, fontWeight = Tok.w600, color = Tok.ink)
            }
            Text(
                text = stringResource(R.string.common_minutes, minutes),
                fontSize = 22.sp,
                fontWeight = Tok.w800,
                color = Tok.ink,
            )
            CircleBtn(onClick = onPlus, size = 44.dp, desc = stringResource(R.string.timer_extend_more)) {
                Text("+", fontSize = 22.sp, fontWeight = Tok.w600, color = Tok.ink)
            }
        }
        Row(
            Modifier.padding(top = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PressableRow(onClick = onCancel, mod = Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.common_cancel), fontSize = Tok.body, color = Tok.sub)
                }
            }
            PressableRow(onClick = onConfirm, mod = Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.common_ok),
                        fontSize = Tok.body,
                        fontWeight = Tok.w700,
                        color = palette.accent,
                    )
                }
            }
        }
    }
}

/**
 * 环形进度纯函数：totalSec 保底 1s，进度裁剪到 [0,1]。
 * 抽出纯函数供 JVM 单测锁定（对照 BottomCluster 的 clusterNavPillVisible）。
 */
internal fun sheetRingProgress(totalSec: Int, leftSec: Int): Float {
    if (totalSec <= 0) return 0f
    return ((totalSec - leftSec).toFloat() / totalSec).coerceIn(0f, 1f)
}

/** 计时面板圆环（最小叶子）：只在此读取 timerTotalSec / timerLeftSec。 */
@Composable
private fun SheetRing(st: AppState, palette: Palette, modifier: Modifier) {
    val progress = sheetRingProgress(st.timerTotalSec, st.timerLeftSec)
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

/** 时钟文字（最小叶子）：只在此读取 timerLeftSec。 */
@Composable
private fun SheetClockText(st: AppState) {
    val palette = LocalPalette.current
    Text(
        text = LocaleHelper.clock(st.timerLeftSec),
        style = tnumStyle,
        fontSize = 58.sp,
        fontWeight = Tok.w800,
        color = palette.accent,
        maxLines = 1,
    )
}

/** 副标题（最小叶子）：运行态显示当前阶段，暂停态显示下一阶段；只读 timerPhase / timerRunning。 */
@Composable
private fun SheetSubtitle(st: AppState) {
    val text = if (st.timerRunning) {
        stringResource(phaseRes(st.phaseKind(st.timerPhase)))
    } else {
        val nextKind = st.phaseKind((st.timerPhase + 1) % PHASE_COUNT)
        stringResource(R.string.timer_sub_next, stringResource(phaseRes(nextKind)))
    }
    Text(
        text = text,
        fontSize = 17.sp,
        fontWeight = Tok.w500,
        color = Tok.sub,
        maxLines = 2,
    )
}

/** 相位分段点（最小叶子）：只在此读取 timerPhase。 */
@Composable
private fun SheetPhaseDots(st: AppState, palette: Palette, modifier: Modifier) {
    Row(
        modifier,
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
}

/** 播放 / 暂停图标（最小叶子）：只在此读取 timerRunning。 */
@Composable
private fun SheetPlayIcon(st: AppState, onAccent: Color) {
    if (st.timerRunning) Ico.Pause(size = 30.dp, tint = onAccent)
    else Ico.Play(size = 30.dp, tint = onAccent)
}

/** 相位边界触觉（隔离叶子）：持有 prevPhase 与 LaunchedEffect，主体不订阅 timerPhase / timerRunning。 */
@Composable
private fun SheetPhaseHaptics(st: AppState) {
    val haptics = rememberHaptics()
    var prevPhase by remember { mutableStateOf(st.timerPhase) }
    LaunchedEffect(st.timerPhase) {
        if (st.timerPhase != prevPhase) {
            if (st.timerRunning) haptics.tick()
            prevPhase = st.timerPhase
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

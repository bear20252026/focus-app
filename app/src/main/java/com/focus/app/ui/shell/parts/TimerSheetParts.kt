package com.focus.app.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Palette
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.components.SheetShadow
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.components.tnumStyle
private const val PHASE_COUNT = 4

/**
 * R26 计时器面板度量常量（纯数据，JVM 单测锁定）：
 * 底部三键按用户参考图实拍比例 —— 左右 56dp、中央 80dp（约 1 : 1.43）；延长浮层为右上紧凑小卡
 * （宽 216dp、行高 44dp、圆角 20dp、字 15sp），不得再出现「铺满半屏」的大卡。
 */
internal object TimerMetrics {
    const val CONTROL_SIDE_DP = 56f
    const val CONTROL_CENTER_DP = 80f
    const val CONTROL_GAP_DP = 34f
    const val CONTROL_ICON_SIDE_DP = 24f
    const val CONTROL_ICON_CENTER_DP = 32f
    const val EXTEND_CARD_WIDTH_DP = 216f
    const val EXTEND_ROW_HEIGHT_DP = 44f
    const val EXTEND_CORNER_DP = 20f
    const val EXTEND_FONT_SP = 15f
    const val EXTEND_ICON_COLUMN_DP = 20f
    const val EXTEND_CARD_MAX_HEIGHT_DP = 250f
    const val EXTEND_TOP_OFFSET_DP = 84f // 沙漏钮底(≈100dp 含状态栏)下方，不盖标题/沙漏
}

/**
 * 延长时长浮层紧凑小卡（R26 按参考图重做）：右上角 216dp 宽、圆角 20dp、轻投影；
 * 4 档快选每行 44dp（15sp，左缘 18dp）+ 分隔线 + 自定义行（± 图标占 20dp 列，垂直居中、
 * 与文字基线对齐）。总高 ≈ 5×44 + 分隔 ≈ 236dp，不遮左侧「计时器」标题与右上沙漏。
 */
@Composable
internal fun ExtendCard(
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit,
    onCustom: () -> Unit,
) {
    val shape = RoundedCornerShape(TimerMetrics.EXTEND_CORNER_DP.dp)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .width(TimerMetrics.EXTEND_CARD_WIDTH_DP.dp)
            .shadow(
                elevation = 12.dp, shape = shape, clip = false,
                ambientColor = SheetShadow.copy(alpha = 0.20f),
                spotColor = SheetShadow.copy(alpha = 0.08f),
            )
            .clip(shape)
            .background(focusTokens.card)
            .padding(vertical = 4.dp),
    ) {
        listOf(5, 10, 15, 20).forEach { mins ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(TimerMetrics.EXTEND_ROW_HEIGHT_DP.dp)
                    .clickable(interactionSource = interaction, indication = null) { onPick(mins) }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = stringResource(R.string.timer_extend, mins),
                    fontSize = TimerMetrics.EXTEND_FONT_SP.sp,
                    fontWeight = focusTokens.w500,
                    color = focusTokens.ink,
                    maxLines = 1,
                )
            }
        }
        Box(
            Modifier
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(focusTokens.line),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(TimerMetrics.EXTEND_ROW_HEIGHT_DP.dp)
                .clickable(interactionSource = interaction, indication = null, onClick = onCustom)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(TimerMetrics.EXTEND_ICON_COLUMN_DP.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = "±",
                    fontSize = 18.sp,
                    fontWeight = focusTokens.w600,
                    color = focusTokens.ink,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.timer_extend_custom),
                fontSize = TimerMetrics.EXTEND_FONT_SP.sp,
                fontWeight = focusTokens.w500,
                color = focusTokens.ink,
                maxLines = 1,
            )
        }
    }
}

/** 自定义延长时间小卡：− / + 1 分钟步进 + 取消 / 确定。 */
@Composable
internal fun CustomExtendCard(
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
            .background(focusTokens.card)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.timer_extend_custom),
            fontSize = 15.sp,
            fontWeight = focusTokens.w600,
            color = focusTokens.sub,
        )
        Row(
            Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            CircleBtn(onClick = onMinus, size = 44.dp, desc = stringResource(R.string.timer_extend_less)) {
                Text("−", fontSize = 22.sp, fontWeight = focusTokens.w600, color = focusTokens.ink)
            }
            Text(
                text = stringResource(R.string.common_minutes, minutes),
                fontSize = 22.sp,
                fontWeight = focusTokens.w800,
                color = focusTokens.ink,
            )
            CircleBtn(onClick = onPlus, size = 44.dp, desc = stringResource(R.string.timer_extend_more)) {
                Text("+", fontSize = 22.sp, fontWeight = focusTokens.w600, color = focusTokens.ink)
            }
        }
        Row(
            Modifier.padding(top = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PressableRow(onClick = onCancel, mod = Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.common_cancel), fontSize = focusTokens.body, color = focusTokens.sub)
                }
            }
            PressableRow(onClick = onConfirm, mod = Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.common_ok),
                        fontSize = focusTokens.body,
                        fontWeight = focusTokens.w700,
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
internal fun SheetRing(st: AppState, palette: Palette, modifier: Modifier) {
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
internal fun SheetClockText(st: AppState) {
    val palette = LocalPalette.current
    Text(
        text = LocaleHelper.clock(st.timerLeftSec),
        style = tnumStyle,
        fontSize = 58.sp,
        fontWeight = focusTokens.w800,
        color = palette.accent,
        maxLines = 1,
    )
}

/** 副标题（最小叶子）：运行态显示当前阶段，暂停态显示下一阶段；只读 timerPhase / timerRunning。 */
@Composable
internal fun SheetSubtitle(st: AppState) {
    val text = if (st.timerRunning) {
        stringResource(phaseRes(st.phaseKind(st.timerPhase)))
    } else {
        val nextKind = st.phaseKind((st.timerPhase + 1) % PHASE_COUNT)
        stringResource(R.string.timer_sub_next, stringResource(phaseRes(nextKind)))
    }
    Text(
        text = text,
        fontSize = 17.sp,
        fontWeight = focusTokens.w500,
        color = focusTokens.sub,
        maxLines = 2,
    )
}

/** 相位分段点（最小叶子）：只在此读取 timerPhase。 */
@Composable
internal fun SheetPhaseDots(st: AppState, palette: Palette, modifier: Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        repeat(PHASE_COUNT) { i ->
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (i == st.timerPhase) palette.accent else focusTokens.line),
            )
        }
    }
}

/** 播放 / 暂停图标（最小叶子）：只在此读取 timerRunning。 */
@Composable
internal fun SheetPlayIcon(st: AppState, onAccent: Color) {
    if (st.timerRunning) Ico.Pause(size = TimerMetrics.CONTROL_ICON_CENTER_DP.dp, tint = onAccent)
    else Ico.Play(size = TimerMetrics.CONTROL_ICON_CENTER_DP.dp, tint = onAccent)
}

/** 相位边界触觉（隔离叶子）：持有 prevPhase 与 LaunchedEffect，主体不订阅 timerPhase / timerRunning。 */
@Composable
internal fun SheetPhaseHaptics(st: AppState) {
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

/** 圆形控制钮（R26 修正）：必须用「外框固定 size + 实心圆 + 图标居中」自己画圆。
 *  原实现借 CircleBtn -> GlassSurface：GlassSurface 的 Box 是 wrap-content（matchParentSize 子件不参与测量），
 *  蓝底圆实际只有图标大小（≈24–30dp），导致 56/80dp 被静默缩成小圆。 */
@Composable
internal fun ControlBtn(
    onClick: () -> Unit,
    size: Dp,
    bg: Color,
    desc: String? = null,
    icon: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .semantics { if (desc != null) contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

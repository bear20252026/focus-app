package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Lang
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Record
import com.focus.app.core.Tok
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassState
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.a11y
import com.focus.app.ui.common.rememberHaptics
import kotlinx.coroutines.launch
import com.focus.app.ui.common.WheelCycle
import com.focus.app.ui.common.tnumStyle
import androidx.compose.foundation.gestures.detectHorizontalDragGestures

/**
 * 「添加活动」页展示子件与纯派生 helper（从 [AddActivity.kt] 机械拆分，行为等价）。
 * 组件内既有的 remember / rememberLazyListState / LaunchedEffect 仍留在各自原函数体内，
 * 未上提到调用方；页面级状态（workRows、bridge 桥接值）仍在 [ActivityAddScreen] /
 * [AddActivityPopups] 内。
 */

@Composable
internal fun SectionLabel(text: String) {
    Text(text, fontSize = Tok.fsSub, fontWeight = Tok.w500, color = Tok.sub,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 10.dp))
}

/** 类型圆环：蓝色描边 58dp，内白 48dp，居中类型图标。 */
@Composable
internal fun KindRing(kind: String) {
    Box(Modifier.size(Tok.capRing).clip(CircleShape)
        .border(4.dp, LocalPalette.current.accent, CircleShape),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(Tok.capInner).clip(CircleShape).background(Tok.card),
            contentAlignment = Alignment.Center) {
            if (kind == Record.KIND_FOCUS) Ico.Lamp(size = 26.dp, tint = Tok.ink)
            else Ico.Coffee(size = 24.dp, tint = Tok.ink)
        }
    }
}

/** 日期行：标签灰字居左，日期单行右对齐占满弹性宽度，时间在浅灰胶囊内；激活态胶囊文字变蓝。 */
@Composable
internal fun DateRow(label: String, lang: Lang, ms: Long, active: Boolean, chipDescRes: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = Tok.body, color = Tok.sub, maxLines = 1, softWrap = false)
        Text(LocaleHelper.yearMonthDay(lang, ms), fontSize = Tok.body,
            color = Tok.sub, modifier = Modifier.weight(1f), textAlign = TextAlign.End,
            maxLines = 1, softWrap = false)
        Box(
            Modifier.padding(start = 14.dp).clip(RoundedCornerShape(50)).background(Tok.chipBg)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null, onClick = onClick)
                .a11y(chipDescRes)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            Text(clockText(ms), style = tnumStyle, fontSize = Tok.body, fontWeight = Tok.w500,
                color = if (active) LocalPalette.current.accent else Tok.ink,
                maxLines = 1, softWrap = false)
        }
    }
}

/** 时间线草稿：左刻度 + 蓝色时长条 + 左下红点 + 红色细线到底；条可横向拖拽。 */
@Composable
internal fun TimelineDraft(startMs: Long, endMs: Long, kind: String, onDrag: (Float) -> Unit) {
    val palette = LocalPalette.current
    val durMin = ((endMs - startMs) / 60_000f).coerceAtLeast(1f)
    // 条长随时长温和变化：5 分钟 0.64，20 分钟 0.91，25 分钟满幅；避免短条文字溢出。
    val widthFraction = 0.55f + 0.45f * (durMin / 25f).coerceIn(0f, 1f)

    Column(Modifier.fillMaxWidth().height(300.dp)) {
        Text(LocaleHelper.hourLabel(11), style = tnumStyle, fontSize = 12.sp, color = Tok.muted,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp))
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(LocaleHelper.hourLabel(12), style = tnumStyle, fontSize = 12.sp, color = Tok.muted,
                modifier = Modifier.width(44.dp))
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier.fillMaxWidth(widthFraction).height(30.dp)
                        .clip(RoundedCornerShape(14.dp)).background(palette.accent)
                        .pointerInput(Unit) { detectHorizontalDragGestures { _, dx -> onDrag(dx) } },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 12.dp)) {
                        if (kind == Record.KIND_FOCUS) Ico.Lamp(size = 16.dp, tint = Color.White)
                        else Ico.Coffee(size = 15.dp, tint = Color.White)
                        Text(barLabel(startMs, endMs, durMin.toInt()),
                            style = tnumStyle,
                            fontSize = 13.sp, fontWeight = Tok.w500, color = Color.White)
                    }
                }
                // 红点 + 红线（位于长条下方，留缝）
                Box(Modifier.padding(top = 12.dp).fillMaxWidth()) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Tok.danger))
                    Box(Modifier.padding(start = 7.dp).height(1.dp).fillMaxWidth()
                        .background(Tok.danger.copy(alpha = 0.7f)))
                }
            }
        }
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(LocaleHelper.hourLabel(13), style = tnumStyle, fontSize = 12.sp, color = Tok.muted,
                modifier = Modifier.width(44.dp))
            Box(Modifier.height(1.dp).weight(1f).background(Tok.hair))
        }
    }
}

/** 双列循环滚轮（小时 0–23 / 分钟 0–59，首尾相接闭环）：选中行铺满浅灰胶囊，上下渐隐变小。 */
@Composable
internal fun TimeWheel(current: Long, onPick: (Long) -> Unit, modifier: Modifier = Modifier) {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = current }
    val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
    val minute = cal.get(java.util.Calendar.MINUTE)

    // 滚轮底板：中档玻璃 + 卡片白底（气泡底板档）；R25 起宽度铺满内容网格（左右 18dp 与
    // 「开始/结束时间」行同缘），两列等宽、行高 40dp 与居中选中带一致、上下渐隐遮罩。
    GlassSurface(
        modifier = modifier.fillMaxWidth().padding(horizontal = Tok.screenPadH).height(WheelCardH)
            .a11y(R.string.act_add_wheel_desc),
        shape = RoundedCornerShape(26.dp),
        role = GlassRole.Capsule,
        base = Color.Transparent,
    ) {
        Box(
            Modifier.align(Alignment.Center).padding(horizontal = 12.dp).fillMaxWidth()
                .height(WheelRowH)
                .clip(RoundedCornerShape(14.dp)).background(Tok.panelDeep),
        )
        Row(Modifier.fillMaxWidth().height(WheelCardH)) {
            WheelColumn(Modifier.weight(1f), 24, hour) { h ->
                cal.set(java.util.Calendar.HOUR_OF_DAY, h); onPick(cal.timeInMillis)
            }
            WheelColumn(Modifier.weight(1f), 60, minute) { m ->
                cal.set(java.util.Calendar.MINUTE, m); onPick(cal.timeInMillis)
            }
        }
        // 上下渐隐遮罩：把滚出中间的条目淡出，避免硬边。
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(WheelFadeH)
                .background(Brush.verticalGradient(listOf(Tok.card, Tok.card.copy(alpha = 0f)))),
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(WheelFadeH)
                .background(Brush.verticalGradient(listOf(Tok.card.copy(alpha = 0f), Tok.card))),
        )
    }
}

private val WheelCardH = 150.dp
private val WheelRowH = 40.dp
private val WheelFadeH = 46.dp

/**
 * 单列循环滚轮：列表 = 真实值重复 WheelCycle.LOOPS 圈，索引经 WheelCycle 映射回 0 until count；
 * 居中项 = firstVisibleItemIndex（contentPadding 上下对称）；点击任意项动画居中；停止后回写真实值。
 */
@Composable
private fun WheelColumn(modifier: Modifier = Modifier, count: Int, current: Int, onPick: (Int) -> Unit) {
    val total = WheelCycle.total(count)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = WheelCycle.anchor(count, current))
    val wheelHaptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    LaunchedEffect(current) {
        if (WheelCycle.valueAt(state.firstVisibleItemIndex, count) != current) {
            state.scrollToItem(WheelCycle.anchor(count, current))
        }
    }
    LaunchedEffect(state.isScrollInProgress) {
        if (!state.isScrollInProgress) {
            val v = WheelCycle.valueAt(state.firstVisibleItemIndex, count)
            if (v != current) {
                wheelHaptics.tick()
                onPick(v)
            }
        }
    }
    LazyColumn(
        modifier, state = state,
        flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(vertical = (WheelCardH - WheelRowH) / 2),
    ) {
        items(total) { i ->
            val v = WheelCycle.valueAt(i, count)
            val center = state.firstVisibleItemIndex
            val dist = kotlin.math.abs(i - center)
            Box(
                Modifier.fillMaxWidth().height(WheelRowH)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        scope.launch { state.animateScrollToItem(i) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "%02d".format(v), style = tnumStyle, fontSize = 20.sp,
                    color = if (dist == 0) Tok.ink else Tok.faint,
                    fontWeight = if (dist == 0) Tok.w600 else Tok.w400,
                    modifier = Modifier.alpha(when (dist) { 0 -> 1f; 1 -> 0.55f; else -> 0.3f }),
                )
            }
        }
    }
}

@Composable
internal fun MenuOption(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .clickable(interactionSource = remember { MutableInteractionSource() },
            indication = null, onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 13.dp)) {
        Text(label, fontSize = Tok.body, color = Tok.ink)
    }
}

/** 保存钮：46 圆、accent 实心 + 玻璃轻档高光，白色对勾。 */
@Composable
internal fun SaveCheckBtn(onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(Modifier.size(Tok.btnSize).clip(CircleShape)
        .clickable(interactionSource = remember { MutableInteractionSource() },
            indication = null, onClick = onClick),
        contentAlignment = Alignment.Center) {
        GlassSurface(shape = RoundedCornerShape(999.dp), role = GlassRole.SmallButton,
            base = palette.accent, state = GlassState.Selected) {
            Ico.Check(size = 24.dp, tint = palette.onAccent)
        }
    }
}

// ---------------- 纯派生 ----------------

/** 类型默认时长（分钟）：Focus 25；短休 / 长休取设置项。 */
internal fun defaultMinutes(kind: String, st: AppState): Int = when (kind) {
    Record.KIND_SHORT -> st.shortBreakMin
    Record.KIND_LONG -> st.longBreakMin
    else -> 25
}

@Composable
internal fun kindName(kind: String): String = when (kind) {
    Record.KIND_SHORT -> stringResource(R.string.act_add_kind_short)
    Record.KIND_LONG -> stringResource(R.string.act_add_kind_long)
    else -> stringResource(R.string.act_add_kind_focus)
}

private fun clockText(ms: Long): String {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = ms
    return "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
}

private fun barLabel(startMs: Long, endMs: Long, durMin: Int): String {
    val end = if (durMin <= 6) clockText(endMs) else "…"
    return "${clockText(startMs)}–$end (%02d:00)".format(durMin)
}

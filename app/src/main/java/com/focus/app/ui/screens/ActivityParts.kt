package com.focus.app.ui.screens

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.ActSheet
import com.focus.app.core.AppState
import com.focus.app.core.Route
import com.focus.app.core.DayInfo
import com.focus.app.core.Record
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Motion
import com.focus.app.core.TimelineSegment
import com.focus.app.core.Tok
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.SectionHead
import com.focus.app.ui.common.enterFloat
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.tnumStyle

private const val DAY_MS = 86_400_000L

private val WeekdayRes = listOf(R.string.act_week_sun, R.string.act_week_mon, R.string.act_week_tue,
    R.string.act_week_wed, R.string.act_week_thu, R.string.act_week_fri, R.string.act_week_sat)

internal fun weekdayAt(base: DayInfo, index: Int): Int = ((base.weekdayIndex - index) % 7 + 7) % 7

/**
 * 本周日期条：正序 周日 → 周六（下标 0 = 周日 … 6 = 周六），今天落在其真实星期位。
 * 选中日为主题色实心圆 + 白字；过去日浅灰 [Tok.muted]，未来日更浅 [Tok.faint]，未来日可点不禁用。
 * 七格 weight 等分、两端跟随屏幕安全边距，不横向裁切。
 *
 * 选中日期尚未进 [AppState]：`selectedMs` 为局部内存态，切换只在当前屏生效，跨屏 / 重启不保持。
 */
@Composable
internal fun WeekStrip(st: AppState) {
    val palette = LocalPalette.current
    val haptics = rememberHaptics()
    val base = st.nowDate
    var selectedMs by remember { mutableStateOf(base.ms) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(7) { w ->
            val offset = w - base.weekdayIndex // w=0 周日；offset 0 = 今天，负 = 本周过去，正 = 未来
            val dayMs = base.ms + offset * DAY_MS
            val dayNum = LocaleHelper.isoDate(dayMs).substring(8, 10).toInt()
            val isSelected = dayMs == selectedMs
            val dayColor = when {
                isSelected -> palette.onAccent
                offset > 0 -> Tok.muted   // 未来日更浅
                else -> Tok.faint         // 过去日稍深
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp)
                    .clickable {
                        selectedMs = dayMs
                        haptics.tick()
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(WeekdayRes[w]), fontSize = 11.sp,
                    color = if (isSelected) Tok.sub else Tok.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 4.dp).size(34.dp).clip(CircleShape)
                    .background(if (isSelected) palette.accent else Color.Transparent), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.act_day_fmt, dayNum), style = tnumStyle, fontSize = 13.sp,
                        fontWeight = Tok.w600, color = dayColor)
                }
            }
        }
    }
}

@Composable
internal fun GoalCard(st: AppState) {
    // 每日目标：进度按「今日」focus 时段数 / 目标值派生；数字来自真实记录，不写死。
    val todayCount = st.summaryOf(st.nowDate).focus.count
    Card(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
        SectionHead(icon = { Ico.Star(tint = LocalPalette.current.accent) }, title = stringResource(R.string.act_daily_goal))
        val pct = minOf(1f, todayCount.toFloat() / st.goal.coerceAtLeast(1))
        val anim by animateFloatAsState(pct, tween(Motion.tabInMs, easing = Motion.tabIn))
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(190.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
                    val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
                    val style = Stroke(stroke, cap = StrokeCap.Round)
                    drawArc(Tok.goalTrack, 0f, 360f, false, topLeft, arcSize, style = style)
                    if (anim > 0f) drawArc(Tok.goalArc, -90f, anim * 360f, false, topLeft, arcSize, style = style)
                }
                // 内圆纯白空心：不填淡橙饼，仅保留外圈橙弧描边 + 中心橙色数字。
                // padding 15dp → 内圆 160dp（半径 80 < 环内沿 81dp：190dp 盒、14dp 描边），露出完整 14dp 环带。
                Box(Modifier.matchParentSize().padding(15.dp).clip(CircleShape).background(Tok.card),
                    contentAlignment = Alignment.Center) {
                    Text(todayCount.toString(), style = tnumStyle, fontSize = 44.sp, fontWeight = Tok.w700, color = Tok.goalNum)
                }
            }
        }
    }
}

@Composable
internal fun SummaryCard(st: AppState) {
    val ctx = LocalContext.current
    // 概要卡按「今天」聚合：Focus 时段 / 专注时间均来自当日真实记录（st.summaryOf）。
    val summary = st.summaryOf(st.nowDate)
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Pie(tint = LocalPalette.current.accent) }, title = stringResource(R.string.act_summary),
            trailing = { Chevron(color = Tok.faint, size = 14.dp) })
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            SummaryStat(Modifier.weight(1f), stringResource(R.string.act_stat_focus_session),
                summary.focus.count.toString(), summary.focus.count > 0)
            SummaryStat(Modifier.weight(1f), stringResource(R.string.act_stat_focus_time),
                LocaleHelper.durationMin(ctx, summary.focusMinutes), summary.focusMinutes > 0)
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
            SummaryStat(Modifier.weight(1f), stringResource(R.string.timer_phase_short),
                summary.short.count.toString(), summary.short.count > 0)
            SummaryStat(Modifier.weight(1f), stringResource(R.string.timer_phase_long),
                summary.long.count.toString(), summary.long.count > 0)
        }
    }
}

@Composable
private fun RowScope.SummaryStat(mod: Modifier, label: String, value: String, showUp: Boolean) {
    Column(mod, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 12.sp, color = Tok.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = tnumStyle, fontSize = 20.sp, fontWeight = Tok.w700, color = Tok.ink)
            if (showUp) Text(stringResource(R.string.act_trend_up), fontSize = 14.sp, color = Tok.up,
                modifier = Modifier.padding(start = 4.dp))
        }
    }
}

/**
 * 卡片顺序移动（纯函数，供 JVM 单测锁定）：把下标 [index] 的卡片沿 [dir]（-1 上移 / +1 下移）
 * 交换到合法位置；越界钳制，顺序不变时返回原表。
 */
internal fun actMove(order: List<String>, index: Int, dir: Int): List<String> {
    if (order.isEmpty()) return order
    val from = index.coerceIn(0, order.lastIndex)
    val to = (from + dir).coerceIn(0, order.lastIndex)
    if (from == to) return order
    val m = order.toMutableList()
    val item = m.removeAt(from)
    m.add(to, item)
    return m
}

/**
 * R25 柱图纵轴刻度（纯函数，供 JVM 单测锁定）：按真实最大值取 1/2/5/10/15/20/30/60… 步长，
 * 使纵轴最多 4 格且顶格 ≥ 最大值；0 / 空数据给 [1, 0]。返回由顶到低的刻度值。
 */
internal fun chartAxisTicks(maxValue: Int): List<Int> {
    if (maxValue <= 0) return listOf(1, 0)
    val steps = intArrayOf(1, 2, 5, 10, 15, 20, 30, 60, 120, 240, 480, 720, 1440)
    val step = steps.firstOrNull { (maxValue + it - 1) / it <= 4 } ?: ((maxValue + 3) / 4)
    val top = ((maxValue + step - 1) / step) * step
    return (top downTo 0 step step).toList()
}

/** 柱宽自适应决策（纯函数，供 JVM 单测锁定）：7 天 24dp；10 天 16dp；本月（28–31 根）弹性细柱 ≤8dp。 */
internal fun barWidthMode(bucketCount: Int): Int = when {
    bucketCount <= 7 -> 0
    bucketCount <= 10 -> 1
    else -> 2
}

/** 横轴标签是否显示：7 天 / 10 天全显；本月稀疏（首、尾、每 5 天）避免挤成一团。 */
internal fun barLabelVisible(bucketCount: Int, index: Int): Boolean =
    bucketCount <= 10 || index == 0 || index == bucketCount - 1 || (index + 1) % 5 == 0

@Composable
internal fun BarCol(mod: Modifier, label: String, v: Int, maxW: Int, index: Int, bucketCount: Int = 7) {
    val palette = LocalPalette.current
    val anim = enterFloat(0f, 1f, delayMs = (index * 30).coerceAtMost(240))
    val barHeight = maxOf(4.dp, (v.toFloat() / maxW * 88f).dp * anim)
    val barMod = when (barWidthMode(bucketCount)) {
        0 -> Modifier.width(24.dp)
        1 -> Modifier.fillMaxWidth().widthIn(max = 16.dp)
        else -> Modifier.fillMaxWidth(0.72f).widthIn(max = 8.dp)
    }
    Column(mod, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
        Box(barMod.height(barHeight)
            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
            .background(palette.accent.copy(alpha = if (v == 0) 0.2f else 1f)))
        Text(if (barLabelVisible(bucketCount, index)) label else "", fontSize = 11.sp, color = Tok.sub,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun ActivityTimelineCard(st: AppState) {
    val palette = LocalPalette.current
    val segs = st.timelineToday()
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Calendar(tint = palette.accent) }, title = stringResource(R.string.act_timeline),
            trailing = { AllTrailing(st) })
        if (segs.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.act_timeline_empty), fontSize = Tok.body, color = Tok.sub)
            }
        } else segs.forEach { TimelineRow(it) }
    }
}

@Composable
private fun TimelineRow(seg: TimelineSegment) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.padding(top = 8.dp).size(10.dp).clip(CircleShape).background(palette.accent))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(kindLabel(seg), fontSize = 17.sp, fontWeight = Tok.w600, color = palette.accent,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.act_time_range, clockMin(seg.startMin), clockMin(seg.endMin)),
                    style = tnumStyle, fontSize = Tok.fsSub, color = Tok.sub)
            }
            Text(durationText(LocalContext.current, seg.sec), style = tnumStyle, fontSize = 24.sp, fontWeight = Tok.w700, color = Tok.ink,
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun kindLabel(seg: TimelineSegment): String = when (seg.kind) {
    Record.KIND_SHORT -> stringResource(R.string.timer_phase_short)
    Record.KIND_LONG -> stringResource(R.string.timer_phase_long)
    Record.KIND_READING -> seg.label ?: stringResource(R.string.dash_label_reading)
    else -> stringResource(R.string.act_focus_session_label)
}

@Composable
private fun durationText(ctx: Context, sec: Int): String {
    val min = sec / 60
    val remain = sec % 60
    return when {
        min > 0 && remain > 0 -> stringResource(R.string.act_duration_fmt, min, remain)
        min > 0 -> LocaleHelper.durationMin(ctx, min)
        else -> pluralStringResource(R.plurals.act_plural_second, sec, sec)
    }
}

@Composable
internal fun sessionMinLine(ctx: Context, sessions: Int, minutes: Int): String =
    stringResource(R.string.act_summary_line,
        pluralStringResource(R.plurals.act_focus_sessions, sessions, sessions),
        LocaleHelper.durationMin(ctx, minutes))

@Composable
internal fun AllTrailing(st: AppState) {
    PressableRow(onClick = { st.push(Route.YearOverview) }) {
        Text(stringResource(R.string.common_all), fontSize = Tok.body, color = Tok.faint)
        Chevron(color = Tok.faint, size = 14.dp)
    }
}

@Composable
internal fun BottomPills(st: AppState) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
        PillBtn(ghost = false, onClick = { st.openActSheet(ActSheet.SHARE) }) {
            Text(stringResource(R.string.act_share), fontSize = 18.sp, fontWeight = Tok.w600,
                color = LocalPalette.current.onAccent)
        }
    }
}

@Composable
private fun PillBtn(ghost: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(999.dp))
        .background(if (ghost) Color.Transparent else if (pressed) palette.accentDark else palette.accent)
        .then(if (ghost) Modifier.border(1.dp, Tok.stroke, RoundedCornerShape(999.dp)) else Modifier)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { content() }
}

private fun clockMin(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

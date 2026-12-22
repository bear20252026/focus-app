package com.focus.app.ui.feature.activity

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.DayInfo
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Summary
import com.focus.app.core.TimelineSegment
import com.focus.app.ui.components.Card
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.GoalRing
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.components.SectionHead
import com.focus.app.ui.components.WeekdayFamily
import com.focus.app.ui.components.enterFloat
import com.focus.app.ui.components.clockMinOfDay
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.components.weekdayRes
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.theme.focusTokens
import java.time.ZoneId
import java.util.Calendar

private const val DAY_MS = 86_400_000L

internal fun weekdayAt(base: DayInfo, index: Int): Int = ((base.weekdayIndex - index) % 7 + 7) % 7

/** R27 活动页比例（对照设计稿 1170×2532：圆环约屏宽 38%、更细环带、更小中心字；日期列 42×76dp 白色胶囊）。 */
internal object ActivityMetrics {
    const val RING_DP = com.focus.app.ui.theme.FocusSpacing.GOAL_RING_DP
    const val RING_STROKE_DP = com.focus.app.ui.theme.FocusSpacing.GOAL_RING_STROKE_DP
    const val RING_INNER_PAD_DP = 12f
    const val RING_NUM_SP = com.focus.app.ui.theme.FocusSpacing.GOAL_RING_NUM_SP
    const val WEEK_COL_W_DP = 42f
    const val WEEK_COL_H_DP = 76f
    const val WEEK_GAP_DP = 10f
    const val WEEK_CIRCLE_DP = 36f
    const val WEEK_RADIUS_DP = 16f
    const val PAST_DAYS = 30
    const val FUTURE_DAYS = 6
    const val INITIAL_SHOW_PAST = 4
}

/** 由任意毫秒构造 [DayInfo]（活动页日期条选择历史日期后供 summaryOf 聚合）。 */
internal fun dayInfoAt(ms: Long, zone: ZoneId): DayInfo {
    val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone(zone)).apply { timeInMillis = ms }
    return DayInfo(
        ms = ms,
        iso = LocaleHelper.isoDate(ms, zone),
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH) + 1,
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
        weekdayIndex = cal.get(Calendar.DAY_OF_WEEK) - 1,
    )
}

/** 目标达成纯判定：目标值为正且当日专注时段数达到目标。供卡片态与单测共用。 */
internal fun goalAchieved(count: Int, goal: Int): Boolean = goal > 0 && count >= goal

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

/**
 * R27 日期条：横向可滚/fling（今天前 30 天 ~ 今天后 6 天），初始定位今天为左起第 5 列。
 * 选中态经 [onSelect] 上送毫秒，与目标卡 / 概要卡 / 标题实时联动。
 */
@Composable
internal fun WeekStrip(
    selectedMs: Long?,
    nowMs: Long,
    nowIso: String,
    zone: ZoneId,
    onSelect: (Long) -> Unit,
) {
    val haptics = rememberHaptics()
    val todayIndex = ActivityMetrics.PAST_DAYS
    val total = ActivityMetrics.PAST_DAYS + 1 + ActivityMetrics.FUTURE_DAYS
    val selectedIso = LocaleHelper.isoDate(selectedMs ?: nowMs, zone)
    val density = LocalDensity.current
    val initialPx = with(density) {
        (((ActivityMetrics.WEEK_COL_W_DP + ActivityMetrics.WEEK_GAP_DP) *
            (ActivityMetrics.PAST_DAYS - ActivityMetrics.INITIAL_SHOW_PAST))).dp.roundToPx()
    }
    val scroll = rememberScrollState(initial = initialPx)
    val shape = RoundedCornerShape(ActivityMetrics.WEEK_RADIUS_DP.dp)

    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(ActivityMetrics.WEEK_GAP_DP.dp),
    ) {
        for (i in 0 until total) {
            val offset = i - todayIndex
            val dayMs = nowMs + offset * DAY_MS
            val iso = LocaleHelper.isoDate(dayMs, zone)
            val isFuture = iso > nowIso
            val isSelected = iso == selectedIso
            val isToday = iso == nowIso
            val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone(zone)).apply { timeInMillis = dayMs }
            val dayNum = cal.get(Calendar.DAY_OF_MONTH)
            val wd = cal.get(Calendar.DAY_OF_WEEK) - 1
            val wdLabel = stringResource(weekdayRes(WeekdayFamily.Act, wd))
            val dayLabel = stringResource(R.string.act_day_fmt, dayNum)
            val interaction = remember(i) { MutableInteractionSource() }
            val bg = when {
                isSelected -> focusTokens.card
                isFuture -> Color.Transparent
                else -> focusTokens.weekPillPast
            }
            Column(
                Modifier
                    .width(ActivityMetrics.WEEK_COL_W_DP.dp)
                    .height(ActivityMetrics.WEEK_COL_H_DP.dp)
                    .then(if (isSelected) Modifier.shadow(2.dp, shape, clip = false) else Modifier)
                    .clip(shape)
                    .background(bg)
                    .semantics {
                        contentDescription = wdLabel + " " + dayLabel
                        testTag = "week_strip_day"
                        selected = isSelected
                        if (isFuture) disabled()
                    }
                    .clickable(
                        enabled = !isFuture,
                        interactionSource = interaction,
                        indication = null,
                    ) {
                        onSelect(dayMs)
                        haptics.tick()
                    }
                    .padding(top = 10.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    wdLabel, fontSize = 11.sp,
                    fontWeight = if (isSelected) focusTokens.w600 else focusTokens.w400,
                    color = when {
                        isFuture -> focusTokens.faint
                        isSelected -> focusTokens.ink
                        else -> focusTokens.sub
                    },
                    maxLines = 1,
                )
                Box(
                    Modifier.padding(top = 6.dp).size(ActivityMetrics.WEEK_CIRCLE_DP.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) LocalPalette.current.accent else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        dayLabel, style = tnumStyle, fontSize = 14.sp,
                        fontWeight = focusTokens.w600,
                        color = when {
                            isSelected -> LocalPalette.current.onAccent
                            isFuture -> focusTokens.faint
                            isToday -> LocalPalette.current.accent
                            else -> focusTokens.ink
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GoalCard(dayCount: Int, goal: Int, isToday: Boolean) {
    val palette = LocalPalette.current
    val ringDesc = stringResource(R.string.act_goal_ring_desc)
    val arcColor = if (isToday) focusTokens.goalArc else palette.accent
    val trackColor = if (isToday) focusTokens.goalTrack else palette.accent.copy(alpha = 0.28f)
    val numColor = if (isToday) focusTokens.goalNum else palette.accent
    Card(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
        SectionHead(icon = { Ico.Star(tint = LocalPalette.current.accent) }, title = stringResource(R.string.act_daily_goal))
        val pct = minOf(1f, dayCount.toFloat() / goal.coerceAtLeast(1))
        val anim by animateFloatAsState(pct, tween(Motion.tabInMs, easing = Motion.tabIn))
        val achieved = goalAchieved(dayCount, goal)
        val goalHaptics = rememberHaptics()
        LaunchedEffect(achieved) {
            if (achieved) goalHaptics.tick()
        }
        Box(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            GoalRing(
                progress = anim,
                modifier = Modifier
                    .size(ActivityMetrics.RING_DP.dp)
                    .then(
                        if (achieved)
                            Modifier.shadow(18.dp, CircleShape, clip = false,
                                ambientColor = palette.accent.copy(alpha = 0.35f),
                                spotColor = palette.accent.copy(alpha = 0.45f))
                        else Modifier
                    ),
                trackColor = trackColor,
                arcColor = arcColor,
                strokeDp = ActivityMetrics.RING_STROKE_DP,
                innerPadDp = ActivityMetrics.RING_INNER_PAD_DP,
                ringDescription = ringDesc,
            ) {
                Text(
                    dayCount.toString(), style = tnumStyle,
                    fontSize = ActivityMetrics.RING_NUM_SP.sp,
                    fontWeight = focusTokens.w700, color = numColor,
                )
            }
        }
    }
}

@Composable
internal fun SummaryCard(summary: Summary, prevSummary: Summary) {
    val ctx = LocalContext.current
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Clipboard(size = 20.dp, tint = LocalPalette.current.accent) }, title = stringResource(R.string.act_summary))
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            SummaryStat(Modifier.weight(1f), stringResource(R.string.act_stat_focus_session),
                summary.focus.count.toString(), summary.focus.count.compareTo(prevSummary.focus.count))
            SummaryStat(Modifier.weight(1f), stringResource(R.string.act_stat_focus_time),
                LocaleHelper.durationMin(ctx, summary.focusMinutes), summary.focusMinutes.compareTo(prevSummary.focusMinutes))
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            SummaryStat(Modifier.weight(1f), stringResource(R.string.timer_phase_short),
                summary.short.count.toString(), summary.short.count.compareTo(prevSummary.short.count))
            SummaryStat(Modifier.weight(1f), stringResource(R.string.timer_phase_long),
                summary.long.count.toString(), summary.long.count.compareTo(prevSummary.long.count))
        }
    }
}

@Composable
private fun RowScope.SummaryStat(mod: Modifier, label: String, value: String, trend: Int) {
    Column(mod, horizontalAlignment = Alignment.Start) {
        Text(label, fontSize = 13.sp, color = focusTokens.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = tnumStyle, fontSize = 22.sp, fontWeight = focusTokens.w700, color = focusTokens.ink)
            when {
                trend > 0 -> Ico.ChevronsUp(size = 16.dp, tint = focusTokens.up,
                    desc = stringResource(R.string.act_trend_up_desc))
                trend < 0 -> Ico.ChevronsDown(size = 16.dp, tint = focusTokens.danger,
                    desc = stringResource(R.string.act_trend_down_desc))
                else -> Ico.TrendFlat(size = 16.dp, tint = focusTokens.muted,
                    desc = stringResource(R.string.act_trend_flat_desc))
            }
        }
    }
}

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
        Text(if (barLabelVisible(bucketCount, index)) label else "", fontSize = 11.sp, color = focusTokens.sub,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun ActivityTimelineCard(timeline: List<TimelineSegment>, onOpenAll: () -> Unit) {
    val palette = LocalPalette.current
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Calendar(tint = palette.accent) }, title = stringResource(R.string.act_timeline),
            trailing = { AllTrailing(onOpenAll) })
        if (timeline.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.act_timeline_empty), fontSize = focusTokens.body, color = focusTokens.sub)
            }
        } else timeline.forEach { TimelineRow(it) }
    }
}

@Composable
private fun TimelineRow(seg: TimelineSegment) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.padding(top = 8.dp).size(10.dp).clip(CircleShape).background(palette.accent))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(kindLabel(seg), fontSize = 17.sp, fontWeight = focusTokens.w600, color = palette.accent,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.act_time_range, clockMinOfDay(seg.startMin), clockMinOfDay(seg.endMin)),
                    style = tnumStyle, fontSize = focusTokens.fsSub, color = focusTokens.sub)
            }
            Text(durationText(LocalContext.current, seg.sec), style = tnumStyle, fontSize = 24.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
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
internal fun AllTrailing(onOpenAll: () -> Unit) {
    PressableRow(onClick = onOpenAll) {
        Text(stringResource(R.string.common_all), fontSize = focusTokens.body, color = focusTokens.faint)
        Chevron(color = focusTokens.faint, size = 14.dp)
    }
}

package com.focus.app.ui.feature.activity

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.DateRange
import com.focus.app.core.DayBucket
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Summary
import com.focus.app.core.Task
import com.focus.app.core.isoToMs
import com.focus.app.core.isoWeekdayIndex
import com.focus.app.core.toCore
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.components.Card
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.FocusSegmentedControl
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.components.SectionHead
import com.focus.app.ui.components.WeekdayFamily
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.components.weekdayRes
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.theme.focusTokens
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/** 活动卡片渲染上下文：由 [ActivityUiState] 派生核心记录 / 任务与动作，屏幕与子卡共用。 */
internal class ActCardContext(
    val state: ActivityUiState,
    val onAction: (ActivityAction) -> Unit,
) {
    val coreRecords: List<Record> = state.records.map { it.toCore() }
    val tasks: List<Task> get() = state.tasks
    val nowIso: String get() = state.nowIso
    val nowMs: Long get() = state.nowMs
    val zone: java.time.ZoneId get() = state.zone
    val weekStart: Int get() = state.weekStart
    val recentRange: DateRange get() = state.recentRange
    val recentStats: com.focus.app.core.Stats get() = state.recentStats
    val recentBuckets: List<DayBucket> get() = state.recentBuckets
    val allSummary: Summary get() = state.allSummary
    val lastFocusTaskId: String? get() = state.lastFocusTaskId

    fun toggleWeek(v: Boolean) = onAction(ActivityAction.SetCompareFlags(state.compareFlags.copy(week = v)))
    fun toggleSlots(v: Boolean) = onAction(ActivityAction.SetCompareFlags(state.compareFlags.copy(slots = v)))
    fun toggleFocusTime(v: Boolean) = onAction(ActivityAction.SetCompareFlags(state.compareFlags.copy(focusTime = v)))
    fun selectRange(range: DateRange) = onAction(ActivityAction.SelectRecentRange(range))
    fun removeCard(key: String) = onAction(ActivityAction.RemoveCard(key))
    fun moveCard(key: String, dir: Int) = onAction(ActivityAction.MoveCard(key, dir))
    fun openTask(id: String) = onAction(ActivityAction.OpenTask(id))
    fun openYearOverview() = onAction(ActivityAction.OpenYearOverview)
}

/** R27 活动页新增卡（本周 / 时段）数据模型：全部来自真实 records 聚合，不写死。 */
internal data class ActWeekRow(
    val labelRes: Int,
    val iso: String,
    val day: Int,
    val future: Boolean,
    val sessions: Int,
    val minutes: Int,
    val percent: Int,
    val completed: Boolean,
    val trend: Int,
)

internal fun actWeekLabelRes(i: Int): Int = weekdayRes(WeekdayFamily.Act, i)

internal fun buildActWeekRows(coreRecords: List<Record>, todayIso: String, zone: java.time.ZoneId, goal: Int): List<ActWeekRow> {
    val goalSafe = goal.coerceAtLeast(1)
    val byIso = coreRecords.filter { it.kind == Record.KIND_FOCUS && Repo.plausible(it) }
        .groupBy { Repo.recordDate(it, zone) }
        .mapValues { (_, list) -> list.size to (list.sumOf { it.sec } / 60) }
    val d = java.time.LocalDate.parse(todayIso)
    val start = d.minusDays((d.dayOfWeek.value % 7).toLong())
    return (0..6).map { i ->
        val day = start.plusDays(i.toLong())
        val iso = day.toString()
        val (cnt, min) = byIso[iso] ?: (0 to 0)
        val prev = byIso[start.plusDays(i.toLong() - 1).toString()]?.second ?: 0
        val future = iso > todayIso
        ActWeekRow(
            labelRes = actWeekLabelRes(i), iso = iso, day = day.dayOfMonth, future = future,
            sessions = cnt, minutes = min, percent = cnt * 100 / goalSafe, completed = cnt >= goalSafe,
            trend = when { i == 0 || future -> 0; min > prev -> 1; min < prev -> -1; else -> 0 },
        )
    }
}

/** 趋势徽标：上升绿 / 下降红 / 持平灰；颜色随真实差值，不再写死绿色上箭头。 */
@Composable
internal fun TrendBadge(trend: Int, modifier: Modifier = Modifier) {
    val bg = when (trend) {
        1 -> focusTokens.up
        -1 -> focusTokens.danger
        else -> focusTokens.muted
    }
    Box(
        modifier.padding(start = 5.dp).size(18.dp).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        when {
            trend > 0 -> Ico.ChevronsUp(size = 12.dp, tint = Color.White,
                desc = stringResource(R.string.act_trend_up_desc))
            trend < 0 -> Ico.ChevronsDown(size = 12.dp, tint = Color.White,
                desc = stringResource(R.string.act_trend_down_desc))
            else -> Ico.TrendFlat(size = 12.dp, tint = Color.White,
                desc = stringResource(R.string.act_trend_flat_desc))
        }
    }
}

/** 比较指标开关行（浅蓝底圆角框，真实切换并持久化）；也被添加卡片 Sheet 复用。 */
@Composable
internal fun ActCompareRow(enabled: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.act_compare_metrics)
    Row(
        modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(14.dp))
            .background(LocalPalette.current.accent.copy(alpha = 0.10f))
            .border(1.dp, LocalPalette.current.accent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .toggleableCompat(enabled, onToggle)
            .semantics { contentDescription = label }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = focusTokens.sub, modifier = Modifier.weight(1f))
        Box(
            Modifier.width(42.dp).height(24.dp).clip(RoundedCornerShape(999.dp))
                .background(if (enabled) LocalPalette.current.accent else focusTokens.actCompareTrack)
                .padding(2.dp),
            contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White)) }
    }
}

private fun Modifier.toggleableCompat(enabled: Boolean, onToggle: (Boolean) -> Unit): Modifier =
    this.toggleable(
        value = enabled, role = Role.Switch, onValueChange = onToggle,
    )

/** 活动页「本周」卡（与添加卡片 Sheet 预览共用同一实现）。 */
@Composable
internal fun ActivityWeekCard(ctx: ActCardContext, modifier: Modifier = Modifier, embedded: Boolean = false) {
    val ctxLocal = LocalContext.current
    val rows = remember(ctx.coreRecords, ctx.nowIso) {
        buildActWeekRows(ctx.coreRecords, ctx.nowIso, ctx.zone, ctx.state.goal)
    }
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (embedded) Modifier else Modifier.clip(shape).background(focusTokens.card).border(1.dp, focusTokens.hair, shape))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico.Calendar(size = 22.dp, tint = LocalPalette.current.accent)
            Text(stringResource(R.string.act_week_title), fontSize = 17.sp, fontWeight = focusTokens.w700,
                color = focusTokens.ink, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(focusTokens.line))
        rows.forEach { d -> ActWeekRowView(d, ctxLocal, ctx.state.compareFlags.week) }
        ActCompareRow(
            enabled = ctx.state.compareFlags.week,
            onToggle = ctx::toggleWeek,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ActWeekRowView(d: ActWeekRow, ctx: android.content.Context, showCompare: Boolean) {
    Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            when {
                d.future || d.sessions == 0 -> Text(
                    d.day.toString(), style = tnumStyle, fontSize = 13.sp, fontWeight = focusTokens.w600, color = focusTokens.muted,
                )
                d.completed -> Box(
                    Modifier.size(24.dp).clip(CircleShape).background(focusTokens.up),
                    contentAlignment = Alignment.Center,
                ) { Ico.Check(size = 14.dp, tint = Color.White) }
                else -> Box(
                    Modifier.size(24.dp).clip(CircleShape).border(2.dp, focusTokens.goalArc, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        d.percent.coerceAtMost(100).toString(), style = tnumStyle,
                        fontSize = 9.sp, fontWeight = focusTokens.w700, color = focusTokens.goalArc,
                    )
                }
            }
        }
        Text(stringResource(d.labelRes), fontSize = 14.sp, color = focusTokens.ink, modifier = Modifier.padding(start = 8.dp))
        Box(Modifier.weight(1f))
        if (!d.future) {
            Ico.Lamp(size = 16.dp, tint = LocalPalette.current.accent)
            Text(d.sessions.toString(), style = tnumStyle, fontSize = 14.sp, fontWeight = focusTokens.w600,
                color = focusTokens.ink, modifier = Modifier.padding(start = 4.dp))
            if (showCompare && d.sessions > 0) {
                when {
                    d.trend > 0 -> Box(Modifier.padding(start = 4.dp)) { DoubleUpChevron(Modifier.size(13.dp, 10.dp)) }
                    d.trend < 0 -> Box(Modifier.padding(start = 4.dp)) { Ico.ChevronsDown(size = 12.dp, tint = focusTokens.danger) }
                    else -> Text(
                        stringResource(R.string.act_trend_equal), fontSize = 12.sp, color = focusTokens.muted,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            Ico.Hourglass(size = 15.dp, tint = LocalPalette.current.accent)
            Text(
                if (d.minutes > 0) LocaleHelper.durationMin(ctx, d.minutes) else "0",
                style = tnumStyle, fontSize = 13.sp, color = focusTokens.ink, modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** 活动页「时段」卡：今日 / 本周 / 本月 focus 时段数（真实聚合）。 */
@Composable
internal fun ActivitySlotsCard(ctx: ActCardContext, modifier: Modifier = Modifier, embedded: Boolean = false) {
    val zone = ctx.zone
    val today = Repo.rangeStats(ctx.coreRecords, DateRange.TODAY, ctx.nowIso, zone).sessions
    val week = Repo.rangeStats(ctx.coreRecords, DateRange.WEEK, ctx.nowIso, zone).sessions
    val month = Repo.rangeStats(ctx.coreRecords, DateRange.MONTH, ctx.nowIso, zone).sessions
    val todayDelta = Repo.periodCountDelta(ctx.coreRecords, DateRange.TODAY, ctx.nowIso, zone, ctx.weekStart)
    val weekDelta = Repo.periodCountDelta(ctx.coreRecords, DateRange.WEEK, ctx.nowIso, zone, ctx.weekStart)
    val monthDelta = Repo.periodCountDelta(ctx.coreRecords, DateRange.MONTH, ctx.nowIso, zone, ctx.weekStart)
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (embedded) Modifier else Modifier.clip(shape).background(focusTokens.card).border(1.dp, focusTokens.hair, shape))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico.Hourglass(size = 20.dp, tint = LocalPalette.current.accent)
            Text(stringResource(R.string.act_slots_title), fontSize = 17.sp, fontWeight = focusTokens.w700,
                color = focusTokens.ink, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(focusTokens.line))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
            SlotColumn(stringResource(R.string.act_today_label), today, ctx.state.compareFlags.slots, todayDelta, Modifier.weight(1f))
            SlotColumn(stringResource(R.string.act_range_week), week, ctx.state.compareFlags.slots, weekDelta, Modifier.weight(1f))
            SlotColumn(stringResource(R.string.act_range_month), month, ctx.state.compareFlags.slots, monthDelta, Modifier.weight(1f))
        }
        ActCompareRow(
            enabled = ctx.state.compareFlags.slots,
            onToggle = ctx::toggleSlots,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun SlotColumn(label: String, value: Int, showCompare: Boolean, delta: Repo.PeriodDelta, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = focusTokens.sub)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value.toString(), style = tnumStyle, fontSize = 22.sp, fontWeight = focusTokens.w700, color = focusTokens.ink)
            if (showCompare && delta.hasBaseline) {
                TrendBadge(delta.trend)
            }
        }
    }
}

/** 活动页「专注时间」卡：今日 / 本周 / 本月 focus 分钟（真实聚合）+ 真实差值趋势。 */
@Composable
internal fun ActivityFocusTimeCard(ctx: ActCardContext, modifier: Modifier = Modifier, embedded: Boolean = false) {
    val ctxLocal = LocalContext.current
    val zone = ctx.zone
    val today = Repo.rangeStats(ctx.coreRecords, DateRange.TODAY, ctx.nowIso, zone).focusMinutes
    val week = Repo.rangeStats(ctx.coreRecords, DateRange.WEEK, ctx.nowIso, zone).focusMinutes
    val month = Repo.rangeStats(ctx.coreRecords, DateRange.MONTH, ctx.nowIso, zone).focusMinutes
    val todayDelta = Repo.periodSecDelta(ctx.coreRecords, DateRange.TODAY, ctx.nowIso, zone, ctx.weekStart)
    val weekDelta = Repo.periodSecDelta(ctx.coreRecords, DateRange.WEEK, ctx.nowIso, zone, ctx.weekStart)
    val monthDelta = Repo.periodSecDelta(ctx.coreRecords, DateRange.MONTH, ctx.nowIso, zone, ctx.weekStart)
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (embedded) Modifier else Modifier.clip(shape).background(focusTokens.card).border(1.dp, focusTokens.hair, shape))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico.Clock(size = 20.dp, tint = LocalPalette.current.accent)
            Text(stringResource(R.string.act_stat_focus_time), fontSize = 17.sp, fontWeight = focusTokens.w700,
                color = focusTokens.ink, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(focusTokens.line))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
            TimeColumn(stringResource(R.string.act_today_label), today, ctx.state.compareFlags.focusTime, todayDelta, ctxLocal, Modifier.weight(1f))
            TimeColumn(stringResource(R.string.act_range_week), week, ctx.state.compareFlags.focusTime, weekDelta, ctxLocal, Modifier.weight(1f))
            TimeColumn(stringResource(R.string.act_range_month), month, ctx.state.compareFlags.focusTime, monthDelta, ctxLocal, Modifier.weight(1f))
        }
        ActCompareRow(
            enabled = ctx.state.compareFlags.focusTime,
            onToggle = ctx::toggleFocusTime,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun TimeColumn(label: String, minutes: Int, showCompare: Boolean, delta: Repo.PeriodDelta, ctx: android.content.Context, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = focusTokens.sub)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                LocaleHelper.durationMin(ctx, minutes), style = tnumStyle,
                fontSize = if (minutes >= 60) 15.sp else 20.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                maxLines = 1,
            )
            if (showCompare && delta.hasBaseline) {
                TrendBadge(delta.trend)
            }
        }
    }
}

/** 近期活动：分段 + 区间摘要 + 柱图 + 纵轴；三段（本周 / 过去 10 天 / 本月）均取真实聚合；0 值柱 alpha 0.2。 */
@Composable
internal fun RecentCard(ctx: ActCardContext) {
    val ctxLocal = LocalContext.current
    val palette = LocalPalette.current
    val range = ctx.recentRange
    val stats = ctx.recentStats
    val buckets = ctx.recentBuckets
    val minutes = buckets.sumOf { it.count }
    val base = ctx.nowIso
    val zone = ctx.zone
    val startMs = isoToMs(Repo.rangeStartIso(range, base, zone), zone)
    val endIso = if (range == DateRange.WEEK) {
        minOf(buckets.lastOrNull()?.iso ?: base, base)
    } else base
    val endMs = isoToMs(endIso, zone)
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Bars(tint = palette.accent) }, title = stringResource(R.string.act_recent),
            trailing = { AllTrailing(ctx::openYearOverview) })
        SegRow(ctx, range)
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(stringResource(rangeTitleRes(range)), fontSize = 13.sp, color = focusTokens.sub)
            Text(sessionMinLine(ctxLocal, stats.sessions, minutes), style = tnumStyle, fontSize = 22.sp, fontWeight = focusTokens.w700,
                color = focusTokens.ink, modifier = Modifier.padding(vertical = 2.dp))
            Text(stringResource(R.string.act_range_label,
                LocaleHelper.monthDay(ctxLocal, startMs), LocaleHelper.monthDay(ctxLocal, endMs)),
                fontSize = 12.sp, color = focusTokens.sub)
        }
        val ticks = chartAxisTicks(buckets.maxOfOrNull { it.count } ?: 0)
        val axisTop = ticks.first().coerceAtLeast(1)
        val plotH = 96.dp
        val labelH = 20.dp
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth().height(plotH), verticalAlignment = Alignment.Bottom) {
                    buckets.forEach { b ->
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                            val frac = b.count.toFloat() / axisTop
                            val h = if (b.count <= 0) 3.dp else maxOf(4.dp, (plotH - 2.dp) * frac)
                            val wMod = when (barWidthMode(buckets.size)) {
                                0 -> Modifier.width(16.dp)
                                1 -> Modifier.width(10.dp)
                                else -> Modifier.fillMaxWidth(0.5f).widthIn(max = 5.dp)
                            }
                            Box(wMod.height(h)
                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(palette.accent.copy(alpha = if (b.count <= 0) 0.28f else 1f)))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(labelH), verticalAlignment = Alignment.Top) {
                    buckets.forEachIndexed { i, b ->
                        Box(Modifier.weight(1f).padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
                            Text(if (barLabelVisible(buckets.size, i)) barLabel(range, ctx.nowMs, ctx.zone, b.iso, i, buckets.size) else "",
                                fontSize = 10.5.sp, color = focusTokens.sub, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            Column(Modifier.padding(start = 4.dp).width(30.dp).height(plotH),
                verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                ticks.forEach { t ->
                    Text(t.toString(), style = tnumStyle, fontSize = 10.5.sp, color = focusTokens.muted)
                }
            }
        }
    }
}

/** 分段区间 → 标题文案资源（本周 / 过去 10 天 / 本月）。 */
private fun rangeTitleRes(range: DateRange): Int = when (range) {
    DateRange.WEEK -> R.string.act_range_week
    DateRange.LAST_10 -> R.string.act_range_10d
    DateRange.MONTH -> R.string.act_range_month
    else -> R.string.act_range_week
}

/** 柱底标签：本周段按柱位 ISO 日期取星期（对齐口径）；过去 10 天按「距今天数」取星期；本月段用日号。 */
@Composable
private fun barLabel(range: DateRange, baseMs: Long, zone: java.time.ZoneId, iso: String, index: Int, count: Int): String = when (range) {
    DateRange.MONTH -> stringResource(R.string.act_day_fmt, iso.substring(8, 10).toIntOrNull() ?: 1)
    DateRange.WEEK -> stringResource(weekdayRes(WeekdayFamily.Act, isoWeekdayIndex(iso)))
    else -> stringResource(weekdayRes(WeekdayFamily.Act, weekdayAt(dayInfoAt(baseMs, zone), count - 1 - index)))
}

/** 三段区间控件：选中态真实切换，图表 / 汇总 / 区间文案随 [range] 一起更新。 */
@Composable
private fun SegRow(ctx: ActCardContext, selected: DateRange) {
    val options = listOf(DateRange.WEEK, DateRange.LAST_10, DateRange.MONTH)
    val labels = listOf(
        stringResource(R.string.act_range_week),
        stringResource(R.string.act_range_10d),
        stringResource(R.string.act_range_month),
    )
    FocusSegmentedControl(
        options = labels,
        selected = options.indexOf(selected).coerceAtLeast(0),
        onSelect = { ctx.selectRange(options[it]) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        haptics = false,
        maxLines = 2,
        unselectedContentColor = focusTokens.sub,
        spacingDp = 2f,
    )
}

/** 任务活动卡：关联任务名 + 汇总副行；无专注记录时走空态。 */
@Composable
internal fun TaskActivityCard(ctx: ActCardContext) {
    val ctxLocal = LocalContext.current
    val palette = LocalPalette.current
    val summary = ctx.allSummary
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Pie(tint = palette.accent) }, title = stringResource(R.string.act_task_activity))
        if (summary.focus.count == 0) {
            Text(stringResource(R.string.act_task_empty), fontSize = 15.sp, color = focusTokens.sub,
                modifier = Modifier.padding(vertical = 14.dp))
        } else {
            val focusRecords = ctx.coreRecords.filter { it.kind == Record.KIND_FOCUS && Repo.plausible(it) }
            val focusTaskId = focusRecords.lastOrNull()?.taskId
            val taskRecords = focusRecords.filter { it.taskId == focusTaskId }
            val task = focusTaskId?.let { id -> ctx.tasks.find { it.id == id } }
            val title = task?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.timer_focus)
            PressableRow(
                onClick = {
                    if (task != null) ctx.openTask(task.id)
                },
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 17.sp, fontWeight = focusTokens.w600, color = focusTokens.ink,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(sessionMinLine(ctxLocal, taskRecords.size, taskRecords.sumOf { it.sec } / 60),
                        style = tnumStyle, fontSize = 12.sp, color = focusTokens.sub,
                        modifier = Modifier.padding(top = 4.dp))
                }
                Box(Modifier.size(26.dp).clip(CircleShape).background(palette.accent))
                Chevron(color = focusTokens.faint, size = 14.dp)
            }
        }
    }
}

/** 活动卡片键 → 内容卡（默认键见 core `ACT_DEFAULT_CARD_KEYS`，全量键见 `ACT_ALL_CARD_KEYS`）。 */
@Composable
internal fun ActCardByKey(key: String, ctx: ActCardContext) {
    when (key) {
        "goal" -> {
            val selectedIso = ctx.state.selectedMs?.let { LocaleHelper.isoDate(it, ctx.zone) } ?: ctx.state.nowIso
            GoalCard(ctx.state.summary.focus.count, ctx.state.goal, selectedIso == ctx.state.nowIso)
        }
        "summary" -> SummaryCard(ctx.state.summary, ctx.state.prevSummary)
        "recent" -> RecentCard(ctx)
        "task" -> TaskActivityCard(ctx)
        "week" -> ActivityWeekCard(ctx, Modifier.padding(bottom = 14.dp))
        "slots" -> ActivitySlotsCard(ctx, Modifier.padding(bottom = 14.dp))
        "focusTime" -> ActivityFocusTimeCard(ctx, Modifier.padding(bottom = 14.dp))
        else -> ActivityTimelineCard(ctx.state.timeline, ctx::openYearOverview)
    }
}

/**
 * R27 编辑态单卡容器（Apple 主屏编辑模式）：
 * 抖动容器 + 长按拖动落位 + 左上红圆 − 删除 + 右上 < > 辅助排序。
 */
@Composable
internal fun EditableActCard(
    key: String,
    index: Int,
    order: List<String>,
    descLabel: String,
    onRemove: () -> Unit,
    onMove: (Int) -> Unit,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val reduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val transition = rememberInfiniteTransition(label = "actWiggle")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = Motion.actWigglePeriodMs, delayMillis = (index % 4) * Motion.actWigglePhaseStepMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wigglePhase",
    )
    var dragging by remember { mutableStateOf(false) }
    var dragY by remember { mutableStateOf(0f) }
    var acc by remember { mutableStateOf(0f) }
    var removing by remember { mutableStateOf(false) }
    val removeScale by animateFloatAsState(if (removing) 0f else 1f, tween(Motion.actRemoveMs), label = "removeScale")
    LaunchedEffect(removing) {
        if (removing) {
            delay(Motion.actRemoveMs.toLong())
            onRemove()
        }
    }
    val removeDesc = stringResource(R.string.act_remove_card_desc, descLabel)
    Box(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                rotationZ = if (!reduceMotion && !dragging) sin(phase * 2f * PI.toFloat()) * Motion.actWiggleDeg else 0f
                translationY = dragY
                val sc = removeScale * if (dragging) 1.03f else 1f
                scaleX = sc
                scaleY = sc
                shadowElevation = if (dragging) 16f else 0f
            }
            .pointerInput(key) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragging = true; acc = 0f },
                    onDragCancel = { dragging = false; dragY = 0f; acc = 0f },
                    onDragEnd = { dragging = false; dragY = 0f; acc = 0f },
                    onDrag = { change, amount ->
                        change.consume()
                        dragY += amount.y
                        acc += amount.y
                        val thr = 110.dp.toPx()
                        val cur = order.indexOf(key)
                        if (cur >= 0) {
                            if (acc > thr && cur < order.lastIndex) {
                                onMove(1); acc = 0f
                            } else if (acc < -thr && cur > 0) {
                                onMove(-1); acc = 0f
                            }
                        }
                    },
                )
            },
    ) {
        content()
        Box(
            Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 8.dp)
                .size(38.dp).clip(CircleShape).background(focusTokens.danger)
                .semantics { contentDescription = removeDesc }
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    if (!removing) removing = true
                },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.width(14.dp).height(2.5.dp).clip(RoundedCornerShape(999.dp)).background(Color.White)) }
        Row(
            Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EditRoundBtn(stringResource(R.string.dash_edit_up), index > 0) { onMove(-1) }
            EditRoundBtn(stringResource(R.string.dash_edit_down), index < order.lastIndex) { onMove(1) }
        }
    }
}

@Composable
private fun EditRoundBtn(desc: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(focusTokens.card)
            .border(1.dp, focusTokens.hair, CircleShape)
            .semantics { contentDescription = desc }
            .clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Ico.Next(size = 14.dp, tint = if (enabled) focusTokens.ink else focusTokens.faint) }
}

/** 双上箭头趋势图标（本周卡复用）。 */
@Composable
internal fun DoubleUpChevron(modifier: Modifier = Modifier, color: Color = focusTokens.up) {
    Ico.ChevronsUp(size = 13.dp, tint = color)
}

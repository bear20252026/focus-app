package com.focus.app.ui.screens

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import com.focus.app.core.DesignDimens
import com.focus.app.core.Tok
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.SectionHead
import com.focus.app.ui.common.enterFloat
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.tnumStyle
import com.focus.app.ui.shell.UiBridge
import java.util.Calendar

private const val DAY_MS = 86_400_000L

/** 过去可选日期列的淡白胶囊底（§3.2b 一次性品牌色）。 */
private val WeekPillPast = Color(0xD9FFFFFF)

private val WeekdayRes = listOf(R.string.act_week_sun, R.string.act_week_mon, R.string.act_week_tue,
    R.string.act_week_wed, R.string.act_week_thu, R.string.act_week_fri, R.string.act_week_sat)

internal fun weekdayAt(base: DayInfo, index: Int): Int = ((base.weekdayIndex - index) % 7 + 7) % 7

/** R27 活动页比例（对照设计稿 1170×2532：圆环约屏宽 38%、更细环带、更小中心字；日期列 42×76dp 白色胶囊）。 */
internal object ActivityMetrics {
    const val RING_DP = DesignDimens.GOAL_RING_DP
    const val RING_STROKE_DP = DesignDimens.GOAL_RING_STROKE_DP
    const val RING_INNER_PAD_DP = 12f
    const val RING_NUM_SP = DesignDimens.GOAL_RING_NUM_SP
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
internal fun dayInfoAt(ms: Long, zone: java.time.ZoneId): DayInfo {
    val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone(zone)).apply { timeInMillis = ms }
    return DayInfo(
        ms = ms,
        iso = LocaleHelper.isoDate(ms),
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH) + 1,
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
        weekdayIndex = cal.get(Calendar.DAY_OF_WEEK) - 1,
    )
}

/**
 * R27 日期条：横向可滚/fling（今天前 30 天 ~ 今天后 6 天），初始定位今天为左起第 5 列
 * （与设计稿 13–19 日、17 日选中一致）。
 * - 今天及以前：亮黑字、可点选；每列白色圆角胶囊底（过去列淡白、选中列纯白 + 蓝色实心圆白字）；
 * - 未来日期：整列发灰、无胶囊底、禁用点击。
 * 选中态存 [UiBridge.actSelectedMs]（默认跟随今天），与目标卡/概要卡/标题实时联动。
 */
@Composable
internal fun WeekStrip(st: AppState, bridge: UiBridge) {
    val palette = LocalPalette.current
    val haptics = rememberHaptics()
    val base = st.nowDate
    val todayIndex = ActivityMetrics.PAST_DAYS
    val total = ActivityMetrics.PAST_DAYS + 1 + ActivityMetrics.FUTURE_DAYS
    val selectedIso = LocaleHelper.isoDate(bridge.actSelectedMs.value ?: base.ms)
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
            val dayMs = base.ms + offset * DAY_MS
            val iso = LocaleHelper.isoDate(dayMs)
            val isFuture = iso > base.iso
            val isSelected = iso == selectedIso
            val isToday = iso == base.iso
            val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone(st.clock.zone())).apply { timeInMillis = dayMs }
            val dayNum = cal.get(Calendar.DAY_OF_MONTH)
            val wd = cal.get(Calendar.DAY_OF_WEEK) - 1
            val wdLabel = stringResource(WeekdayRes[wd])
            val dayLabel = stringResource(R.string.act_day_fmt, dayNum)
            val interaction = remember(i) { MutableInteractionSource() }
            val bg = when {
                isSelected -> Tok.card
                isFuture -> Color.Transparent
                else -> WeekPillPast // 过去可选列：淡白胶囊底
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
                        selected = isSelected
                        if (isFuture) disabled()
                    }
                    .clickable(
                        enabled = !isFuture,
                        interactionSource = interaction,
                        indication = null,
                    ) {
                        bridge.actSelectedMs.value = dayMs
                        haptics.tick()
                    }
                    .padding(top = 10.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    wdLabel, fontSize = 11.sp,
                    fontWeight = if (isSelected) Tok.w600 else Tok.w400,
                    color = when {
                        isFuture -> Tok.faint
                        isSelected -> Tok.ink
                        else -> Tok.sub
                    },
                    maxLines = 1,
                )
                Box(
                    Modifier.padding(top = 6.dp).size(ActivityMetrics.WEEK_CIRCLE_DP.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) palette.accent else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        dayLabel, style = tnumStyle, fontSize = 14.sp,
                        fontWeight = Tok.w600,
                        color = when {
                            isSelected -> palette.onAccent
                            isFuture -> Tok.faint
                            isToday -> palette.accent   // 未选中的今天：蓝色文字、不带圆底
                            else -> Tok.ink
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GoalCard(st: AppState, day: DayInfo = st.nowDate) {
    // 每日目标：进度按选中日（默认今天）的 focus 时段数 / 目标值派生；数字来自真实记录，不写死。
    val palette = LocalPalette.current
    val dayCount = st.summaryOf(day).focus.count
    val ringDesc = stringResource(R.string.act_goal_ring_desc)
    // 今天用目标橙环；选中过去日期时按设计稿改为主题蓝环（轨道淡蓝）。
    val isToday = day.iso == st.nowDate.iso
    val arcColor = if (isToday) Tok.goalArc else palette.accent
    val trackColor = if (isToday) Tok.goalTrack else palette.accent.copy(alpha = 0.28f)
    val numColor = if (isToday) Tok.goalNum else palette.accent
    Card(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
        SectionHead(icon = { Ico.Star(tint = LocalPalette.current.accent) }, title = stringResource(R.string.act_daily_goal))
        val pct = minOf(1f, dayCount.toFloat() / st.goal.coerceAtLeast(1))
        val anim by animateFloatAsState(pct, tween(Motion.tabInMs, easing = Motion.tabIn))
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(ActivityMetrics.RING_DP.dp)
                    .semantics { contentDescription = ringDesc },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = ActivityMetrics.RING_STROKE_DP.dp.toPx()
                    val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
                    val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
                    val style = Stroke(stroke, cap = StrokeCap.Round)
                    drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = style)
                    if (anim > 0f) drawArc(arcColor, -90f, anim * 360f, false, topLeft, arcSize, style = style)
                }
                Box(
                    Modifier.matchParentSize().padding(ActivityMetrics.RING_INNER_PAD_DP.dp)
                        .clip(CircleShape).background(Tok.card),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        dayCount.toString(), style = tnumStyle,
                        fontSize = ActivityMetrics.RING_NUM_SP.sp,
                        fontWeight = Tok.w700, color = numColor,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SummaryCard(st: AppState, day: DayInfo = st.nowDate) {
    val ctx = LocalContext.current
    // 概要卡按选中日（默认今天）聚合：Focus 时段 / 专注时间均来自当日真实记录（st.summaryOf）。
    val summary = st.summaryOf(day)
    Card(Modifier.padding(bottom = 14.dp)) {
        // R27：图标由饼图改为设计稿蓝色剪贴板。
        SectionHead(icon = { Ico.Clipboard(size = 20.dp, tint = LocalPalette.current.accent) }, title = stringResource(R.string.act_summary),
            trailing = { Chevron(color = Tok.faint, size = 14.dp) })
        // 对比前一日真实记录：增→绿双上箭头，降→红双下箭头，持平→灰等号。
        val prev = st.summaryOf(dayInfoAt(day.ms - DAY_MS, st.clock.zone()))
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            SummaryStat(Modifier.weight(1f), stringResource(R.string.act_stat_focus_session),
                summary.focus.count.toString(), summary.focus.count.compareTo(prev.focus.count))
            SummaryStat(Modifier.weight(1f), stringResource(R.string.act_stat_focus_time),
                LocaleHelper.durationMin(ctx, summary.focusMinutes), summary.focusMinutes.compareTo(prev.focusMinutes))
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            SummaryStat(Modifier.weight(1f), stringResource(R.string.timer_phase_short),
                summary.short.count.toString(), summary.short.count.compareTo(prev.short.count))
            SummaryStat(Modifier.weight(1f), stringResource(R.string.timer_phase_long),
                summary.long.count.toString(), summary.long.count.compareTo(prev.long.count))
        }
    }
}

@Composable
private fun RowScope.SummaryStat(mod: Modifier, label: String, value: String, trend: Int) {
    Column(mod, horizontalAlignment = Alignment.Start) {
        Text(label, fontSize = 13.sp, color = Tok.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = tnumStyle, fontSize = 22.sp, fontWeight = Tok.w700, color = Tok.ink)
            when {
                trend > 0 -> Ico.ChevronsUp(size = 16.dp, tint = Tok.up,
                    desc = stringResource(R.string.act_trend_up_desc))
                trend < 0 -> Ico.ChevronsDown(size = 16.dp, tint = Tok.danger,
                    desc = stringResource(R.string.act_trend_down_desc))
                else -> Ico.TrendFlat(size = 16.dp, tint = Tok.muted,
                    desc = stringResource(R.string.act_trend_flat_desc))
            }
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

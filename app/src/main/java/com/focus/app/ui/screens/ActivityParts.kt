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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.focus.app.core.DateRange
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

private const val DAY_MS = 86_400_000L

private val WeekdayRes = listOf(R.string.act_week_sun, R.string.act_week_mon, R.string.act_week_tue,
    R.string.act_week_wed, R.string.act_week_thu, R.string.act_week_fri, R.string.act_week_sat)

internal fun weekdayAt(base: DayInfo, index: Int): Int = ((base.weekdayIndex - index) % 7 + 7) % 7

internal fun dayMsAt(base: DayInfo, index: Int): Long = base.ms - index * DAY_MS

internal fun dayOfMonthAt(base: DayInfo, index: Int): Int =
    LocaleHelper.isoDate(dayMsAt(base, index)).substring(8, 10).toInt()

@Composable
internal fun WeekStrip(st: AppState) {
    val palette = LocalPalette.current
    val base = st.nowDate
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(7) { i ->
            val isToday = i == 0
            Column(Modifier.weight(1f).padding(vertical = 10.dp).clip(RoundedCornerShape(18.dp))
                .then(if (isToday) Modifier.shadow(1.dp, RoundedCornerShape(18.dp)).background(Tok.card) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(WeekdayRes[weekdayAt(base, i)]), fontSize = 11.sp,
                    color = if (isToday) Tok.sub else Tok.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 7.dp).size(38.dp).clip(CircleShape)
                    .background(if (isToday) palette.accent else Color.Transparent), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.act_day_fmt, dayOfMonthAt(base, i)), fontSize = 13.sp,
                        fontWeight = Tok.w600, color = if (isToday) palette.onAccent else Tok.muted)
                }
            }
        }
    }
}

@Composable
internal fun GoalCard(st: AppState) {
    Card(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
        SectionHead(icon = { Ico.Star(tint = Tok.goalRing) }, title = stringResource(R.string.act_daily_goal))
        val pct = minOf(1f, st.stats.sessions.toFloat() / st.goal.coerceAtLeast(1))
        val anim by animateFloatAsState(pct, tween(Motion.tabInMs, easing = Motion.tabIn))
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(190.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
                    val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
                    val style = Stroke(stroke, cap = StrokeCap.Round)
                    drawArc(Tok.goalTrack, 0f, 360f, false, topLeft, arcSize, style = style)
                    if (anim > 0f) drawArc(Tok.goalRing, -90f, anim * 360f, false, topLeft, arcSize, style = style)
                }
                Box(Modifier.matchParentSize().padding(9.dp).clip(CircleShape).background(Tok.goalInner),
                    contentAlignment = Alignment.Center) {
                    Text(st.stats.sessions.toString(), fontSize = 44.sp, fontWeight = Tok.w700, color = Tok.goalRing)
                }
            }
        }
    }
}

@Composable
internal fun SummaryCard(st: AppState) {
    val ctx = LocalContext.current
    val summary = st.rangeSummary(DateRange.ALL)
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
            Text(value, fontSize = 20.sp, fontWeight = Tok.w700, color = Tok.ink)
            if (showUp) Text(stringResource(R.string.act_trend_up), fontSize = 14.sp, color = Tok.up,
                modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Composable
internal fun BarCol(mod: Modifier, base: DayInfo, v: Int, maxW: Int, index: Int) {
    val palette = LocalPalette.current
    val anim = enterFloat(0f, 1f, delayMs = index * 45)
    val barHeight = maxOf(4.dp, (v.toFloat() / maxW * 88f).dp * anim)
    Column(mod, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
        Box(Modifier.width(24.dp).height(barHeight)
            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
            .background(palette.accent.copy(alpha = if (v == 0) 0.2f else 1f)))
        Text(stringResource(WeekdayRes[weekdayAt(base, index)]), fontSize = 11.sp, color = Tok.sub,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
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
                    fontSize = Tok.fsSub, color = Tok.sub)
            }
            Text(durationText(LocalContext.current, seg.sec), fontSize = 24.sp, fontWeight = Tok.w700, color = Tok.ink,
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
        PillBtn(ghost = true, onClick = { st.showHint("edit_activity") }) {
            Text(stringResource(R.string.act_edit), fontSize = 18.sp, fontWeight = Tok.w600, color = Tok.ink)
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

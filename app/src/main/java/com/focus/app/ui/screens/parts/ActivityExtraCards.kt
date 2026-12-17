package com.focus.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.DateRange
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.tnumStyle
import java.time.LocalDate

/** R27 活动页新增卡（本周 / 时段）数据模型：全部来自真实 records 聚合，不写死。 */
internal data class ActWeekRow(
    val labelRes: Int, val iso: String, val day: Int, val future: Boolean,
    val sessions: Int, val minutes: Int, val percent: Int, val completed: Boolean, val trend: Int,
)

private val ActCompareBg = Color(0xFFEAF2FE)
private val ActCompareBorder = Color(0xFFB9D4FB)
private val ActCompareTrack = Color(0xFFDDE3EA)

internal fun buildActWeekRows(st: AppState, todayIso: String): List<ActWeekRow> {
    val zone = st.clock.zone()
    val goal = st.goal.coerceAtLeast(1)
    val byIso = st.records.filter { it.kind == Record.KIND_FOCUS && Repo.plausible(it) }
        .groupBy { Repo.recordDate(it, zone) }
        .mapValues { (_, list) -> list.size to (list.sumOf { it.sec } / 60) }
    val d = LocalDate.parse(todayIso)
    val start = d.minusDays((d.dayOfWeek.value % 7).toLong())
    return (0..6).map { i ->
        val day = start.plusDays(i.toLong())
        val iso = day.toString()
        val (cnt, min) = byIso[iso] ?: (0 to 0)
        val prev = byIso[start.plusDays(i.toLong() - 1).toString()]?.second ?: 0
        val future = iso > todayIso
        ActWeekRow(
            labelRes = actWeekLabelRes(i), iso = iso, day = day.dayOfMonth, future = future,
            sessions = cnt, minutes = min, percent = cnt * 100 / goal, completed = cnt >= goal,
            trend = when { i == 0 || future -> 0; min > prev -> 1; min < prev -> -1; else -> 0 },
        )
    }
}

internal fun actWeekLabelRes(i: Int): Int = when (i) {
    0 -> R.string.act_week_sun; 1 -> R.string.act_week_mon; 2 -> R.string.act_week_tue; 3 -> R.string.act_week_wed
    4 -> R.string.act_week_thu; 5 -> R.string.act_week_fri; else -> R.string.act_week_sat
}

/** 活动页「本周」卡（与添加卡片 Sheet 预览共用同一实现）。 */
@Composable
internal fun ActivityWeekCard(st: AppState, modifier: Modifier = Modifier, embedded: Boolean = false) {
    val ctx = LocalContext.current
    val rows = remember(st.records, st.nowDate.iso) { buildActWeekRows(st, st.nowDate.iso) }
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (embedded) Modifier else Modifier.clip(shape).background(Tok.card).border(1.dp, Tok.hair, shape))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico.Calendar(size = 22.dp, tint = LocalPalette.current.accent)
            Text(stringResource(R.string.act_week_title), fontSize = 17.sp, fontWeight = Tok.w700,
                color = Tok.ink, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Tok.line))
        rows.forEach { d -> ActWeekRowView(d, ctx, st.actCompareWeek) }
        ActCompareRow(
            enabled = st.actCompareWeek,
            onToggle = { st.setActCompareWeek(it) },
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ActWeekRowView(d: ActWeekRow, ctx: Context, showCompare: Boolean) {
    Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            when {
                d.future || d.sessions == 0 -> Text(
                    d.day.toString(), style = tnumStyle, fontSize = 13.sp, fontWeight = Tok.w600, color = Tok.muted,
                )
                d.completed -> Ico.CheckCircle(size = 24.dp, tint = Tok.up)
                else -> Box(
                    Modifier.size(24.dp).clip(CircleShape).border(2.dp, Tok.goalArc, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        d.percent.coerceAtMost(100).toString(), style = tnumStyle,
                        fontSize = 9.sp, fontWeight = Tok.w700, color = Tok.goalArc,
                    )
                }
            }
        }
        Text(stringResource(d.labelRes), fontSize = 14.sp, color = Tok.ink, modifier = Modifier.padding(start = 8.dp))
        Spacer(Modifier.weight(1f))
        if (!d.future) {
            Ico.Lamp(size = 16.dp, tint = LocalPalette.current.accent)
            Text(d.sessions.toString(), style = tnumStyle, fontSize = 14.sp, fontWeight = Tok.w600,
                color = Tok.ink, modifier = Modifier.padding(start = 4.dp))
            if (showCompare && d.sessions > 0) {
                when {
                    d.trend > 0 -> Box(Modifier.padding(start = 4.dp)) { DoubleUpChevron(Modifier.size(13.dp, 10.dp)) }
                    d.trend < 0 -> Box(Modifier.padding(start = 4.dp)) { Ico.ChevronsDown(size = 12.dp, tint = Tok.danger) }
                    else -> Text(
                        stringResource(R.string.act_trend_equal), fontSize = 12.sp, color = Tok.muted,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            Ico.Hourglass(size = 15.dp, tint = LocalPalette.current.accent)
            Text(
                if (d.minutes > 0) LocaleHelper.durationMin(ctx, d.minutes) else "0",
                style = tnumStyle, fontSize = 13.sp, color = Tok.ink, modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** 活动页「时段」卡：今日 / 本周 / 本月 focus 时段数（真实聚合）。 */
@Composable
internal fun ActivitySlotsCard(st: AppState, modifier: Modifier = Modifier, embedded: Boolean = false) {
    val today = st.rangeStats(DateRange.TODAY).sessions
    val week = st.rangeStats(DateRange.WEEK).sessions
    val month = st.rangeStats(DateRange.MONTH).sessions
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (embedded) Modifier else Modifier.clip(shape).background(Tok.card).border(1.dp, Tok.hair, shape))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico.Hourglass(size = 20.dp, tint = LocalPalette.current.accent)
            Text(stringResource(R.string.act_slots_title), fontSize = 17.sp, fontWeight = Tok.w700,
                color = Tok.ink, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Tok.line))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
            SlotColumn(stringResource(R.string.act_today_label), today, st.actCompareSlots, Modifier.weight(1f))
            SlotColumn(stringResource(R.string.act_range_week), week, st.actCompareSlots, Modifier.weight(1f))
            SlotColumn(stringResource(R.string.act_range_month), month, st.actCompareSlots, Modifier.weight(1f))
        }
        ActCompareRow(
            enabled = st.actCompareSlots,
            onToggle = { st.setActCompareSlots(it) },
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun SlotColumn(label: String, value: Int, showCompare: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = Tok.sub)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value.toString(), style = tnumStyle, fontSize = 22.sp, fontWeight = Tok.w700, color = Tok.ink)
            if (showCompare) {
                Box(
                    Modifier.padding(start = 5.dp).size(18.dp).clip(CircleShape).background(Tok.up),
                    contentAlignment = Alignment.Center,
                ) { Ico.ChevronsUp(size = 12.dp, tint = Color.White) }
            }
        }
    }
}

/** 比较指标开关行（浅蓝底圆角框，真实切换并持久化）；也被添加卡片 Sheet 复用。 */
@Composable
internal fun ActCompareRow(enabled: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.act_compare_metrics)
    Row(
        modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(14.dp))
            .background(ActCompareBg)
            .border(1.dp, ActCompareBorder, RoundedCornerShape(14.dp))
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle)
            .semantics { contentDescription = label }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = Tok.sub, modifier = Modifier.weight(1f))
        Box(
            Modifier.width(42.dp).height(24.dp).clip(RoundedCornerShape(999.dp))
                .background(if (enabled) LocalPalette.current.accent else ActCompareTrack)
                .padding(2.dp),
            contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White)) }
    }
}

/** 活动页「专注时间」卡：今日 / 本周 / 本月 focus 分钟（真实聚合）+ 绿箭头对比。 */
@Composable
internal fun ActivityFocusTimeCard(st: AppState, modifier: Modifier = Modifier, embedded: Boolean = false) {
    val ctx = LocalContext.current
    val today = st.rangeStats(DateRange.TODAY).focusMinutes
    val week = st.rangeStats(DateRange.WEEK).focusMinutes
    val month = st.rangeStats(DateRange.MONTH).focusMinutes
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (embedded) Modifier else Modifier.clip(shape).background(Tok.card).border(1.dp, Tok.hair, shape))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico.Clock(size = 20.dp, tint = LocalPalette.current.accent)
            Text(stringResource(R.string.act_stat_focus_time), fontSize = 17.sp, fontWeight = Tok.w700,
                color = Tok.ink, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Tok.line))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
            TimeColumn(stringResource(R.string.act_today_label), today, st.actCompareFocusTime, ctx, Modifier.weight(1f))
            TimeColumn(stringResource(R.string.act_range_week), week, st.actCompareFocusTime, ctx, Modifier.weight(1f))
            TimeColumn(stringResource(R.string.act_range_month), month, st.actCompareFocusTime, ctx, Modifier.weight(1f))
        }
        ActCompareRow(
            enabled = st.actCompareFocusTime,
            onToggle = { st.setActCompareFocusTime(it) },
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun TimeColumn(label: String, minutes: Int, showCompare: Boolean, ctx: Context, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = Tok.sub)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                LocaleHelper.durationMin(ctx, minutes), style = tnumStyle,
                fontSize = if (minutes >= 60) 15.sp else 20.sp, fontWeight = Tok.w700, color = Tok.ink,
                maxLines = 1,
            )
            if (showCompare) {
                Box(
                    Modifier.padding(start = 4.dp).size(18.dp).clip(CircleShape).background(Tok.up),
                    contentAlignment = Alignment.Center,
                ) { Ico.ChevronsUp(size = 12.dp, tint = Color.White) }
            }
        }
    }
}

/** 活动页「专注时间」卡：今日 / 本周 / 本月 focus 分钟（真实聚合）+ 绿箭头对比。 */
@Composable
internal fun ActivityFocusTimeCard(st: AppState, modifier: Modifier = Modifier, embedded: Boolean = false) {
    val ctx = LocalContext.current
    val today = st.rangeStats(DateRange.TODAY).focusMinutes
    val week = st.rangeStats(DateRange.WEEK).focusMinutes
    val month = st.rangeStats(DateRange.MONTH).focusMinutes
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth()
            .then(if (embedded) Modifier else Modifier.clip(shape).background(Tok.card).border(1.dp, Tok.hair, shape))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico.Clock(size = 20.dp, tint = LocalPalette.current.accent)
            Text(stringResource(R.string.act_stat_focus_time), fontSize = 17.sp, fontWeight = Tok.w700,
                color = Tok.ink, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Tok.line))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
            TimeColumn(stringResource(R.string.act_today_label), today, st.actCompareFocusTime, ctx, Modifier.weight(1f))
            TimeColumn(stringResource(R.string.act_range_week), week, st.actCompareFocusTime, ctx, Modifier.weight(1f))
            TimeColumn(stringResource(R.string.act_range_month), month, st.actCompareFocusTime, ctx, Modifier.weight(1f))
        }
        ActCompareRow(
            enabled = st.actCompareFocusTime,
            onToggle = { st.setActCompareFocusTime(it) },
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun TimeColumn(label: String, minutes: Int, showCompare: Boolean, ctx: Context, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = Tok.sub)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                LocaleHelper.durationMin(ctx, minutes), style = tnumStyle,
                fontSize = if (minutes >= 60) 15.sp else 20.sp, fontWeight = Tok.w700, color = Tok.ink,
                maxLines = 1,
            )
            if (showCompare) {
                Box(
                    Modifier.padding(start = 4.dp).size(18.dp).clip(CircleShape).background(Tok.up),
                    contentAlignment = Alignment.Center,
                ) { Ico.ChevronsUp(size = 12.dp, tint = Color.White) }
            }
        }
    }
}

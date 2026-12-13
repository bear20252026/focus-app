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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Motion
import com.focus.app.core.Record
import com.focus.app.core.Tok
import com.focus.app.ui.common.enterFloat
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.SectionHead
import java.util.Calendar
import java.util.Date

/** 近 7 天日期条：下标 0 为今天；日期与星期均取真实日期。 */
@Composable
internal fun WeekStrip(ctx: Context, now: Date) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(7) { i ->
            val cal = remember(now, i) { Calendar.getInstance().apply { time = now; add(Calendar.DAY_OF_YEAR, -i) } }
            val isToday = i == 0
            Column(Modifier.weight(1f).padding(vertical = 10.dp).clip(RoundedCornerShape(18.dp))
                .then(if (isToday) Modifier.shadow(1.dp, RoundedCornerShape(18.dp)).background(Tok.card) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(LocaleHelper.dayName(ctx, cal.time), fontSize = 11.sp, color = if (isToday) Tok.sub else Tok.muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 7.dp).size(38.dp).clip(CircleShape)
                    .background(if (isToday) palette.accent else Color.Transparent), contentAlignment = Alignment.Center) {
                    Text(cal.get(Calendar.DAY_OF_MONTH).toString(), fontSize = 13.sp, fontWeight = Tok.w600,
                        color = if (isToday) palette.onAccent else Tok.muted)
                }
            }
        }
    }
}

/** 每日目标环：轨道 14dp accentLight，进度弧 14dp 圆头 accent，中心 172dp 内圈。 */
@Composable
internal fun GoalCard(st: AppState) {
    val palette = LocalPalette.current
    Card(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
        SectionHead(icon = { Ico.Star(tint = palette.accent) }, title = stringResource(R.string.act_daily_goal))
        val pct = minOf(1f, st.stats.sessions.toFloat() / st.goal.coerceAtLeast(1))
        val anim by animateFloatAsState(pct, tween(Motion.tabInMs, easing = Motion.tabIn))
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(190.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
                    val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
                    val style = Stroke(stroke, cap = StrokeCap.Round)
                    drawArc(palette.accentLight, 0f, 360f, false, topLeft, arcSize, style = style)
                    if (anim > 0f) drawArc(palette.accent, -90f, anim * 360f, false, topLeft, arcSize, style = style)
                }
                Box(Modifier.matchParentSize().padding(9.dp).clip(CircleShape).background(Tok.card),
                    contentAlignment = Alignment.Center) {
                    Text(st.stats.sessions.toString(), fontSize = 44.sp, fontWeight = Tok.w700, color = Tok.ink)
                }
            }
        }
    }
}

/** 概要：休息两类本轮数据层无来源，显示 0。 */
@Composable
internal fun SummaryCard(st: AppState, ctx: Context) {
    val palette = LocalPalette.current
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Pie(tint = palette.accent) }, title = stringResource(R.string.act_summary))
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            SummaryStat(Modifier.weight(1f), stringResource(R.string.act_stat_focus_session),
                st.stats.sessions.toString(), st.stats.sessions > 0)
            SummaryStat(Modifier.weight(1f), stringResource(R.string.act_stat_focus_time),
                LocaleHelper.durationMin(ctx, st.stats.focusMinutes), st.stats.focusMinutes > 0)
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
            SummaryStat(Modifier.weight(1f), stringResource(R.string.timer_phase_short), "0", false)
            SummaryStat(Modifier.weight(1f), stringResource(R.string.timer_phase_long), "0", false)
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

/** 单根柱：高度按周峰值归一，0 值柱 alpha 0.2，入场延迟 index*45ms。 */
@Composable
internal fun BarCol(mod: Modifier, ctx: Context, now: Date, v: Int, maxW: Int, index: Int) {
    val palette = LocalPalette.current
    val anim = enterFloat(0f, 1f, delayMs = index * 45)
    val cal = remember(now, index) { Calendar.getInstance().apply { time = now; add(Calendar.DAY_OF_YEAR, -index) } }
    val barHeight = maxOf(4.dp, (v.toFloat() / maxW * 88f).dp * anim)
    Column(mod, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
        Box(Modifier.width(24.dp).height(barHeight)
            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
            .background(palette.accent.copy(alpha = if (v == 0) 0.2f else 1f)))
        Text(LocaleHelper.dayName(ctx, cal.time), fontSize = 11.sp, color = Tok.sub, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
}

/** 时间线：左 accent 圆点，中标签 + 时长，右起止时刻。 */
@Composable
internal fun TimelineCard(st: AppState, ctx: Context) {
    val palette = LocalPalette.current
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Calendar(tint = palette.accent) }, title = stringResource(R.string.act_timeline),
            trailing = { AllTrailing() })
        st.records.forEach { r -> TimelineRow(r, ctx) }
    }
}

@Composable
private fun TimelineRow(r: Record, ctx: Context) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.padding(top = 8.dp).size(10.dp).clip(CircleShape).background(palette.accent))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.act_focus_session_label), fontSize = 17.sp, fontWeight = Tok.w600,
                    color = palette.accent, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                Text(stringResource(R.string.act_time_range, clockMin(r.startMin), clockMin(r.endMin)),
                    fontSize = Tok.fsSub, color = Tok.sub)
            }
            Text(durationText(ctx, r.sec), fontSize = 24.sp, fontWeight = Tok.w700, color = Tok.ink,
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** 时长：满分满秒走格式串，仅分走分钟资源，仅秒走复数资源。 */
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

/** “N 个 Focus 时段 / M 分钟”汇总行：时段走复数，分钟走分钟资源。 */
@Composable
internal fun sessionMinLine(ctx: Context, sessions: Int, minutes: Int): String =
    stringResource(R.string.act_summary_line,
        pluralStringResource(R.plurals.act_focus_sessions, sessions, sessions),
        LocaleHelper.durationMin(ctx, minutes))

/** 卡片尾部「全部 ›」，本轮仅按压。 */
@Composable
internal fun AllTrailing() {
    PressableRow(onClick = {}) {
        Text(stringResource(R.string.common_all), fontSize = Tok.body, color = Tok.faint)
        Chevron(color = Tok.faint, size = 14.dp)
    }
}

/** 底部通栏胶囊：主按钮 accent 实心，次按钮 ghost 透明描边；本轮仅按压。 */
@Composable
internal fun BottomPills() {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
        PillBtn(ghost = false) {
            Text(stringResource(R.string.act_share), fontSize = 18.sp, fontWeight = Tok.w600,
                color = LocalPalette.current.onAccent)
        }
        PillBtn(ghost = true) {
            Text(stringResource(R.string.act_edit), fontSize = 18.sp, fontWeight = Tok.w600, color = Tok.ink)
        }
    }
}

@Composable
private fun PillBtn(ghost: Boolean, content: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(999.dp))
        .background(if (ghost) Color.Transparent else if (pressed) palette.accentDark else palette.accent)
        .then(if (ghost) Modifier.border(1.dp, Tok.stroke, RoundedCornerShape(999.dp)) else Modifier)
        .clickable(interactionSource = interaction, indication = null, onClick = {}), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) { content() }
}

/** 当日分钟数 → HH:mm（纯数字补零，不涉及语言文案）。 */
private fun clockMin(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

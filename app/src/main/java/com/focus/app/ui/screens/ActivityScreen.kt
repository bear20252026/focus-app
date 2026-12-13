package com.focus.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.ui.common.a11y
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.SectionHead
import java.util.Calendar
import java.util.Date

/** 活动页组装：顶栏 + 标题 + 各展示卡（纯展示块见 ActivityParts.kt）。 */
@Composable
internal fun ActivityScreen(st: AppState, mod: Modifier = Modifier) {
    val ctx = LocalContext.current
    val now = remember { Date() }
    Column(
        modifier = mod.padding(PaddingValues(
            top = Tok.screenPadTop, start = Tok.screenPadH,
            end = Tok.screenPadH, bottom = Tok.screenPadBottom,
        )),
    ) {
        ActivityTopBar(st)
        Text(stringResource(R.string.act_title), fontSize = Tok.h1, fontWeight = Tok.w800,
            color = Tok.ink, letterSpacing = Type.letterSpacing(st.lang),
            modifier = Modifier.padding(vertical = 8.dp))
        WeekStrip(ctx, now)
        GoalCard(st)
        SummaryCard(st, ctx)
        RecentCard(st, ctx, now)
        TaskActivityCard(st, ctx)
        TimelineCard(st, ctx)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line).padding(bottom = 14.dp))
        BottomPills()
    }
}

/** 顶栏：左设置圆钮；右日历回仪表板，分享/添加/更多本轮仅按压。 */
@Composable
private fun ActivityTopBar(st: AppState) {
    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        CircleBtn(onClick = { st.push(Route.Settings) },
            mod = Modifier.a11y(R.string.act_desc_settings)) {
            Ico.User(tint = Tok.ink)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            ToolBtn(stringResource(R.string.act_desc_calendar), { st.setTab(Route.Dashboard) }) {
                Ico.Calendar(tint = Tok.ink)
            }
            ToolBtn(stringResource(R.string.act_desc_share), {}) { Ico.Share(tint = Tok.ink) }
            ToolBtn(stringResource(R.string.act_desc_add), {}) { Ico.Plus(tint = Tok.ink) }
            ToolBtn(stringResource(R.string.act_desc_more), {}) { Ico.Dots(tint = Tok.ink) }
        }
    }
}

/** 工具条透明按钮 44×38，按压底 chipBg。 */
@Composable
private fun ToolBtn(desc: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(Modifier.size(width = 44.dp, height = 38.dp).clip(RoundedCornerShape(999.dp))
        .background(if (pressed) Tok.chipBg else Color.Transparent)
        .semantics { contentDescription = desc }.clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center) { content() }
}

/** 近期活动：分段 + 区间摘要 + 7 柱 + 纵轴；0 值柱 alpha 0.2，入场逐根延迟。 */
@Composable
private fun RecentCard(st: AppState, ctx: Context, now: Date) {
    val palette = LocalPalette.current
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Bars(tint = palette.accent) }, title = stringResource(R.string.act_recent),
            trailing = { AllTrailing() })
        SegRow()
        val start = remember(now) { Calendar.getInstance().apply { time = now; add(Calendar.DAY_OF_YEAR, -6) } }
        val endDay = remember(now) { Calendar.getInstance().apply { time = now }.get(Calendar.DAY_OF_MONTH) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.act_range_week), fontSize = 13.sp, color = Tok.sub)
            Text(sessionMinLine(ctx, st.stats.sessions, st.stats.focusMinutes), fontSize = 22.sp, fontWeight = Tok.w700,
                color = Tok.ink, modifier = Modifier.padding(vertical = 2.dp))
            Text(stringResource(R.string.act_range_label, LocaleHelper.monthDay(ctx, start.time), endDay),
                fontSize = 12.sp, color = Tok.sub)
        }
        Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom) {
            val week = st.week
            val maxW = maxOf(1, week.maxOrNull() ?: 1)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                week.forEachIndexed { i, v -> BarCol(Modifier.weight(1f), ctx, now, v, maxW, i) }
            }
            AxisCol(st.goal)
        }
    }
}

/** 三段区间控件：仅第一段为本周（本轮唯一数据），另两段只做视觉态。 */
@Composable
private fun SegRow() {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(999.dp))
        .background(Tok.panelDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        SegBtn(stringResource(R.string.act_range_week), true)
        SegBtn(stringResource(R.string.act_range_10d), false)
        SegBtn(stringResource(R.string.act_range_month), false)
    }
}

@Composable
private fun RowScope.SegBtn(label: String, selected: Boolean) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(999.dp))
        .background(if (selected) palette.accent else Color.Transparent)
        .clickable(interactionSource = interaction, indication = null, onClick = {}), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 15.sp, fontWeight = if (selected) Tok.w600 else Tok.w400,
            color = if (selected) palette.onAccent else Tok.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** 纵轴刻度：goal(3) → 0 四档，垂直均匀分布，底留 28dp 对齐柱底。 */
@Composable
private fun AxisCol(goal: Int) {
    Column(Modifier.width(14.dp).height(120.dp).padding(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        repeat(goal + 1) { i -> Text((goal - i).toString(), fontSize = 11.sp, color = Tok.muted) }
    }
}

/** 任务活动卡：关联任务名 + 汇总副行；任务缺失回退到专注。 */
@Composable
private fun TaskActivityCard(st: AppState, ctx: Context) {
    val palette = LocalPalette.current
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Pie(tint = palette.accent) }, title = stringResource(R.string.act_task_activity))
        PressableRow(onClick = {}) {
            val task = st.taskById(st.timerTaskId)
            val title = task?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.timer_focus)
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, fontWeight = Tok.w600, color = Tok.ink,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(sessionMinLine(ctx, st.stats.sessions, st.stats.focusMinutes), fontSize = 12.sp, color = Tok.sub,
                    modifier = Modifier.padding(top = 4.dp))
            }
            Box(Modifier.size(26.dp).clip(CircleShape).background(palette.accent))
            Chevron(color = Tok.faint, size = 14.dp)
        }
    }
}

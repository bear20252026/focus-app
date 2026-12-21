package com.focus.app.ui.feature.dashboard

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.DateRange
import com.focus.app.core.LocaleHelper
import com.focus.app.core.TimelineSegment
import com.focus.app.core.TimelineLayout
import com.focus.app.core.minuteOfDay
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.LsRole
import com.focus.app.ui.theme.QuoteFamily
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.theme.Type
import com.focus.app.ui.components.Card
import com.focus.app.ui.components.GoalRing
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.Pill
import com.focus.app.ui.components.SectionHead
import com.focus.app.ui.components.WeekdayFamily
import com.focus.app.ui.components.clockMinOfDay
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.components.weekdayRes
import com.focus.app.ui.navigation.FocusRoute

// 时间线几何：08:00–20:00 共 13 格，每格 56dp，左侧 56dp 刻度栏。
/**
 * R27 仪表板比例锁定（对齐设计稿 1170×2532 = 390×844dp @3x 的视觉重量）：
 * 标题 30sp；引言大引号 108sp 实心灰、正文 16.5sp/27sp 行高、左右各多留 16dp（总侧边距 36dp）、
 * 署名 13.5sp 右对齐；活动概要卡「星期四」24sp、圆环 88dp/描边 10dp/中心字 20sp；
 * 顶栏圆钮 46dp 白底细描边。改这些数前先对照 r27/r28 验收图。
 */
internal object DashboardMetrics {
    const val TITLE_SP = 30f
    const val TITLE_LINE_SP = 34f
    const val QUOTE_MARK_SP = 36f
    const val QUOTE_MARK_LINE_SP = 18f
    const val QUOTE_BODY_SP = 14f
    const val QUOTE_BODY_LINE_SP = 20f
    const val QUOTE_BODY_MAX_LINES = 2
    const val QUOTE_SIDE_EXTRA_DP = 8f
    const val QUOTE_BYLINE_SP = 12f
    const val QUOTE_BYLINE_LINE_SP = 16f
    const val WEEKDAY_SP = 24f
    const val WEEKDAY_LINE_SP = 26f
    const val RING_DP = 88f
    const val RING_STROKE_DP = 10f
    const val RING_NUM_SP = 20f
    const val STAT_ICON_DP = 16f
    const val OVERVIEW_PAD_V_DP = 14f
    const val OVERVIEW_HEAD_SP = 17f
    const val TOP_BTN_DP = 46f
    const val TOP_BTN_ICON_DP = 24f
}

/** 仪表板：顶栏 + 引语区 + 活动概要 + 当日时间线。所有时间与数字均由 [state] 派生，屏幕不取系统时钟。 */
@Composable
internal fun DashboardScreen(
    state: DashboardUiState,
    onAction: (DashboardAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    mod: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val order = state.dashOrder
    val hidden = state.dashHidden

    Column(
        modifier = mod
            .verticalScroll(scroll)
            .padding(
                PaddingValues(
                    top = 12.dp + focusTokens.btnSize + 8.dp, start = 20.dp,
                    end = 20.dp, bottom = focusTokens.screenPadBottom,
                ),
            ),
    ) {
        Text(
            stringResource(R.string.dash_title),
            fontSize = DashboardMetrics.TITLE_SP.sp,
            lineHeight = DashboardMetrics.TITLE_LINE_SP.sp, fontWeight = focusTokens.w900,
            letterSpacing = Type.spacing(LsRole.H1), color = focusTokens.ink,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )
        if (state.editing) {
            EditPanel(
                order = order,
                hidden = hidden,
                onToggle = { key -> onAction(DashboardAction.ToggleCardVisibility(key)) },
                onMove = { key, dir -> onAction(DashboardAction.MoveCard(key, dir)) },
            )
        }
        // 首屏视觉中心：今日 Focus 概要 hero 卡（进度环 / 时段数 / 专注·短休·长休 breakdown）。
        order.forEach { key ->
            when (DashModule.byKey(key)) {
                DashModule.OVERVIEW -> if (!hidden.contains(key)) OverviewCard(state)
                DashModule.TIMELINE -> if (!hidden.contains(key)) TimelineCard(state, onAction)
            }
        }
        // 引言收为紧凑 editorial 页脚卡，不占首屏 40% 视口。
        QuoteBlock(state.quote)
    }
}

/** 可编排卡片枚举：引语为固定装饰，不参与显隐 / 排序。 */
private enum class DashModule(val key: String, val labelRes: Int) {
    OVERVIEW("overview", R.string.dash_overview),
    TIMELINE("timeline", R.string.dash_edit_timeline);

    companion object {
        fun byKey(key: String): DashModule = entries.firstOrNull { it.key == key } ?: OVERVIEW
    }
}

/** 引语页脚（紧凑 editorial 卡）：收在概要 / 时间线之后，最多 2 行斜体正文 + 小字署名。 */
@Composable
private fun QuoteBlock(quote: com.focus.app.domain.model.Quote) {
    val side = DashboardMetrics.QUOTE_SIDE_EXTRA_DP.dp
    Card(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.dash_quote_mark),
                fontFamily = QuoteFamily,
                fontSize = DashboardMetrics.QUOTE_MARK_SP.sp,
                lineHeight = DashboardMetrics.QUOTE_MARK_LINE_SP.sp,
                letterSpacing = Type.spacing(LsRole.QuoteMark),
                color = focusTokens.quoteMark,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                quote.text,
                fontFamily = QuoteFamily, fontStyle = FontStyle.Italic,
                fontSize = DashboardMetrics.QUOTE_BODY_SP.sp,
                lineHeight = DashboardMetrics.QUOTE_BODY_LINE_SP.sp,
                letterSpacing = Type.spacing(LsRole.QuoteBody),
                color = focusTokens.quoteText, textAlign = TextAlign.Center,
                maxLines = DashboardMetrics.QUOTE_BODY_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(start = side, end = side, top = 2.dp),
            )
            Text(
                quote.byline,
                fontFamily = QuoteFamily,
                fontSize = DashboardMetrics.QUOTE_BYLINE_SP.sp,
                lineHeight = DashboardMetrics.QUOTE_BYLINE_LINE_SP.sp,
                color = focusTokens.sub,
                textAlign = TextAlign.End, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(start = side, end = side, top = 2.dp),
            )
        }
    }
}

/** 编辑态面板：逐行显隐开关 + 上移 / 下移；变更即时回写设置仓持久化。 */
@Composable
private fun EditPanel(
    order: List<String>,
    hidden: Set<String>,
    onToggle: (String) -> Unit,
    onMove: (String, Int) -> Unit,
) {
    Card(Modifier.padding(bottom = 14.dp)) {
        Text(
            stringResource(R.string.dash_edit_title),
            fontSize = focusTokens.cardTitle, fontWeight = focusTokens.w700, color = focusTokens.ink,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        order.forEachIndexed { index, key ->
            val module = DashModule.byKey(key)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(module.labelRes),
                    Modifier.weight(1f),
                    fontSize = focusTokens.body, color = focusTokens.ink,
                )
                CompactStep(
                    enabled = index > 0,
                    desc = stringResource(R.string.dash_edit_up),
                    onClick = { onMove(key, -1) },
                ) { Ico.ChevronsUp(tint = focusTokens.ink) }
                CompactStep(
                    enabled = index < order.lastIndex,
                    desc = stringResource(R.string.dash_edit_down),
                    onClick = { onMove(key, 1) },
                ) { Ico.ChevronsDown(tint = focusTokens.ink) }
                CompactStep(
                    enabled = true,
                    desc = if (hidden.contains(key))
                        stringResource(R.string.dash_edit_show)
                    else stringResource(R.string.dash_edit_hide),
                    onClick = { onToggle(key) },
                ) {
                    if (hidden.contains(key)) Ico.XCircle(tint = focusTokens.faint)
                    else Ico.CheckCircle(tint = focusTokens.ink)
                }
            }
        }
    }
}

/** 编辑面板内 36dp 紧凑操作钮：禁用态不响应点击；无障碍标签挂在语义层。 */
@Composable
private fun CompactStep(
    enabled: Boolean,
    desc: String,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .then(if (enabled) Modifier else Modifier.alpha(0.35f))
            .semantics { contentDescription = desc }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 活动概要：星期 + 今日时段数圆环 + 三格统计。数字全部来自核心派生快照。 */
@Composable
private fun OverviewCard(state: DashboardUiState) {
    val palette = LocalPalette.current
    val goalTrack = focusTokens.goalTrack
    val goalArc = focusTokens.goalArc
    val summary = state.summary
    Card(
        Modifier.padding(bottom = 12.dp),
        pad = PaddingValues(
            start = 18.dp, end = 18.dp,
            top = DashboardMetrics.OVERVIEW_PAD_V_DP.dp,
            bottom = DashboardMetrics.OVERVIEW_PAD_V_DP.dp,
        ),
    ) {
        Row(
            Modifier.padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico.Bars(tint = palette.accent)
            Text(
                stringResource(R.string.dash_overview),
                fontSize = DashboardMetrics.OVERVIEW_HEAD_SP.sp,
                fontWeight = focusTokens.w700, color = focusTokens.ink,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(focusTokens.line))
        Text(
            stringResource(weekdayRes(WeekdayFamily.Dash, state.weekdayIndex)),
            fontSize = DashboardMetrics.WEEKDAY_SP.sp,
            lineHeight = DashboardMetrics.WEEKDAY_LINE_SP.sp,
            fontWeight = focusTokens.w800, letterSpacing = Type.spacing(LsRole.DayTitle),
            color = focusTokens.ink,
            modifier = Modifier.padding(top = 10.dp),
        )
        val goalTotal = state.goal.coerceAtLeast(1)
        val goalPct = minOf(1f, state.segmentsToday.toFloat() / goalTotal)
        GoalRing(
            progress = goalPct,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp).size(DashboardMetrics.RING_DP.dp)
                .align(Alignment.CenterHorizontally),
            trackColor = goalTrack,
            arcColor = goalArc,
            strokeDp = DashboardMetrics.RING_STROKE_DP,
            innerPadDp = 11f,
        ) {
            Text(
                state.segmentsToday.toString(), style = tnumStyle,
                fontSize = DashboardMetrics.RING_NUM_SP.sp, fontWeight = focusTokens.w700, color = focusTokens.goalNum,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val icon = DashboardMetrics.STAT_ICON_DP.dp
            StatCell(Modifier.weight(1f), { Ico.Lamp(size = icon, tint = focusTokens.faint) },
                stringResource(R.string.dash_label_focus), state.minutesToday)
            StatCell(Modifier.weight(1f), { Ico.Coffee(size = icon, tint = focusTokens.faint) },
                stringResource(R.string.timer_phase_short), summary.shortMinutes)
            StatCell(Modifier.weight(1f), { Ico.Sofa(size = icon, tint = focusTokens.faint) },
                stringResource(R.string.timer_phase_long), summary.longMinutes)
        }
    }
}

/** 单格统计：图标 + 标签，数值 + 单位。 */
@Composable
private fun RowScope.StatCell(
    mod: Modifier, icon: @Composable () -> Unit, label: String, value: Int,
) {
    Column(mod, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            icon()
            Text(
                label, fontSize = 12.sp, fontWeight = focusTokens.w700,
                letterSpacing = Type.spacing(LsRole.StatLabel), color = focusTokens.faint,
            )
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value.toString(), style = tnumStyle, fontSize = focusTokens.statVal, fontWeight = focusTokens.w700, color = focusTokens.ink)
            Text(
                stringResource(R.string.dash_unit_min),
                fontSize = 13.sp, fontWeight = focusTokens.w500, color = focusTokens.ink,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** 当日时间线：窗口按当天记录自适应；刻度间距 400dp/小时线性映射真实分钟；
 *  多条按实际时间纵向堆叠、重叠时分道避让；可视高度上限 420dp，超出内部滚动。 */
@Composable
private fun TimelineCard(state: DashboardUiState, onAction: (DashboardAction) -> Unit) {
    val palette = LocalPalette.current
    val dateHead = LocaleHelper.yearMonthDay(state.lang, state.nowMs, state.zone)
    val segs = state.timeline
    val nowMin = minuteOfDay(state.nowMs, state.zone)
    val win = TimelineLayout.windowFor(
        segs.minOfOrNull { it.startMin },
        segs.maxOfOrNull { it.endMin },
        nowMin,
    )
    val (lanes, laneCount) = TimelineLayout.assignLanes(segs)
    val contentH = TimelineLayout.contentHeightDp(win).dp
    val viewportH = TimelineLayout.viewportHeightDp(win).dp

    Card(Modifier.padding(bottom = 12.dp)) {
        SectionHead(
            icon = { Ico.Timeline(tint = palette.accent) },
            title = dateHead,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(focusTokens.line))
        if (segs.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(R.string.dash_timeline_empty),
                    fontSize = 14.sp, color = focusTokens.sub, textAlign = TextAlign.Center,
                )
                Pill(
                    Modifier.padding(top = 2.dp),
                    bg = palette.accent,
                    onClick = { onAction(DashboardAction.OpenTimer) },
                ) {
                    Text(
                        stringResource(R.string.dash_empty_cta),
                        fontSize = 15.sp, fontWeight = focusTokens.w600, color = palette.onAccent,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            Box(
                Modifier.fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp)
                    .height(viewportH),
            ) {
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(contentH)) {
                    val availW = maxWidth - TimelineLayout.GUTTER_DP.dp - 8.dp
                    val laneGap = 4.dp
                    val laneW = if (laneCount > 0) (availW - laneGap * (laneCount - 1).toFloat()) / laneCount.toFloat() else availW

                    // 刻度：每 30 分钟一条线；整点/半点都标 HH:MM，首尾即窗口边界。
                    TimelineLayout.ticks(win).forEach { t ->
                        val y = TimelineLayout.yDp(t, win.startMin).dp
                        val lineY = y.coerceIn(0.dp, contentH - 1.dp)
                        Box(
                            Modifier.fillMaxWidth().height(1.dp)
                                .offset(y = lineY).background(focusTokens.line),
                        )
                        Text(
                            clockMinOfDay(t),
                            style = tnumStyle,
                            fontSize = 13.sp, color = focusTokens.faint,
                            modifier = Modifier.offset(y = (lineY - 9.dp).coerceAtLeast(0.dp)),
                        )
                    }
                    // 事件条：位置/高度按分钟线性映射；同刻多条走各自 lane（横向避让，非重叠仍全宽）。
                    segs.forEachIndexed { i, seg ->
                        val top = TimelineLayout.yDp(seg.startMin, win.startMin).dp
                        val h = TimelineLayout.pillHeightDp(seg.startMin, seg.endMin, win.endMin).dp
                        val lane = lanes.getOrElse(i) { 0 }
                        Box(
                            Modifier
                                .offset(x = TimelineLayout.GUTTER_DP.dp + (laneW + laneGap) * lane.toFloat(), y = top)
                                .width(laneW)
                                .height(h)
                                .clip(RoundedCornerShape(8.dp)).background(palette.accentMid),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                pillLabel(seg),
                                style = tnumStyle,
                                fontSize = 12.sp, fontWeight = focusTokens.w500, color = palette.accentDark,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 记录时长：满一分钟显示“分 秒”，否则只显示秒（plurals）。 */
@Composable
private fun recordDuration(sec: Int): String {
    val min = sec / 60
    val remain = sec % 60
    return when {
        min > 0 && remain == 0 -> stringResource(R.string.dash_duration_m, min)
        min > 0 -> stringResource(R.string.dash_duration_ms, min, remain)
        else -> pluralStringResource(R.plurals.dash_plural_second, sec, sec)
    }
}

/** 胶囊文案：起止时刻（时长），起止与时长均来自核心记录段。 */
@Composable
private fun pillLabel(seg: TimelineSegment): String {
    val range = stringResource(R.string.dash_pill_range, clockMinOfDay(seg.startMin), clockMinOfDay(seg.endMin))
    val dur = recordDuration(seg.sec)
    return stringResource(R.string.dash_pill_label, range, dur)
}

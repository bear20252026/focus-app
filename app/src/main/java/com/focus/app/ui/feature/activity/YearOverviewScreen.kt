package com.focus.app.ui.feature.activity

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Repo
import com.focus.app.core.isoToMs
import com.focus.app.core.localDateIso
import com.focus.app.core.toCore
import com.focus.app.ui.components.Card
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Type
import com.focus.app.ui.theme.focusTokens

/**
 * 年度概览（#18 特性化迁移）：渲染全年 12 个月，可折叠 / 可滚动。
 * 大标题「YYYY年」+ 12 张月度卡：月份（主题色）+ 活跃天数；两列统计（Focus 时段 / 专注时间，
 * 趋势对比上一等长周期：上升绿 / 下降红 / 持平灰，无基线隐藏）；展开后按日期列出当月有
 * Focus 记录的日期行。点日期行 → 选中该日并返回活动页。
 *
 * 纯数据快照来自 [ActivityUiState]；聚合复用核心纯函数（[Repo]）在观察到的记录上现算。
 */
@Composable
internal fun YearOverviewScreen(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    mod: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val ctx = LocalContext.current
    val zone = state.zone
    val coreRecords = state.records.map { it.toCore() }
    val year = state.nowIso.substring(0, 4).toIntOrNull() ?: 0
    val minutes = Repo.yearMonths(coreRecords, year, zone)
    val extras = state.monthExtras
    val names = ctx.resources.getStringArray(R.array.act_months)
    val selectedIso = state.selectedMs?.let { localDateIso(it, zone) } ?: state.nowIso
    val currentMonth = state.nowIso.substring(5, 7).toIntOrNull() ?: 1
    var expandedMonth by remember { mutableStateOf(currentMonth) }

    Column(
        mod
            .verticalScroll(scroll)
            .padding(
                // 顶部让出浮层关闭圆钮（statusBarsPadding 已由内容槽注入；12dp topActionInset + 46dp 圆钮 + 12dp 间距）。
                top = 12.dp + 46.dp + 12.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = focusTokens.screenPadBottomNoNav,
            ),
    ) {
        Text(
            stringResource(R.string.act_year_title, year),
            fontSize = focusTokens.h1, fontWeight = focusTokens.w900, color = focusTokens.ink,
            letterSpacing = Type.letterSpacing(state.lang),
            modifier = Modifier.padding(bottom = 10.dp),
        )

        (1..12).forEach { m ->
            val monthIdx = m - 1
            val expanded = expandedMonth == m
            val minutesMonth = minutes[monthIdx]
            val extra = extras[monthIdx]
            val sessionDelta = Repo.monthSessionDelta(coreRecords, year, m, zone)
            val secDelta = Repo.monthSecDelta(coreRecords, year, m, zone)
            val dayExtras = remember(state.records.size, year, m) {
                Repo.monthDayExtras(coreRecords, year, m, zone)
            }

            Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .clickable { expandedMonth = if (expanded) -1 else m }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            names[monthIdx],
                            fontSize = 20.sp, fontWeight = focusTokens.w700,
                            color = LocalPalette.current.accent,
                        )
                        Text(
                            ctx.resources.getQuantityString(
                                R.plurals.act_active_days, extra.activeDays, extra.activeDays,
                            ),
                            style = tnumStyle, fontSize = 13.sp, color = focusTokens.sub,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            extra.sessions.toString(), style = tnumStyle,
                            fontSize = 16.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                        )
                        Text(
                            LocaleHelper.durationMin(ctx, minutesMonth), style = tnumStyle,
                            fontSize = 13.sp, color = focusTokens.sub,
                        )
                    }
                    Ico.ChevronDown(size = 20.dp, tint = focusTokens.sub)
                }

                if (expanded) {
                    // 两列月度统计：Focus 时段 / 专注时间；趋势对比上月，不再写死绿色上箭头。
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.act_stat_focus_session), fontSize = 14.sp, color = focusTokens.sub)
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    extra.sessions.toString(), style = tnumStyle,
                                    fontSize = 26.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                                )
                                if (sessionDelta.hasBaseline) TrendBadge(sessionDelta.trend)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.act_stat_focus_time), fontSize = 14.sp, color = focusTokens.sub)
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    LocaleHelper.durationMin(ctx, minutesMonth), style = tnumStyle,
                                    fontSize = 26.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                                )
                                if (secDelta.hasBaseline) TrendBadge(secDelta.trend)
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(focusTokens.line))

                    if (dayExtras.isEmpty()) {
                        Text(
                            stringResource(R.string.act_year_empty),
                            fontSize = focusTokens.body, color = focusTokens.sub,
                            modifier = Modifier.padding(vertical = 18.dp, horizontal = 4.dp),
                        )
                    } else {
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            dayExtras.forEachIndexed { idx, day ->
                                val ms = isoToMs(day.iso, zone)
                                val dayInfo = dayInfoAt(ms, zone)
                                val highlighted = day.iso == selectedIso
                                val rowShape = RoundedCornerShape(14.dp)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .clip(rowShape)
                                        .background(if (highlighted) focusTokens.chipBg else Color.Transparent)
                                        .clickable {
                                            onAction(ActivityAction.SelectDate(ms))
                                            onNavigate(FocusRoute.Activity)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "${dayInfo.month}/${dayInfo.dayOfMonth} ${LocaleHelper.dayName(state.lang, ms)}",
                                            fontSize = 15.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            stringResource(R.string.act_stat_focus_session),
                                            fontSize = 13.sp, color = focusTokens.sub,
                                            modifier = Modifier.padding(top = 6.dp),
                                        )
                                        Text(
                                            stringResource(R.string.act_stat_focus_time),
                                            fontSize = 13.sp, color = focusTokens.sub,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                    Column(Modifier.width(96.dp)) {
                                        Text(
                                            day.sessions.toString(), style = tnumStyle,
                                            fontSize = 15.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                                        )
                                        Text(
                                            LocaleHelper.durationMin(ctx, day.minutes), style = tnumStyle,
                                            fontSize = 15.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                                            modifier = Modifier.padding(top = 16.dp),
                                        )
                                    }
                                    Chevron(color = focusTokens.chev, size = 16.dp)
                                }
                                if (idx < dayExtras.lastIndex) {
                                    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(focusTokens.line))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

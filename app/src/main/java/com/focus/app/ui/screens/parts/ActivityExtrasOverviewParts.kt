package com.focus.app.ui.screens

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
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.MonthExtra
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.core.isoToMs
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.tnumStyle
import com.focus.app.ui.shell.UiBridge

/**
 * 年度概览（R27 按设计稿重做）：大标题「YYYY年」+ 当月白色圆角大卡：
 * 月份（主题蓝）+ 折叠箭头 + 活跃天数；两列统计（Focus 时段 / 专注时间 + 绿双上箭头）；
 * 分隔线下按日期倒序列出当月有 Focus 记录的日期行，右侧数值 + 箭头。
 * 点日期行 → 切回活动页并选中该日；× 关闭回活动页（浮层 TopBars 统一提供）。
 */

/**
 * 月度补充统计委托：时段数 / 活跃天数聚合已下沉 core（[Repo.monthExtras] / ActivityRepository.monthExtras），
 * 屏幕只读取结果；本签名保留以兼容既有调用与测试。分钟数仍取 [AppState.yearMonths]。
 */
internal fun monthExtras(st: AppState, year: Int): List<MonthExtra> =
    st.monthExtras(year)

@Composable
internal fun YearOverviewScreen(
    st: AppState,
    bridge: UiBridge,
    mod: Modifier = Modifier,
    scroll: ScrollState = ScrollState(0),
) {
    val ctx = LocalContext.current
    val year = st.nowDate.year
    val monthIdx = st.nowDate.month - 1
    val minutes = st.yearMonths(year)
    val extras = monthExtras(st, year)
    val names = ctx.resources.getStringArray(R.array.act_months)
    var expanded by remember { mutableStateOf(true) }
    val zone = st.clock.zone()
    val selectedIso = LocaleHelper.isoDate(bridge.actSelectedMs.value ?: st.nowDate.ms, zone)

    val prefix = "%04d-%02d".format(year, st.nowDate.month)
    val monthIsos = remember(st.records, year, st.nowDate.month, selectedIso) {
        st.records.filter { it.kind == Record.KIND_FOCUS && Repo.plausible(it) }
            .map { Repo.recordDate(it, zone) }
            .filter { it.startsWith(prefix) }
            .distinct()
            .sortedDescending()
    }
    val m = minutes[monthIdx]
    val e = extras[monthIdx]

    Column(
        mod
            .verticalScroll(scroll)
            .padding(
                // 顶部让出浮层关闭圆钮（statusBarsPadding 已由内容槽注入；12dp topActionInset + 46dp 圆钮 + 12dp 间距）。
                top = 12.dp + 46.dp + 12.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = Tok.screenPadBottomNoNav,
            ),
    ) {
        Text(
            stringResource(R.string.act_year_title, year),
            fontSize = Tok.h1, fontWeight = Tok.w900, color = Tok.ink,
            letterSpacing = Type.letterSpacing(st.lang),
            modifier = Modifier.padding(bottom = 10.dp),
        )

        Card(Modifier.fillMaxWidth()) {
            // 月份头：蓝色月份名 + 活跃天数；右侧折叠箭头（收起/展开当月明细）。
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        names[monthIdx],
                        fontSize = 22.sp, fontWeight = Tok.w700,
                        color = LocalPalette.current.accent,
                    )
                    Text(
                        stringResource(R.string.act_active_days, e.activeDays),
                        style = tnumStyle, fontSize = 14.sp, color = Tok.sub,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Ico.ChevronDown(size = 20.dp, tint = Tok.sub)
            }

            if (expanded) {
                // 两列月度统计：Focus 时段 / 专注时间 + 绿色双上箭头。
                Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.act_stat_focus_session), fontSize = 14.sp, color = Tok.sub)
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                e.sessions.toString(), style = tnumStyle,
                                fontSize = 26.sp, fontWeight = Tok.w700, color = Tok.ink,
                            )
                            Ico.ChevronsUp(size = 18.dp, tint = Tok.up,
                                desc = stringResource(R.string.act_trend_up_desc))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.act_stat_focus_time), fontSize = 14.sp, color = Tok.sub)
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                LocaleHelper.durationMin(ctx, m), style = tnumStyle,
                                fontSize = 26.sp, fontWeight = Tok.w700, color = Tok.ink,
                            )
                            Ico.ChevronsUp(size = 18.dp, tint = Tok.up,
                                desc = stringResource(R.string.act_trend_up_desc))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line))
            }

            if (expanded) {
                if (monthIsos.isEmpty()) {
                    Text(
                        stringResource(R.string.act_year_empty),
                        fontSize = Tok.body, color = Tok.sub,
                        modifier = Modifier.padding(vertical = 18.dp, horizontal = 4.dp),
                    )
                } else {
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        monthIsos.forEachIndexed { idx, iso ->
                            val ms = isoToMs(iso, zone)
                            val day = dayInfoAt(ms, zone)
                            val sm = st.summaryOf(day)
                            val highlighted = iso == selectedIso
                            val rowShape = RoundedCornerShape(14.dp)
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clip(rowShape)
                                    .background(if (highlighted) Tok.chipBg else androidx.compose.ui.graphics.Color.Transparent)
                                    .clickable {
                                        bridge.actSelectedMs.value = ms
                                        st.pop()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${day.month}/${day.dayOfMonth} ${LocaleHelper.dayName(st.lang, ms)}",
                                        fontSize = 15.sp, fontWeight = Tok.w700, color = Tok.ink,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        stringResource(R.string.act_stat_focus_session),
                                        fontSize = 13.sp, color = Tok.sub,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                    Text(
                                        stringResource(R.string.act_stat_focus_time),
                                        fontSize = 13.sp, color = Tok.sub,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                                Column(Modifier.width(96.dp)) {
                                    Text(
                                        sm.focus.count.toString(), style = tnumStyle,
                                        fontSize = 15.sp, fontWeight = Tok.w700, color = Tok.ink,
                                    )
                                    Text(
                                        LocaleHelper.durationMin(ctx, sm.focusMinutes), style = tnumStyle,
                                        fontSize = 15.sp, fontWeight = Tok.w700, color = Tok.ink,
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                                Chevron(color = Tok.chev, size = 16.dp)
                            }
                            if (idx < monthIsos.lastIndex) {
                                Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(Tok.line))
                            }
                        }
                    }
                }
            }
        }
    }
}

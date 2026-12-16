package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.MonthExtra
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.tnumStyle

/**
 * 年度概览（从 [ActivityExtras.kt] 机械拆分，行为等价）。
 * 月度补充统计委托签名保留以兼容既有调用与测试；指标标 [DoubleUpChevron] 在 [ActivityExtrasParts.kt]。
 */

/**
 * 月度补充统计委托：时段数 / 活跃天数聚合已下沉 core（[Repo.monthExtras] / ActivityRepository.monthExtras），
 * 屏幕只读取结果；本签名保留以兼容既有调用与测试。分钟数仍取 [AppState.yearMonths]。
 */
internal fun monthExtras(st: AppState, year: Int): List<MonthExtra> =
    st.monthExtras(year)

/** 年度概览整页：12 个月行，点击展开当月 Focus 时段 / 专注时间；数据全部来自 core 聚合与 records。 */
@Composable
internal fun YearOverviewScreen(
    st: AppState,
    mod: Modifier = Modifier,
    scroll: ScrollState = ScrollState(0),
) {
    val ctx = LocalContext.current
    val year = st.nowDate.year
    val minutes = st.yearMonths(year)
    val extras = monthExtras(st, year)
    val names = ctx.resources.getStringArray(R.array.act_months)
    var expanded by remember { mutableStateOf(st.nowDate.month - 1) }

    Column(
        mod
            .verticalScroll(scroll)
            .padding(
                top = 12.dp, start = 16.dp, end = 16.dp,
                bottom = Tok.screenPadBottomNoNav,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // R18：关闭圆钮已提升到 AppShell 浮层，这里留等宽占位保持标题对齐。
            Spacer(Modifier.size(44.dp))
            Text(
                stringResource(R.string.act_year_title, year),
                fontSize = Tok.h1, fontWeight = Tok.w900, color = Tok.ink,
                letterSpacing = Type.letterSpacing(st.lang),
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        val total = minutes.sum()
        if (total == 0) {
            Card(Modifier.padding(top = 18.dp)) {
                Text(stringResource(R.string.act_year_empty), fontSize = Tok.body, color = Tok.sub)
            }
        } else {
        repeat(12) { i ->
            val m = minutes[i]
            val e = extras[i]
            val has = m > 0 || e.sessions > 0
            Card(Modifier.padding(top = if (i == 0) 18.dp else 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        expanded = if (expanded == i) -1 else i
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            names[i],
                            fontSize = 20.sp, fontWeight = Tok.w700,
                            color = if (has) LocalPalette.current.accent else Tok.sub,
                        )
                        Text(
                            stringResource(R.string.act_active_days, e.activeDays),
                            style = tnumStyle,
                            fontSize = 14.sp, color = Tok.sub,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Chevron(color = Tok.chev, size = 18.dp)
                }
                if (expanded == i) {
                    Box(
                        Modifier.fillMaxWidth().padding(top = 14.dp)
                            .height(1.dp).background(Tok.line),
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.act_stat_focus_session),
                                fontSize = 14.sp, color = Tok.sub,
                            )
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    e.sessions.toString(),
                                    style = tnumStyle,
                                    fontSize = Tok.statVal, fontWeight = Tok.w700, color = Tok.ink,
                                )
                                DoubleUpChevron(Modifier.padding(start = 6.dp))
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.act_stat_focus_time),
                                fontSize = 14.sp, color = Tok.sub,
                            )
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    LocaleHelper.durationMin(ctx, m),
                                    style = tnumStyle,
                                    fontSize = Tok.statVal, fontWeight = Tok.w700, color = Tok.ink,
                                )
                                DoubleUpChevron(Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

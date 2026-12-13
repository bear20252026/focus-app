package com.focus.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SectionHead
import com.focus.app.ui.common.SquareBtn
import java.util.Date

// 时间线几何：08:00–20:00 共 13 格，每格 56dp，左侧 56dp 刻度栏。
private const val START_HOUR = 8
private const val END_HOUR = 20
private const val MIN_DAY_MIN = 480
private val ROW_H = 56.dp
private val GUTTER = 56.dp
private val MIN_PILL_H = 24.dp

/** 仪表板：顶栏 + 引语卡 + 活动概要 + 当日时间线。 */
@Composable
internal fun DashboardScreen(st: AppState, mod: Modifier = Modifier) {
    val ctx = LocalContext.current
    val now = remember { Date() }
    Column(
        mod = mod,
        contentPadding = PaddingValues(
            top = Tok.screenPadTop, start = Tok.screenPadH,
            end = Tok.screenPadH, bottom = Tok.screenPadBottom,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleBtn(
                onClick = { st.push(Route.Settings) },
                mod = Modifier.semantics { contentDescription = stringResource(R.string.dash_desc_settings) },
            ) { Ico.User(tint = Tok.ink) }
            SquareBtn(
                onClick = { st.push(Route.Settings) },
                mod = Modifier.semantics { contentDescription = stringResource(R.string.dash_desc_settings) },
            ) { Ico.Grid(tint = Tok.ink) }
        }
        Text(
            stringResource(R.string.dash_title),
            fontSize = Tok.h1, fontWeight = Tok.w800, color = Tok.ink,
            modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
        )
        QuoteCard()
        OverviewCard(st)
        TimelineCard(st, ctx, now)
    }
}

/** 固定引语卡：装饰引号 + 引文 + 署名。 */
@Composable
private fun QuoteCard() {
    val palette = LocalPalette.current
    Card(Modifier.padding(bottom = 16.dp)) {
        Text(
            stringResource(R.string.dash_quote_mark),
            fontSize = 74.sp, color = palette.accent.copy(alpha = 0.16f),
        )
        Text(
            stringResource(R.string.dash_quote_text),
            fontSize = Tok.body, color = Tok.ink,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            stringResource(R.string.dash_quote_by),
            fontSize = Tok.sub, color = Tok.sub,
            modifier = Modifier.align(Alignment.End).padding(top = 12.dp),
        )
    }
}

/** 活动概要：星期 + 时段数大圆 + 三格统计。 */
@Composable
private fun OverviewCard(st: AppState) {
    val ctx = LocalContext.current
    val now = remember { Date() }
    val palette = LocalPalette.current
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(
            icon = { Ico.Bars(tint = palette.accent) },
            title = stringResource(R.string.dash_overview),
        )
        Text(
            LocaleHelper.dayName(ctx, now),
            fontSize = 30.sp, fontWeight = Tok.w800, color = Tok.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp),
        )
        Box(
            Modifier.size(150.dp).padding(top = 8.dp, bottom = 22.dp)
                .align(Alignment.Center).background(Tok.panelDeep, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(st.stats.sessions.toString(), fontSize = 34.sp, fontWeight = Tok.w700, color = Tok.sub)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatCell(Modifier.weight(1f), { Ico.Lamp(tint = Tok.faint) },
                stringResource(R.string.dash_label_focus), st.stats.focusMinutes)
            StatCell(Modifier.weight(1f), { Ico.Coffee(tint = Tok.faint) },
                stringResource(R.string.dash_label_break), 0)
            StatCell(Modifier.weight(1f), { Ico.Book(size = 18.dp, tint = Tok.faint) },
                stringResource(R.string.dash_label_break), 0)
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
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            icon()
            Text(label, fontSize = 12.sp, fontWeight = Tok.w700, color = Tok.faint)
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value.toString(), fontSize = 20.sp, fontWeight = Tok.w700, color = Tok.ink)
            Text(
                stringResource(R.string.dash_unit_min),
                fontSize = 13.sp, fontWeight = Tok.w500, color = Tok.ink,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** 当日时间线：08:00–20:00 刻度 + 记录 pill，位置按时长真实映射。 */
@Composable
private fun TimelineCard(st: AppState, ctx: Context, now: Date) {
    val palette = LocalPalette.current
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(
            icon = { Ico.Calendar(tint = palette.accent) },
            title = LocaleHelper.yearMonthDay(ctx, now),
        )
        Box(
            Modifier.fillMaxWidth().padding(top = 10.dp)
                .height((END_HOUR - START_HOUR + 1) * ROW_H),
        ) {
            for (h in START_HOUR..END_HOUR) {
                Box(
                    Modifier.fillMaxWidth().height(ROW_H)
                        .offset(y = (h - START_HOUR) * ROW_H),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(1.dp)
                            .align(Alignment.TopStart).background(Tok.line),
                    )
                    Text(
                        String.format("%02d:00", h),
                        fontSize = 13.sp, color = Tok.faint,
                        modifier = Modifier.align(Alignment.TopStart).offset(y = (-9).dp),
                    )
                }
            }
            st.records.forEach { r ->
                val top = ((r.startMin - MIN_DAY_MIN) / 60f) * ROW_H
                val height = max(MIN_PILL_H, (r.sec / 3600f) * ROW_H)
                Box(
                    Modifier.fillMaxWidth().padding(start = GUTTER, end = 8.dp)
                        .offset(y = top).height(height)
                        .clip(RoundedCornerShape(8.dp)).background(palette.accentMid),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        recordDuration(r.sec),
                        fontSize = 12.sp, fontWeight = Tok.w500, color = palette.accentDark,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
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
    return if (min > 0) stringResource(R.string.dash_duration_ms, min, remain)
    else pluralStringResource(R.plurals.dash_plural_second, sec, sec)
}

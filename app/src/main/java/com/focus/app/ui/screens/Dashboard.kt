package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.core.AppState
import com.focus.app.core.DateRange
import com.focus.app.core.LocalPalette
import com.focus.app.core.QuoteFamily
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.core.TimelineSegment
import com.focus.app.ui.common.a11y
import com.focus.app.R
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SectionHead
import com.focus.app.ui.common.SquareBtn

// 时间线几何：08:00–20:00 共 13 格，每格 56dp，左侧 56dp 刻度栏。
private const val START_HOUR = 8
private const val END_HOUR = 20
private val ROW_H = 56.dp
private val GUTTER = 56.dp

// 原型 CSS 专用色（Tok 中性灰阶未覆盖的取色点，屏幕内集中定义，禁止散落自造）。
private val QuoteMarkColor = Color(0xFF9AA0A6)
private val QuoteTextColor = Color(0xFF54585E)
private val TimelineLine = Color(0xFFF1F2F4)

/** 星期资源下标：0 = 周日 … 6 = 周六，与 [AppState.weekdayIndex] 对齐。 */
private val WeekdayRes = listOf(
    R.string.dash_week_sun, R.string.dash_week_mon, R.string.dash_week_tue,
    R.string.dash_week_wed, R.string.dash_week_thu, R.string.dash_week_fri,
    R.string.dash_week_sat,
)

/** 仪表板：顶栏 + 引语卡 + 活动概要 + 当日时间线。所有时间与数字均由 [st] 派生，屏幕不取系统时钟。 */
@Composable
internal fun DashboardScreen(
    st: AppState,
    mod: Modifier = Modifier,
    scroll: ScrollState = ScrollState(0),
) {
    Column(
        modifier = mod
            .verticalScroll(scroll)
            .padding(
                PaddingValues(
                    top = Tok.screenPadTop, start = 20.dp,
                    end = 20.dp, bottom = Tok.screenPadBottom,
                ),
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleBtn(
                onClick = { st.push(Route.Settings) },
                mod = Modifier.a11y(R.string.dash_desc_settings),
            ) { Ico.User(tint = Tok.ink) }
            SquareBtn(
                onClick = { st.push(Route.Settings) },
                mod = Modifier.a11y(R.string.dash_desc_settings),
            ) { Ico.Grid(tint = Tok.ink) }
        }
        Text(
            stringResource(R.string.dash_title),
            fontSize = Tok.h1, lineHeight = 43.2.sp, fontWeight = Tok.w900,
            letterSpacing = Tok.lsH1, color = Tok.ink,
            modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
        )
        QuoteCard()
        OverviewCard(st)
        TimelineCard(st)
    }
}

/** 固定引语卡：衬线大引号 + 衬线斜体引文 + 右对齐署名（原型 Georgia, italic）。 */
@Composable
private fun QuoteCard() {
    Card(
        mod = Modifier.padding(top = 2.dp, bottom = 16.dp),
        pad = PaddingValues(start = 22.dp, end = 22.dp, top = 30.dp, bottom = 24.dp),
    ) {
        Text(
            stringResource(R.string.dash_quote_mark),
            fontFamily = QuoteFamily, fontSize = 74.sp, lineHeight = 44.4.sp,
            letterSpacing = (-4).sp, color = QuoteMarkColor,
        )
        Text(
            stringResource(R.string.dash_quote_text),
            fontFamily = QuoteFamily, fontStyle = FontStyle.Italic,
            fontSize = Tok.quote, lineHeight = 28.sp, letterSpacing = 0.1.sp,
            color = QuoteTextColor,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            stringResource(R.string.dash_quote_by),
            fontFamily = QuoteFamily, fontSize = Tok.fsSub, color = Tok.sub,
            textAlign = TextAlign.End,
            modifier = Modifier.align(Alignment.End).padding(top = 12.dp),
        )
    }
}

/** 活动概要：星期 + 今日时段数大圆 + 三格统计。数字全部来自 core 派生 API。 */
@Composable
private fun OverviewCard(st: AppState) {
    val palette = LocalPalette.current
    val summary = st.rangeSummary(DateRange.TODAY)
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(
            icon = { Ico.Bars(tint = palette.accent) },
            title = stringResource(R.string.dash_overview),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line))
        Text(
            stringResource(WeekdayRes[st.weekdayIndex.coerceIn(0, 6)]),
            fontSize = Tok.dayTtl, fontWeight = Tok.w800, letterSpacing = Tok.lsDayTtl,
            color = Tok.ink,
            modifier = Modifier.padding(top = 18.dp, bottom = 4.dp),
        )
        Box(
            Modifier.size(150.dp).padding(top = 8.dp, bottom = 22.dp)
                .align(Alignment.CenterHorizontally).background(Tok.panelDeep, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(st.segmentsToday().toString(), fontSize = Tok.zeroNum, fontWeight = Tok.w700, color = Tok.sub)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatCell(Modifier.weight(1f), { Ico.Lamp(tint = Tok.faint) },
                stringResource(R.string.dash_label_focus), st.minutes(DateRange.TODAY))
            StatCell(Modifier.weight(1f), { Ico.Coffee(tint = Tok.faint) },
                stringResource(R.string.dash_label_break), summary.shortMinutes)
            StatCell(Modifier.weight(1f), { Ico.Book(tint = Tok.faint) },
                stringResource(R.string.dash_label_reading), summary.readingMinutes)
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
            Text(
                label, fontSize = 12.sp, fontWeight = Tok.w700,
                letterSpacing = 0.4.sp, color = Tok.faint,
            )
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value.toString(), fontSize = Tok.statVal, fontWeight = Tok.w700, color = Tok.ink)
            Text(
                stringResource(R.string.dash_unit_min),
                fontSize = 13.sp, fontWeight = Tok.w500, color = Tok.ink,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** 当日时间线：08:00–20:00 刻度 + 今日记录胶囊，位置/高度由 core 时间轴 API 给出。 */
@Composable
private fun TimelineCard(st: AppState) {
    val palette = LocalPalette.current
    val day = st.nowDate
    val dateHead = stringResource(
        R.string.dash_date_full,
        day.year, day.month, day.dayOfMonth,
    )
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(
            icon = { Ico.Calendar(tint = palette.accent) },
            title = dateHead,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line))
        Box(
            Modifier.fillMaxWidth().padding(top = 10.dp)
                .height(ROW_H * (END_HOUR - START_HOUR + 1)),
        ) {
            for (h in START_HOUR..END_HOUR) {
                Box(
                    Modifier.fillMaxWidth().height(ROW_H)
                        .offset(y = ROW_H * (h - START_HOUR)),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(1.dp)
                            .align(Alignment.TopStart).background(TimelineLine),
                    )
                    Text(
                        String.format("%02d:00", h),
                        fontSize = 13.sp, color = Tok.faint,
                        modifier = Modifier.align(Alignment.TopStart).offset(y = (-9).dp),
                    )
                }
            }
            st.timelineToday().forEach { seg ->
                Box(
                    Modifier.fillMaxWidth().padding(start = GUTTER, end = 8.dp)
                        .offset(y = seg.top.dp).height(seg.height.dp)
                        .clip(RoundedCornerShape(8.dp)).background(palette.accentMid),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        pillLabel(seg),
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

/** 分钟数 → HH:MM（与语言无关，core 时钟格式化出口）。 */
private fun clockMin(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

/** 胶囊文案：起止时刻（时长），起止与时长均来自 core 记录段。 */
@Composable
private fun pillLabel(seg: TimelineSegment): String {
    val range = stringResource(R.string.dash_pill_range, clockMin(seg.startMin), clockMin(seg.endMin))
    val dur = recordDuration(seg.sec)
    return stringResource(R.string.dash_pill_label, range, dur)
}

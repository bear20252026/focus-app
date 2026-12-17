package com.focus.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.focus.app.core.AppState
import com.focus.app.core.DateRange
import com.focus.app.core.LocalPalette
import com.focus.app.core.LsRole
import com.focus.app.core.QuoteFamily
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.core.TimelineSegment
import com.focus.app.R
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SectionHead
import com.focus.app.ui.common.tnumStyle

// 时间线几何：08:00–20:00 共 13 格，每格 56dp，左侧 56dp 刻度栏。
/**
 * R27 仪表板比例锁定（对齐设计稿 1170×2532 = 390×844dp @3x 的视觉重量）：
 * 标题 30sp；引言大引号 108sp 实心灰、正文 16.5sp/27sp 行高、左右各多留 16dp（总侧边距 36dp）、
 * 署名 13.5sp 右对齐；活动概要卡「星期四」24sp、圆环 88dp/描边 10dp/中心字 20sp；
 * 顶栏圆钮 46dp 白底细描边。改这些数前先对照 r27/r28 验收图。
 */
object DashboardMetrics {
    const val TITLE_SP = 30f
    const val TITLE_LINE_SP = 36f
    const val QUOTE_MARK_SP = 108f
    const val QUOTE_MARK_LINE_SP = 56f
    const val QUOTE_BODY_SP = 16.5f
    const val QUOTE_BODY_LINE_SP = 27f
    const val QUOTE_BODY_MAX_LINES = 4
    const val QUOTE_SIDE_EXTRA_DP = 16f
    const val QUOTE_BYLINE_SP = 13.5f
    const val QUOTE_BYLINE_LINE_SP = 19f
    const val WEEKDAY_SP = 24f
    const val WEEKDAY_LINE_SP = 30f
    const val RING_DP = 88f
    const val RING_STROKE_DP = 10f
    const val RING_NUM_SP = 20f
    const val STAT_ICON_DP = 16f
    const val OVERVIEW_PAD_V_DP = 14f
    const val OVERVIEW_HEAD_SP = 17f
    const val TOP_BTN_DP = 46f
    const val TOP_BTN_ICON_DP = 24f
}

private const val START_HOUR = 8
private const val END_HOUR = 20
private val ROW_H = 56.dp
private val GUTTER = 56.dp

/** 星期资源下标：0 = 周日 … 6 = 周六，与 [AppState.weekdayIndex] 对齐。 */
private val WeekdayRes = listOf(
    R.string.dash_week_sun, R.string.dash_week_mon, R.string.dash_week_tue,
    R.string.dash_week_wed, R.string.dash_week_thu, R.string.dash_week_fri,
    R.string.dash_week_sat,
)

/** 仪表板：顶栏 + 引语区 + 活动概要 + 当日时间线。所有时间与数字均由 [st] 派生，屏幕不取系统时钟。 */
@Composable
internal fun DashboardScreen(
    st: AppState,
    bridge: com.focus.app.ui.shell.UiBridge,
    mod: Modifier = Modifier,
    scroll: ScrollState = ScrollState(0),
) {
    // 编辑态（R18 提升到浮层共享）：顺序 / 显隐由 SettingsRepository 持久化，重启后保持；本地仅做可变镜像。
    val editing by bridge.dashEditing
    val order = remember { mutableStateListOf(*st.dashOrder.toTypedArray()) }
    val hidden = remember { mutableStateSetOf(*st.dashHidden.toTypedArray()) }

    Column(
        modifier = mod
            .verticalScroll(scroll)
            .padding(
                PaddingValues(
                    // R18：顶栏圆钮已提升到 AppShell 浮层，内容顶部留出 12dp + 46dp 圆钮高度。
                    top = 12.dp + Tok.btnSize + 8.dp, start = 20.dp,
                    end = 20.dp, bottom = Tok.screenPadBottom,
                ),
            ),
    ) {
        Text(
            stringResource(R.string.dash_title),
            fontSize = DashboardMetrics.TITLE_SP.sp,
            lineHeight = DashboardMetrics.TITLE_LINE_SP.sp, fontWeight = Tok.w900,
            letterSpacing = Type.spacing(LsRole.H1), color = Tok.ink,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )
        if (editing) {
            EditPanel(
                order = order,
                hidden = hidden,
                onToggle = { key ->
                    if (hidden.contains(key)) hidden.remove(key) else hidden.add(key)
                    st.toggleDashHidden(key)
                },
                onMove = { key, dir ->
                    val i = order.indexOf(key)
                    val j = (i + dir).coerceIn(0, order.lastIndex)
                    if (i != j) {
                        val moved = order.removeAt(i)
                        order.add(j, moved)
                        st.setDashOrder(order)
                    }
                },
            )
        }
        QuoteBlock(st.quote)
        order.forEach { key ->
            when (DashModule.byKey(key)) {
                DashModule.OVERVIEW -> if (!hidden.contains(key)) OverviewCard(st)
                DashModule.TIMELINE -> if (!hidden.contains(key)) TimelineCard(st)
            }
        }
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

/** 引语区（VIDEO_FACTS §7 / R27 设计稿比例）：无卡片包裹，直接落在 Tok.bg 浅灰底上；
 *  大实心灰衬线引号 + 缩一档的衬线斜体居中正文（左右更宽边距，最多 4 行）+ 右对齐小字署名。
 *  R27：正文 / 署名取自本次进程选定的 [quote]（[AppState.quote]，冷启动轮播）；字符串已由
 *  QuotesEn 静态初始化折行拼好，这里不做任何解析或重建，换行交给 Text 自动换行。 */
@Composable
private fun QuoteBlock(quote: com.focus.app.core.Quote) {
    val side = DashboardMetrics.QUOTE_SIDE_EXTRA_DP.dp
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.dash_quote_mark),
            fontFamily = QuoteFamily,
            fontSize = DashboardMetrics.QUOTE_MARK_SP.sp,
            lineHeight = DashboardMetrics.QUOTE_MARK_LINE_SP.sp,
            letterSpacing = Type.spacing(LsRole.QuoteMark),
            color = Tok.quoteMark,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            quote.text,
            fontFamily = QuoteFamily, fontStyle = FontStyle.Italic,
            fontSize = DashboardMetrics.QUOTE_BODY_SP.sp,
            lineHeight = DashboardMetrics.QUOTE_BODY_LINE_SP.sp,
            letterSpacing = Type.spacing(LsRole.QuoteBody),
            color = Tok.quoteText, textAlign = TextAlign.Center,
            maxLines = DashboardMetrics.QUOTE_BODY_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(start = side, end = side, top = 10.dp),
        )
        Text(
            quote.byline,
            fontFamily = QuoteFamily,
            fontSize = DashboardMetrics.QUOTE_BYLINE_SP.sp,
            lineHeight = DashboardMetrics.QUOTE_BYLINE_LINE_SP.sp,
            color = Tok.sub,
            textAlign = TextAlign.End, maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(start = side, end = side, top = 6.dp),
        )
    }
}

/** 编辑态面板：逐行显隐开关 + 上移 / 下移；变更即时回写 SettingsRepository 持久化。 */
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
            fontSize = Tok.cardTitle, fontWeight = Tok.w700, color = Tok.ink,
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
                    fontSize = Tok.body, color = Tok.ink,
                )
                CompactStep(
                    enabled = index > 0,
                    desc = stringResource(R.string.dash_edit_up),
                    onClick = { onMove(key, -1) },
                ) { Ico.Prev(tint = Tok.ink) }
                CompactStep(
                    enabled = index < order.lastIndex,
                    desc = stringResource(R.string.dash_edit_down),
                    onClick = { onMove(key, 1) },
                ) { Ico.Next(tint = Tok.ink) }
                CompactStep(
                    enabled = true,
                    desc = if (hidden.contains(key))
                        stringResource(R.string.dash_edit_show)
                    else stringResource(R.string.dash_edit_hide),
                    onClick = { onToggle(key) },
                ) {
                    if (hidden.contains(key)) Ico.XCircle(tint = Tok.faint)
                    else Ico.CheckCircle(tint = Tok.ink)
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
            .semantics { contentDescription = desc }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 活动概要：星期 + 今日时段数圆环 + 三格统计（R27 按设计稿收紧：星期 24sp、圆环 88dp、
 *  统计行完整落在底部计时胶囊上方）。数字全部来自 core 派生 API。 */
@Composable
private fun OverviewCard(st: AppState) {
    val palette = LocalPalette.current
    val summary = st.rangeSummary(DateRange.TODAY)
    Card(
        Modifier.padding(bottom = 12.dp),
        pad = PaddingValues(
            start = 18.dp, end = 18.dp,
            top = DashboardMetrics.OVERVIEW_PAD_V_DP.dp,
            bottom = DashboardMetrics.OVERVIEW_PAD_V_DP.dp,
        ),
    ) {
        // 卡内标题行：蓝色柱图标 + 17sp 标题，收紧下留白（不改变其他屏 SectionHead 默认值）。
        Row(
            Modifier.padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico.Bars(tint = palette.accent)
            Text(
                stringResource(R.string.dash_overview),
                fontSize = DashboardMetrics.OVERVIEW_HEAD_SP.sp,
                fontWeight = Tok.w700, color = Tok.ink,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line))
        Text(
            stringResource(WeekdayRes[st.weekdayIndex.coerceIn(0, 6)]),
            fontSize = DashboardMetrics.WEEKDAY_SP.sp,
            lineHeight = DashboardMetrics.WEEKDAY_LINE_SP.sp,
            fontWeight = Tok.w800, letterSpacing = Type.spacing(LsRole.DayTitle),
            color = Tok.ink,
            modifier = Modifier.padding(top = 10.dp),
        )
        // 暖橙色空心进度圆环：外圈目标轨 + 暖橙弧描边，内圆纯白不填橙饼，中心橙色时段数。
        val goalTotal = st.goal.coerceAtLeast(1)
        val goalPct = minOf(1f, st.segmentsToday().toFloat() / goalTotal)
        // 注意：size 必须保持 1:1 正方形（padding 放外层）——若把不对称纵向 padding 写在
        // size 之后，内容区变成非正方形，matchParentSize 的内圆会被 CircleShape 裁成椭圆
        //（R24 CI 出图 04-dashboard 暴露）。
        Box(
            Modifier.padding(top = 2.dp, bottom = 6.dp).size(DashboardMetrics.RING_DP.dp)
                .align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = DashboardMetrics.RING_STROKE_DP.dp.toPx()
                val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
                val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
                val style = Stroke(stroke, cap = StrokeCap.Round)
                drawArc(Tok.goalTrack, 0f, 360f, false, topLeft, arcSize, style = style)
                if (goalPct > 0f) drawArc(Tok.goalArc, -90f, goalPct * 360f, false, topLeft, arcSize, style = style)
            }
            // 内圆纯白：半径 = 88/2 - 11 = 33dp，露完整 10dp 空心环（描边居中在外圈轨道上）。
            Box(Modifier.matchParentSize().padding(11.dp).clip(CircleShape).background(Tok.card),
                contentAlignment = Alignment.Center) {
                Text(
                    st.segmentsToday().toString(), style = tnumStyle,
                    fontSize = DashboardMetrics.RING_NUM_SP.sp, fontWeight = Tok.w700, color = Tok.goalNum,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val icon = DashboardMetrics.STAT_ICON_DP.dp
            StatCell(Modifier.weight(1f), { Ico.Lamp(size = icon, tint = Tok.faint) },
                stringResource(R.string.dash_label_focus), st.minutes(DateRange.TODAY))
            StatCell(Modifier.weight(1f), { Ico.Coffee(size = icon, tint = Tok.faint) },
                stringResource(R.string.dash_label_break), summary.shortMinutes)
            StatCell(Modifier.weight(1f), { Ico.Book(size = icon, tint = Tok.faint) },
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
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            icon()
            Text(
                label, fontSize = 12.sp, fontWeight = Tok.w700,
                letterSpacing = Type.spacing(LsRole.StatLabel), color = Tok.faint,
            )
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value.toString(), style = tnumStyle, fontSize = Tok.statVal, fontWeight = Tok.w700, color = Tok.ink)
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
                            .align(Alignment.TopStart).background(Tok.line),
                    )
                    Text(
                        String.format("%02d:00", h),
                        style = tnumStyle,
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
                        style = tnumStyle,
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

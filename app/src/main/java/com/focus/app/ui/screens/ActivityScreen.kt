package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.ActSheet
import com.focus.app.core.ActivityDateTitle
import com.focus.app.core.AppState
import com.focus.app.core.DateRange
import com.focus.app.core.DayInfo
import com.focus.app.core.Record
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.core.isoToMs
import com.focus.app.core.isoWeekdayIndex
import com.focus.app.ui.shell.UiBridge
import com.focus.app.ui.common.BubbleOverlay
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.SectionHead
import com.focus.app.ui.common.tnumStyle
import com.focus.app.ui.common.a11y

/**
 * 活动页内容区：独立滚动卡片列。固定前景 Header（顶栏行 + 大标题 + 正序日期条 + 渐变羽化）
 * 已在 R23 #5 提升到外壳 [AppShell] 的 GlassOverlayLayer 浮层（见 [ActivityHeaderBand]），
 * 本屏不再自建屏内录制层；浮层兄弟子树直接读外壳 LocalBackdrop，不构成自引用环。
 *
 * 备注：Header 顶部状态栏 inset 由外壳浮层统一注入；内容列顶部占位由浮层测量回传的
 * [headerHeight] 给出，首屏卡片不被固定 Header 遮挡。
 */
@Composable
internal fun ActivityScreen(
    st: AppState,
    bridge: UiBridge,
    mod: Modifier = Modifier,
    scroll: ScrollState = ScrollState(0),
    headerHeight: Dp = 0.dp,
) {
    val editing = bridge.actEditing.value
    // R27：选中日期与标题/目标环/概要卡联动（默认跟随今天；仅会话内 UI 态）。
    val selectedMs = bridge.actSelectedMs.value ?: st.nowDate.ms
    val selectedDay = if (LocaleHelper.isoDate(selectedMs) == st.nowDate.iso) st.nowDate
    else dayInfoAt(selectedMs, st.clock.zone())
    Box(mod.fillMaxSize()) {
        // 独立垂直滚动，卡片从 Header 下方穿过。
        Column(
            modifier = Modifier
                .verticalScroll(scroll)
                .padding(PaddingValues(
                    top = headerHeight, start = Tok.screenPadH,
                    end = Tok.screenPadH, bottom = Tok.screenPadBottom,
                )),
        ) {
            // 编辑态：顶部编排面板（上移 / 下移 / 隐藏 / 显示），顺序与隐藏态来自 bridge。
            if (editing) ActivityEditPanel(bridge)
            bridge.actOrder.forEach { key ->
                if (key !in bridge.actHidden) ActCardByKey(key, st, selectedDay)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line).padding(bottom = 14.dp))
            BottomPills(st)
        }
    }
}

/** 活动卡片键 → 内容卡（与 [UiBridge] 的 ACT_CARD_KEYS 一一对应）。 */
@Composable
private fun ActCardByKey(key: String, st: AppState, day: DayInfo = st.nowDate) {
    when (key) {
        "goal" -> GoalCard(st, day)
        "summary" -> SummaryCard(st, day)
        "recent" -> RecentCard(st)
        "task" -> TaskActivityCard(st)
        else -> ActivityTimelineCard(st)
    }
}

/** 活动卡片编辑面板：逐卡上移 / 下移 / 隐藏(红 -) / 显示；隐藏卡真实不渲染。 */
@Composable
private fun ActivityEditPanel(bridge: UiBridge) {
    Card(Modifier.padding(bottom = 14.dp)) {
        Text(
            stringResource(R.string.act_edit_title),
            fontSize = Tok.cardTitle, fontWeight = Tok.w700, color = Tok.ink,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        bridge.actOrder.forEachIndexed { index, key ->
            val hidden = key in bridge.actHidden
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    actCardLabel(key), Modifier.weight(1f),
                    fontSize = Tok.body, color = Tok.ink,
                )
                if (hidden) {
                    PanelStep(
                        desc = stringResource(R.string.dash_edit_show),
                        enabled = true,
                        onClick = { bridge.actHidden.remove(key) },
                    ) { Ico.CheckCircle(tint = Tok.ink) }
                } else {
                    PanelStep(
                        desc = stringResource(R.string.dash_edit_up),
                        enabled = index > 0,
                        onClick = { moveActCard(bridge, index, -1) },
                    ) { Ico.Prev(tint = Tok.ink) }
                    PanelStep(
                        desc = stringResource(R.string.dash_edit_down),
                        enabled = index < bridge.actOrder.lastIndex,
                        onClick = { moveActCard(bridge, index, 1) },
                    ) { Ico.Next(tint = Tok.ink) }
                    PanelStep(
                        desc = stringResource(R.string.dash_edit_hide),
                        enabled = true,
                        onClick = { bridge.actHidden.add(key) },
                    ) { Ico.XCircle(tint = Tok.danger) }
                }
            }
        }
    }
}

/** 卡片顺序移动：纯函数 [actMove] 结果回写 bridge 顺序表。 */
private fun moveActCard(bridge: UiBridge, index: Int, dir: Int) {
    val next = actMove(bridge.actOrder.toList(), index, dir)
    bridge.actOrder.clear()
    bridge.actOrder.addAll(next)
}

/** 卡片键 → 面板标签文案。 */
@Composable
private fun actCardLabel(key: String): String = stringResource(
    when (key) {
        "goal" -> R.string.act_edit_card_goal
        "summary" -> R.string.act_edit_card_summary
        "recent" -> R.string.act_edit_card_recent
        "task" -> R.string.act_edit_card_task
        else -> R.string.act_edit_card_timeline
    },
)

/** 编辑面板内 36dp 紧凑操作钮：禁用态不响应点击；无障碍标签挂在语义层。 */
@Composable
private fun PanelStep(desc: String, enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .semantics { contentDescription = desc }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * 活动页固定前景 Header 浮层（R23 #5 提升到外壳 GlassOverlayLayer）：顶栏行 / 大标题 / 日期条；
 * 滚动时位置完全不动，卡片从日期条下沿的渐变羽化处穿过。外壳兄弟子树采样外壳录制层，
 * 屏内不再自建录制层。测量出的整带高度经 [onHeight] 回传内容列做顶部占位。
 */
@Composable
internal fun ActivityHeaderBand(st: AppState, bridge: UiBridge, onHeight: (Dp) -> Unit) {
    val density = LocalDensity.current
    Box(Modifier.fillMaxWidth().statusBarsPadding()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Tok.bg)
                .onGloballyPositioned { onHeight(with(density) { it.size.height.toDp() }) },
        ) {
            // R25 顶部收紧（按设计稿 1170×2532 比例实测）：顶栏上留白 46→14dp、标题上下 8→4/2dp、
            // 日期条垂直留白 10→4dp / 圆 38→34dp / 字-圆间距 7→4dp、底部羽化 24→12dp；
            // 整带高度较改版前缩短 ≈80dp，首屏按设计稿露出「每日目标 / 活动概要」卡片主体。
            // R27：顶栏上留白 14→12dp，与仪表板/任务 TopActionsOverlay 的 topActionInset 对齐，
            // 三个主 Tab 的设置头像圆钮同坐标同尺寸（左上角白圆钮 46dp）。
            Column(Modifier.padding(start = Tok.screenPadH, end = Tok.screenPadH)
                .padding(top = 12.dp)) {
                ActivityTopBar(st, bridge)
                // R27 标题规则：今天 / 昨天 / 前天 / 更早显示完整年月日（随选中日期变化）。
                val selMs = bridge.actSelectedMs.value ?: st.nowDate.ms
                val selIso = LocaleHelper.isoDate(selMs)
                val selDay = if (selIso == st.nowDate.iso) st.nowDate else dayInfoAt(selMs, st.clock.zone())
                val todayLabel = stringResource(R.string.act_title)
                val titleText = ActivityDateTitle.label(
                    lang = st.lang,
                    offsetDays = ActivityDateTitle.offsetDays(st.nowDate.iso, selIso),
                    selectedMs = selDay.ms,
                    todayLabel = todayLabel,
                    yesterdayLabel = stringResource(R.string.act_title_yesterday),
                    dayBeforeLabel = stringResource(R.string.act_title_day_before),
                )
                Text(titleText, fontSize = Tok.h1, fontWeight = Tok.w800,
                    color = Tok.ink, letterSpacing = Type.letterSpacing(st.lang),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
                WeekStrip(st, bridge)
            }
            // 底部渐变羽化：Tok.bg → 透明，上滑卡片从此线下方穿过，避免硬边。
            Box(Modifier.fillMaxWidth().height(12.dp)
                .background(Brush.verticalGradient(listOf(Tok.bg, Color.Transparent))))
        }
    }
}

/** 顶栏：左设置圆钮；右玻璃胶囊内 日历 / 分享 / 添加 / 更多 四枚工具钮。 */
@Composable
private fun ActivityTopBar(st: AppState, bridge: UiBridge) {
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(onClick = { st.push(Route.Settings) },
                mod = Modifier.a11y(R.string.act_desc_settings)) {
                Ico.User(size = 24.dp, tint = Tok.ink)
            }
            // R27：「…」点击后原地替换为白色圆角胶囊（蓝色编辑图标 +「编辑活动」），无压暗遮罩/下拉卡；
            // 再次点空白 / 返回恢复四钮玻璃胶囊。
            if (bridge.actMenuOpen.value && !bridge.actEditing.value) {
                val palette = LocalPalette.current
                val actEditEntryDesc = stringResource(R.string.act_edit_menu)
                Row(
                    Modifier
                        .width(190.dp).height(46.dp)
                        .shadow(2.dp, RoundedCornerShape(999.dp), clip = false)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Tok.card)
                        .border(1.dp, Tok.hair, RoundedCornerShape(999.dp))
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                            bridge.actMenuOpen.value = false
                            bridge.actEditing.value = true
                        }
                        .semantics { contentDescription = actEditEntryDesc },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Ico.EditPanel(size = 20.dp, tint = palette.accent)
                    Text(
                        stringResource(R.string.act_edit_menu),
                        fontSize = 15.sp, fontWeight = Tok.w600, color = Tok.ink,
                        modifier = Modifier.padding(start = 6.dp), maxLines = 1,
                    )
                }
            } else {
                // 顶栏工具胶囊：中档玻璃外壳（顶栏档），四枚工具钮共用同一玻璃背板。
                GlassSurface(
                    mod = Modifier.padding(4.dp),
                    shape = RoundedCornerShape(999.dp),
                    role = GlassRole.Bar,
                    base = Color.Transparent,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ToolBtn(stringResource(R.string.act_desc_calendar), { st.push(Route.YearOverview) }) {
                            Ico.Calendar(tint = Tok.ink)
                        }
                        ToolBtn(stringResource(R.string.act_desc_share), { st.openActSheet(ActSheet.SHARE) }) {
                            Ico.Share(tint = Tok.ink)
                        }
                        ToolBtn(stringResource(R.string.act_desc_add), { st.push(Route.ActivityAdd) }) {
                            Ico.Plus(tint = Tok.ink)
                        }
                        val editing = bridge.actEditing.value
                        ToolBtn(
                            desc = stringResource(if (editing) R.string.act_edit_done else R.string.act_desc_more),
                            onClick = {
                                if (editing) {
                                    bridge.actEditing.value = false
                                    bridge.resetActLayout()
                                } else {
                                    bridge.actMenuOpen.value = true
                                }
                            },
                        ) {
                            if (editing) Ico.Check(tint = Tok.ink) else Ico.Dots(tint = Tok.ink)
                        }
                    }
                }
            }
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

/** 近期活动：分段 + 区间摘要 + 柱图 + 纵轴；三段（本周 / 过去 10 天 / 本月）均取真实聚合；0 值柱 alpha 0.2。 */
@Composable
private fun RecentCard(st: AppState) {
    val ctx = LocalContext.current
    val palette = LocalPalette.current
    var range by remember { mutableStateOf(DateRange.WEEK) }
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Bars(tint = palette.accent) }, title = stringResource(R.string.act_recent),
            trailing = { AllTrailing(st) })
        SegRow(st, range) { range = it }
        // R25：柱图按「专注分钟」画（与汇总同一口径）：本周段走周起始对齐窗口（alignedWeekStats +
        // alignedWeekMinuteBars，含周起始偏好），过去 10 天 / 本月走滚动 / 自然月窗口。
        val palette = LocalPalette.current
        val stats = if (range == DateRange.WEEK) st.alignedWeekStats() else st.rangeStats(range)
        val buckets = when (range) {
            DateRange.WEEK -> st.alignedWeekMinuteBars()
            else -> st.dailyMinuteBuckets(range)
        }
        val base = st.nowDate
        val zone = st.clock.zone()
        val startMs = isoToMs(st.rangeStartIso(range), zone)
        val endIso = if (range == DateRange.WEEK) {
            minOf(buckets.lastOrNull()?.iso ?: st.today, st.today)
        } else st.today
        val endMs = isoToMs(endIso, zone)
        // 汇总分钟 = 柱桶分钟之和（同一份数据，绝不出现「0 分钟却满格柱」）。
        val minutes = buckets.sumOf { it.count }
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(stringResource(rangeTitleRes(range)), fontSize = 13.sp, color = Tok.sub)
            Text(sessionMinLine(ctx, stats.sessions, minutes), style = tnumStyle, fontSize = 22.sp, fontWeight = Tok.w700,
                color = Tok.ink, modifier = Modifier.padding(vertical = 2.dp))
            Text(stringResource(R.string.act_range_label,
                LocaleHelper.monthDay(ctx, startMs), LocaleHelper.monthDay(ctx, endMs)),
                fontSize = 12.sp, color = Tok.sub)
        }
        // 柱图：7 等分柱列（weight）对齐同一基线；柱高 = 分钟 / 纵轴顶；0 值画 3dp 底线条；
        // 标签单列居中在柱下；纵轴刻度按真实最大值取 nice 步长、与绘图区等高均布（0 在最底）。
        val ticks = chartAxisTicks(buckets.maxOfOrNull { it.count } ?: 0)
        val axisTop = ticks.first().coerceAtLeast(1)
        val plotH = 96.dp
        val labelH = 20.dp
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth().height(plotH), verticalAlignment = Alignment.Bottom) {
                    buckets.forEach { b ->
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                            val frac = b.count.toFloat() / axisTop
                            val h = if (b.count <= 0) 3.dp else maxOf(4.dp, (plotH - 2.dp) * frac)
                            val wMod = when (barWidthMode(buckets.size)) {
                                0 -> Modifier.width(16.dp)
                                1 -> Modifier.width(10.dp)
                                else -> Modifier.fillMaxWidth(0.5f).widthIn(max = 5.dp)
                            }
                            Box(wMod.height(h)
                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(palette.accent.copy(alpha = if (b.count <= 0) 0.28f else 1f)))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(labelH), verticalAlignment = Alignment.Top) {
                    buckets.forEachIndexed { i, b ->
                        Box(Modifier.weight(1f).padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
                            Text(if (barLabelVisible(buckets.size, i)) barLabel(range, base, b.iso, i) else "",
                                fontSize = 10.5.sp, color = Tok.sub, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            Column(Modifier.padding(start = 4.dp).width(16.dp).height(plotH),
                verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                ticks.forEach { t ->
                    Text(t.toString(), style = tnumStyle, fontSize = 10.5.sp, color = Tok.muted)
                }
            }
        }
    }
}

/** 分段区间 → 标题文案资源（本周 / 过去 10 天 / 本月）。 */
private fun rangeTitleRes(range: DateRange): Int = when (range) {
    DateRange.WEEK -> R.string.act_range_week
    DateRange.LAST_10 -> R.string.act_range_10d
    DateRange.MONTH -> R.string.act_range_month
    else -> R.string.act_range_week
}

/** 柱底标签：本周段按柱位 ISO 日期取星期（对齐口径）；过去 10 天按下标相对今天取星期；本月段用日号。 */
@Composable
private fun barLabel(range: DateRange, base: DayInfo, iso: String, index: Int): String = when (range) {
    DateRange.MONTH -> stringResource(R.string.act_day_fmt, iso.substring(8, 10).toIntOrNull() ?: 1)
    DateRange.WEEK -> stringResource(ActivityWeekdayRes[isoWeekdayIndex(iso)])
    else -> stringResource(ActivityWeekdayRes[weekdayAt(base, index)])
}

private val ActivityWeekdayRes = listOf(R.string.act_week_sun, R.string.act_week_mon, R.string.act_week_tue,
    R.string.act_week_wed, R.string.act_week_thu, R.string.act_week_fri, R.string.act_week_sat)

/** 三段区间控件：选中态真实切换，图表 / 汇总 / 区间文案随 [range] 一起更新。 */
@Composable
private fun SegRow(st: AppState, selected: DateRange, onSelect: (DateRange) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(999.dp))
        .background(Tok.panelDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        SegBtn(stringResource(R.string.act_range_week), selected == DateRange.WEEK) { onSelect(DateRange.WEEK) }
        SegBtn(stringResource(R.string.act_range_10d), selected == DateRange.LAST_10) { onSelect(DateRange.LAST_10) }
        SegBtn(stringResource(R.string.act_range_month), selected == DateRange.MONTH) { onSelect(DateRange.MONTH) }
    }
}

@Composable
private fun RowScope.SegBtn(label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(999.dp))
        .then(if (selected) Modifier.shadow(1.dp, RoundedCornerShape(999.dp)).background(Tok.card) else Modifier)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(label, fontSize = 15.sp, fontWeight = if (selected) Tok.w600 else Tok.w400,
            color = if (selected) Tok.ink else Tok.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** 纵轴刻度：goal(3) → 0 四档，垂直均匀分布，底留 28dp 对齐柱底。 */
@Composable
private fun AxisCol(goal: Int) {
    Column(Modifier.width(14.dp).height(120.dp).padding(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        repeat(goal + 1) { i -> Text((goal - i).toString(), style = tnumStyle, fontSize = 11.sp, color = Tok.muted) }
    }
}

/** 任务活动卡：关联任务名 + 汇总副行；无专注记录时走空态。 */
@Composable
private fun TaskActivityCard(st: AppState) {
    val ctx = LocalContext.current
    val palette = LocalPalette.current
    val summary = st.rangeSummary(DateRange.ALL)
    Card(Modifier.padding(bottom = 14.dp)) {
        SectionHead(icon = { Ico.Pie(tint = palette.accent) }, title = stringResource(R.string.act_task_activity))
        if (summary.focus.count == 0) {
            Text(stringResource(R.string.act_task_empty), fontSize = 15.sp, color = Tok.sub,
                modifier = Modifier.padding(vertical = 14.dp))
        } else {
            val focusTaskId = st.records.lastOrNull { it.kind == Record.KIND_FOCUS }?.taskId
            val task = focusTaskId?.let { st.taskById(it) }
            val title = task?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.timer_focus)
            PressableRow(
                onClick = {
                    if (task != null) st.push(Route.Detail(task.id, false))
                    else st.showHint("task_missing")
                },
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 17.sp, fontWeight = Tok.w600, color = Tok.ink,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(sessionMinLine(ctx, summary.focus.count, summary.focusMinutes), style = tnumStyle, fontSize = 12.sp, color = Tok.sub,
                        modifier = Modifier.padding(top = 4.dp))
                }
                Box(Modifier.size(26.dp).clip(CircleShape).background(palette.accent))
                Chevron(color = Tok.faint, size = 14.dp)
            }
        }
    }
}

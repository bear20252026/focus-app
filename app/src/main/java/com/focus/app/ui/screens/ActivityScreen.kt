package com.focus.app.ui.screens

import androidx.compose.foundation.background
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
                if (key !in bridge.actHidden) ActCardByKey(key, st)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line).padding(bottom = 14.dp))
            BottomPills(st)
        }
    }
}

/** 活动卡片键 → 内容卡（与 [UiBridge] 的 ACT_CARD_KEYS 一一对应）。 */
@Composable
private fun ActCardByKey(key: String, st: AppState) {
    when (key) {
        "goal" -> GoalCard(st)
        "summary" -> SummaryCard(st)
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
            Column(Modifier.padding(start = Tok.screenPadH, end = Tok.screenPadH)
                .padding(top = Tok.screenPadTop)) {
                ActivityTopBar(st, bridge)
                Text(stringResource(R.string.act_title), fontSize = Tok.h1, fontWeight = Tok.w800,
                    color = Tok.ink, letterSpacing = Type.letterSpacing(st.lang),
                    modifier = Modifier.padding(vertical = 8.dp))
                WeekStrip(st)
            }
            // 底部渐变羽化：Tok.bg → 透明，上滑卡片从此线下方穿过，避免硬边。
            Box(Modifier.fillMaxWidth().height(24.dp)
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
                Ico.User(tint = Tok.ink)
            }
            // 顶栏工具胶囊：中档玻璃外壳（顶栏档），四枚工具钮共用同一玻璃背板。
            GlassSurface(
                mod = Modifier.padding(4.dp),
                shape = RoundedCornerShape(999.dp),
                role = GlassRole.Bar,
                base = Color.Transparent,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    ToolBtn(stringResource(R.string.act_desc_calendar), { st.setTab(Route.Dashboard) }) {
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

/**
 * 活动页「更多」气泡菜单（挂在浮层全尺寸子树内，遮罩覆盖整屏）：点遮罩 / 返回键先收菜单；
 * 选「编辑活动」关闭菜单并进入卡片编辑态。
 */
@Composable
internal fun ActivityMoreMenu(bridge: UiBridge) {
    BubbleOverlay(
        visible = bridge.actMenuOpen.value,
        onDismiss = { bridge.actMenuOpen.value = false },
        anchor = Alignment.TopEnd,
    ) {
        GlassSurface(
            Modifier.padding(top = 92.dp, end = 14.dp).width(200.dp),
            shape = RoundedCornerShape(Tok.cardRadius),
            role = GlassRole.Capsule,
            base = Color.Transparent,
        ) {
            Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(4.dp)) {
                MenuRow(stringResource(R.string.act_edit_menu)) {
                    bridge.actMenuOpen.value = false
                    bridge.actEditing.value = true
                }
            }
        }
    }
}

/** 气泡菜单单行：按压底 chipBg，整行可点。 */
@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp))
            .background(if (pressed) Tok.chipBg else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontSize = Tok.body, fontWeight = Tok.w600, color = Tok.ink)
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
        val stats = st.rangeStats(range)
        // 「本周」段按周起始偏好对齐（alignedWeekBars，下标 0 = 本周锚点日）；
        // 「过去 10 天 / 本月」仍走滚动 7/10 天或自然月口径（dailyBuckets）。
        val buckets = when (range) {
            DateRange.WEEK -> st.alignedWeekBars()
            else -> st.dailyBuckets(range)
        }
        val base = st.nowDate
        val startMs = isoToMs(st.rangeStartIso(range), st.clock.zone())
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(stringResource(rangeTitleRes(range)), fontSize = 13.sp, color = Tok.sub)
            Text(sessionMinLine(ctx, stats.sessions, stats.focusMinutes), style = tnumStyle, fontSize = 22.sp, fontWeight = Tok.w700,
                color = Tok.ink, modifier = Modifier.padding(vertical = 2.dp))
            Text(stringResource(R.string.act_range_label,
                LocaleHelper.monthDay(ctx, startMs), LocaleHelper.monthDay(ctx, base.ms)),
                fontSize = 12.sp, color = Tok.sub)
        }
        Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom) {
            val maxW = maxOf(1, buckets.maxOfOrNull { it.count } ?: 1)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                buckets.forEachIndexed { i, b ->
                    BarCol(
                        Modifier.weight(1f),
                        barLabel(range, base, b.iso, i),
                        b.count, maxW, i,
                        bucketCount = buckets.size,
                    )
                }
            }
            AxisCol(st.goal)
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

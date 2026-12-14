package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.core.AppState
import com.focus.app.core.DayInfo
import com.focus.app.core.Lang
import com.focus.app.core.LocalPalette
import com.focus.app.core.Tok
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SheetIconBtn
import com.focus.app.ui.common.SheetShadow
import com.focus.app.ui.common.hair
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.tnumStyle

/**
 * 任务相关三张底部弹层：到期日（sheet-due）、时段分配（sheet-alloc）、自定义时长（sheet-dur）。
 * 几何与动效照原型：
 * - 遮罩 rgba(18,20,24,.16) + 3px 模糊（RenderEffect 仅 API≥31，低版本退化为纯色）；
 * - sheet 左/右 14、底 14、圆角 30、底 #F6F7F9、阴影 `0 26px 70px rgba(10,14,22,.26)`；
 * - 入场 cubic-bezier(.16,1.02,.28,1) 420ms（[Motion.sheetIn]），关闭 cubic-bezier(.4,0,.6,1) 260ms；
 * - 顶部 40×5 拖拽把手；左 X 取消、右对勾确认（accent 实心）。
 */

private val SheetHandleColor = Color(0xFFDDE1E7)
private val SheetScrim = Color(0xFF121418)
private val WheelItemH = 36.dp
private val WheelPad = 48.dp

/** 星期资源下标：0 = 周日 … 6 = 周六，与 DayInfo.weekdayIndex 对齐（短标签）。 */
private val WeekdayRes = listOf(
    R.string.task_week_sun, R.string.task_week_mon, R.string.task_week_tue,
    R.string.task_week_wed, R.string.task_week_thu, R.string.task_week_fri,
    R.string.task_week_sat,
)

/** 弹层骨架：B3 跟手下拉 + fling/位移关闭 + spring 回弹 + 下层微缩；遮罩点按关闭。 */
@Composable
internal fun TaskSheet(
    title: String,
    onClose: () -> Unit,
    onConfirm: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalPalette.current
    BottomSheetHost(onClose = onClose, scrim = SheetScrim.copy(alpha = 0.16f)) {
        Column(
            Modifier
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .fillMaxWidth(),
        ) {
            // Sheet 底板：Capsule 档玻璃 + 浅底，阴影保留在玻璃外层。
            GlassSurface(
                Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 26.dp,
                        shape = RoundedCornerShape(Tok.sheetRadius),
                        ambientColor = SheetShadow.copy(alpha = 0.26f),
                        spotColor = SheetShadow.copy(alpha = 0.08f),
                    ),
                shape = RoundedCornerShape(Tok.sheetRadius),
                role = GlassRole.Capsule,
                base = Tok.bg.copy(alpha = 0.55f),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    Box(
                        Modifier
                            .padding(bottom = 10.dp)
                            .align(Alignment.CenterHorizontally)
                            .size(width = 40.dp, height = 5.dp)
                            .clip(CircleShape)
                            .background(SheetHandleColor),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SheetIconBtn(onClick = onClose, desc = stringResource(R.string.sheet_close_desc)) {
                            Ico.X(tint = Tok.ink)
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(title, fontSize = Tok.h2, fontWeight = Tok.w700, color = Tok.ink)
                        }
                        if (onConfirm != null) {
                            SheetIconBtn(onClick = onConfirm, desc = stringResource(R.string.sheet_ok_desc)) {
                                Box(
                                    Modifier.matchParentSize().clip(CircleShape).background(palette.accent),
                                    contentAlignment = Alignment.Center,
                                ) { Ico.Check(size = 20.dp, tint = palette.onAccent) }
                            }
                        } else {
                            Box(Modifier.size(44.dp))
                        }
                    }
                    content()
                }
            }
        }
    }
}

/** 两段式分段选择器（.seg2）：底 #F0F1F4、圆 999、padding 3；选中白底 + 浅阴影 + w600。 */
@Composable
internal fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val segHaptics = rememberHaptics()
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Tok.panelDeep)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .then(
                        if (on) Modifier.shadow(
                            elevation = 1.dp,
                            shape = RoundedCornerShape(999.dp),
                            ambientColor = hair(0.1f),
                            spotColor = hair(0.1f),
                        ) else Modifier,
                    )
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Tok.card else Color.Transparent)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        segHaptics.tick()
                        onSelect(i)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 15.sp,
                    fontWeight = if (on) Tok.w600 else Tok.w400,
                    color = Tok.ink,
                )
            }
        }
    }
}

/**
 * 滚轮选择器（.picker）：高 132，条目 36，上下各 48 留白；选中带 12 圆角灰底带。
 * 数值由时钟/任务派生，条目文案仅做展示，不写死任何具体值。
 */
@Composable
internal fun WheelPicker(
    values: List<String>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = current)
    val wheelHaptics = rememberHaptics()
    LaunchedEffect(current) {
        if (state.firstVisibleItemIndex != current) state.scrollToItem(current)
    }
    LaunchedEffect(state.isScrollInProgress) {
        if (!state.isScrollInProgress) {
            val idx = state.firstVisibleItemIndex.coerceIn(0, values.lastIndex)
            if (idx != current) {
                wheelHaptics.tick()
                onSelect(idx)
                state.animateScrollToItem(idx)
            }
        }
    }
    Box(modifier.height(132.dp)) {
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(WheelItemH)
                .clip(RoundedCornerShape(12.dp))
                .background(Tok.panelDeep),
        )
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = WheelPad),
        ) {
            itemsIndexed(values) { i, v ->
                Box(
                    Modifier.fillMaxWidth().height(WheelItemH),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        v,
                        style = tnumStyle,
                        fontSize = 18.sp,
                        color = Tok.ink,
                    )
                }
            }
        }
    }
}

/** 每月天数；2 月按闰年规则。 */
private fun daysInMonth(y: Int, m: Int): Int {
    val feb = if (y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)) 29 else 28
    return intArrayOf(31, feb, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)[m - 1]
}

/** 当月 1 号星期下标（0=周日）；由当前时钟的星期与日号回推，不取系统日历实例。 */
private fun firstWeekday(base: DayInfo, viewMonth: Int): Int {
    val diff = base.month - viewMonth
    val baseWeekday = base.weekdayIndex
    val baseDow = base.dayOfMonth
    return ((baseWeekday - (baseDow - 1) - diff) % 7 + 7) % 7
}

/** 到期日弹层：月历选择；点选日期即写回草稿并关闭。 */
@Composable
internal fun DueSheet(
    st: AppState,
    currentDue: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val base = st.nowDate
    var viewYear by remember { mutableStateOf(base.year) }
    var viewMonth by remember { mutableStateOf(base.month) }
    val days = daysInMonth(viewYear, viewMonth)
    val firstDow = firstWeekday(base, viewMonth)

    fun shiftMonth(delta: Int) {
        val (y, m) = shiftMonthState(viewYear to viewMonth, delta)
        viewYear = y; viewMonth = m
    }

    TaskSheet(
        title = stringResource(R.string.sheet_due_title),
        onClose = onDismiss,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Tok.card)
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(monthLabel(viewYear, viewMonth, st.lang), fontSize = 17.sp, fontWeight = Tok.w700, color = Tok.ink)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(32.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { shiftMonth(-1) },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Prev(size = 18.dp, tint = Tok.ink) }
                    Box(
                        Modifier.size(32.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { shiftMonth(1) },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Next(size = 18.dp, tint = Tok.ink) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                repeat(7) { i ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(WeekdayRes[i]),
                            fontSize = 12.sp,
                            color = Tok.faint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val cells = firstDow + days
            Column(Modifier.fillMaxWidth()) {
                repeat((cells + 6) / 7) { row ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { col ->
                            val idx = row * 7 + col
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                if (idx >= firstDow && idx < firstDow + days) {
                                    val day = idx - firstDow + 1
                                    val iso = "%04d-%02d-%02d".format(viewYear, viewMonth, day)
                                    val selected = iso == currentDue
                                    val today = iso == st.today
                                    DayCell(
                                        day = day,
                                        selected = selected,
                                        today = today,
                                        onClick = { onPick(iso); onDismiss() },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: Int, selected: Boolean, today: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val bg = when {
        selected -> palette.accent
        else -> Color.Transparent
    }
    val fg = when {
        selected -> palette.onAccent
        else -> Tok.ink
    }
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(day.toString(), style = tnumStyle, fontSize = 16.sp, fontWeight = if (selected) Tok.w600 else Tok.w400, color = fg)
    }
}

/** 月份前后切换；跨年回绕。 */
private fun shiftMonthState(state: Pair<Int, Int>, delta: Int): Pair<Int, Int> {
    var (y, m) = state
    m += delta
    if (m < 1) { m = 12; y-- }
    if (m > 12) { m = 1; y++ }
    return y to m
}

/** 英文月份缩写；日期符号，不进文案资源。 */
private val EnMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** 月份标题（zh `yyyy年M月` / en `MMM yyyy`）；按 core 语言判定，不取系统时间实例。 */
@Composable
private fun monthLabel(y: Int, m: Int, lang: Lang): String {
    val zh = lang == Lang.ZH
    return if (zh) stringResource(R.string.sheet_month_year, y, m) else "${EnMonths[m - 1]} $y"
}

/** 时段分配弹层：时段数 / 小时·分钟双滚轮；确认写回草稿时段数。 */
@Composable
internal fun AllocSheet(
    currentSegs: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(0) }
    var segs by remember { mutableStateOf(currentSegs) }
    var hrs by remember { mutableStateOf(0) }
    var mins by remember { mutableStateOf(0) }

    TaskSheet(
        title = stringResource(R.string.sheet_alloc_title),
        onClose = onDismiss,
        onConfirm = { onPick(segs); onDismiss() },
    ) {
        Text(
            stringResource(R.string.sheet_alloc_question),
            fontSize = 16.sp,
            color = Tok.sub,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Tok.card)
                .padding(16.dp),
        ) {
            Segmented(
                options = listOf(
                    stringResource(R.string.sheet_alloc_seg),
                    stringResource(R.string.sheet_alloc_time),
                ),
                selected = mode,
                onSelect = { mode = it },
            )
            if (mode == 0) {
                WheelPicker(
                    values = (0..20).map { it.toString() },
                    current = segs,
                    onSelect = { segs = it },
                )
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.weight(1f)) {
                        WheelPicker(
                            values = (0..8).map { "$it${stringResource(R.string.sheet_alloc_hour_unit)}" },
                            current = hrs,
                            onSelect = { hrs = it },
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        WheelPicker(
                            values = (0..59).map { "$it${stringResource(R.string.sheet_alloc_min_unit)}" },
                            current = mins,
                            onSelect = { mins = it },
                        )
                    }
                }
            }
        }
    }
}

/** 自定义时长弹层：Focus / 短暂休息 / 长时间休息三行，点行展开内嵌滚轮。 */
@Composable
internal fun DurSheet(
    focus: Int,
    short: Int,
    long: Int,
    onConfirm: (focus: Int, short: Int, long: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var f by remember { mutableStateOf(focus) }
    var s by remember { mutableStateOf(short) }
    var l by remember { mutableStateOf(long) }
    val open = remember { mutableStateMapOf("focus" to true) }

    @Composable
    fun row(key: String, label: String, value: Int, icon: @Composable () -> Unit,
            showDivider: Boolean, onChange: (Int) -> Unit) {
        val expanded = open[key] == true
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        open[key] = !expanded
                    }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(20.dp)) { icon() }
                Text(label, Modifier.weight(1f), fontSize = 17.sp, fontWeight = Tok.w600, color = Tok.ink)
                Text(stringResource(R.string.common_minutes, value), style = tnumStyle, fontSize = 16.sp, color = Tok.sub)
            }
            if (expanded) {
                WheelPicker(
                    values = (0..60).map { it.toString() },
                    current = value,
                    onSelect = onChange,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            if (showDivider) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line))
            }
        }
    }

    TaskSheet(
        title = stringResource(R.string.sheet_dur_title),
        onClose = onDismiss,
        onConfirm = { onConfirm(f, s, l); onDismiss() },
    ) {
        Text(
            stringResource(R.string.sheet_dur_desc1),
            fontSize = 15.sp,
            color = Tok.sub,
            lineHeight = 22.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        Text(
            stringResource(R.string.sheet_dur_desc2),
            fontSize = 15.sp,
            color = Tok.sub,
            lineHeight = 22.sp,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 18.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Tok.card)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            row("focus", stringResource(R.string.sheet_dur_focus), f,
                { Ico.Lamp(tint = Tok.ink) }, showDivider = true) { f = it }
            row("short", stringResource(R.string.timer_phase_short), s,
                { Ico.Coffee(tint = Tok.ink) }, showDivider = true) { s = it }
            row("long", stringResource(R.string.timer_phase_long), l,
                { Ico.Book(tint = Tok.ink) }, showDivider = false) { l = it }
        }
    }
}

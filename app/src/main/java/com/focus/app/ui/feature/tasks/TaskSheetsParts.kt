package com.focus.app.ui.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.domain.model.Lang
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.WeekdayFamily
import com.focus.app.ui.components.weekdayRes
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.theme.AppSans
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens
import java.util.Locale

/** 月历日期格子子件。 */
@Composable
internal fun DayCell(day: Int, selected: Boolean, today: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val bg = when {
        selected -> palette.accent
        else -> Color.Transparent
    }
    val fg = when {
        selected -> palette.onAccent
        else -> focusTokens.ink
    }
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(day.toString(), style = tnumStyle, fontSize = 16.sp, fontWeight = if (selected) focusTokens.w600 else focusTokens.w400, color = fg)
    }
}

/** 表单字段：副标题（.flabel）+ 白色圆角输入框（.field，圆角 22、padding 16/18、16sp）。 */
@Composable
internal fun DraftField(
    label: String,
    value: String,
    placeholder: String,
    multiline: Boolean,
    onChange: (String) -> Unit,
) {
    Text(
        label,
        fontSize = 15.sp,
        color = focusTokens.sub,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
    val palette = LocalPalette.current
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onChange,
        cursorBrush = SolidColor(palette.accent),
        textStyle = TextStyle(
            fontFamily = AppSans,
            fontSize = 16.sp,
            color = focusTokens.ink,
        ),
        minLines = if (multiline) 4 else 1,
        maxLines = if (multiline) 6 else 1,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(focusTokens.card)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 16.sp, color = focusTokens.faint)
                }
                inner()
            }
        },
    )
}

/** 表单参数芯片（.chip）：白底描边 / 选中浅 accent 底；图标与文字均为 accent 色。 */
@Composable
internal fun DraftChip(
    label: String,
    active: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) palette.accentLight else focusTokens.card)
            .border(
                1.dp,
                if (active) palette.accentRing else focusTokens.stroke,
                RoundedCornerShape(50),
            )
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 13.dp)
            .height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        icon()
        Text(label, fontSize = 15.sp, fontWeight = focusTokens.w500, color = palette.accent)
    }
}

/**
 * 到期日弹层：月历选择；点选日期即写回草稿并关闭。
 * 日期基准（年 / 月 / 周起始 / 语言 / 今天）由 VM 快照传入，屏幕不自行取系统时间。
 */
@Composable
internal fun DueSheet(
    baseYear: Int,
    baseMonth: Int,
    weekStart: Int,
    lang: Lang,
    today: String,
    currentDue: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var viewYear by remember { mutableStateOf(baseYear) }
    var viewMonth by remember { mutableStateOf(baseMonth) }
    var picked by remember(currentDue) { mutableStateOf(currentDue) }
    val days = monthDayCount(viewYear, viewMonth)
    val firstDow = monthFirstColumn(viewYear, viewMonth, weekStart)

    fun shiftMonth(delta: Int) {
        var y = viewYear
        var m = viewMonth + delta
        if (m < 1) { m = 12; y-- }
        if (m > 12) { m = 1; y++ }
        viewYear = y
        viewMonth = m
    }

    TaskSheet(
        title = stringResource(R.string.sheet_due_title),
        onClose = onDismiss,
        onConfirm = { picked?.let { onPick(it) }; onDismiss() },
        onDelete = { onPick(null); onDismiss() },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(focusTokens.card)
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(monthLabel(viewYear, viewMonth, lang), fontSize = 17.sp, fontWeight = focusTokens.w700, color = focusTokens.ink)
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
                    ) { Ico.Prev(size = 18.dp, tint = focusTokens.ink) }
                    Box(
                        Modifier.size(32.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { shiftMonth(1) },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Next(size = 18.dp, tint = focusTokens.ink) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                repeat(7) { i ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(weekdayRes(WeekdayFamily.Task, (i + weekStart) % 7)),
                            fontSize = 12.sp,
                            color = focusTokens.faint,
                            maxLines = 1,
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
                                    val selected = iso == picked
                                    val todayCell = iso == today
                                    DayCell(
                                        day = day,
                                        selected = selected,
                                        today = todayCell,
                                        onClick = { picked = iso },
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

/** 时段分配弹层：时段数 / 小时·分钟双滚轮。 */
@Composable
internal fun AllocSheet(
    currentSegs: Int,
    currentPlannedMin: Int,
    onPickSegs: (Int) -> Unit,
    onPickPlanned: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(0) }
    var segs by remember { mutableStateOf(currentSegs) }
    var hrs by remember { mutableStateOf((currentPlannedMin / 60).coerceIn(0, 8)) }
    var mins by remember { mutableStateOf(currentPlannedMin % 60) }

    TaskSheet(
        title = stringResource(R.string.sheet_alloc_title),
        onClose = onDismiss,
        onConfirm = {
            if (mode == 1) onPickPlanned(plannedMinutesTotal(hrs, mins)) else onPickSegs(segs)
            onDismiss()
        },
    ) {
        Text(
            stringResource(R.string.sheet_alloc_question),
            fontSize = 16.sp,
            color = focusTokens.sub,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(focusTokens.card)
                .padding(16.dp)
                .semantics { testTag = "alloc_sheet" },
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
                Row(Modifier.fillMaxWidth().semantics { testTag = "alloc_planned_minutes" },
                    horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.weight(1f)) {
                        WheelPicker(
                            values = (0..8).map { "$it${stringResource(R.string.sheet_alloc_hour_unit)}" },
                            current = hrs,
                            onSelect = { hrs = it },
                            cyclic = true,
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        WheelPicker(
                            values = (0..59).map { "$it${stringResource(R.string.sheet_alloc_min_unit)}" },
                            current = mins,
                            onSelect = { mins = it },
                            cyclic = true,
                        )
                    }
                }
            }
        }
    }
}

/** 自定义时长弹层：Focus / 短暂休息 / 长时间休息三行，确认后真实回写并持久化。 */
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
    fun rowCard(key: String, label: String, value: Int, range: IntRange,
                icon: @Composable () -> Unit, onChange: (Int) -> Unit) {
        val expanded = open[key] == true
        fun toggle() {
            if (expanded) open[key] = false else {
                open.clear()
                open[key] = true
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(focusTokens.card)
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = ::toggle)
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(20.dp)) { icon() }
                Text(label, Modifier.weight(1f), fontSize = 17.sp, fontWeight = focusTokens.w600, color = focusTokens.ink)
                Text(stringResource(R.string.common_minutes, value), style = tnumStyle, fontSize = 16.sp, color = focusTokens.sub)
            }
            if (expanded) {
                WheelPicker(
                    values = range.map { it.toString() },
                    current = wheelIndex(value, range),
                    onSelect = { onChange(wheelValue(it, range)) },
                    modifier = Modifier.padding(bottom = 10.dp),
                )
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
            color = focusTokens.sub,
            lineHeight = 22.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        Text(
            stringResource(R.string.sheet_dur_desc2),
            fontSize = 15.sp,
            color = focusTokens.sub,
            lineHeight = 22.sp,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 18.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rowCard("focus", stringResource(R.string.sheet_dur_focus), f, 5..90,
                { Ico.Lamp(tint = focusTokens.ink) }) { f = it }
            rowCard("short", stringResource(R.string.timer_phase_short), s, 1..30,
                { Ico.Coffee(tint = focusTokens.ink) }) { s = it }
            rowCard("long", stringResource(R.string.timer_phase_long), l, 5..60,
                { Ico.Book(tint = focusTokens.ink) }) { l = it }
        }
    }
}

/** 月份标题（zh `yyyy年M月` / en `MMM yyyy`）；按语言判定，不取系统时间实例。 */
@Composable
private fun monthLabel(y: Int, m: Int, lang: Lang): String {
    val zh = com.focus.app.core.LocaleHelper.isZh(lang, Locale.getDefault().language)
    return if (zh) stringResource(R.string.sheet_month_year, y, m) else "${DetailEnMonths[m - 1]} $y"
}

/** 英文月份缩写；日期符号，不进文案资源。 */
private val DetailEnMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

package com.focus.app.ui.screens.parts

import androidx.compose.foundation.background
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.screens.TaskSheet
import com.focus.app.ui.screens.Segmented
import com.focus.app.ui.screens.WheelPicker

/**
 * 时段分配 / 自定义时长弹层（从 [TaskSheets.kt] 机械拆分，行为等价）。
 * 共享骨架与控件见 [TaskSheets.kt]：[TaskSheet] / [Segmented] / [WheelPicker]。
 */

/**
 * 轮子索引 ↔ 取值映射（纯函数，可单测）：
 * 轮子下标 0 对齐 range.first，取值 = range.first + 下标。
 */
internal fun wheelIndex(value: Int, range: IntRange): Int =
    (value - range.first).coerceIn(0, (range.last - range.first).coerceAtLeast(0))

internal fun wheelValue(index: Int, range: IntRange): Int = range.first + index

/**
 * Time 模式总分钟 → 时段数：按单段 [sessionMinutes] 向上取整，钳到 0..20。
 * 旧折算口径（R30 保留供既有测试与兼容）；R31 起 Time 模式直接编辑 [plannedMinutes]，
 * 不再折算成时段写回。
 */
internal fun plannedMinutesToSegments(hrs: Int, mins: Int, sessionMinutes: Int = 25): Int {
    val total = (hrs.coerceAtLeast(0) * 60) + mins.coerceAtLeast(0)
    return ((total + sessionMinutes - 1) / sessionMinutes).coerceIn(0, 20)
}

/** Time 模式 hrs/mins → 计划总分钟（钳到合法区间）；直接落库 [Task.plannedMinutes]，不折算 segments。 */
internal fun plannedMinutesTotal(hrs: Int, mins: Int): Int =
    com.focus.app.core.Repo.clampPlannedMinutes(hrs.coerceAtLeast(0) * 60 + mins.coerceAtLeast(0))

/**
 * 时段分配弹层：时段数 / 小时·分钟双滚轮。
 * - 时段模式：确认写回时段数（[onPickSegs]）；
 * - 时间模式：确认直接写回计划总分钟（[onPickPlanned]），不再折算 segments。
 */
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

/** 自定义时长弹层：Focus / 短暂休息 / 长时间休息三行，点行展开内嵌滚轮，确认后真实回写并持久化。 */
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
        // 手风琴：一次只展开一个轮；点开新行时收起其余行。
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

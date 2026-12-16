package com.focus.app.ui.screens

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.tnumStyle

/**
 * 时段分配 / 自定义时长弹层（从 [TaskSheets.kt] 机械拆分，行为等价）。
 * 共享骨架与控件见 [TaskSheets.kt]：[TaskSheet] / [Segmented] / [WheelPicker]。
 */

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

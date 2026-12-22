package com.focus.app.ui.feature.activity

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import com.focus.app.R
import com.focus.app.core.Record
import com.focus.app.ui.components.Card
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.AppSans
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/**
 * 「添加活动」全屏页（FocusRoute.ActivityAdd）。无状态：表单值读 [ActivityUiState.draft]，
 * 类型 / 起止 / 任务 / 工作行变更与保存经 [ActivityAction] 上送 VM；浮层菜单 / 滚轮 /
 * 任务选择由 [AddActivityPopups] 在外壳浮层子树挂载。
 */
@Composable
internal fun AddActivityScreen(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    scroll: ScrollState = rememberScrollState(),
) {
    val palette = LocalPalette.current
    val draft = state.draft
    val kind = draft.kind
    val startMs = draft.startMs
    val endMs = draft.endMs
    val overlay = state.overlay
    val selectedTask = draft.taskId?.let { id -> state.tasks.find { it.id == id } }

    Column(
        Modifier
            .fillMaxSize()
            .fillMaxWidth()
            .verticalScroll(scroll)
            .imePadding()
            .padding(
                top = focusTokens.screenPadTop + focusTokens.btnSize,
                start = focusTokens.screenPadH,
                end = focusTokens.screenPadH,
                bottom = focusTokens.screenPadBottomNoNav,
            ),
    ) {
        // ---- 该时段 ----
        SectionLabel(stringResource(R.string.act_add_section_period))
        Card(Modifier.padding(bottom = 14.dp)) {
            Row(
                Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onAction(ActivityAction.SetOverlay(AddOverlay.KIND_MENU)) }
                    .a11y(R.string.act_add_kind_row_desc),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                KindRing(kind)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(kindName(kind), fontSize = focusTokens.cardTitle, fontWeight = focusTokens.w700,
                            color = palette.accent)
                        Box(Modifier.size(30.dp).clip(CircleShape).background(focusTokens.chipBg),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.rotate(90f)) { Ico.Next(size = 14.dp, tint = focusTokens.chev) }
                        }
                    }
                    Text(stringResource(R.string.common_minutes, actualDurationMinutes(startMs, endMs)),
                        style = tnumStyle,
                        fontSize = focusTokens.fsSub, color = focusTokens.sub,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }

            Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DateRow(stringResource(R.string.act_add_start_date), state.lang, startMs, state.zone,
                    active = overlay == AddOverlay.WHEEL_START,
                    chipDescRes = R.string.act_add_start_chip_desc) {
                    onAction(ActivityAction.SetOverlay(AddOverlay.WHEEL_START))
                }
                DateRow(stringResource(R.string.act_add_end_date), state.lang, endMs, state.zone,
                    active = overlay == AddOverlay.WHEEL_END,
                    chipDescRes = R.string.act_add_end_chip_desc) {
                    onAction(ActivityAction.SetOverlay(AddOverlay.WHEEL_END))
                }
            }
        }

        // ---- 时间线 ----
        SectionLabel(stringResource(R.string.act_timeline))
        Card(Modifier.padding(bottom = 14.dp)) {
            TimelineDraft(startMs, endMs, kind, state.zone) { minutes ->
                onAction(ActivityAction.ShiftTime(minutes))
            }
        }

        // ---- 关联任务（仅 Focus 可关联） ----
        if (kind == Record.KIND_FOCUS) {
            SectionLabel(stringResource(R.string.act_add_section_task))
            Card(Modifier.padding(bottom = 14.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() },
                            indication = null) { onAction(ActivityAction.SetOverlay(AddOverlay.TASK_MENU)) }
                        .a11y(R.string.act_add_task_row_desc)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Ico.Tasks(size = 22.dp, tint = palette.accent)
                    Text(
                        selectedTask?.title ?: stringResource(R.string.act_add_task_hint),
                        fontSize = focusTokens.body,
                        color = if (selectedTask == null) focusTokens.faint else focusTokens.ink,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // ---- 工作内容 ----
        SectionLabel(stringResource(R.string.act_add_section_work))
        Card(Modifier.padding(bottom = 14.dp)) {
            draft.detailRows.forEachIndexed { index, row ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BasicTextField(
                        value = row,
                        onValueChange = {
                            val rows = draft.detailRows.toMutableList()
                            rows[index] = it
                            onAction(ActivityAction.UpdateDraft(draft.copy(detailRows = rows)))
                        },
                        cursorBrush = SolidColor(palette.accent),
                        textStyle = TextStyle(
                            fontFamily = AppSans,
                            fontSize = focusTokens.body,
                            color = focusTokens.ink,
                        ),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (row.isEmpty()) {
                                    Text(stringResource(R.string.act_add_work_hint),
                                        fontSize = focusTokens.body, color = focusTokens.faint)
                                }
                                inner()
                            }
                        },
                    )
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .a11y(R.string.act_add_work_remove)
                            .clickable(interactionSource = remember { MutableInteractionSource() },
                                indication = null, onClick = {
                                    if (draft.detailRows.size > 1) {
                                        onAction(ActivityAction.RemoveWorkRow(index))
                                    }
                                }),
                        contentAlignment = Alignment.Center,
                    ) { Ico.X(size = 16.dp, tint = focusTokens.sub) }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(palette.accentLight)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null) {
                        onAction(ActivityAction.AddWorkRow)
                    },
                    contentAlignment = Alignment.Center) {
                    Ico.Plus(size = 22.dp, tint = palette.accent)
                }
            }
        }
    }
}

package com.focus.app.ui.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.Task
import com.focus.app.ui.components.BubbleOverlay
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.components.ScrimDark
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Palette
import com.focus.app.ui.theme.Type
import com.focus.app.ui.theme.focusTokens

/**
 * 任务详情（既有任务）。读侧来自 [TasksUiState]，写侧经 [TasksAction] 上交 VM；
 * 草稿由 VM 的 SavedStateHandle 持有，保存一次性写回领域仓库。
 */
@Composable
internal fun TasksDetailScreen(
    state: TasksUiState,
    onAction: (TasksAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    mod: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val palette = LocalPalette.current
    val existing = state.detailTask
    val draft = state.draft
    val canSave = draft.title.trim().isNotEmpty()
    val isNew = existing == null

    var confirmDiscard by remember(state.detailId) { mutableStateOf(false) }
    val draftDirty = draft.title.isNotBlank() || draft.note.isNotBlank() ||
        draft.due != null || draft.segments != 0 || draft.minutes != 25 || draft.plannedMinutes != 0

    fun updateDraft(transform: (TaskDraft) -> TaskDraft) {
        onAction(TasksAction.UpdateDraft(transform(draft)))
    }

    @Composable
    fun FormBody() {
        DraftField(
            label = stringResource(R.string.detail_label_title),
            value = draft.title,
            placeholder = stringResource(R.string.detail_placeholder_title),
            multiline = false,
            onChange = { updateDraft { d -> d.copy(title = it) } },
        )
        DraftField(
            label = stringResource(R.string.detail_label_note),
            value = draft.note,
            placeholder = stringResource(R.string.detail_placeholder_note),
            multiline = true,
            onChange = { updateDraft { d -> d.copy(note = it) } },
        )
        DetailChips(
            draft = draft,
            palette = palette,
            lang = state.lang,
            todayIso = state.today,
            tomorrowIso = state.tomorrow,
            onOpenSub = { onAction(TasksAction.OpenDetailSub(it)) },
        )
        Text(
            stringResource(R.string.detail_activity),
            fontSize = 15.sp,
            color = focusTokens.sub,
            modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp),
        )
        DraftActivityCard(
            taskId = existing?.id,
            stat = existing?.id?.let { state.taskStats[it] },
        )
        if (existing != null) {
            Row(
                Modifier.fillMaxWidth().padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!existing.done) {
                    DetailActionPill(
                        label = stringResource(R.string.tasks_mark_done),
                        accent = true,
                        onClick = { onAction(TasksAction.ToggleDone(existing.id)) },
                    )
                }
                DetailActionPill(
                    label = stringResource(R.string.tasks_start_focus),
                    accent = false,
                    onClick = { onAction(TasksAction.StartFocus(existing.id)) },
                )
            }
        }
        val existingId = existing?.id
        if (!isNew && existingId != null) {
            PressableRow(
                onClick = { onAction(TasksAction.SoftDelete(existingId)); onAction(TasksAction.CloseDetail) },
                mod = Modifier.fillMaxWidth().padding(top = 18.dp),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.tasks_delete_task),
                        color = focusTokens.danger, fontSize = 16.sp, fontWeight = focusTokens.w600,
                    )
                }
            }
        }
    }

    if (isNew) {
        Box(mod.fillMaxSize().background(ScrimDark.copy(alpha = 0.4f))) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = 26.dp)
                    .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
                    .background(focusTokens.bg)
                    .imePadding()
                    .verticalScroll(scroll)
                    .padding(
                        top = 12.dp,
                        start = focusTokens.screenPadH,
                        end = focusTokens.screenPadH,
                        bottom = focusTokens.screenPadBottomNoNav,
                    ),
            ) {
                Box(Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(999.dp)).background(focusTokens.line))
                }
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val closeDesc = stringResource(R.string.common_close)
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(focusTokens.card)
                            .border(1.dp, focusTokens.hair, CircleShape)
                            .semantics { contentDescription = closeDesc }
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (draftDirty) confirmDiscard = true else onAction(TasksAction.CloseDetail)
                            },
                        contentAlignment = Alignment.Center,
                    ) { Ico.X(size = 20.dp, tint = focusTokens.ink) }
                    Text(
                        stringResource(R.string.detail_new_title),
                        Modifier.weight(1f),
                        fontSize = focusTokens.h2,
                        fontWeight = focusTokens.w700,
                        color = focusTokens.ink,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    val okDesc = stringResource(R.string.sheet_ok_desc)
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (canSave) palette.accent else focusTokens.hair)
                            .semantics { contentDescription = okDesc }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = canSave,
                            ) {
                                onAction(TasksAction.SaveDraft)
                                onAction(TasksAction.CloseDetail)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Ico.Check(size = 20.dp, tint = if (canSave) palette.onAccent else focusTokens.faintStrong)
                    }
                }
                FormBody()
            }
            BubbleOverlay(visible = confirmDiscard, onDismiss = { confirmDiscard = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.tasks_discard_title),
                        fontSize = focusTokens.h2, fontWeight = focusTokens.w700, color = focusTokens.ink,
                    )
                    Text(
                        stringResource(R.string.tasks_discard_body),
                        fontSize = focusTokens.body, color = focusTokens.sub,
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        DetailActionPill(
                            label = stringResource(R.string.tasks_keep_editing),
                            accent = false,
                            onClick = { confirmDiscard = false },
                        )
                        DetailActionPill(
                            label = stringResource(R.string.tasks_discard_action),
                            accent = true,
                            danger = true,
                            onClick = { confirmDiscard = false; onAction(TasksAction.DiscardDraft); onAction(TasksAction.CloseDetail) },
                        )
                    }
                }
            }
        }
    } else {
        Column(
            mod
                .verticalScroll(scroll)
                .fillMaxWidth()
                .imePadding()
                .padding(
                    top = 12.dp,
                    start = focusTokens.screenPadH,
                    end = focusTokens.screenPadH,
                    bottom = focusTokens.screenPadBottomNoNav,
                ),
        ) {
            DetailHeader(canSave = canSave, palette = palette, lang = state.lang, onSave = {
                onAction(TasksAction.SaveDraft)
                onAction(TasksAction.CloseDetail)
            })
            FormBody()
        }
    }

    DetailSheets(state, onAction)
}

/** 新建草稿入口：与详情同体，[TasksUiState.detailTask] 为 null 即新建。 */
@Composable
internal fun NewTaskScreen(
    state: TasksUiState,
    onAction: (TasksAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    mod: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) = TasksDetailScreen(state, onAction, onNavigate, mod, scroll)

/** 详情底部弹层：到期日 / 时段分配 / 持续时长；草稿回填写回 VM。 */
@Composable
private fun DetailSheets(state: TasksUiState, onAction: (TasksAction) -> Unit) {
    val draft = state.draft
    val todayParts = state.today.split("-")
    val baseYear = todayParts.getOrNull(0)?.toIntOrNull() ?: 2026
    val baseMonth = todayParts.getOrNull(1)?.toIntOrNull() ?: 1
    when (state.detailSub) {
        "due" -> DueSheet(
            baseYear = baseYear,
            baseMonth = baseMonth,
            weekStart = state.weekStart,
            lang = state.lang,
            today = state.today,
            currentDue = draft.due,
            onPick = { onAction(TasksAction.UpdateDraft(draft.copy(due = it))) },
            onDismiss = { onAction(TasksAction.OpenDetailSub(null)) },
        )
        "alloc" -> AllocSheet(
            currentSegs = draft.segments,
            currentPlannedMin = draft.plannedMinutes,
            onPickSegs = { onAction(TasksAction.UpdateDraft(draft.copy(segments = it))) },
            onPickPlanned = { onAction(TasksAction.UpdateDraft(draft.copy(plannedMinutes = it))) },
            onDismiss = { onAction(TasksAction.OpenDetailSub(null)) },
        )
        "dur" -> DurSheet(
            focus = draft.minutes,
            short = state.shortBreakMin,
            long = state.longBreakMin,
            onConfirm = { f, s, l ->
                onAction(TasksAction.UpdateDraft(draft.copy(minutes = f)))
                onAction(TasksAction.SetShortBreakMin(s))
                onAction(TasksAction.SetLongBreakMin(l))
            },
            onDismiss = { onAction(TasksAction.OpenDetailSub(null)) },
        )
        else -> Unit
    }
}

/** 详情快捷操作胶囊：accent 填充主操作，否则描边；danger 用于放弃/删除类。 */
@Composable
private fun DetailActionPill(
    label: String,
    accent: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val filled = accent && !danger
    val bg = if (filled) palette.accent else focusTokens.card
    val fg = when {
        danger -> focusTokens.danger
        filled -> palette.onAccent
        else -> focusTokens.ink
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .then(if (!filled) Modifier.border(1.dp, focusTokens.hair, RoundedCornerShape(999.dp)) else Modifier)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(label, fontSize = 15.sp, fontWeight = focusTokens.w600, color = fg)
    }
}

@Composable
private fun DetailHeader(
    canSave: Boolean,
    palette: Palette,
    lang: Lang,
    onSave: () -> Unit,
) {
    val saveDesc = stringResource(R.string.sheet_ok_desc)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.foundation.layout.Spacer(Modifier.size(focusTokens.btnSize))
        Text(
            stringResource(R.string.detail_title),
            fontSize = 20.sp,
            fontWeight = focusTokens.w700,
            color = focusTokens.ink,
            letterSpacing = Type.letterSpacing(lang),
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (canSave) palette.accent else focusTokens.hair)
                .semantics { contentDescription = saveDesc }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = canSave,
                ) { onSave() },
            contentAlignment = Alignment.Center,
        ) {
            Ico.Check(
                size = 20.dp,
                tint = if (canSave) palette.onAccent else focusTokens.faintStrong,
            )
        }
    }
}

/** 详情参数芯片行：到期日 / 分配时段 / 持续时间。 */
@Composable
private fun DetailChips(
    draft: TaskDraft,
    palette: Palette,
    lang: Lang,
    todayIso: String,
    tomorrowIso: String,
    onOpenSub: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text(
            stringResource(R.string.detail_chip_due),
            fontSize = 15.sp,
            color = focusTokens.sub,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        val dueLabel = draft.due?.let { iso ->
            when (iso) {
                todayIso -> stringResource(R.string.act_title)
                tomorrowIso -> stringResource(R.string.detail_tomorrow)
                else -> dueDayLabel(iso, lang)
            }
        } ?: stringResource(R.string.detail_chip_due)
        DraftChip(
            label = dueLabel,
            active = draft.due != null,
            icon = { Ico.Calendar(size = 18.dp, tint = palette.accent) },
            onClick = { onOpenSub("due") },
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DraftChip(
                label = when {
                    draft.plannedMinutes > 0 -> stringResource(R.string.common_minutes, draft.plannedMinutes)
                    draft.segments > 0 -> stringResource(R.string.detail_stat_seg_val, draft.segments)
                    else -> stringResource(R.string.detail_chip_alloc)
                },
                active = draft.plannedMinutes > 0 || draft.segments > 0,
                icon = { Ico.Pie(size = 18.dp, tint = palette.accent) },
                onClick = { onOpenSub("alloc") },
            )
            Spacer(Modifier.size(8.dp))
            DraftChip(
                label = stringResource(R.string.detail_stat_min_val, draft.minutes),
                active = true,
                icon = { Ico.Clock(size = 18.dp, tint = palette.accent) },
                onClick = { onOpenSub("dur") },
            )
        }
    }
}

/**
 * 任务活动内卡：Focus 时段 / 专注时间两项，全部由记录现算。草稿（无 taskId）渲染全 0 空态说明。
 */
@Composable
private fun DraftActivityCard(
    taskId: String?,
    stat: TaskStat?,
) {
    if (taskId == null) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(focusTokens.card)
                .padding(18.dp),
        ) {
            Text(
                stringResource(R.string.detail_activity_all),
                fontSize = 17.sp,
                fontWeight = focusTokens.w700,
                color = focusTokens.ink,
            )
            Text(
                stringResource(R.string.detail_activity_new_hint),
                fontSize = 14.sp,
                color = focusTokens.sub,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        return
    }
    val segCount = stat?.segments ?: 0
    val focusMin = stat?.focusMin ?: 0
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(focusTokens.card)
            .padding(18.dp),
    ) {
        Text(
            stringResource(R.string.detail_activity_all),
            fontSize = 17.sp,
            fontWeight = focusTokens.w700,
            color = focusTokens.ink,
        )
        Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Box(Modifier.weight(1f)) {
                StatCol(stringResource(R.string.detail_stat_seg), stringResource(R.string.detail_stat_seg_val, segCount))
            }
            Box(Modifier.weight(1f)) {
                StatCol(stringResource(R.string.detail_stat_min), stringResource(R.string.detail_stat_min_val, focusMin))
            }
        }
    }
}

@Composable
private fun StatCol(k: String, v: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(k, fontSize = 12.sp, color = focusTokens.sub)
        Text(v, style = com.focus.app.ui.components.tnumStyle, fontSize = 20.sp, fontWeight = focusTokens.w700, color = focusTokens.ink, modifier = Modifier.padding(top = 4.dp))
    }
}

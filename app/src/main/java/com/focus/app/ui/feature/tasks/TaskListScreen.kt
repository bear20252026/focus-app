package com.focus.app.ui.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.LocaleHelper
import com.focus.app.domain.model.DeletedTask
import com.focus.app.domain.model.TaskKind
import com.focus.app.core.isoToMs
import com.focus.app.domain.model.Task
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.components.a11y
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/** 五个任务子页共用骨架：顶栏、标题/副标题、列表、空态、FAB。 */
@Composable
internal fun TasksListScreen(
    state: TasksUiState,
    onAction: (TasksAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    mod: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val kind = state.listKind
    val config = cfg(kind)
    val today = state.today
    val todayLabel = stringResource(R.string.tasks_group_today)

    // 刚软删的条目：短时间内提供撤销胶囊；恢复后即从回收站取回。
    var pendingTrash by remember { mutableStateOf<DeletedTask?>(null) }
    // 刚标记完成的条目：短时间内可撤销回未完成；再次点完成不弹撤销。
    var pendingDone by remember { mutableStateOf<Task?>(null) }

    Box(mod.fillMaxSize()) {
        if (config.trash) {
            LazyColumn(
                Modifier.fillMaxWidth().padding(
                    top = 12.dp + focusTokens.btnSize, start = focusTokens.screenPadH,
                    end = focusTokens.screenPadH, bottom = focusTokens.screenPadBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        stringResource(config.title), fontSize = focusTokens.h1, fontWeight = focusTokens.w800,
                        color = focusTokens.ink,
                        modifier = Modifier.padding(top = 12.dp, bottom = if (config.sub != null) 7.dp else 18.dp),
                    )
                    if (config.sub != null) {
                        Text(stringResource(config.sub), fontSize = focusTokens.fsSub, color = focusTokens.sub,
                            modifier = Modifier.padding(bottom = 16.dp))
                    }
                }
                if (state.deleted.isEmpty()) {
                    item { EmptyState(emptyIcon(kind), stringResource(R.string.tasks_empty_trash)) }
                } else {
                    val deletedGroups = groupDeletedByLabel(state.deleted, todayLabel)
                    deletedGroups.forEach { group ->
                        item(key = "hdr-${group.label}") {
                            Text(
                                group.label, fontSize = focusTokens.body, fontWeight = focusTokens.w600, color = focusTokens.sub,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp),
                            )
                        }
                        items(group.items, key = { it.id }) { d ->
                            DeletedRow(
                                title = d.title.ifEmpty { stringResource(R.string.tasks_untitled) },
                                onClick = { onAction(TasksAction.OpenDetail(d.id)) },
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .verticalScroll(scroll)
                    .fillMaxWidth()
                    .padding(
                        top = 12.dp + focusTokens.btnSize, start = focusTokens.screenPadH,
                        end = focusTokens.screenPadH, bottom = focusTokens.screenPadBottom,
                    ),
            ) {
                Text(
                    stringResource(config.title), fontSize = focusTokens.h1, fontWeight = focusTokens.w800,
                    color = focusTokens.ink,
                    modifier = Modifier.padding(top = 12.dp, bottom = if (config.sub != null) 7.dp else 18.dp),
                )
                if (config.sub != null) {
                    Text(stringResource(config.sub), fontSize = focusTokens.fsSub, color = focusTokens.sub,
                        modifier = Modifier.padding(bottom = 16.dp))
                }

                val sorted = state.lists[kind].orEmpty()
                sorted.forEach { t ->
                    TaskRow(
                        task = t,
                        muted = t.title.isEmpty(),
                        overdue = isOverdue(t, today),
                        state = state,
                        onToggleDone = { onAction(TasksAction.ToggleDone(t.id)) },
                        onOpen = { onAction(TasksAction.OpenDetail(t.id)) },
                        onDelete = { onAction(TasksAction.SoftDelete(t.id)) },
                    )
                }
                if (sorted.isEmpty() && config.empty != null) {
                    EmptyState(emptyIcon(kind), stringResource(config.empty))
                }
            }
        }

        state.pendingTrashId?.let { trashId ->
            val trashed = state.deleted.firstOrNull { it.id == trashId }
            if (trashed != null) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = focusTokens.screenPadBottom)
                        .clip(RoundedCornerShape(18.dp))
                        .background(focusTokens.card)
                        .border(1.dp, focusTokens.hair, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        trashed.title.ifEmpty { stringResource(R.string.tasks_untitled) },
                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontSize = 15.sp, color = focusTokens.ink,
                    )
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                onAction(TasksAction.Restore(trashed.id))
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.tasks_undo), fontSize = 15.sp, fontWeight = focusTokens.w700,
                            color = LocalPalette.current.accent)
                    }
                }
            }
        }

        state.pendingDoneId?.let { doneId ->
            val done = state.active.firstOrNull { it.id == doneId }
            if (done != null) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = focusTokens.screenPadBottom)
                        .clip(RoundedCornerShape(18.dp))
                        .background(focusTokens.card)
                        .border(1.dp, focusTokens.hair, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        done.title.ifEmpty { stringResource(R.string.tasks_untitled) },
                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontSize = 15.sp, color = focusTokens.ink,
                    )
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                onAction(TasksAction.ToggleDone(done.id))
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.tasks_undo), fontSize = 15.sp, fontWeight = focusTokens.w700,
                            color = LocalPalette.current.accent)
                    }
                }
            }
        }
    }
}

/** 已逾期：未完成、到期日早于今天。 */
private fun isOverdue(t: Task, today: String): Boolean {
    val due = t.due ?: return false
    return !t.done && due < today
}

/** 普通任务行：整行进详情；左侧圆点单独切换完成态；右侧垃圾桶软删（可撤销）。 */
@Composable
private fun TaskRow(
    task: Task,
    muted: Boolean,
    overdue: Boolean,
    state: TasksUiState,
    onToggleDone: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalPalette.current
    val rowHaptics = rememberHaptics()
    val done = task.done
    val title = task.title.ifEmpty { stringResource(R.string.tasks_untitled) }
    val noteSnippet = task.note.lineSequence().firstOrNull()?.trim().orEmpty()
    val stateDesc = if (done) stringResource(R.string.tasks_card_done)
    else stringResource(R.string.search_filter_open)
    PressableRow(onClick = onOpen) {
        val interaction = remember { MutableInteractionSource() }
        val ring = if (done) Modifier.background(palette.accent)
        else Modifier.border(2.dp, palette.accent, CircleShape)
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .semantics {
                    role = Role.Checkbox
                    stateDescription = stateDesc
                }
                .clickable(interactionSource = interaction, indication = null, onClick = {
                    rowHaptics.click()
                    onToggleDone()
                }),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).then(ring), contentAlignment = Alignment.Center) {
                if (done) Ico.Check(size = 14.dp, tint = palette.onAccent)
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                title,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                color = when {
                    done -> focusTokens.sub
                    muted -> focusTokens.sub
                    else -> focusTokens.ink
                },
                fontSize = focusTokens.body, fontWeight = focusTokens.w600,
            )
            if (noteSnippet.isNotEmpty()) {
                Text(
                    noteSnippet,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, color = focusTokens.sub,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Row(
                Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                task.due?.let { iso ->
                    TaskChip {
                        Text(
                            dueLabel(iso, state),
                            fontSize = 12.sp, color = focusTokens.sub,
                        )
                    }
                }
                if (task.segments > 0) {
                    TaskChip {
                        Text(
                            stringResource(R.string.detail_stat_seg_val, task.segments),
                            fontSize = 12.sp, color = focusTokens.sub,
                        )
                    }
                }
                if (task.plannedMinutes > 0) {
                    TaskChip {
                        Text(
                            stringResource(R.string.common_minutes, task.plannedMinutes),
                            fontSize = 12.sp, color = focusTokens.sub,
                        )
                    }
                }
                if (overdue) {
                    Text(
                        stringResource(R.string.tasks_overdue),
                        fontSize = 12.sp, color = focusTokens.danger,
                    )
                }
            }
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .a11y(R.string.tasks_delete_task)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) { Ico.Trash(size = 18.dp, tint = focusTokens.sub) }
        Chevron()
    }
}

/** 任务行内小徽标胶囊（到期日 / 时段数）。 */
@Composable
private fun TaskChip(content: @Composable () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp)).background(focusTokens.chipBg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) { content() }
}

/** 到期日短标签：今天 / 明天 / 月日（走 LocaleHelper 本地化，不拼字符串）。 */
@Composable
private fun dueLabel(iso: String, state: TasksUiState): String {
    return when (iso) {
        state.today -> stringResource(R.string.act_title)
        state.tomorrow -> stringResource(R.string.detail_tomorrow)
        else -> LocaleHelper.monthDay(state.lang, isoToMs(iso, state.zone), state.zone)
    }
}

/** 回收站条目：整行打开恢复 / 彻底删除操作浮层。 */
@Composable
private fun DeletedRow(title: String, onClick: () -> Unit) {
    PressableRow(onClick = onClick) {
        Text(
            title, Modifier.weight(1f),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = focusTokens.sub, fontSize = focusTokens.body, fontWeight = focusTokens.w600,
        )
        Chevron()
    }
}

/** 回收站日期分组（纯数据，供 JVM 单测锁定）：[label] 为分组标题，[items] 为组内条目。 */
internal data class DeletedGroup(val label: String, val items: List<DeletedTask>)

/**
 * 按日期标签预分组回收站条目：保留原列表首次出现顺序；空 / 空白标签回退到 [todayLabel]。
 */
internal fun groupDeletedByLabel(deleted: List<DeletedTask>, todayLabel: String): List<DeletedGroup> {
    val groups = LinkedHashMap<String, MutableList<DeletedTask>>()
    for (d in deleted) {
        val label = d.whenLabel.ifBlank { todayLabel }
        groups.getOrPut(label) { mutableListOf() }.add(d)
    }
    return groups.map { DeletedGroup(it.key, it.value) }
}

@Composable
private fun EmptyState(icon: @Composable () -> Unit, label: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(15.dp)) {
            icon()
            Text(label, fontSize = focusTokens.h2, fontWeight = focusTokens.w700, color = focusTokens.ink)
        }
    }
}

private data class Cfg(val title: Int, val sub: Int?, val modes: List<com.focus.app.core.SortMode>, val fab: Boolean, val trash: Boolean, val empty: Int?)

private fun cfg(kind: TaskKind): Cfg = when (kind) {
    TaskKind.ALL -> Cfg(R.string.tasks_title_all, null,
        listOf(com.focus.app.core.SortMode.MANUAL, com.focus.app.core.SortMode.EARLIEST, com.focus.app.core.SortMode.LATEST, com.focus.app.core.SortMode.NAME),
        true, false, R.string.tasks_empty_all)
    TaskKind.TODAY -> Cfg(R.string.tasks_title_today, R.string.tasks_sub_today,
        listOf(com.focus.app.core.SortMode.EARLIEST, com.focus.app.core.SortMode.LATEST, com.focus.app.core.SortMode.NAME),
        true, false, R.string.tasks_empty_today)
    TaskKind.DUE -> Cfg(R.string.tasks_title_due, R.string.tasks_sub_due,
        listOf(com.focus.app.core.SortMode.EARLIEST, com.focus.app.core.SortMode.LATEST, com.focus.app.core.SortMode.NAME),
        true, false, R.string.tasks_empty_due)
    TaskKind.DONE -> Cfg(R.string.tasks_title_done, null, emptyList(), false, false, R.string.tasks_empty_all)
    TaskKind.DELETED -> Cfg(R.string.tasks_title_deleted, null, emptyList(), false, true, null)
}

@Composable
private fun emptyIcon(kind: TaskKind): @Composable () -> Unit = when (kind) {
    TaskKind.TODAY -> { { Ico.Star() } }
    TaskKind.DUE -> { { Ico.CalDots() } }
    else -> { { Ico.Inbox() } }
}

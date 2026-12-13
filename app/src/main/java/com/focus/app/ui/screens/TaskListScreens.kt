package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.SortMode
import com.focus.app.core.Task
import com.focus.app.core.TaskKind
import com.focus.app.core.Tok
import com.focus.app.core.isoDate
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import java.util.Date

/** 五个任务子页共用骨架：顶栏、标题/副标题、列表、空态、FAB。 */
@Composable
internal fun TaskListScreen(st: AppState, kind: TaskKind, mod: Modifier = Modifier) {
    var showSort by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val config = cfg(kind)

    Column(
        mod.fillMaxWidth().padding(
            top = Tok.screenPadTop, start = Tok.screenPadH,
            end = Tok.screenPadH, bottom = Tok.screenPadBottom,
        ),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            CircleBtn(
                onClick = { st.pop() },
                mod = Modifier.semantics { contentDescription = stringResource(R.string.tasks_back_desc) },
            ) { Ico.Prev() }
            when {
                config.trash -> CircleBtn(
                    onClick = { showDelete = true },
                    mod = Modifier.semantics { contentDescription = stringResource(R.string.tasks_trash_desc) },
                ) { Ico.Trash() }
                config.modes.isNotEmpty() -> CircleBtn(
                    onClick = { showSort = true },
                    mod = Modifier.semantics { contentDescription = stringResource(R.string.tasks_sort_desc) },
                ) { Ico.Sort() }
                else -> Spacer(Modifier.size(Tok.btnSize))
            }
        }
        Text(
            stringResource(config.title), fontSize = Tok.h1, fontWeight = Tok.w800,
            color = Tok.ink,
            modifier = Modifier.padding(top = 12.dp, bottom = if (config.sub != null) 7.dp else 18.dp),
        )
        if (config.sub != null) {
            Text(stringResource(config.sub), fontSize = Tok.sub, color = Tok.sub,
                modifier = Modifier.padding(bottom = 16.dp))
        }

        if (config.trash) {
            if (st.deleted.isNotEmpty()) {
                Text(stringResource(R.string.tasks_group_today), fontSize = Tok.body,
                    fontWeight = Tok.w600, color = Tok.sub,
                    modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
            }
            st.deleted.forEach { d ->
                TaskRow(d.title.ifEmpty { stringResource(R.string.tasks_untitled) }, true, false, true)
            }
        } else {
            val today = isoDate(Date())
            val sorted = sortTasks(filterTasks(st, kind, today), st.sortFor(kind))
            sorted.forEach { t ->
                TaskRow(t.title.ifEmpty { stringResource(R.string.tasks_untitled) },
                    t.title.isEmpty(), t.done, false)
            }
            if (sorted.isEmpty() && config.empty != null) {
                EmptyState(emptyIcon(kind), stringResource(config.empty))
            }
        }
    }

    if (showSort) {
        PopOverlay(onDismiss = { showSort = false }) { SortSheet(st, kind) { showSort = false } }
    }
    if (showDelete) {
        PopOverlay(onDismiss = { showDelete = false }) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                Text(stringResource(R.string.tasks_delete_confirm), fontSize = Tok.body, color = Tok.ink)
                PressableRow(
                    onClick = { st.clearDeleted(); showDelete = false },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.tasks_delete_action), color = Tok.danger, fontWeight = Tok.w600)
                    }
                }
            }
        }
    }
    if (config.fab) {
        FabButton(onClick = {}, Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 190.dp))
    }
}

/** 排序菜单内容：选项按 kind 取，当前项右侧勾选，色 Tok.ink；外壳由 [PopOverlay] 提供。 */
@Composable
internal fun SortSheet(st: AppState, kind: TaskKind, onPick: () -> Unit = {}) {
    val current = st.sortFor(kind)
    cfg(kind).modes.forEach { mode ->
        SortItem(stringResource(sortLabel(mode)), mode == current) {
            st.setSort(kind, mode); onPick()
        }
    }
}

@Composable
internal fun PopOverlay(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        val scrim = remember { MutableInteractionSource() }
        Box(
            Modifier.fillMaxSize().background(Tok.ink.copy(alpha = 0.16f))
                .clickable(scrim, onClick = onDismiss),
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 92.dp, end = 14.dp).width(250.dp)
                .clip(RoundedCornerShape(24.dp)).background(Tok.card).padding(9.dp),
        ) { content() }
    }
}

@Composable
private fun SortItem(label: String, checked: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
            .background(if (pressed) Tok.chipBg else Color.Transparent)
            .clickable(interaction, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (checked) Ico.Check(size = 18.dp, tint = Tok.ink)
        }
        Text(label, Modifier.padding(start = 8.dp).weight(1f), fontSize = Tok.body,
            fontWeight = Tok.w600, color = Tok.ink)
    }
}

@Composable
private fun TaskRow(title: String, muted: Boolean, done: Boolean, deleted: Boolean) {
    val palette = LocalPalette.current
    PressableRow(onClick = {}) {
        if (!deleted) {
            val ring = if (done) Modifier.background(palette.accent)
            else Modifier.border(2.dp, palette.accent, CircleShape)
            Box(Modifier.size(24.dp).clip(CircleShape).then(ring), contentAlignment = Alignment.Center) {
                if (done) Ico.Check(size = 14.dp, tint = palette.onAccent)
            }
        }
        Text(
            title, Modifier.weight(1f).padding(start = if (deleted) 0.dp else 14.dp),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = if (muted) Tok.sub else Tok.ink, fontSize = Tok.body, fontWeight = Tok.w600,
        )
        Chevron()
    }
}

@Composable
private fun EmptyState(icon: @Composable () -> Unit, label: String) {
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.Center, verticalArrangement = Arrangement.spacedBy(15.dp)) {
            icon()
            Text(label, fontSize = Tok.h2, fontWeight = Tok.w700, color = Tok.ink)
        }
    }
}

private data class Cfg(val title: Int, val sub: Int?, val modes: List<SortMode>, val fab: Boolean, val trash: Boolean, val empty: Int?)

private fun cfg(kind: TaskKind): Cfg = when (kind) {
    TaskKind.ALL -> Cfg(R.string.tasks_title_all, null,
        listOf(SortMode.MANUAL, SortMode.EARLIEST, SortMode.LATEST, SortMode.NAME),
        true, false, R.string.tasks_empty_all)
    TaskKind.TODAY -> Cfg(R.string.tasks_title_today, R.string.tasks_sub_today,
        listOf(SortMode.EARLIEST, SortMode.LATEST, SortMode.NAME),
        true, false, R.string.tasks_empty_today)
    TaskKind.DUE -> Cfg(R.string.tasks_title_due, R.string.tasks_sub_due,
        listOf(SortMode.EARLIEST, SortMode.LATEST, SortMode.NAME),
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

private fun sortLabel(mode: SortMode): Int = when (mode) {
    SortMode.MANUAL -> R.string.tasks_sort_manual
    SortMode.EARLIEST -> R.string.tasks_sort_earliest
    SortMode.LATEST -> R.string.tasks_sort_latest
    SortMode.NAME -> R.string.tasks_sort_name
}

private fun filterTasks(st: AppState, kind: TaskKind, today: String): List<Task> = when (kind) {
    TaskKind.ALL -> st.tasks
    TaskKind.TODAY -> st.tasks.filter { !it.done && it.due == today }
    TaskKind.DUE -> st.tasks.filter { !it.done && it.due != null && it.due > today }
    TaskKind.DONE -> st.tasks.filter { it.done }
    TaskKind.DELETED -> emptyList()
}

private fun sortTasks(list: List<Task>, mode: SortMode): List<Task> {
    val a = list.toMutableList()
    when (mode) {
        SortMode.NAME -> a.sortBy { it.title }
        SortMode.EARLIEST -> a.sortBy { it.due ?: "9999" }
        SortMode.LATEST -> a.reverse()
        SortMode.MANUAL -> Unit
    }
    return a
}

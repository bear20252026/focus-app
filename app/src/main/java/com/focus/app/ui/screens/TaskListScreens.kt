package com.focus.app.ui.screens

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.focus.app.ui.components.a11y
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.DeletedTask
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Repo
import com.focus.app.core.Route
import com.focus.app.core.SortMode
import com.focus.app.core.Task
import com.focus.app.core.TaskKind
import com.focus.app.core.TaskPredicates
import com.focus.app.ui.theme.focusTokens
import com.focus.app.core.isoToMs
import com.focus.app.core.shiftDay
import com.focus.app.ui.components.BubbleOverlay
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.components.NonModalOverlay
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.shell.UiBridge

/** 五个任务子页共用骨架：顶栏、标题/副标题、列表、空态、FAB。 */
@Composable
internal fun TaskListScreen(
    st: AppState,
    kind: TaskKind,
    bridge: UiBridge,
    mod: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val config = cfg(kind)
    val today = st.today
    // 今日分组标签在组合期取值（stringResource 是组合期 API，不能放进 LazyListScope 构建 lambda）。
    val todayLabel = stringResource(R.string.tasks_group_today)
    // 刚软删的条目：短时间内提供撤销胶囊；恢复后即从回收站取回。
    var pendingTrash by remember { mutableStateOf<DeletedTask?>(null) }
    LaunchedEffect(pendingTrash) {
        if (pendingTrash != null) {
            kotlinx.coroutines.delay(2600)
            pendingTrash = null
        }
    }
    // 刚标记完成的条目：短时间内可撤销回未完成；再次点完成不弹撤销。
    var pendingDone by remember { mutableStateOf<com.focus.app.core.Task?>(null) }
    LaunchedEffect(pendingDone) {
        if (pendingDone != null) {
            kotlinx.coroutines.delay(2600)
            pendingDone = null
        }
    }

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
                if (st.deleted.isEmpty()) {
                    item { EmptyState(emptyIcon(kind), stringResource(R.string.tasks_empty_trash)) }
                } else {
                    // 日期分组在组合期一次性算出（纯函数），LazyColumn 内不再靠可变 lastLabel 判组。
                    val deletedGroups = groupDeletedByLabel(st.deleted, todayLabel)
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
                                onClick = { bridge.actionFor.value = d },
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
                        // R18：顶栏圆钮已提升到 AppShell 浮层，内容顶部留出 12dp + 46dp 圆钮高度。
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

                // 分组（今天 / 即将到期 / 已完成）一律由 core 按当前时钟重算，屏幕不写 due 比较。
                val sorted = st.sortedFor(kind)
                sorted.forEach { t ->
                    TaskRow(
                        task = t,
                        muted = t.title.isEmpty(),
                        overdue = TaskPredicates.isOverdue(t, today),
                        st = st,
                        todayIso = st.today,
                        tomorrowIso = shiftDay(st.today, 1, st.clock.zone()),
                        onToggleDone = {
                            // 仅从「未完成」点成「已完成」才提供撤销；取消完成不弹撤销。
                            pendingDone = if (TaskPredicates.shouldOfferDoneUndo(t.done)) t else null
                            st.toggleTaskDone(t.id)
                        },
                        onOpen = { st.push(Route.Detail(t.id, false)) },
                        onDelete = {
                            st.softDeleteTask(t.id)
                            pendingTrash = st.deleted.firstOrNull { it.id == t.id }
                        },
                    )
                }
                if (sorted.isEmpty() && config.empty != null) {
                    EmptyState(emptyIcon(kind), stringResource(config.empty))
                }
            }
        }

        pendingTrash?.let { trashed ->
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
                            st.restoreTask(trashed.id)
                            pendingTrash = null
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(R.string.tasks_undo), fontSize = 15.sp, fontWeight = focusTokens.w700,
                        color = LocalPalette.current.accent)
                }
            }
        }

        pendingDone?.let { done ->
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
                            st.toggleTaskDone(done.id)
                            pendingDone = null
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

/**
 * 任务子页气泡菜单（浮层挂载）：排序浮层 / 清空确认 / 恢复·彻底删除。
 * 由外壳 [GlassOverlayLayer] 在浮层子树内调用，状态读 [bridge]，
 * 弹出时底层内容仍可见（本轮纯色 / 白底，未接玻璃）。
 */
@Composable
internal fun TaskListPopups(st: AppState, kind: TaskKind, bridge: UiBridge) {
    // R27：排序浮层改为右上白色下拉菜单卡，无页面压暗遮罩（透明触点层只负责点外关闭）。
    SortMenuOverlay(
        visible = bridge.showSort.value,
        onDismiss = { bridge.showSort.value = false },
    ) {
        SortSheet(st, kind) { bridge.showSort.value = false }
    }
    PopOverlay(
        visible = bridge.showDeleteConfirm.value && st.deleted.isNotEmpty(),
        onDismiss = { bridge.showDeleteConfirm.value = false },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(stringResource(R.string.tasks_delete_confirm), fontSize = focusTokens.body, color = focusTokens.ink)
            PressableRow(
                onClick = { st.clearDeleted(); bridge.showDeleteConfirm.value = false },
                mod = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.tasks_delete_action), color = focusTokens.danger, fontWeight = focusTokens.w600)
                }
            }
            PressableRow(
                onClick = { bridge.showDeleteConfirm.value = false },
                mod = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.sheet_close_desc), color = focusTokens.ink, fontWeight = focusTokens.w600)
                }
            }
        }
    }
    val action = bridge.actionFor.value
    PopOverlay(
        visible = action != null,
        onDismiss = { bridge.actionFor.value = null },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(action?.title.orEmpty().ifEmpty { stringResource(R.string.tasks_untitled) },
                fontSize = focusTokens.body, fontWeight = focusTokens.w600, color = focusTokens.ink)
            if (action != null) {
                PressableRow(
                    onClick = { st.restoreTask(action.id); bridge.actionFor.value = null },
                    mod = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.tasks_restore), color = focusTokens.ink, fontWeight = focusTokens.w600)
                    }
                }
                PressableRow(
                    onClick = { st.purgeTask(action.id); bridge.actionFor.value = null },
                    mod = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.tasks_purge), color = focusTokens.danger, fontWeight = focusTokens.w600)
                    }
                }
                Text(
                    stringResource(R.string.tasks_purge_confirm), fontSize = 12.sp, color = focusTokens.sub,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}

/** R27 排序下拉菜单比例（对照设计稿 1170×2532：宽约 230–249dp、3 行×48dp、圆角 28dp）。 */
internal object TaskSortMetrics {
    const val WIDTH_DP = 232f
    const val RADIUS_DP = 28f
    const val ROW_HEIGHT_DP = 48f
    const val PANEL_PAD_V_DP = 6f
    const val ROW_PAD_H_DP = 18f
    const val CHECK_DP = 18f
    const val ANCHOR_TOP_DP = 6f
}

/** 排序菜单内容：选项按 kind 取，选中项左侧 ✓；必须置于 Column 中（R27 修复原 BoxScope 叠行）。 */
@Composable
internal fun SortSheet(st: AppState, kind: TaskKind, onPick: () -> Unit = {}) {
    val current = st.sortFor(kind)
    Column(Modifier.fillMaxWidth()) {
        cfg(kind).modes.forEach { mode ->
            SortItem(stringResource(sortLabel(mode)), mode == current) {
                st.setSort(kind, mode); onPick()
            }
        }
    }
}

/**
 * R27 排序下拉菜单专属浮层：
 * - 透明 scrim（不压暗页面），只拦截外部点按用于关闭；底层页面保持正常亮度；
 * - 面板锚定右上、右缘与顶栏圆钮 / 标题卡片网格同 padding（focusTokens.screenPadH）；
 * - 白底圆角卡 + 轻投影，高度随选项数自适应（3 项 156dp / 全部 4 项 204dp）。
 */
@Composable
internal fun SortMenuOverlay(visible: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    if (!visible) return
    // R27 统一非模态浮层：无 scrim、点外部关闭、右上白色圆角卡。
    NonModalOverlay(onDismiss = onDismiss) {
        val shape = RoundedCornerShape(TaskSortMetrics.RADIUS_DP.dp)
        val sortMenuDescLabel = stringResource(R.string.tasks_sort_menu_desc)
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = TaskSortMetrics.ANCHOR_TOP_DP.dp, end = focusTokens.screenPadH)
                .width(TaskSortMetrics.WIDTH_DP.dp)
                .shadow(elevation = 12.dp, shape = shape, clip = false)
                .clip(shape)
                .background(focusTokens.card)
                .border(1.dp, focusTokens.hair, shape)
                .padding(vertical = TaskSortMetrics.PANEL_PAD_V_DP.dp)
                .semantics { contentDescription = sortMenuDescLabel },
        ) { content() }
    }
}

@Composable
internal fun PopOverlay(visible: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    BubbleOverlay(
        visible = visible,
        onDismiss = onDismiss,
        anchor = Alignment.TopEnd,
    ) {
        // 气泡菜单底板：Capsule 档玻璃 + 卡片白底。
        GlassSurface(
            Modifier.padding(top = 92.dp, end = 14.dp).width(250.dp).padding(9.dp),
            shape = RoundedCornerShape(24.dp),
            role = GlassRole.Capsule,
            base = Color.Transparent,
        ) { content() }
    }
}

@Composable
private fun SortItem(label: String, checked: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        Modifier.fillMaxWidth().height(TaskSortMetrics.ROW_HEIGHT_DP.dp).padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) focusTokens.chipBg else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = (TaskSortMetrics.ROW_PAD_H_DP - 6f).dp)
            .semantics { selected = checked },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (checked) Ico.Check(size = TaskSortMetrics.CHECK_DP.dp, tint = focusTokens.ink)
        }
        Text(label, Modifier.padding(start = 8.dp).weight(1f), fontSize = 16.5.sp,
            fontWeight = FontWeight.Medium, color = focusTokens.ink, maxLines = 1)
    }
}

/** 普通任务行：整行进详情；左侧圆点单独切换完成态；右侧垃圾桶软删（可撤销）。
 *  行内展示到期日 pill、附注摘要、时段徽标；完成态删除线 + 变暗，与搜索页一致。 */
@Composable
private fun TaskRow(
    task: Task,
    muted: Boolean,
    overdue: Boolean,
    st: AppState,
    todayIso: String,
    tomorrowIso: String,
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
        // 完成勾选：视觉 24dp，热区扩到 48dp；Role.Checkbox + stateDescription。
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
                            dueLabel(iso, st, todayIso, tomorrowIso),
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
        // 删除钮：视觉 18dp 图标，热区 48dp。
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
private fun dueLabel(iso: String, st: AppState, todayIso: String, tomorrowIso: String): String {
    return when (iso) {
        todayIso -> stringResource(R.string.act_title)
        tomorrowIso -> stringResource(R.string.detail_tomorrow)
        else -> LocaleHelper.monthDay(st.lang, isoToMs(iso, st.clock.zone()), st.clock.zone())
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
 * 组合期一次性算出，LazyColumn 内只负责渲染，不再变异可变 lastLabel。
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

/** 吸顶顶栏所需的任务子页配置（标题 / 右侧钮形态），供浮层 StickyTopBar 读取。 */
internal data class StickyBarConfig(val title: Int, val trash: Boolean, val sortable: Boolean)

internal fun stickyBarConfig(kind: TaskKind): StickyBarConfig {
    val c = cfg(kind)
    return StickyBarConfig(c.title, c.trash, c.modes.isNotEmpty())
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

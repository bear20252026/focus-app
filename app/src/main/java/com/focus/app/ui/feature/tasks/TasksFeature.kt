package com.focus.app.ui.feature.tasks

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.core.Repo
import com.focus.app.core.SortMode
import com.focus.app.domain.model.TaskKind
import com.focus.app.core.TasksFab
import com.focus.app.core.localDateIso
import com.focus.app.core.shiftDay
import com.focus.app.domain.model.DeletedTask
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.UUID

/**
 * 任务详情草稿（#13 §4.4 / §4.5）：经 `SavedStateHandle` 持久化，
 * 配置变更（旋转 / 语言 recreate）与进程死亡后重建 VM 均可回填；草稿**不进**浮层栈。
 */
@Immutable
data class TaskDraft(
    val taskId: String? = null,
    val title: String = "",
    val note: String = "",
    val due: String? = null,
    val slot: String? = null,
    val segments: Int = 0,
    val minutes: Int = 25,
    val plannedMinutes: Int = 0,
)

/**
 * 草稿 ↔ [SavedStateHandle] 存取器。只存基本类型 / 字符串 / 字符串列表，
 * 保证经 Bundle 序列化存活；重建时由键还原 [TaskDraft]。
 */
class TaskDraftStore(private val handle: SavedStateHandle) {

    val draft: TaskDraft
        get() = TaskDraft(
            taskId = handle.get<String>(KEY_ID),
            title = handle.get<String>(KEY_TITLE) ?: "",
            note = handle.get<String>(KEY_NOTE) ?: "",
            due = handle.get<String>(KEY_DUE),
            slot = handle.get<String>(KEY_SLOT),
            segments = handle.get<Int>(KEY_SEGMENTS) ?: 0,
            minutes = handle.get<Int>(KEY_MINUTES) ?: 25,
            plannedMinutes = handle.get<Int>(KEY_PLANNED) ?: 0,
        )

    fun setDraft(draft: TaskDraft) {
        handle[KEY_ID] = draft.taskId
        handle[KEY_TITLE] = draft.title
        handle[KEY_NOTE] = draft.note
        handle[KEY_DUE] = draft.due
        handle[KEY_SLOT] = draft.slot
        handle[KEY_SEGMENTS] = draft.segments
        handle[KEY_MINUTES] = draft.minutes
        handle[KEY_PLANNED] = draft.plannedMinutes
    }

    fun clear() {
        KEYS.forEach { handle.remove<Any?>(it) }
    }

    /** 导出当前草稿键值对；模拟进程死亡后据此重建 `SavedStateHandle` 恢复草稿。 */
    fun snapshot(): Map<String, Any?> = KEYS.associateWith { handle.get<Any?>(it) }

    companion object {
        private const val KEY_ID = "draft_task_id"
        private const val KEY_TITLE = "draft_title"
        private const val KEY_NOTE = "draft_note"
        private const val KEY_DUE = "draft_due"
        private const val KEY_SLOT = "draft_slot"
        private const val KEY_SEGMENTS = "draft_segments"
        private const val KEY_MINUTES = "draft_minutes"
        private const val KEY_PLANNED = "draft_planned"
        val KEYS: List<String> = listOf(
            KEY_ID, KEY_TITLE, KEY_NOTE, KEY_DUE, KEY_SLOT,
            KEY_SEGMENTS, KEY_MINUTES, KEY_PLANNED,
        )
    }
}

/** 单任务在活动记录中的派生统计（时段数 / 专注分钟，由记录现算，不写死）。 */
@Immutable
data class TaskStat(val segments: Int, val focusMin: Int)

/** 排序气泡菜单快照：所属子页 [kind] 与当前排序 [current]。 */
@Immutable
data class TaskSortMenu(val kind: TaskKind, val current: SortMode)

/** 回收站条目操作弹层快照：待恢复 / 彻底删除目标 [taskId] + 展示 [title]。 */
@Immutable
data class TaskDeletedAction(val taskId: String, val title: String)

/** 任务页不可变快照。 */
@Immutable
data class TasksUiState(
    val active: List<Task> = emptyList(),
    val deleted: List<DeletedTask> = emptyList(),
    val today: String = "",
    val tomorrow: String = "",
    val lang: Lang = Lang.SYSTEM,
    val zone: ZoneId = ZoneId.systemDefault(),
    /** 各分类计数；DELETED 走回收站列表。 */
    val counts: Map<TaskKind, Int> = emptyMap(),
    /** 各分类过滤 + 排序后的活动任务；DELETED 不在此表（读 [deleted]）。 */
    val lists: Map<TaskKind, List<Task>> = emptyMap(),
    val sortByKind: Map<TaskKind, SortMode> = emptyMap(),
    /** 当前所处的任务子页分类。 */
    val listKind: TaskKind = TaskKind.ALL,
    /** 详情页目标任务 id；null 表示新建草稿。 */
    val detailId: String? = null,
    /** 详情页对应的既有任务；null 为新建。 */
    val detailTask: Task? = null,
    /** 详情底部弹层：`due` / `alloc` / `dur`；null 关闭。 */
    val detailSub: String? = null,
    /** 刚软删条目（撤销胶囊）；null 关闭。 */
    val pendingTrashId: String? = null,
    /** 刚标记完成条目（撤销胶囊）；null 关闭。 */
    val pendingDoneId: String? = null,
    val shortBreakMin: Int = 5,
    val longBreakMin: Int = 20,
    val weekStart: Int = 0,
    /** 单任务派生统计（key = 任务 id）。 */
    val taskStats: Map<String, TaskStat> = emptyMap(),
    val draft: TaskDraft = TaskDraft(),
    /** 排序气泡菜单；null 关闭。 */
    val sortMenu: TaskSortMenu? = null,
    /** 清空回收站二次确认是否展开。 */
    val confirmClearTrash: Boolean = false,
    /** 回收站条目恢复 / 彻底删除目标；null 关闭。 */
    val actionFor: TaskDeletedAction? = null,
)

/** 任务页动作。 */
sealed interface TasksAction {
    data class SelectListKind(val kind: TaskKind) : TasksAction
    data class ToggleDone(val id: String) : TasksAction
    data class SoftDelete(val id: String) : TasksAction
    data class Restore(val id: String) : TasksAction
    data class Purge(val id: String) : TasksAction
    data object ClearTrash : TasksAction
    data class SetSort(val kind: TaskKind, val mode: SortMode) : TasksAction
    data class Reorder(val orderedIds: List<String>) : TasksAction
    data class OpenList(val kind: TaskKind) : TasksAction
    data class OpenDetail(val id: String?) : TasksAction
    data class StartNewTask(val dueSeed: String?) : TasksAction
    data object CloseDetail : TasksAction
    data class OpenDetailSub(val sheet: String?) : TasksAction
    data class StartFocus(val taskId: String) : TasksAction
    data class SetShortBreakMin(val min: Int) : TasksAction
    data class SetLongBreakMin(val min: Int) : TasksAction
    data class UpdateDraft(val draft: TaskDraft) : TasksAction
    data object SaveDraft : TasksAction
    data object DiscardDraft : TasksAction

    /** 打开排序气泡菜单（[kind] 所属子页，[current] 当前排序）。 */
    data class OpenSortMenu(val kind: TaskKind, val current: SortMode) : TasksAction
    data object CloseSortMenu : TasksAction
    /** 选中排序：写排序并收起菜单。 */
    data class PickSort(val kind: TaskKind, val mode: SortMode) : TasksAction
    data object OpenClearTrashConfirm : TasksAction
    data object CloseClearTrashConfirm : TasksAction
    /** 确认清空回收站并收起确认胶囊。 */
    data object ConfirmClearTrash : TasksAction
    data class OpenDeletedTask(val taskId: String, val title: String) : TasksAction
    data object CloseDeletedTask : TasksAction
}

/**
 * 任务分类纯谓词 / 排序（不依赖 Compose / Android，口径与 core 任务仓库逐字对齐）。
 * TODAY 口径 = 今天到期 **或已逾期**（`!done && due <= today`）；DUE = 未来到期。
 */
internal object TasksFilters {

    fun filter(tasks: List<Task>, kind: TaskKind, today: String): List<Task> = when (kind) {
        TaskKind.ALL -> tasks
        TaskKind.TODAY -> tasks.filter { !it.done && it.due != null && it.due <= today }
        TaskKind.DUE -> tasks.filter { !it.done && it.due != null && it.due > today }
        TaskKind.DONE -> tasks.filter { it.done }
        TaskKind.DELETED -> emptyList()
    }

    fun sort(list: List<Task>, mode: SortMode): List<Task> = when (mode) {
        SortMode.NAME -> list.sortedBy { it.title }
        SortMode.EARLIEST -> list.sortedBy { it.due ?: "9999" }
        SortMode.LATEST -> list.reversed()
        SortMode.MANUAL -> list
    }

    fun count(tasks: List<Task>, deletedCount: Int, kind: TaskKind, today: String): Int =
        if (kind == TaskKind.DELETED) deletedCount else filter(tasks, kind, today).size
}

/**
 * 任务 / 回收站 ViewModel（#13 §4.5）。读侧组合任务与回收站可观察流；
 * 写侧经领域仓库挂起方法执行；详情草稿由 [TaskDraftStore] 绑定 SavedStateHandle。
 */
class TasksViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val taskRepo = container.taskRepository
    private val activityRepo = container.activityRepository
    private val settingsRepo = container.settingsRepository
    private val clock = container.clock
    private val draftStore = TaskDraftStore(savedStateHandle)

    private val _sortByKind = MutableStateFlow<Map<TaskKind, SortMode>>(emptyMap())
    private val _listKind = MutableStateFlow(TaskKind.ALL)
    private val _detailId = MutableStateFlow<String?>(null)
    private val _detailSub = MutableStateFlow<String?>(null)
    private val _pendingTrashId = MutableStateFlow<String?>(null)
    private val _pendingDoneId = MutableStateFlow<String?>(null)
    private val _sortMenu = MutableStateFlow<TaskSortMenu?>(null)
    private val _confirmClearTrash = MutableStateFlow(false)
    private val _actionFor = MutableStateFlow<TaskDeletedAction?>(null)

    val uiState: StateFlow<TasksUiState> = combine(
        taskRepo.observeActiveTasks(),
        taskRepo.observeDeletedTasks(),
        activityRepo.observeRecords(0L, Long.MAX_VALUE),
        settingsRepo.settings,
        _sortByKind,
        _listKind,
        _detailId,
        _detailSub,
        _pendingTrashId,
        _pendingDoneId,
        _sortMenu,
        _confirmClearTrash,
        _actionFor,
    ) { arrays ->
        @Suppress("UNCHECKED_CAST")
        val active = arrays[0] as List<Task>
        @Suppress("UNCHECKED_CAST")
        val deleted = arrays[1] as List<DeletedTask>
        @Suppress("UNCHECKED_CAST")
        val records = arrays[2] as List<com.focus.app.domain.model.ActivityRecord>
        @Suppress("UNCHECKED_CAST")
        val settings = arrays[3] as com.focus.app.domain.model.FocusSettings
        @Suppress("UNCHECKED_CAST")
        val sortByKind = arrays[4] as Map<TaskKind, SortMode>
        @Suppress("UNCHECKED_CAST")
        val listKind = arrays[5] as TaskKind
        @Suppress("UNCHECKED_CAST")
        val detailId = arrays[6] as String?
        @Suppress("UNCHECKED_CAST")
        val detailSub = arrays[7] as String?
        @Suppress("UNCHECKED_CAST")
        val pendingTrashId = arrays[8] as String?
        @Suppress("UNCHECKED_CAST")
        val pendingDoneId = arrays[9] as String?
        @Suppress("UNCHECKED_CAST")
        val sortMenu = arrays[10] as TaskSortMenu?
        @Suppress("UNCHECKED_CAST")
        val confirmClearTrash = arrays[11] as Boolean
        @Suppress("UNCHECKED_CAST")
        val actionFor = arrays[12] as TaskDeletedAction?

        val zone = clock.zone()
        val today = localDateIso(clock.nowMs(), zone)
        val counts = TaskKind.entries.associateWith { kind ->
            TasksFilters.count(active, deleted.size, kind, today)
        }
        val lists = TaskKind.entries.filter { it != TaskKind.DELETED }.associateWith { kind ->
            TasksFilters.sort(TasksFilters.filter(active, kind, today), sortByKind[kind] ?: SortMode.MANUAL)
        }
        val detailTask = active.firstOrNull { it.id == detailId }
        val taskStats = records
            .filter { it.taskId != null }
            .groupBy { it.taskId ?: "" }
            .mapValues { (_, recs) ->
                TaskStat(segments = recs.size, focusMin = recs.sumOf { it.sec } / 60)
            }
        TasksUiState(
            active = active,
            deleted = deleted,
            today = today,
            tomorrow = shiftDay(today, 1, zone),
            lang = settings.lang,
            zone = zone,
            counts = counts,
            lists = lists,
            sortByKind = sortByKind,
            listKind = listKind,
            detailId = detailId,
            detailTask = detailTask,
            detailSub = detailSub,
            pendingTrashId = pendingTrashId,
            pendingDoneId = pendingDoneId,
            shortBreakMin = settings.shortBreakMin,
            longBreakMin = settings.longBreakMin,
            weekStart = settings.weekStart,
            taskStats = taskStats,
            draft = draftStore.draft,
            sortMenu = sortMenu,
            confirmClearTrash = confirmClearTrash,
            actionFor = actionFor,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TasksUiState(),
    )

    fun onAction(action: TasksAction) {
        viewModelScope.launch {
            when (action) {
                is TasksAction.SelectListKind -> _listKind.value = action.kind
                is TasksAction.ToggleDone -> {
                    val wasDone = uiState.value.active
                        .firstOrNull { it.id == action.id }?.done ?: false
                    taskRepo.toggleDone(action.id)
                    _pendingDoneId.value = if (!wasDone) action.id else null
                }
                is TasksAction.SoftDelete -> {
                    taskRepo.softDelete(action.id)
                    _pendingTrashId.value = action.id
                }
                is TasksAction.Restore -> {
                    taskRepo.restore(action.id)
                    _pendingTrashId.value = null
                    _actionFor.value = null
                }
                is TasksAction.Purge -> {
                    taskRepo.purge(action.id)
                    _actionFor.value = null
                }
                TasksAction.ClearTrash -> taskRepo.clearTrash()
                is TasksAction.SetSort -> _sortByKind.value =
                    _sortByKind.value + (action.kind to action.mode)
                is TasksAction.Reorder -> taskRepo.reorder(action.orderedIds)
                is TasksAction.OpenDetail -> {
                    _detailId.value = action.id
                    seedDraft(action.id)
                }
                is TasksAction.StartNewTask -> {
                    _detailId.value = null
                    seedNewDraft(action.dueSeed)
                }
                TasksAction.CloseDetail -> {
                    draftStore.clear()
                    _detailId.value = null
                    _detailSub.value = null
                }
                is TasksAction.OpenDetailSub -> _detailSub.value = action.sheet
                is TasksAction.OpenSortMenu ->
                    _sortMenu.value = TaskSortMenu(action.kind, action.current)
                TasksAction.CloseSortMenu -> _sortMenu.value = null
                is TasksAction.PickSort -> {
                    _sortByKind.value = _sortByKind.value + (action.kind to action.mode)
                    _sortMenu.value = null
                }
                TasksAction.OpenClearTrashConfirm -> _confirmClearTrash.value = true
                TasksAction.CloseClearTrashConfirm -> _confirmClearTrash.value = false
                TasksAction.ConfirmClearTrash -> {
                    taskRepo.clearTrash()
                    _confirmClearTrash.value = false
                }
                is TasksAction.OpenDeletedTask ->
                    _actionFor.value = TaskDeletedAction(action.taskId, action.title)
                TasksAction.CloseDeletedTask -> _actionFor.value = null
                is TasksAction.StartFocus -> {
                    container.timerCoordinator.setLinkedTask(action.taskId)
                    container.timerCoordinator.openTimer()
                    container.timerCoordinator.toggleStartPause()
                }
                is TasksAction.SetShortBreakMin -> settingsRepo.updateBreakDurations(action.min, uiState.value.longBreakMin)
                is TasksAction.SetLongBreakMin -> settingsRepo.updateBreakDurations(uiState.value.shortBreakMin, action.min)
                is TasksAction.UpdateDraft -> draftStore.setDraft(action.draft)
                TasksAction.SaveDraft -> saveDraft()
                TasksAction.DiscardDraft -> draftStore.clear()
                is TasksAction.OpenList -> Unit // 导航由屏幕 onNavigate 处理
            }
        }
    }

    /** 进入详情：以既有任务回填草稿；无任务保持空草稿。 */
    private fun seedDraft(id: String?) {
        val existing = uiState.value.active.firstOrNull { it.id == id }
        if (existing != null) {
            draftStore.setDraft(
                TaskDraft(
                    taskId = existing.id,
                    title = existing.title,
                    note = existing.note,
                    due = existing.due,
                    slot = existing.slot,
                    segments = existing.segments,
                    minutes = existing.minutes,
                    plannedMinutes = existing.plannedMinutes,
                ),
            )
        }
    }

    /** 新建草稿：按来源页种子预填到期日；不写其他字段。 */
    private fun seedNewDraft(dueSeed: String?) {
        val zone = clock.zone()
        val today = localDateIso(clock.nowMs(), zone)
        draftStore.setDraft(
            TaskDraft(
                taskId = null,
                due = TasksFab.seedDue(today, dueSeed, zone),
                minutes = 25,
            ),
        )
    }

    private suspend fun saveDraft() {
        val draft = draftStore.draft
        val trimmed = draft.title.trim()
        val existing = uiState.value.detailTask
        val planned = Repo.clampPlannedMinutes(draft.plannedMinutes)
        if (existing != null) {
            taskRepo.upsert(
                Task(
                    id = existing.id,
                    title = trimmed,
                    note = draft.note,
                    due = draft.due,
                    slot = draft.slot,
                    segments = draft.segments,
                    minutes = draft.minutes,
                    plannedMinutes = planned,
                    done = existing.done,
                    deleted = existing.deleted,
                    color = existing.color,
                ),
            )
        } else {
            taskRepo.upsert(
                Task(
                    id = draft.taskId ?: UUID.randomUUID().toString(),
                    title = trimmed,
                    note = draft.note,
                    due = draft.due,
                    slot = draft.slot,
                    segments = draft.segments,
                    minutes = draft.minutes,
                    plannedMinutes = planned,
                ),
            )
        }
        draftStore.clear()
    }
}

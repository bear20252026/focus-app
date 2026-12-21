package com.focus.app.ui.feature.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.core.SortMode
import com.focus.app.core.TaskKind
import com.focus.app.domain.model.DeletedTask
import com.focus.app.domain.model.Task
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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
            minutes = handle.get<Int>(KEY_MINUTES) ?: 25,
            plannedMinutes = handle.get<Int>(KEY_PLANNED) ?: 0,
        )

    fun setDraft(draft: TaskDraft) {
        handle[KEY_ID] = draft.taskId
        handle[KEY_TITLE] = draft.title
        handle[KEY_NOTE] = draft.note
        handle[KEY_DUE] = draft.due
        handle[KEY_SLOT] = draft.slot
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
        private const val KEY_MINUTES = "draft_minutes"
        private const val KEY_PLANNED = "draft_planned"
        val KEYS: List<String> = listOf(KEY_ID, KEY_TITLE, KEY_NOTE, KEY_DUE, KEY_SLOT, KEY_MINUTES, KEY_PLANNED)
    }
}

/** 任务页不可变快照。 */
@Immutable
data class TasksUiState(
    val active: List<Task> = emptyList(),
    val deleted: List<DeletedTask> = emptyList(),
    val sortByKind: Map<TaskKind, SortMode> = emptyMap(),
    val query: String = "",
    val draft: TaskDraft = TaskDraft(),
)

/** 任务页动作。 */
sealed interface TasksAction {
    data class ToggleDone(val id: String) : TasksAction
    data class SoftDelete(val id: String) : TasksAction
    data class Restore(val id: String) : TasksAction
    data class Purge(val id: String) : TasksAction
    data object ClearTrash : TasksAction
    data class SetSort(val kind: TaskKind, val mode: SortMode) : TasksAction
    data class Reorder(val orderedIds: List<String>) : TasksAction
    data class OpenDetail(val id: String?) : TasksAction
    data class UpdateDraft(val draft: TaskDraft) : TasksAction
    data object SaveDraft : TasksAction
    data object DiscardDraft : TasksAction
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
    private val draftStore = TaskDraftStore(savedStateHandle)

    private val _sortByKind = MutableStateFlow<Map<TaskKind, SortMode>>(emptyMap())
    private val _query = MutableStateFlow("")

    val uiState: StateFlow<TasksUiState> = combine(
        taskRepo.observeActiveTasks(),
        taskRepo.observeDeletedTasks(),
        _sortByKind,
        _query,
    ) { active, deleted, sort, query ->
        TasksUiState(
            active = active,
            deleted = deleted,
            sortByKind = sort,
            query = query,
            draft = draftStore.draft,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TasksUiState(),
    )

    fun onAction(action: TasksAction) {
        viewModelScope.launch {
            when (action) {
                is TasksAction.ToggleDone -> taskRepo.toggleDone(action.id)
                is TasksAction.SoftDelete -> taskRepo.softDelete(action.id)
                is TasksAction.Restore -> taskRepo.restore(action.id)
                is TasksAction.Purge -> taskRepo.purge(action.id)
                TasksAction.ClearTrash -> taskRepo.clearTrash()
                is TasksAction.SetSort -> _sortByKind.value =
                    _sortByKind.value + (action.kind to action.mode)
                is TasksAction.Reorder -> taskRepo.reorder(action.orderedIds)
                is TasksAction.OpenDetail -> Unit // 导航由屏幕 onNavigate 处理
                is TasksAction.UpdateDraft -> draftStore.setDraft(action.draft)
                TasksAction.SaveDraft -> {
                    val draft = draftStore.draft
                    val task = Task(
                        id = draft.taskId ?: UUID.randomUUID().toString(),
                        title = draft.title.trim(),
                        note = draft.note,
                        due = draft.due,
                        slot = draft.slot,
                        minutes = draft.minutes,
                        plannedMinutes = draft.plannedMinutes,
                    )
                    taskRepo.upsert(task)
                    draftStore.clear()
                }
                TasksAction.DiscardDraft -> draftStore.clear()
            }
        }
    }
}

/** 任务页无状态屏；真实渲染由后续切片从 `ui/screens/TaskListScreens.kt` / `TaskDetail.kt` 迁入。 */
@Composable
fun TasksScreen(
    state: TasksUiState,
    onAction: (TasksAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)
}

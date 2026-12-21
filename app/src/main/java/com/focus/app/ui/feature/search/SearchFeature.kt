package com.focus.app.ui.feature.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.Task
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** 搜索页不可变快照。 */
@Immutable
data class SearchUiState(
    val query: String = "",
    val tasks: List<Task> = emptyList(),
    val records: List<ActivityRecord> = emptyList(),
)

/** 搜索动作。 */
sealed interface SearchAction {
    data class QueryChange(val query: String) : SearchAction
    data class OpenTask(val id: String) : SearchAction
    data class OpenRecord(val id: String) : SearchAction
}

/** 搜索匹配纯函数：任务标题 / 备注、记录标签 / 工作内容大小写不敏感包含。 */
object SearchMatcher {
    fun matchTask(task: Task, query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim()
        return task.title.contains(q, ignoreCase = true) ||
            task.note.contains(q, ignoreCase = true)
    }

    fun matchRecord(record: ActivityRecord, query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim()
        return (record.label ?: "").contains(q, ignoreCase = true) ||
            (record.detail ?: "").contains(q, ignoreCase = true)
    }
}

/**
 * 搜索 ViewModel（#13 §4.5）。读侧组合任务 / 记录流与查询词；匹配在 VM 内纯函数完成。
 */
class SearchViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val taskRepo = container.taskRepository
    private val activityRepo = container.activityRepository
    private val _query = MutableStateFlow("")

    val uiState: StateFlow<SearchUiState> = combine(
        taskRepo.observeActiveTasks(),
        activityRepo.observeRecords(0L, Long.MAX_VALUE),
        _query,
    ) { tasks, records, query ->
        SearchUiState(
            query = query,
            tasks = tasks.filter { SearchMatcher.matchTask(it, query) },
            records = records.filter { SearchMatcher.matchRecord(it, query) },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(),
    )

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.QueryChange -> _query.value = action.query
            is SearchAction.OpenTask -> Unit // 导航由屏幕 onNavigate 处理
            is SearchAction.OpenRecord -> Unit
        }
    }
}

/** 搜索页无状态屏；真实渲染由后续切片从 `ui/screens/SearchScreen.kt` 迁入。 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    onAction: (SearchAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)
}

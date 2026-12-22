package com.focus.app.ui.feature.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.core.localDateIso
import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

const val SEARCH_FILTER_ALL = 0
const val SEARCH_FILTER_OPEN = 1
const val SEARCH_FILTER_DONE = 2

/** 搜索页不可变快照；query/filter 草稿经 SavedStateHandle 保留配置变更。 */
@Immutable
data class SearchUiState(
    val query: String = "",
    val filter: Int = SEARCH_FILTER_ALL,
    val tasks: List<Task> = emptyList(),
    val today: String = "",
    val zone: ZoneId = ZoneId.systemDefault(),
    val lang: Lang = Lang.SYSTEM,
)

/** 搜索动作。 */
sealed interface SearchAction {
    data class QueryChange(val query: String) : SearchAction
    data class FilterChange(val filter: Int) : SearchAction
    data class ToggleDone(val id: String) : SearchAction
    data class OpenTask(val id: String) : SearchAction
    data object NavigateBack : SearchAction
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

private fun matches(task: Task, query: String, filter: Int): Boolean {
    val q = query.trim()
    val qMatch = q.isEmpty() || task.title.contains(q, ignoreCase = true)
    val fMatch = when (filter) {
        SEARCH_FILTER_OPEN -> !task.done
        SEARCH_FILTER_DONE -> task.done
        else -> true
    }
    return qMatch && fMatch
}

/**
 * 搜索 ViewModel（#13 §4.5）。读侧组合任务流与设置流；匹配在 VM 内纯函数完成。
 * query / filter 写入 SavedStateHandle，配置变更后保留。
 */
class SearchViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val taskRepo = container.taskRepository
    private val settingsRepo = container.settingsRepository
    private val clock = container.clock

    private val _query = MutableStateFlow(savedStateHandle.get<String>(KEY_QUERY) ?: "")
    private val _filter = MutableStateFlow(savedStateHandle.get<Int>(KEY_FILTER) ?: SEARCH_FILTER_ALL)

    val uiState: StateFlow<SearchUiState> = combine(
        taskRepo.observeActiveTasks(),
        settingsRepo.settings,
        _query,
        _filter,
    ) { tasks, settings, query, filter ->
        val zone = clock.zone()
        SearchUiState(
            query = query,
            filter = filter,
            tasks = tasks.filter { matches(it, query, filter) },
            today = localDateIso(clock.nowMs(), zone),
            zone = zone,
            lang = settings.lang,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(),
    )

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.QueryChange -> {
                _query.value = action.query
                savedStateHandle[KEY_QUERY] = action.query
            }
            is SearchAction.FilterChange -> {
                _filter.value = action.filter
                savedStateHandle[KEY_FILTER] = action.filter
            }
            is SearchAction.ToggleDone -> viewModelScope.launch { taskRepo.toggleDone(action.id) }
            is SearchAction.OpenTask, SearchAction.NavigateBack -> Unit
        }
    }

    private companion object {
        const val KEY_QUERY = "search.query"
        const val KEY_FILTER = "search.filter"
    }
}

package com.focus.app.ui.feature.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Task
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 仪表板不可变快照（#13 §4.5）。纯数据、无 Compose / Android 框架引用，可直接预览与截图。
 */
@Immutable
data class DashboardUiState(
    val tasks: List<Task> = emptyList(),
    val settings: FocusSettings = FocusSettings(),
    val editing: Boolean = false,
    val quote: String = "",
)

/** 仪表板动作；UI 只上送意图，VM 经领域仓库执行。 */
sealed interface DashboardAction {
    data class ToggleTaskDone(val id: String) : DashboardAction
    data class DeleteTask(val id: String) : DashboardAction
    data class OpenTask(val id: String) : DashboardAction
    data object AddTask : DashboardAction
    data object OpenSearch : DashboardAction
    data class ToggleCardVisibility(val key: String) : DashboardAction
}

/**
 * 仪表板 ViewModel（#13 §4.5）。
 *
 * 读侧经 `container.taskRepository` / `container.settingsRepository` 的可观察流组合；
 * 写侧在协程内调领域仓库挂起方法，不经 `AppState` 门面。
 */
class DashboardViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val taskRepo = container.taskRepository
    private val settingsRepo = container.settingsRepository

    private val _editing = MutableStateFlow(false)

    val uiState: StateFlow<DashboardUiState> = combine(
        taskRepo.observeActiveTasks(),
        settingsRepo.settings,
        _editing,
    ) { tasks, settings, editing ->
        DashboardUiState(tasks = tasks, settings = settings, editing = editing)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(settings = settingsRepo.settings.value),
    )

    fun onAction(action: DashboardAction) {
        viewModelScope.launch {
            when (action) {
                is DashboardAction.ToggleTaskDone -> taskRepo.toggleDone(action.id)
                is DashboardAction.DeleteTask -> taskRepo.softDelete(action.id)
                is DashboardAction.OpenTask -> Unit // 导航由屏幕 onNavigate 处理
                DashboardAction.AddTask -> Unit
                DashboardAction.OpenSearch -> Unit
                is DashboardAction.ToggleCardVisibility -> {
                    val current = settingsRepo.settings.value
                    val hidden = if (action.key in current.dashHidden) {
                        current.dashHidden - action.key
                    } else {
                        current.dashHidden + action.key
                    }
                    settingsRepo.updateDashboardLayout(current.dashOrder, hidden)
                }
            }
        }
    }
}

/**
 * 仪表板无状态屏（#13 §4.5）：只接收快照与回调，不持有 `AppState` / `UiBridge`。
 * 真实渲染由后续切片从 `ui/screens/Dashboard.kt` 迁入本组件。
 */
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onAction: (DashboardAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    // state.tasks / state.settings 供渲染消费；新增 / 完成 / 删除 / 进详情经 onAction 上送 VM。
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)
}

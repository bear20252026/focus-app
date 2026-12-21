package com.focus.app.ui.feature.timer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.domain.timer.TimerSnapshot
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** 计时页不可变快照；直接转发协调器快照，UI 不自行递减秒数。 */
@Immutable
data class TimerUiState(
    val snapshot: TimerSnapshot = TimerSnapshot(
        phaseIndex = 1,
        phaseKind = com.focus.app.domain.timer.PhaseKind.FOCUS,
        mode = com.focus.app.domain.timer.TimerMode.POMODORO,
        totalSec = 25 * 60,
        leftSec = 25 * 60,
        progress = 0f,
        running = false,
        linkedTaskId = null,
    ),
)

/** 计时动作。 */
sealed interface TimerAction {
    data object ToggleStartPause : TimerAction
    data object NextPhase : TimerAction
    data object PrevPhase : TimerAction
    data object FinishEarly : TimerAction
    data class AddMinutes(val minutes: Int) : TimerAction
    data class SetLinkedTask(val taskId: String?) : TimerAction
    data object ToggleMode : TimerAction
    data object OpenSheet : TimerAction
    data object CloseSheet : TimerAction
}

/**
 * 计时 ViewModel（#13 §4.5）。唯一数据源为 `container.timerCoordinator` 的状态流；
 * 动作转发协调器方法，不在 VM 内自建第二份计时器。
 */
class TimerViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val coordinator = container.timerCoordinator

    val uiState: StateFlow<TimerUiState> = coordinator.state
        .map { TimerUiState(snapshot = it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TimerUiState(),
        )

    fun onAction(action: TimerAction) {
        when (action) {
            TimerAction.ToggleStartPause -> coordinator.toggleStartPause()
            TimerAction.NextPhase -> coordinator.nextPhase()
            TimerAction.PrevPhase -> coordinator.prevPhase()
            TimerAction.FinishEarly -> coordinator.finishEarly()
            is TimerAction.AddMinutes -> coordinator.addMinutes(action.minutes)
            is TimerAction.SetLinkedTask -> coordinator.setLinkedTask(action.taskId)
            TimerAction.ToggleMode -> coordinator.toggleMode()
            TimerAction.OpenSheet -> coordinator.openTimer()
            TimerAction.CloseSheet -> coordinator.closeTimer()
        }
    }
}

/** 计时页无状态屏；真实渲染由后续切片从 `ui/shell/TimerSheet.kt` 迁入。 */
@Composable
fun TimerScreen(
    state: TimerUiState,
    onAction: (TimerAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)
}

package com.focus.app.ui.feature.timer

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.domain.model.Lang
import com.focus.app.domain.timer.TimerSnapshot
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId

/** 相位定义顺序（与协调器 phases() 一致）：break / focus / short / long。 */
internal val TIMER_PHASE_ORDER: List<String> = listOf("break", "focus", "short", "long")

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
    val lang: Lang = Lang.SYSTEM,
    val zone: ZoneId = ZoneId.systemDefault(),
    val shortBreakMin: Int = 5,
    val longBreakMin: Int = 20,
    /** 当前相位 kind 字符串（focus / break / short / long）。 */
    val phaseKind: String = "focus",
    /** 下一相位 kind 字符串（暂停态副标题用）。 */
    val nextPhaseKind: String = "short",
)

/** 计时动作。 */
sealed interface TimerAction {
    data object ToggleStartPause : TimerAction
    data object NextPhase : TimerAction
    data object PrevPhase : TimerAction
    data object FinishEarly : TimerAction
    data class AddMinutes(val minutes: Int) : TimerAction
    data class SetPhase(val index: Int) : TimerAction
    data class SetCustomDuration(val minutes: Int) : TimerAction
    data class SetLinkedTask(val taskId: String?) : TimerAction
    data object ToggleMode : TimerAction
    data object OpenSheet : TimerAction
    data object CloseSheet : TimerAction
}

/**
 * 计时 ViewModel（#13 §4.5）。唯一数据源为 `container.timerCoordinator` 的状态流；
 * 动作转发协调器方法，不在 VM 内自建第二份计时器。休息时长 / 语言从设置仓读取。
 */
class TimerViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val coordinator = container.timerCoordinator
    private val settingsRepo = container.settingsRepository
    private val clock = container.clock

    val uiState: StateFlow<TimerUiState> = combine(
        coordinator.state,
        settingsRepo.settings,
    ) { snapshot, settings ->
        val phaseKind = TIMER_PHASE_ORDER[((snapshot.phaseIndex % TIMER_PHASE_ORDER.size)
            + TIMER_PHASE_ORDER.size) % TIMER_PHASE_ORDER.size]
        val nextKind = TIMER_PHASE_ORDER[((snapshot.phaseIndex + 1) % TIMER_PHASE_ORDER.size)]
        TimerUiState(
            snapshot = snapshot,
            lang = settings.lang,
            zone = clock.zone(),
            shortBreakMin = settings.shortBreakMin,
            longBreakMin = settings.longBreakMin,
            phaseKind = phaseKind,
            nextPhaseKind = nextKind,
        )
    }.stateIn(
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
            is TimerAction.SetPhase -> coordinator.setPhase(action.index)
            is TimerAction.SetCustomDuration -> coordinator.setCustomDuration(action.minutes)
            is TimerAction.SetLinkedTask -> coordinator.setLinkedTask(action.taskId)
            TimerAction.ToggleMode -> coordinator.toggleMode()
            TimerAction.OpenSheet -> coordinator.openTimer()
            TimerAction.CloseSheet -> coordinator.closeTimer()
        }
    }
}

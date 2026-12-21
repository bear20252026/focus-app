package com.focus.app.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 引导页不可变快照。 */
@Immutable
data class OnboardingUiState(
    val step: Int = 0,
    val onboarded: Boolean = false,
)

/** 引导动作。 */
sealed interface OnboardingAction {
    data object Next : OnboardingAction
    data object Back : OnboardingAction
    data object Finish : OnboardingAction
}

private const val KEY_STEP = "onboard_step"
private const val MAX_STEP = 2

/**
 * 引导 ViewModel（#13 §4.5）。步序存 `SavedStateHandle`（配置变更存活）；
 * 完成后经设置仓库持久化 `onboarded`，冷启不再进引导页。
 */
class OnboardingViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val settingsRepo = container.settingsRepository
    private val _step = MutableStateFlow(savedStateHandle.get<Int>(KEY_STEP) ?: 0)

    val uiState: StateFlow<OnboardingUiState> = combine(
        settingsRepo.settings,
        _step,
    ) { settings, step ->
        OnboardingUiState(step = step, onboarded = settings.onboarded)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OnboardingUiState(),
    )

    fun onAction(action: OnboardingAction) {
        when (action) {
            OnboardingAction.Next -> {
                val next = (_step.value + 1).coerceAtMost(MAX_STEP)
                _step.value = next
                savedStateHandle[KEY_STEP] = next
            }
            OnboardingAction.Back -> {
                val prev = (_step.value - 1).coerceAtLeast(0)
                _step.value = prev
                savedStateHandle[KEY_STEP] = prev
            }
            OnboardingAction.Finish -> viewModelScope.launch {
                settingsRepo.markOnboarded()
            }
        }
    }
}

/** 引导页无状态屏；真实渲染由后续切片从 `ui/screens/Onboarding.kt` 迁入。 */
@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onAction: (OnboardingAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)
}

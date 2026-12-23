package com.focus.app.ui.feature.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.core.LauncherIcon
import com.focus.app.domain.model.FocusSettings
import kotlinx.coroutines.channels.Channel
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
    val accentHex: String = "",
    val appIcon: Int = 0,
)

/** 引导动作。 */
sealed interface OnboardingAction {
    data object Next : OnboardingAction
    data object Back : OnboardingAction
    data object Finish : OnboardingAction
    data class UpdateAccentHex(val hex: String) : OnboardingAction
    data class UpdateAppIcon(val index: Int) : OnboardingAction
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

    /** 用户在图标步最近一次选中的图标下标；Finish 时据此切一次桌面 alias（随机预览连点不刷 IPC）。 */
    private var latestIcon: Int? = null

    // 高频连点保护：颜色 / 图标点击进入 CONFLATED 通道，单一协程串行写 DataStore。
    // 一万次快速切换只保留最新待落盘值，避免堆积一万个写协程导致卡顿 / ANR。
    private val pendingAccent = Channel<String>(Channel.CONFLATED)
    private val pendingIcon = Channel<Int>(Channel.CONFLATED)

    init {
        viewModelScope.launch {
            for (hex in pendingAccent) settingsRepo.updateAccentHex(hex)
        }
        viewModelScope.launch {
            for (index in pendingIcon) settingsRepo.updateAppIcon(index)
        }
    }

    val uiState: StateFlow<OnboardingUiState> = combine(
        settingsRepo.settings,
        _step,
    ) { settings, step ->
        OnboardingUiState(
            step = step,
            onboarded = settings.onboarded,
            accentHex = settings.accentHex,
            appIcon = settings.appIcon,
        )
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
                val icon = latestIcon ?: settingsRepo.settings.value.appIcon
                // 完成引导即用户显式确认所选图标：此时落库并切换一次桌面 alias。
                settingsRepo.updateAppIcon(icon)
                settingsRepo.markOnboarded()
                LauncherIcon.apply(container.appContext, icon)
                _step.value = 0
                savedStateHandle[KEY_STEP] = 0
            }
            is OnboardingAction.UpdateAccentHex -> pendingAccent.trySend(action.hex)
            is OnboardingAction.UpdateAppIcon -> {
                val index = FocusSettings.clampAppIcon(action.index)
                latestIcon = index
                pendingIcon.trySend(index)
            }
        }
    }
}

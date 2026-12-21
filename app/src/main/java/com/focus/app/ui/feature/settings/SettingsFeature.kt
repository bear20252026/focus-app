package com.focus.app.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 设置页不可变快照。 */
@Immutable
data class SettingsUiState(
    val settings: FocusSettings = FocusSettings(),
)

/** 设置动作。 */
sealed interface SettingsAction {
    data class UpdateThemeMode(val mode: ThemeMode) : SettingsAction
    data class UpdateAccentHex(val hex: String) : SettingsAction
    data class UpdateLang(val lang: Lang) : SettingsAction
    data class UpdateBreakDurations(val shortMin: Int, val longMin: Int) : SettingsAction
    data class UpdateGoal(val segments: Int) : SettingsAction
    data class UpdateWeekStart(val dayOfWeek: Int) : SettingsAction
    data class UpdateNotifications(val enabled: Boolean) : SettingsAction
    data class UpdatePreventSleep(val enabled: Boolean) : SettingsAction
    data class UpdateAppIcon(val index: Int) : SettingsAction
}

/**
 * 设置 ViewModel（#13 §4.5）。读侧订阅 `settingsRepository.settings`；
 * 写侧在协程内调挂起更新器，后台 DataStore 持久化。
 */
class SettingsViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val settingsRepo = container.settingsRepository

    val uiState: StateFlow<SettingsUiState> = settingsRepo.settings
        .map { SettingsUiState(settings = it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(settings = settingsRepo.settings.value),
        )

    fun onAction(action: SettingsAction) {
        viewModelScope.launch {
            when (action) {
                is SettingsAction.UpdateThemeMode -> settingsRepo.updateThemeMode(action.mode)
                is SettingsAction.UpdateAccentHex -> settingsRepo.updateAccentHex(action.hex)
                is SettingsAction.UpdateLang -> settingsRepo.updateLang(action.lang)
                is SettingsAction.UpdateBreakDurations ->
                    settingsRepo.updateBreakDurations(action.shortMin, action.longMin)
                is SettingsAction.UpdateGoal -> settingsRepo.updateDailyGoal(action.segments)
                is SettingsAction.UpdateWeekStart -> settingsRepo.updateWeekStart(action.dayOfWeek)
                is SettingsAction.UpdateNotifications -> settingsRepo.updateNotifications(action.enabled)
                is SettingsAction.UpdatePreventSleep -> settingsRepo.updatePreventSleep(action.enabled)
                is SettingsAction.UpdateAppIcon -> settingsRepo.updateAppIcon(action.index)
            }
        }
    }
}

/** 设置页无状态屏；真实渲染由后续切片从 `ui/screens/SettingsScreen.kt` / `ThemeScreens.kt` 迁入。 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)
}

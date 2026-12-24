package com.focus.app.ui.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Immutable
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.core.LauncherIcon
import com.focus.app.core.LocaleHelper
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 设置页不可变快照；读侧全部来自领域设置流，屏幕不直接触碰核心快照持有者。 */
@Immutable
data class SettingsUiState(
    val settings: FocusSettings = FocusSettings(),
) {
    val goal: Int get() = settings.dailyGoal
    val notifications: Boolean get() = settings.notifications
    val lang: Lang get() = settings.lang
    val themeMode: ThemeMode get() = settings.themeMode
    val appIcon: Int get() = settings.appIcon
    val preventSleep: Boolean get() = settings.preventSleep
    val accentHex: String get() = settings.accentHex
    val shortBreakMin: Int get() = settings.shortBreakMin
    val longBreakMin: Int get() = settings.longBreakMin
    val weekStart: Int get() = settings.weekStart
}

/**
 * 设置动作：更新类由 VM 持久化；跳转 / 弹层类由外壳把 [FocusRoute] / 桥接浮层兑现，
 * VM 不持有导航与浮层态。
 */
sealed interface SettingsAction {
    data class UpdateNotifications(val enabled: Boolean) : SettingsAction
    data class UpdateLang(val lang: Lang) : SettingsAction
    data class UpdateGoal(val segments: Int) : SettingsAction
    data class UpdateWeekStart(val day: Int) : SettingsAction
    data class UpdateShortBreakMin(val min: Int) : SettingsAction
    data class UpdateLongBreakMin(val min: Int) : SettingsAction
    data class UpdateThemeMode(val mode: ThemeMode) : SettingsAction
    data class UpdatePreventSleep(val enabled: Boolean) : SettingsAction
    data class UpdateAppIcon(val index: Int) : SettingsAction
    data class UpdateAccentHex(val hex: String) : SettingsAction

    data object OpenAppearance : SettingsAction
    data object OpenAccent : SettingsAction
    data object OpenActivity : SettingsAction
    data object OpenSessionSheet : SettingsAction
    data object OpenThemeSheet : SettingsAction
    data object OpenAboutSheet : SettingsAction
    data object NavigateBack : SettingsAction
}

/**
 * 设置 ViewModel（#13 §4.5）。读侧订阅领域 `settingsRepository.settings`；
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
                is SettingsAction.UpdateNotifications -> settingsRepo.updateNotifications(action.enabled)
                is SettingsAction.UpdateLang -> {
                    settingsRepo.updateLang(action.lang)
                    // 切换后立即落地应用内语言；SYSTEM 空标签跟随系统。
                    val tag = LocaleHelper.languageTag(action.lang)
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags(tag.ifBlank { null }),
                    )
                }
                is SettingsAction.UpdateGoal -> settingsRepo.updateDailyGoal(action.segments)
                is SettingsAction.UpdateWeekStart -> settingsRepo.updateWeekStart(action.day)
                is SettingsAction.UpdateShortBreakMin ->
                    settingsRepo.updateBreakDurations(action.min, uiState.value.longBreakMin)
                is SettingsAction.UpdateLongBreakMin ->
                    settingsRepo.updateBreakDurations(uiState.value.shortBreakMin, action.min)
                is SettingsAction.UpdateThemeMode -> settingsRepo.updateThemeMode(action.mode)
                is SettingsAction.UpdatePreventSleep -> settingsRepo.updatePreventSleep(action.enabled)
                is SettingsAction.UpdateAppIcon -> {
                    val index = com.focus.app.domain.model.FocusSettings.clampAppIcon(action.index)
                    settingsRepo.updateAppIcon(index)
                    // 只在用户显式点选图标时启用目标 alias（冷启动绝不自动对账；当下不禁用旧 alias，避免杀当前页面）；
                    // 旧 alias 在用户退后台时由 MainActivity.onStop 安全退役。
                    LauncherIcon.enableAliasNow(container.appContext, settingsRepo.settings.value.appIcon)
                }
                is SettingsAction.UpdateAccentHex -> settingsRepo.updateAccentHex(action.hex)
                // 跳转 / 弹层意图由外壳兑现，VM 不落库。
                SettingsAction.OpenAppearance,
                SettingsAction.OpenAccent,
                SettingsAction.OpenActivity,
                SettingsAction.OpenSessionSheet,
                SettingsAction.OpenThemeSheet,
                SettingsAction.OpenAboutSheet,
                SettingsAction.NavigateBack -> Unit
            }
        }
    }
}

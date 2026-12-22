package com.focus.app.domain.repository

import com.focus.app.domain.model.ActivityCompareFlags
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 内存假设置仓库：JVM 单测注入，状态流可观察。 */
class FakeSettingsRepository : SettingsRepository {

    private val state = MutableStateFlow(FocusSettings())

    override val settings: StateFlow<FocusSettings> = state

    override suspend fun updateThemeMode(mode: ThemeMode) {
        state.value = state.value.copy(themeMode = mode)
    }

    override suspend fun updateAccentHex(hex: String) {
        state.value = state.value.copy(accentHex = hex)
    }

    override suspend fun updateBreakDurations(shortMin: Int, longMin: Int) {
        state.value = state.value.copy(shortBreakMin = shortMin, longBreakMin = longMin)
    }

    override suspend fun updateDailyGoal(segments: Int) {
        state.value = state.value.copy(dailyGoal = segments)
    }

    override suspend fun updateWeekStart(dayOfWeek: Int) {
        state.value = state.value.copy(weekStart = dayOfWeek)
    }

    override suspend fun updateNotifications(enabled: Boolean) {
        state.value = state.value.copy(notifications = enabled)
    }

    override suspend fun updatePreventSleep(enabled: Boolean) {
        state.value = state.value.copy(preventSleep = enabled)
    }

    override suspend fun updateAppIcon(index: Int) {
        state.value = state.value.copy(appIcon = index)
    }

    override suspend fun updateDashboardLayout(order: List<String>, hidden: Set<String>) {
        state.value = state.value.copy(dashOrder = order, dashHidden = hidden)
    }

    override suspend fun updateActivityCards(order: List<String>, compareFlags: ActivityCompareFlags) {
        state.value = state.value.copy(actOrder = order, compareFlags = compareFlags)
    }

    override suspend fun markOnboarded() {
        state.value = state.value.copy(onboarded = true)
    }

    override suspend fun updateLang(lang: Lang) {
        state.value = state.value.copy(lang = lang)
    }

    override suspend fun updateOnboardStep(step: Int) {
        state.value = state.value.copy(onboardStep = step)
    }

    override suspend fun updateQuoteIndex(index: Int) {
        state.value = state.value.copy(quoteIndex = index)
    }
}

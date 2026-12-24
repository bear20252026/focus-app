package com.focus.app.domain.repository

import com.focus.app.domain.model.ActivityCompareFlags
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 内存假设置仓库：JVM 单测注入，清洗规则与 DataStore 写侧一致（复用 FocusSettings.sanitized）。 */
class FakeSettingsRepository : SettingsRepository {

    private val state = MutableStateFlow(FocusSettings())

    override val settings: StateFlow<FocusSettings> = state

    private fun mutate(transform: (FocusSettings) -> FocusSettings) {
        state.value = transform(state.value).sanitized()
    }

    override suspend fun updateThemeMode(mode: ThemeMode) = mutate { it.copy(themeMode = mode) }

    override suspend fun updateAccentHex(hex: String) = mutate { it.copy(accentHex = hex) }

    override suspend fun updateBreakDurations(shortMin: Int, longMin: Int) =
        mutate { it.copy(shortBreakMin = shortMin, longBreakMin = longMin) }

    override suspend fun updateDailyGoal(segments: Int) = mutate { it.copy(dailyGoal = segments) }

    override suspend fun updateWeekStart(dayOfWeek: Int) = mutate { it.copy(weekStart = dayOfWeek) }

    override suspend fun updateNotifications(enabled: Boolean) = mutate { it.copy(notifications = enabled) }

    override suspend fun updatePreventSleep(enabled: Boolean) = mutate { it.copy(preventSleep = enabled) }

    override suspend fun updateAppIcon(index: Int) = mutate { it.copy(appIcon = index) }

    override suspend fun updateDashboardLayout(order: List<String>, hidden: Set<String>) =
        mutate { it.copy(dashOrder = order, dashHidden = hidden) }

    override suspend fun updateActivityCards(order: List<String>, compareFlags: ActivityCompareFlags) =
        mutate { it.copy(actOrder = order, compareFlags = compareFlags) }

    override suspend fun markOnboarded() = mutate { it.copy(onboarded = true) }

    override suspend fun updateLang(lang: Lang) = mutate { it.copy(lang = lang) }

    override suspend fun updateOnboardStep(step: Int) = mutate { it.copy(onboardStep = step) }

    override suspend fun updateQuoteIndex(index: Int) {
        state.value = state.value.copy(quoteIndex = index)
    }
}

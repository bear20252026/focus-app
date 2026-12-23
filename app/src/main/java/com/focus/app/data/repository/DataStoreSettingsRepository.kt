package com.focus.app.data.repository

import com.focus.app.data.local.SettingsDataStore
import com.focus.app.domain.model.ActivityCompareFlags
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import com.focus.app.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** DataStore 后端的设置领域仓库实现。 */
class DataStoreSettingsRepository(
    private val store: SettingsDataStore,
    scope: CoroutineScope,
) : SettingsRepository {

    private val _loaded = MutableStateFlow(false)

    /** 首次真实读盘 emission 完成前为 false，启动对账不得用默认快照覆盖用户已选图标 / 主题。 */
    val loaded: StateFlow<Boolean> get() = _loaded

    override val settings: StateFlow<FocusSettings> =
        store.settings.onEach { _loaded.value = true }
            .stateIn(scope, SharingStarted.Eagerly, FocusSettings())

    override suspend fun updateThemeMode(mode: ThemeMode) =
        store.update { it.copy(themeMode = mode) }

    override suspend fun updateAccentHex(hex: String) =
        store.update { it.copy(accentHex = hex) }

    override suspend fun updateBreakDurations(shortMin: Int, longMin: Int) =
        store.update {
            it.copy(
                shortBreakMin = shortMin.coerceIn(1, 120),
                longBreakMin = longMin.coerceIn(1, 120),
            )
        }

    override suspend fun updateDailyGoal(segments: Int) =
        store.update { it.copy(dailyGoal = segments.coerceAtLeast(1)) }

    override suspend fun updateWeekStart(dayOfWeek: Int) =
        store.update { it.copy(weekStart = dayOfWeek.coerceIn(0, 6)) }

    override suspend fun updateNotifications(enabled: Boolean) =
        store.update { it.copy(notifications = enabled) }

    override suspend fun updatePreventSleep(enabled: Boolean) =
        store.update { it.copy(preventSleep = enabled) }

    override suspend fun updateAppIcon(index: Int) =
        store.update { it.copy(appIcon = index) }

    override suspend fun updateDashboardLayout(order: List<String>, hidden: Set<String>) {
        val valid = FocusSettings.DEFAULT_DASH_ORDER
        val cleanedOrder = order.filter { it in valid }.distinct().ifEmpty { valid }
        val cleanedHidden = hidden.filter { it in valid }.toSet()
        store.update { it.copy(dashOrder = cleanedOrder, dashHidden = cleanedHidden) }
    }

    override suspend fun updateActivityCards(order: List<String>, compareFlags: ActivityCompareFlags) {
        val valid = FocusSettings.ACT_ALL_CARD_KEYS
        val cleanedOrder = order.filter { it in valid }.distinct().ifEmpty { FocusSettings.DEFAULT_ACT_ORDER }
        store.update { it.copy(actOrder = cleanedOrder, compareFlags = compareFlags) }
    }

    override suspend fun markOnboarded() =
        store.update { it.copy(onboarded = true) }

    override suspend fun updateLang(lang: Lang) =
        store.update { it.copy(lang = lang) }

    override suspend fun updateOnboardStep(step: Int) =
        store.update { it.copy(onboardStep = step) }

    override suspend fun updateQuoteIndex(index: Int) =
        store.update { it.copy(quoteIndex = index) }
}

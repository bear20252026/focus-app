package com.focus.app.domain.repository

import com.focus.app.domain.model.ActivityCompareFlags
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.StateFlow

/**
 * 设置领域仓库契约（#13 §4.2）。当前全部设置经单一 [settings] 状态流暴露；
 * 各更新器挂起并在后台线程持久化，不在主线程做磁盘 IO。
 *
 * 除 §4.2 规定的更新器外，下列额外成员为既有功能所需（语言 / 引导步骤 / 引言下标），
 * 属允许的接口扩展，不弱化基础签名。
 */
interface SettingsRepository {
    /** 当前全部设置的可观察状态流。 */
    val settings: StateFlow<FocusSettings>

    suspend fun updateThemeMode(mode: ThemeMode)
    suspend fun updateAccentHex(hex: String)
    suspend fun updateBreakDurations(shortMin: Int, longMin: Int)
    suspend fun updateDailyGoal(segments: Int)
    suspend fun updateWeekStart(dayOfWeek: Int)
    suspend fun updateNotifications(enabled: Boolean)
    suspend fun updatePreventSleep(enabled: Boolean)
    suspend fun updateAppIcon(index: Int)
    suspend fun updateDashboardLayout(order: List<String>, hidden: Set<String>)
    suspend fun updateActivityCards(order: List<String>, compareFlags: ActivityCompareFlags)
    suspend fun markOnboarded()

    // ---- 额外既有功能所需 ----
    suspend fun updateLang(lang: Lang)
    suspend fun updateOnboardStep(step: Int)
    suspend fun updateQuoteIndex(index: Int)
}

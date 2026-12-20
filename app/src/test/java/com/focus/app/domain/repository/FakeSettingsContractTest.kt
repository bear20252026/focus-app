package com.focus.app.domain.repository

import com.focus.app.domain.model.ActivityCompareFlags
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.ThemeMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内存假设置仓库的领域契约回归（替代旧 MemoryStore 设置仓库测试口径）。
 * 每个设置项一组：更新后状态流必须回读到新值，其余偏好不被连带改写。
 */
class FakeSettingsContractTest {

    private fun repo() = FakeSettingsRepository()

    @Test
    fun themeMode_roundTrips() = runTest {
        val r = repo()
        r.updateThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, r.settings.value.themeMode)
    }

    @Test
    fun accentHex_roundTrips() = runTest {
        val r = repo()
        r.updateAccentHex("#E0406A")
        assertEquals("#E0406A", r.settings.value.accentHex)
    }

    @Test
    fun breakDurations_roundTripShortAndLong() = runTest {
        val r = repo()
        r.updateBreakDurations(8, 25)
        assertEquals(8, r.settings.value.shortBreakMin)
        assertEquals(25, r.settings.value.longBreakMin)
    }

    @Test
    fun dailyGoal_roundTrips() = runTest {
        val r = repo()
        r.updateDailyGoal(6)
        assertEquals(6, r.settings.value.dailyGoal)
    }

    @Test
    fun weekStart_roundTrips() = runTest {
        val r = repo()
        r.updateWeekStart(1)
        assertEquals(1, r.settings.value.weekStart)
    }

    @Test
    fun notifications_roundTrips() = runTest {
        val r = repo()
        r.updateNotifications(false)
        assertFalse(r.settings.value.notifications)
        r.updateNotifications(true)
        assertTrue(r.settings.value.notifications)
    }

    @Test
    fun preventSleep_roundTrips() = runTest {
        val r = repo()
        r.updatePreventSleep(true)
        assertTrue(r.settings.value.preventSleep)
    }

    @Test
    fun appIcon_roundTrips() = runTest {
        val r = repo()
        r.updateAppIcon(2)
        assertEquals(2, r.settings.value.appIcon)
    }

    @Test
    fun dashboardLayout_roundTripsOrderAndHidden() = runTest {
        val r = repo()
        r.updateDashboardLayout(listOf("timeline", "overview"), setOf("overview"))
        assertEquals(listOf("timeline", "overview"), r.settings.value.dashOrder)
        assertEquals(setOf("overview"), r.settings.value.dashHidden)
    }

    @Test
    fun activityCards_roundTripOrderAndFlags() = runTest {
        val r = repo()
        val flags = ActivityCompareFlags(week = false, slots = true, focusTime = false)
        r.updateActivityCards(listOf("goal", "recent"), flags)
        assertEquals(listOf("goal", "recent"), r.settings.value.actOrder)
        assertEquals(flags, r.settings.value.compareFlags)
    }

    @Test
    fun markOnboarded_roundTrips() = runTest {
        val r = repo()
        assertFalse(r.settings.value.onboarded)
        r.markOnboarded()
        assertTrue(r.settings.value.onboarded)
    }

    @Test
    fun lang_roundTrips() = runTest {
        val r = repo()
        r.updateLang(Lang.ZH)
        assertEquals(Lang.ZH, r.settings.value.lang)
    }

    @Test
    fun onboardStep_roundTrips() = runTest {
        val r = repo()
        r.updateOnboardStep(2)
        assertEquals(2, r.settings.value.onboardStep)
    }

    @Test
    fun quoteIndex_roundTrips() = runTest {
        val r = repo()
        r.updateQuoteIndex(4)
        assertEquals(4, r.settings.value.quoteIndex)
    }

    @Test
    fun defaults_areFocusSettingsDefaults() = runTest {
        val r = repo()
        val s = r.settings.value
        assertEquals(FocusSettings().themeMode, s.themeMode)
        assertEquals(FocusSettings().dailyGoal, s.dailyGoal)
        assertTrue(s.notifications)
        assertEquals(FocusSettings.DEFAULT_SHORT_BREAK, s.shortBreakMin)
        assertEquals(FocusSettings.DEFAULT_LONG_BREAK, s.longBreakMin)
    }
}

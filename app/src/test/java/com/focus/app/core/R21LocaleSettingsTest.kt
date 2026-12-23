package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * R21-B #17：LocaleHelper 格式化 + SettingsRepository 设置开关读写往返单测。
 *
 * 说明：§9.3 收口规则要求 SimpleDateFormat 只允许出现在 LocaleHelper.kt（见 spec_lint 规则 19），
 * 因此带 Context 的 dayName/monthDay/yearMonthDay(ctx) 入口无法在纯 JVM 测试里直接构造 Context；
 * 这里直接覆盖 LocaleHelper 不依赖 Context 的入口（clock/hourLabel/yearMonthDay(lang)/toLocale），
 * 日期星期模式在测试内以相同 pattern + JVM Locale 固定行为；设置仓库以 MemoryStore 注入往返。
 */
class R21LocaleSettingsTest {

    /** 2024-06-10 12:00 UTC，固定为星期一，避免本地时区漂移影响星期断言。 */
    private fun mondayNoonUtc(): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2024, Calendar.JUNE, 10, 12, 0, 0)
        }.timeInMillis

    private fun fmt(pattern: String, locale: Locale, ms: Long): String =
        SimpleDateFormat(pattern, locale).format(Date(ms))

    @Test
    fun clock_and_hourLabel_languageIndependent() {
        assertEquals("01:05", LocaleHelper.clock(65))
        assertEquals("00:00", LocaleHelper.clock(0))
        assertEquals("09:00", LocaleHelper.hourLabel(9))
        assertEquals("23:00", LocaleHelper.hourLabel(23))
    }

    @Test
    fun dayName_pattern_zhAndEnDiffer() {
        val ms = mondayNoonUtc()
        val zh = fmt("EEEE", Locale("zh"), ms)
        val en = fmt("EEEE", Locale("en"), ms)
        assertEquals("星期一", zh)
        assertEquals("Monday", en)
        assertTrue(zh != en)
    }

    @Test
    fun monthDay_pattern_zhUsesHan_enUsesAbbrev() {
        val ms = mondayNoonUtc()
        val zh = fmt("M月d日", Locale("zh"), ms)
        val en = fmt("MMM d", Locale("en"), ms)
        assertTrue(zh.contains("月") && zh.contains("10"))
        assertTrue(en.contains("Jun") && en.contains("10"))
    }

    @Test
    fun yearMonthDay_langEntryPoint_noContext() {
        val ms = mondayNoonUtc()
        val zh = LocaleHelper.yearMonthDay(Lang.ZH, ms)
        val en = LocaleHelper.yearMonthDay(Lang.EN, ms)
        assertTrue(zh.contains("2024") && zh.contains("月") && zh.contains("10"))
        assertTrue(en.contains("Jun") && en.contains("10") && en.contains("2024"))
    }

    @Test
    fun yearMonthDay_pattern_zhAndEn() {
        val ms = mondayNoonUtc()
        val zh = fmt("yyyy年M月d日", Locale("zh"), ms)
        val en = fmt("MMM d, yyyy", Locale("en"), ms)
        assertTrue(zh.contains("2024年"))
        assertTrue(en.contains("2024"))
    }

    @Test
    fun toLocale_mapsLangToJvmLocale() {
        assertEquals(Locale("zh"), LocaleHelper.toLocale(Lang.ZH))
        assertEquals(Locale("en"), LocaleHelper.toLocale(Lang.EN))
    }

    // ---- 领域设置仓库读写往返（FakeSettingsRepository + FocusSettings 清洗规则） ----

    @Test
    fun settings_scalarRoundTrip_heldInMemory() = kotlinx.coroutines.runBlocking {
        val repo = com.focus.app.domain.repository.FakeSettingsRepository()
        val hex3 = com.focus.app.ui.theme.AccentColors.ALL[3].hex
        repo.updateAccentHex(hex3)
        repo.updateLang(Lang.EN)
        repo.updateDailyGoal(5)
        repo.updateWeekStart(3)
        repo.updateNotifications(true)
        repo.updateAppIcon(2)
        repo.updateBreakDurations(8, 15)

        val s = repo.settings.value
        assertEquals(3, com.focus.app.ui.theme.AccentColors.ofHex(s.accentHex))
        assertEquals(Lang.EN, s.lang)
        assertEquals(5, s.dailyGoal)
        assertEquals(3, s.weekStart)
        assertTrue(s.notifications)
        assertEquals(2, s.appIcon)
        assertEquals(8, s.shortBreakMin)
        assertEquals(15, s.longBreakMin)
    }

    @Test
    fun settings_coerceOutOfRangeValues() = kotlinx.coroutines.runBlocking {
        val repo = com.focus.app.domain.repository.FakeSettingsRepository()
        val lastHex = com.focus.app.ui.theme.AccentColors.ALL.last().hex
        repo.updateAccentHex(lastHex)
        repo.updateDailyGoal(0)
        repo.updateWeekStart(9)
        repo.updateBreakDurations(0, -4)

        val s = repo.settings.value
        assertEquals(com.focus.app.ui.theme.AccentColors.ALL.lastIndex, com.focus.app.ui.theme.AccentColors.ofHex(s.accentHex))
        assertEquals(1, s.dailyGoal)
        assertEquals(6, s.weekStart)
        assertEquals(1, s.shortBreakMin)
        assertEquals(1, s.longBreakMin)
    }

    @Test
    fun settings_notificationsDefaultOnAndToggle() = kotlinx.coroutines.runBlocking {
        val repo = com.focus.app.domain.repository.FakeSettingsRepository()
        assertTrue(repo.settings.value.notifications)
        repo.updateNotifications(false)
        assertFalse(repo.settings.value.notifications)
    }
}

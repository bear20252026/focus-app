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

    // ---- SettingsRepository 读写往返（MemoryStore 注入） ----

    @Test
    fun settings_scalarRoundTrip_persistedToStore() {
        val store = MemoryStore()
        val repo = SettingsRepository(store)

        repo.setTheme(3)
        repo.setLang(Lang.EN)
        repo.setGoal(5)
        repo.setWeekStart(3)
        repo.setNotifications(true)
        repo.setAppIcon(2)
        repo.setShortBreakMin(8)
        repo.setLongBreakMin(15)

        assertEquals(3, repo.themeIndex)
        assertEquals(Lang.EN, repo.lang)
        assertEquals(5, repo.goal)
        assertEquals(3, repo.weekStart)
        assertTrue(repo.notifications)
        assertEquals(2, repo.appIcon)
        assertEquals(8, repo.shortBreakMin)
        assertEquals(15, repo.longBreakMin)

        // 二次实例从同一 MemoryStore 读回，验证持久化往返。
        val reloaded = SettingsRepository(store)
        assertEquals(3, reloaded.themeIndex)
        assertEquals(Lang.EN, reloaded.lang)
        assertEquals(5, reloaded.goal)
        assertEquals(3, reloaded.weekStart)
        assertTrue(reloaded.notifications)
        assertEquals(2, reloaded.appIcon)
        assertEquals(8, reloaded.shortBreakMin)
        assertEquals(15, reloaded.longBreakMin)
    }

    @Test
    fun settings_coerceOutOfRangeValues() {
        val repo = SettingsRepository(MemoryStore())

        repo.setTheme(99) // 20 色强调色表（季节 3 + 默认 10 + 柔和 7），合法上限 19
        assertEquals(19, repo.themeIndex)

        repo.setGoal(0) // 每日目标至少 1
        assertEquals(1, repo.goal)

        repo.setWeekStart(9) // 0..6
        assertEquals(6, repo.weekStart)

        repo.setShortBreakMin(0) // 休息时长至少 1
        assertEquals(1, repo.shortBreakMin)

        repo.setLongBreakMin(-4)
        assertEquals(1, repo.longBreakMin)
    }

    @Test
    fun settings_notificationsDefaultOnAndToggle() {
        val repo = SettingsRepository(MemoryStore())
        assertTrue(repo.notifications)
        repo.setNotifications(false)
        assertFalse(repo.notifications)
    }
}

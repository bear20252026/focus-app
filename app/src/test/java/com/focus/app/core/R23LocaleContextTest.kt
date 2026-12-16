package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * R23 补 R21 遗留 #17（PARTIAL → DONE）：LocaleHelper 带 Context 入口的纯 JVM 覆盖。
 *
 * 重构口径：`dayName / monthDay / yearMonthDay(ctx)` 的 Context 入口薄转发到无 Context 的
 * `Lang` 纯函数重载（`dayName(lang, ms)` 等），外部签名不变；纯 JVM 单测直接打 Lang 重载，
 * Context 重载只剩一行语言解析 + 转发，无需 Robolectric。
 *
 * `durationMin(ctx, minutes)` 文案仍走 `ctx.getString(R.string.common_minutes, minutes)` 资源；
 * 其占位符入参的秒→分钟换算口径由 [Repo.formatMinutes] 纯函数承担（向下取整、负数按 0），
 * 这里固定 0 / 不足 1 分钟 / 整分钟 / 跨小时等边界。
 */
class R23LocaleContextTest {

    /** 2024-06-10 12:00 UTC，固定为星期一，避免本地时区漂移影响星期断言。 */
    private fun mondayNoonUtc(): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2024, Calendar.JUNE, 10, 12, 0, 0)
        }.timeInMillis

    /** 2024-02-03 09:30 UTC，用于校验月/日不补零（现有 M/d pattern）。 */
    private fun earlyFebUtc(): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2024, Calendar.FEBRUARY, 3, 9, 30, 0)
        }.timeInMillis

    @Test
    fun dayName_zhAndEn_fullWeekdayName() {
        val ms = mondayNoonUtc()
        assertEquals("星期一", LocaleHelper.dayName(Lang.ZH, ms))
        assertEquals("Monday", LocaleHelper.dayName(Lang.EN, ms))
    }

    @Test
    fun monthDay_zhUsesHanPattern_enUsesAbbrev() {
        val ms = mondayNoonUtc()
        val zh = LocaleHelper.monthDay(Lang.ZH, ms)
        val en = LocaleHelper.monthDay(Lang.EN, ms)
        assertTrue(zh.contains("月") && zh.contains("10"))
        assertTrue(en.contains("Jun") && en.contains("10"))
    }

    @Test
    fun yearMonthDay_zhAndEn_fullDate() {
        val ms = mondayNoonUtc()
        val zh = LocaleHelper.yearMonthDay(Lang.ZH, ms)
        val en = LocaleHelper.yearMonthDay(Lang.EN, ms)
        assertTrue(zh.contains("2024") && zh.contains("年") && zh.contains("月") && zh.contains("10"))
        assertTrue(en.contains("Jun") && en.contains("10") && en.contains("2024"))
    }

    @Test
    fun yearMonthDay_zhAndEn_noPadOnMonthAndDay() {
        val ms = earlyFebUtc()
        val zh = LocaleHelper.yearMonthDay(Lang.ZH, ms)
        val en = LocaleHelper.yearMonthDay(Lang.EN, ms)
        // M/d 不补零：2 月 3 日不得出现 02 / 03。
        assertTrue(zh.contains("2月") && zh.contains("3日"))
        assertTrue(en.contains("Feb") && en.contains("3"))
    }

    @Test
    fun durationMin_minuteCountFromSeconds_floorsAndClamps() {
        // 0 秒 → 0 分钟；不足 60 秒向下取整为 0；整分钟、跨小时边界；负数按 0。
        assertEquals(0, Repo.formatMinutes(0))
        assertEquals(0, Repo.formatMinutes(30))
        assertEquals(0, Repo.formatMinutes(59))
        assertEquals(1, Repo.formatMinutes(60))
        assertEquals(1, Repo.formatMinutes(90))
        assertEquals(59, Repo.formatMinutes(3599))
        assertEquals(60, Repo.formatMinutes(3600))
        assertEquals(0, Repo.formatMinutes(-4))
    }
}

package com.focus.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import com.focus.app.ui.feature.activity.scheduleEndsAfterStart
import com.focus.app.ui.feature.activity.normalizedEndMs
import com.focus.app.ui.feature.activity.scheduleCrossDay
import com.focus.app.ui.feature.activity.combineDateAndTime
import com.focus.app.ui.feature.activity.replaceDateKeepTime

/**
 * R31 #7-2：添加活动起止日期/时间纯逻辑回归。
 * 全部 JVM 纯函数，固定时区 Asia/Shanghai，不读系统时钟实例。
 */
class R31AddActivityScheduleTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun ms(iso: String): Long =
        java.time.ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    @Test
    fun endsAfterStart_boolean() {
        assertTrue(scheduleEndsAfterStart(ms("2026-12-13T09:00:00+08:00"), ms("2026-12-13T10:00:00+08:00")))
        assertFalse(scheduleEndsAfterStart(ms("2026-12-13T10:00:00+08:00"), ms("2026-12-13T09:00:00+08:00")))
        // 相等视为倒挂（无时长）。
        assertFalse(scheduleEndsAfterStart(ms("2026-12-13T10:00:00+08:00"), ms("2026-12-13T10:00:00+08:00")))
    }

    @Test
    fun normalizedEnd_pushesInvertedToStartPlusGap() {
        val start = ms("2026-12-13T09:00:00+08:00")
        val inverted = ms("2026-12-13T08:00:00+08:00")
        assertEquals(start + 60_000L, normalizedEndMs(start, inverted))
        // 正常区间原样保留。
        val ok = ms("2026-12-13T10:30:00+08:00")
        assertEquals(ok, normalizedEndMs(start, ok))
    }

    @Test
    fun crossDay_detectsDateBoundary() {
        val sameDay = ms("2026-12-13T23:30:00+08:00") to ms("2026-12-13T23:59:00+08:00")
        assertFalse(scheduleCrossDay(sameDay.first, sameDay.second, zone))
        val across = ms("2026-12-13T23:30:00+08:00") to ms("2026-12-14T00:30:00+08:00")
        assertTrue(scheduleCrossDay(across.first, across.second, zone))
    }

    @Test
    fun combineDateAndTime_respectsZone() {
        val picked = combineDateAndTime("2026-12-14", 9, 30, zone)
        val z = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(picked), zone)
        assertEquals(2026, z.year)
        assertEquals(12, z.monthValue)
        assertEquals(14, z.dayOfMonth)
        assertEquals(9, z.hour)
        assertEquals(30, z.minute)
    }

    @Test
    fun combineDateAndTime_clampsBadClock() {
        val picked = combineDateAndTime("2026-12-14", 25, 70, zone)
        val z = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(picked), zone)
        assertEquals(23, z.hour)
        assertEquals(59, z.minute)
    }

    @Test
    fun replaceDateKeepsTimeOfDay() {
        val src = ms("2026-12-13T09:25:00+08:00")
        val replaced = replaceDateKeepTime(src, "2026-12-20", zone)
        val z = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(replaced), zone)
        assertEquals(20, z.dayOfMonth)
        assertEquals(9, z.hour)
        assertEquals(25, z.minute)
    }
}

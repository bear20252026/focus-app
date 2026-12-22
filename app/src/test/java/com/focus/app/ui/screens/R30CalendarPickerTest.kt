package com.focus.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import com.focus.app.ui.feature.tasks.wheelIndex
import com.focus.app.ui.feature.tasks.wheelValue
import com.focus.app.ui.feature.tasks.plannedMinutesToSegments
import com.focus.app.ui.feature.tasks.monthDayCount
import com.focus.app.ui.feature.tasks.monthFirstColumn

/**
 * R30 C 线回归：月历首日星期 / 滚轮索引映射 / Time 模式折算。
 * 纯 JVM 纯函数，不读 Compose、不读系统日历实例。
 */
class R30CalendarPickerTest {

    @Test
    fun firstColumn_matchesLocalDateRotationForEveryMonth() {
        for (year in 2026..2027) {
            for (month in 1..12) {
                val dow = LocalDate.of(year, month, 1).dayOfWeek.value % 7
                for (weekStart in 0..6) {
                    val expected = ((dow - weekStart) % 7 + 7) % 7
                    assertEquals(
                        "year=$year month=$month weekStart=$weekStart",
                        expected,
                        monthFirstColumn(year, month, weekStart),
                    )
                }
            }
        }
    }

    @Test
    fun monthDayCount_leapAndNonLeap() {
        assertEquals(28, monthDayCount(2026, 2))
        assertEquals(29, monthDayCount(2024, 2))
        assertEquals(31, monthDayCount(2026, 12))
        assertEquals(30, monthDayCount(2026, 4))
    }

    @Test
    fun wheelIndexAndValue_roundtripAndClamp() {
        val range = 5..90
        assertEquals(0, wheelIndex(5, range))
        assertEquals(85, wheelIndex(90, range))
        assertEquals(5, wheelValue(0, range))
        assertEquals(90, wheelValue(85, range))
        // 越界钳制：低于首项 → 0；高于末项 → 末项下标。
        assertEquals(0, wheelIndex(-4, range))
        assertEquals(85, wheelIndex(120, range))
        // 往返闭合。
        for (v in 5..90) assertEquals(v, wheelValue(wheelIndex(v, range), range))
    }

    @Test
    fun plannedMinutesToSegments_ceilAndClamp() {
        assertEquals(0, plannedMinutesToSegments(0, 0))
        assertEquals(1, plannedMinutesToSegments(0, 25))
        assertEquals(1, plannedMinutesToSegments(0, 1))
        assertEquals(3, plannedMinutesToSegments(1, 0)) // 60 / 25 向上取整
        assertEquals(5, plannedMinutesToSegments(2, 0)) // 120 / 25 向上取整
        assertEquals(20, plannedMinutesToSegments(8, 59)) // 539 分钟钳到 20 段
    }
}

package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import com.focus.app.ui.feature.activity.chartAxisTicks
import java.time.ZoneId

/**
 * R25 柱图改分钟口径的单测锁定：柱高按真实「专注分钟」聚合、本周段与周汇总同窗口同口径，
 * 汇总分钟 = 柱桶分钟之和（不再出现「0 分钟却满格柱」）；纵轴刻度纯函数按最大值 nice 取档。
 */
class ActivityChartMinutesTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val today = "2026-12-16" // 周三

    private fun rec(id: String, date: String, sec: Int, kind: String = Record.KIND_FOCUS): Record {
        val start = LocalDate.parse(date).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        return Record(id, kind, null, null, start, start + sec * 1000L, sec)
    }

    @Test
    fun alignedWeekMinutes_weekStartSunday_anchorAndMinutes() {
        val records = listOf(
            rec("a", "2026-12-16", 300), // 周三 → 下标 3，5 分钟
            rec("b", "2026-12-14", 660), // 周一 → 下标 1，11 分钟
            rec("c", "2026-12-12", 600), // 上周六 → 不在本桶
            rec("d", "2026-12-15", 600, Record.KIND_SHORT), // 休息不计
        )
        val bars = Repo.alignedWeekMinutes(records, today, zone, weekStart = 0)
        assertEquals(7, bars.size)
        assertEquals("2026-12-13", bars[0].iso)
        assertEquals("2026-12-19", bars[6].iso)
        assertEquals(11, bars[1].count)
        assertEquals(5, bars[3].count)
        assertEquals(0, bars[4].count) // 未来日恒 0
    }

    @Test
    fun alignedWeekStats_sameWindowAsBars() {
        val records = listOf(
            rec("a", "2026-12-16", 300),
            rec("b", "2026-12-14", 660),
            rec("c", "2026-12-12", 600), // 上周，排除
            rec("d", "2026-12-13", 40), // 周日 40 秒 → 0 分钟桶
        )
        val stats = Repo.alignedWeekStats(records, today, zone, weekStart = 0)
        val bars = Repo.alignedWeekMinutes(records, today, zone, weekStart = 0)
        assertEquals(3, stats.sessions)
        assertEquals(16, stats.focusMinutes)
        // 汇总分钟与柱桶之和同口径（单日向下取整误差 ≤ 天数）
        assertEquals(16, bars.sumOf { it.count })
    }

    @Test
    fun dailyBucketMinutes_last10_minutesAndWindow() {
        val records = listOf(rec("a", "2026-12-16", 300), rec("b", "2026-12-07", 60), rec("c", "2026-12-06", 600))
        val bars = Repo.dailyBucketMinutes(records, DateRange.LAST_10, today, zone)
        assertEquals(10, bars.size)
        // 最旧一天在左、今天在右（与 MONTH 口径一致）。
        assertEquals("2026-12-07", bars[0].iso)
        assertEquals(1, bars[0].count)
        assertEquals("2026-12-16", bars[9].iso)
        assertEquals(5, bars[9].count)
        assertEquals(6, bars.sumOf { it.count }) // 12-06 在窗口外
    }

    @Test
    fun chartAxisTicks_niceStep() {
        assertEquals(listOf(1, 0), chartAxisTicks(0))
        assertEquals(listOf(1, 0), chartAxisTicks(1))
        assertEquals(listOf(3, 2, 1, 0), chartAxisTicks(3))
        assertEquals(listOf(8, 6, 4, 2, 0), chartAxisTicks(7))
        assertEquals(listOf(45, 30, 15, 0), chartAxisTicks(45))
        assertEquals(listOf(240, 180, 120, 60, 0), chartAxisTicks(200))
        assertTrue(chartAxisTicks(45).let { it.size <= 5 && it.first() >= 45 && it.last() == 0 })
    }
}

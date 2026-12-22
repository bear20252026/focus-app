package com.focus.app.domain.usecase

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.MonthTotal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 专注统计纯函数（领域用例）：从记录列表聚合月度汇总。
 * 不可信时长（负 / 超 24h）在统计口径外剔除；日期按记录起始毫秒按时区折算。
 */
object StatsCalculator {

    /** 按年度聚合 12 个月的专注分钟 / 时段数 / 活跃天数。 */
    fun monthTotals(records: List<ActivityRecord>, year: Int, zone: ZoneId): List<MonthTotal> {
        val secByMonth = IntArray(12)
        val sessionsByMonth = IntArray(12)
        val daysByMonth = Array(12) { mutableSetOf<String>() }

        records.filter { it.kind == ActivityRecord.KIND_FOCUS && it.sec in 1..RecordValidator.MAX_SEC }
            .forEach { r ->
                val day = LocalDate.ofInstant(Instant.ofEpochMilli(r.startMs), zone).toString()
                if (day.substring(0, 4).toIntOrNull() != year) return@forEach
                val month = day.substring(5, 7).toIntOrNull() ?: return@forEach
                if (month !in 1..12) return@forEach
                val idx = month - 1
                secByMonth[idx] += r.sec
                sessionsByMonth[idx] += 1
                daysByMonth[idx].add(day)
            }

        return (0..11).map { idx ->
            MonthTotal(
                month = idx + 1,
                focusMinutes = secByMonth[idx] / 60,
                sessions = sessionsByMonth[idx],
                activeDays = daysByMonth[idx].size,
            )
        }
    }
}

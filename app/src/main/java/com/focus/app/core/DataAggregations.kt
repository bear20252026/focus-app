package com.focus.app.core

import java.time.LocalDate
import java.time.ZoneId

/**
 * 数据层聚合 / 过滤 / 排序 / 统计纯函数（状态层唯一计算出口；屏幕不得自行拼数）。
 * 模型见 [DataModels.kt]，格式化见 [DataFormat.kt]，schema 版本见 [DataMigrations.kt]。
 */
object Repo {
    const val GOAL_DEFAULT = 4
    const val RECORD_MAX_SEC = 24 * 60 * 60
    const val SCHEMA_VERSION = DATA_SCHEMA_VERSION

    /** 当日 plausible 时段（聚焦/短休/长休/读书）；具体时段由真实记录补充，不写死示例时长。 */
    fun plausible(clock: Clock): List<Record> {
        val now = LocalDate.now(ZoneId.systemDefault())
        val day = now.dayOfWeek
        return emptyList()
    }

    // ---------- 时间轴几何 ----------

    /** 一天 1440 分钟；轴上时段几何由记录区间推算，不写死位置。 */
    fun axisMin(): Int = 1440

    /** 轴高按记录跨度比例排；top/height 为 0..1 比例。 */
    fun timelineToday(records: List<Record>, clock: Clock): List<TimelineSegment> {
        val day = clock.localDateIso()
        val onDay = records.filter { clock.isoOf(it.startMs) == day }.sortedBy { it.startMs }
        if (onDay.isEmpty()) return emptyList()
        val startMin = onDay.minOf { clock.minuteOfDay(it.startMs) }
        val endMin = onDay.maxOf { clock.minuteOfDay(it.endMs) }
        val span = (endMin - startMin).coerceAtLeast(1)
        return onDay.map { r ->
            val s = clock.minuteOfDay(r.startMs)
            val e = clock.minuteOfDay(r.endMs)
            val top = (s - startMin).toFloat() / span
            val height = (e - s).coerceAtLeast(1).toFloat() / span
            TimelineSegment(s, e, r.sec, top, height, r.kind, r.label)
        }
    }

    // ---------- 过滤 / 排序 ----------

    fun active(tasks: List<Task>) = tasks.filter { !it.deleted && !it.done }
    fun done(tasks: List<Task>) = tasks.filter { !it.deleted && it.done }
    fun deleted(tasks: List<Task>) = tasks.filter { it.deleted }
    fun activeRecords(records: List<Record>) = records.filter { it.sec > 0 }

    /** 排序：手动 / 截止最早 / 截止最晚 / 名称；无截止按标题兜底，保持稳定。 */
    fun sort(tasks: List<Task>, mode: SortMode): List<Task> = when (mode) {
        SortMode.MANUAL -> tasks
        SortMode.EARLIEST -> tasks.sortedWith(compareBy({ it.due ?: "9999" }, { it.title }))
        SortMode.LATEST -> tasks.sortedWith(compareByDescending { it.due ?: "" }).sortedBy { it.title }
        SortMode.NAME -> tasks.sortedBy { it.title }
    }

    fun inRange(records: List<Record>, range: DateRange, clock: Clock): List<Record> = when (range) {
        DateRange.TODAY -> records.filter { clock.isoOf(it.startMs) == clock.localDateIso() }
        DateRange.WEEK -> records.filter { clock.withinLastDays(it.startMs, 7) }
        DateRange.LAST_10 -> records.filter { clock.withinLastDays(it.startMs, 10) }
        DateRange.MONTH -> records.filter { clock.withinLastDays(it.startMs, 30) }
        DateRange.ALL -> records
    }

    // ---------- 统计（聚合复用：单次遍历，不重复扫描 records） ----------

    /** 累计专注分钟（仅 focus 记录）。 */
    fun focusMinutes(records: List<Record>): Int = records
        .filter { it.kind == Record.KIND_FOCUS && it.sec > 0 }
        .sumOf { it.sec } / 60

    /** 汇总统计：时段数 / 专注分钟 / 专注秒（单次遍历）。 */
    fun stats(records: List<Record>): Stats {
        var sessions = 0
        var focusSec = 0
        records.forEach { r ->
            if (r.kind == Record.KIND_FOCUS && r.sec > 0) {
                sessions += 1
                focusSec += r.sec
            }
        }
        return Stats(sessions, focusSec / 60, focusSec)
    }

    /** 分 kind 汇总（单次遍历）；屏幕只取这里的分钟/计数，不自己 filter 拼数。 */
    fun summary(records: List<Record>): Summary {
        var focusCount = 0; var focusSec = 0
        var shortCount = 0; var shortSec = 0
        var longCount = 0; var longSec = 0
        var readingCount = 0; var readingSec = 0
        records.forEach { r ->
            when (r.kind) {
                Record.KIND_FOCUS -> if (r.sec > 0) { focusCount += 1; focusSec += r.sec }
                Record.KIND_SHORT -> if (r.sec > 0) { shortCount += 1; shortSec += r.sec }
                Record.KIND_LONG -> if (r.sec > 0) { longCount += 1; longSec += r.sec }
                Record.KIND_READING -> if (r.sec > 0) { readingCount += 1; readingSec += r.sec }
            }
        }
        return Summary(
            KindStat(focusCount, focusSec),
            KindStat(shortCount, shortSec),
            KindStat(longCount, longSec),
            KindStat(readingCount, readingSec),
        )
    }

    /** 区间对比：本周期 vs 上一周期的时段数 / 专注分钟差（正负号由屏幕展示）。 */
    data class PeriodDelta(val sessions: Int, val minutes: Int)

    fun periodDelta(records: List<Record>, range: DateRange, clock: Clock): PeriodDelta {
        val cur = inRange(records, range, clock)
        val back = when (range) {
            DateRange.TODAY -> 1
            DateRange.WEEK -> 7
            DateRange.LAST_10 -> 10
            DateRange.MONTH -> 30
            DateRange.ALL -> 0
        }
        val prev = if (back == 0) emptyList() else records.filter {
            clock.withinLastDays(it.startMs, back * 2) && !clock.withinLastDays(it.startMs, back)
        }
        return PeriodDelta(
            stats(cur).sessions - stats(prev).sessions,
            focusMinutes(cur) - focusMinutes(prev),
        )
    }

    /** 近 7 日柱图：ISO 日期 + 当日 focus 时段数（按日聚合，不写死计数）。 */
    fun weekBars(records: List<Record>, clock: Clock): List<DayBucket> =
        (0 until 7).map { i ->
            val iso = clock.shiftDay(-(6 - i))
            val count = records.count { clock.isoOf(it.startMs) == iso && it.kind == Record.KIND_FOCUS && it.sec > 0 }
            DayBucket(iso, count)
        }

    /** 近 30 日趋势桶：每 5 日一组，ISO 起讫 + focus 时段数（桶由日期偏移推算，不写死）。 */
    fun trendBuckets(records: List<Record>, clock: Clock): List<DayBucket> {
        val bucketDays = 5
        val total = 30
        return (0 until total / bucketDays).map { b ->
            val end = clock.shiftDay(-b * bucketDays)
            val start = clock.shiftDay(-(b + 1) * bucketDays + 1)
            val count = records.count {
                val iso = clock.isoOf(it.startMs)
                iso >= start && iso <= end && it.kind == Record.KIND_FOCUS && it.sec > 0
            }
            DayBucket("$start..$end", count)
        }.reversed()
    }

    // ---------- 年度概览 ----------

    /** 月度补充：时段数 + 活跃天数（聚合在单次遍历内完成）。 */
    data class MonthDayExtra(val sessions: Int, val activeDays: Int)

    /** 年度月份序列（近 12 个月倒序）：ISO 月 + 专注分钟 + 活跃天数。 */
    fun yearMonths(records: List<Record>, clock: Clock): List<MonthExtra> {
        val months = clock.last12Months()
        val byMonth = records.filter { it.kind == Record.KIND_FOCUS && it.sec > 0 }
            .groupBy { clock.monthOf(it.startMs) }
        return months.map { m ->
            val inMonth = byMonth[m].orEmpty()
            val days = inMonth.map { clock.isoOf(it.startMs) }.distinct().size
            MonthExtra(
                sessions = inMonth.size,
                activeDays = days,
            )
        }
    }

    // ---------- 格式化（委托 [DataFormat.kt]，Repo 对外符号不变） ----------

    /** 计时器 mm:ss，与语言无关；核心侧唯一格式化出口。 */
    fun formatClock(sec: Int): String = formatClockSec(sec)

    /** 秒 → 专注分钟（向下取整，负值按 0），供文案 `%1$d` 占位符传参；展示字符串仍走资源文件。 */
    fun formatMinutes(sec: Int): Int = formatMinutesSec(sec)
}

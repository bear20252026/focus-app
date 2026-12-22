package com.focus.app.core

import com.focus.app.domain.model.TaskKind
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * 数据层聚合 / 过滤 / 排序 / 统计纯函数（状态层唯一计算出口；屏幕不得自行拼数）。
 * 模型见 [DataModels.kt]，格式化见 [DataFormat.kt]。
 * 本对象成员与基线 `Data.kt` 中的 `Repo` 逐字对齐：签名、口径、返回类型保持不变。
 */
object Repo {

    /** 每日目标默认值（原型固定 3）。这是可配置项，不是统计结果。 */
    const val GOAL_DEFAULT: Int = 3

    /** 单条记录合法时长上界：24h。超出视为损坏 / 越界数据，聚合时剔除，不污染统计。 */
    const val RECORD_MAX_SEC: Int = 24 * 60 * 60

    /** 记录时长是否可信：sec ∈ [1, 24h]；负时长 / 超长记录不进入任何统计口径。 */
    fun plausible(r: Record): Boolean = r.sec in 1..RECORD_MAX_SEC

    /** 计划时长（分钟）合法上界：24h。负值 / 超大值落库前钳到 [0, PLANNED_MIN_MAX]。 */
    const val PLANNED_MIN_MIN: Int = 0
    const val PLANNED_MIN_MAX: Int = 1440

    /** 计划时长钳制：越界（负 / 超大）收敛到合法区间，不抛异常、不污染统计。 */
    fun clampPlannedMinutes(v: Int): Int = v.coerceIn(PLANNED_MIN_MIN, PLANNED_MIN_MAX)

    /**
     * 旧记录计划时长迁移：v3 JSON / v1/v2 文本缺 `plannedMinutes` 字段时，
     * 以「时段数 × 单段预估分钟」折算总计划分钟，再钳制；字段缺失 / 损坏返回 0。
     */
    fun legacyPlannedMinutes(segments: Int, minutes: Int): Int =
        clampPlannedMinutes(segments.coerceAtLeast(0) * minutes.coerceAtLeast(0))

    /** 存储 schema 版本号：v3 = JSON 数组对象；读到旧 v1/v2 `|` 文本按字段数校验迁移，不丢数据。 */
    const val SCHEMA_VERSION: String = "3"

    /** 今日时间轴胶囊 top：(start-480)/60*56（原型第 487 行）。 */
    fun timelineTop(startMin: Int): Float = (startMin - 480) / 60f * 56f

    /** 今日时间轴胶囊高度：max(24, sec/60/60*56)（原型第 488 行）。 */
    fun timelineHeight(sec: Int): Float = maxOf(24f, sec / 60f / 60f * 56f)

    /**
     * 记录所属 ISO 日期（由 startMs 按时区显式折算，java.time 口径）。
     * DST 边界（23h/25h 切换日）归属日按偏移后的墙钟日期定；跨午夜记录归起始当天，时间轴未截断到当日；
     * 与既有记录的区间重叠由写入闸门校验（见 [ActivityRepository.addRecord]）。
     */
    fun recordDate(r: Record, zone: ZoneId): String =
        localDateIso(r.startMs, zone)

    /** 按分类计数（原型第 541–544 行）；DELETED 计数走回收站列表。 */
    fun count(tasks: List<Task>, kind: TaskKind, deletedCount: Int, today: String): Int =
        filter(tasks, kind, today).size.let { if (kind == TaskKind.DELETED) deletedCount else it }

    /** 按分类过滤（原型第 573–577 行）；列表与计数同源，禁止页面各算一套。 */
    fun filter(tasks: List<Task>, kind: TaskKind, today: String): List<Task> = when (kind) {
        TaskKind.ALL -> tasks
        TaskKind.TODAY -> tasks.filter { !it.done && it.due == today }
        TaskKind.DUE -> tasks.filter { !it.done && it.due != null && it.due > today }
        TaskKind.DONE -> tasks.filter { it.done }
        TaskKind.DELETED -> emptyList()
    }

    /** 排序（原型第 533–538 行）：名称 / 最早到期 / 最近（反向）/ 手动。 */
    fun sort(list: List<Task>, mode: SortMode): List<Task> = when (mode) {
        SortMode.NAME -> list.sortedBy { it.title }
        SortMode.EARLIEST -> list.sortedBy { it.due ?: "9999" }
        SortMode.LATEST -> list.reversed()
        SortMode.MANUAL -> list
    }

    /** 记录是否落在指定区间；ISO 日期零填充，字典序比较即时间序；未来日期（d > today）一律剔除。 */
    fun inRange(r: Record, range: DateRange, today: String, zone: ZoneId): Boolean {
        val d = recordDate(r, zone)
        if (d > today) return false
        return when (range) {
            DateRange.TODAY -> d == today
            DateRange.WEEK -> d >= shiftDay(today, -6, zone)
            DateRange.LAST_10 -> d >= shiftDay(today, -9, zone)
            DateRange.MONTH -> d.startsWith(today.substring(0, 7))
            DateRange.ALL -> true
        }
    }

    /** 区间内的 focus 记录；不可信时长（负 / 超 24h）在统计口径外剔除。 */
    private fun focusRecords(
        records: List<Record>,
        range: DateRange,
        today: String,
        zone: ZoneId,
    ): List<Record> = records.filter {
        it.kind == Record.KIND_FOCUS && plausible(it) && inRange(it, range, today, zone)
    }

    /** 区间内的专注分钟数（仅 focus）。 */
    fun minutes(records: List<Record>, range: DateRange, today: String, zone: ZoneId): Int =
        focusRecords(records, range, today, zone).sumOf { it.sec } / 60

    /** 区间内的 focus 时段数。 */
    fun sessions(records: List<Record>, range: DateRange, today: String, zone: ZoneId): Int =
        focusRecords(records, range, today, zone).size

    /** 区间汇总统计（仅 focus）。 */
    fun rangeStats(
        records: List<Record>,
        range: DateRange,
        today: String,
        zone: ZoneId,
    ): Stats {
        val focus = focusRecords(records, range, today, zone)
        val sec = focus.sumOf { it.sec }
        return Stats(focus.size, sec / 60, sec)
    }

    /** 当期 vs 上一等长周期的差值：[current] 当期值、[previous] 上期值（时段数或秒）。 */
    data class PeriodDelta(val current: Int, val previous: Int) {
        /** 1 上升 / -1 下降 / 0 持平。 */
        val trend: Int get() = when { current > previous -> 1; current < previous -> -1; else -> 0 }
        /** 两侧都为 0 时无基线，趋势标不应展示。 */
        val hasBaseline: Boolean get() = current > 0 || previous > 0
    }

    /** 仅保留可信 focus 记录（供差值 / 趋势口径复用）。 */
    private fun focusOnly(records: List<Record>): List<Record> =
        records.filter { it.kind == Record.KIND_FOCUS && plausible(it) }

    /** 上一周期窗口起始 ISO（WEEK/LAST_10 按对齐周；MONTH 回退一个自然月；TODAY 回退一天）。 */
    private fun previousPeriodStart(
        range: DateRange, today: String, zone: ZoneId, weekStart: Int,
    ): String = when (range) {
        DateRange.TODAY -> shiftDay(today, -1, zone)
        DateRange.WEEK -> {
            val anchor = weekAnchorIso(today, weekStart, zone)
            shiftDay(anchor, -7, zone)
        }
        DateRange.LAST_10 -> shiftDay(today, -9, zone)
        DateRange.MONTH -> {
            val prev = LocalDate.parse(today).minusMonths(1)
            "${prev.year}-${String.format(Locale.ROOT, "%02d", prev.monthValue)}"
        }
        DateRange.ALL -> today
    }

    private fun inPreviousPeriod(
        r: Record, range: DateRange, today: String, zone: ZoneId, weekStart: Int,
    ): Boolean {
        val d = recordDate(r, zone)
        if (d > today) return false
        return when (range) {
            DateRange.TODAY -> d == shiftDay(today, -1, zone)
            DateRange.WEEK -> {
                val anchor = weekAnchorIso(today, weekStart, zone)
                d >= shiftDay(anchor, -7, zone) && d < anchor
            }
            DateRange.LAST_10 -> d in shiftDay(today, -18, zone)..shiftDay(today, -9, zone)
            DateRange.MONTH -> d.startsWith(previousPeriodStart(range, today, zone, weekStart))
            DateRange.ALL -> true
        }
    }

    /** 当期 vs 上期 focus 时段数差值。 */
    fun periodCountDelta(
        records: List<Record>, range: DateRange, today: String, zone: ZoneId, weekStart: Int,
    ): PeriodDelta {
        val all = focusOnly(records)
        val current = all.count { inRange(it, range, today, zone) }
        val previous = all.count { inPreviousPeriod(it, range, today, zone, weekStart) }
        return PeriodDelta(current, previous)
    }

    /** 当期 vs 上期 focus 秒数差值（趋势方向用；展示分钟由调用方除 60）。 */
    fun periodSecDelta(
        records: List<Record>, range: DateRange, today: String, zone: ZoneId, weekStart: Int,
    ): PeriodDelta {
        val all = focusOnly(records)
        val current = all.filter { inRange(it, range, today, zone) }.sumOf { it.sec }
        val previous = all.filter { inPreviousPeriod(it, range, today, zone, weekStart) }.sumOf { it.sec }
        return PeriodDelta(current, previous)
    }

    /** 本月 vs 上月 focus 时段数差值（年度概览月度行用）；上月 = 同年上一月或上年 12 月。 */
    fun monthSessionDelta(
        records: List<Record>, year: Int, month: Int, zone: ZoneId,
    ): PeriodDelta {
        val all = focusOnly(records)
        val curPrefix = "%04d-%02d".format(year, month)
        val prevDate = LocalDate.of(year, month, 1).minusMonths(1)
        val prevPrefix = "%04d-%02d".format(prevDate.year, prevDate.monthValue)
        val current = all.count { recordDate(it, zone).startsWith(curPrefix) }
        val previous = all.count { recordDate(it, zone).startsWith(prevPrefix) }
        return PeriodDelta(current, previous)
    }

    /** 本月 vs 上月 focus 秒数差值（月度专注时间趋势用）。 */
    fun monthSecDelta(
        records: List<Record>, year: Int, month: Int, zone: ZoneId,
    ): PeriodDelta {
        val all = focusOnly(records)
        val curPrefix = "%04d-%02d".format(year, month)
        val prevDate = LocalDate.of(year, month, 1).minusMonths(1)
        val prevPrefix = "%04d-%02d".format(prevDate.year, prevDate.monthValue)
        val current = all.filter { recordDate(it, zone).startsWith(curPrefix) }.sumOf { it.sec }
        val previous = all.filter { recordDate(it, zone).startsWith(prevPrefix) }.sumOf { it.sec }
        return PeriodDelta(current, previous)
    }

    /** 按 kind 汇总；[predicate] 为区间 / 当日过滤条件，屏幕侧不得自行 filter 拼数；不可信时长剔除。 */
    fun summarize(records: List<Record>, predicate: (Record) -> Boolean): Summary {
        val by = HashMap<String, KindStat>()
        records.filter { plausible(it) && predicate(it) }.forEach { r ->
            val cur = by[r.kind] ?: KindStat(0, 0)
            by[r.kind] = KindStat(cur.count + 1, cur.sec + r.sec)
        }
        fun stat(k: String) = by[k] ?: KindStat(0, 0)
        return Summary(
            stat(Record.KIND_FOCUS), stat(Record.KIND_SHORT),
            stat(Record.KIND_LONG), stat(Record.KIND_READING),
        )
    }

    /**
     * 本周锚点日期（ISO）：最近一个星期几等于 [weekStart] 的日期。
     * [weekStart] 语义与设置项一致：0 = 周日 … 6 = 周六（与 [isoWeekdayIndex] 同口径）。
     * 未传偏好的滚动区间调用不受影响。
     */
    fun weekAnchorIso(today: String, weekStart: Int, zone: ZoneId): String {
        val todayDow = isoWeekdayIndex(today)
        val targetDow = weekStart.coerceIn(0, 6)
        val back = ((todayDow - targetDow) % 7 + 7) % 7
        return shiftDay(today, -back, zone)
    }

    /** 近 7 天时段数，下标 0 = 今天，1 = 昨天……由真实记录按日聚合。口径与 rangeStats/sessions 对齐：仅统计 focus；滚动窗口，不随周起始日对齐。 */
    fun weekBars(records: List<Record>, today: String, zone: ZoneId): List<Int> =
        (0..6).map { offset ->
            val day = shiftDay(today, -offset, zone)
            records.count { it.kind == Record.KIND_FOCUS && plausible(it) && recordDate(it, zone) == day }
        }

    /**
     * 按周起始日对齐的本周 7 根柱：下标 0 = 本周锚点日（[weekStart] 指定的星期几），依次到今天所在周末。
     * 与滚动 [weekBars] 并存；现有活动页柱图仍走滚动口径，本方法供周起始偏好接线使用。
     */
    fun alignedWeekBars(
        records: List<Record>,
        today: String,
        zone: ZoneId,
        weekStart: Int,
    ): List<DayBucket> {
        val anchor = weekAnchorIso(today, weekStart, zone)
        val byDay = records
            .filter { it.kind == Record.KIND_FOCUS && plausible(it) }
            .groupingBy { recordDate(it, zone) }
            .eachCount()
        return (0..6).map { offset ->
            val day = shiftDay(anchor, offset, zone)
            DayBucket(day, if (day > today) 0 else byDay[day] ?: 0)
        }
    }

    /** 某月某日的补充明细（年度概览展开行用）。 */
    data class MonthDayExtra(val iso: String, val sessions: Int, val minutes: Int)

    /** 某自然月内按日聚合的 focus 明细（可信记录）；按 ISO 日期升序。 */
    fun monthDayExtras(records: List<Record>, year: Int, month: Int, zone: ZoneId): List<MonthDayExtra> {
        val prefix = "%04d-%02d".format(year, month)
        val focus = records.filter { it.kind == Record.KIND_FOCUS && plausible(it) }
        val counts = focus.groupingBy { recordDate(it, zone) }.eachCount()
        val secs = focus.groupingBy { recordDate(it, zone) }.fold(0) { acc, r -> acc + r.sec }
        return counts.keys.sorted()
            .filter { it.startsWith(prefix) }
            .map { MonthDayExtra(it, counts[it] ?: 0, (secs[it] ?: 0) / 60) }
    }

    /** 月度补充统计：每月 focus 时段数 + 活跃天数；分钟数仍由 [yearMonths] 聚合。纯函数，不读时钟。 */
    fun monthExtras(records: List<Record>, year: Int, zone: ZoneId): List<MonthExtra> {
        val sessions = IntArray(12)
        val days = Array(12) { mutableSetOf<String>() }
        records.filter { it.kind == Record.KIND_FOCUS && plausible(it) }.forEach { r ->
            val d = recordDate(r, zone)
            if (d.substring(0, 4).toIntOrNull() != year) return@forEach
            val m = d.substring(5, 7).toIntOrNull() ?: return@forEach
            if (m !in 1..12) return@forEach
            sessions[m - 1] += 1
            days[m - 1].add(d)
        }
        return (0..11).map { MonthExtra(sessions[it], days[it].size) }
    }

    /** 当月天数（按 today 的 yyyy-MM 推算；闰年 / 闰月由 [LocalDate.lengthOfMonth] 给出，不写死 30/31，不依赖默认时区）。 */
    fun daysInMonth(today: String): Int =
        LocalDate.parse(today).lengthOfMonth().toInt()

    /**
     * 区间按日聚合（仅 focus 记录）：
     * - [DateRange.WEEK]：7 桶，下标 0 = 今天，1 = 昨天……；
     * - [DateRange.LAST_10]：10 桶，同序，正好 10 根柱；
     * - [DateRange.MONTH]：当前自然月 1 日 → 月末正序，非本月记录不入桶；
     * - 其余区间返回空列表（柱图只接这三段）。
     * 空数据每个桶 count = 0；纯函数，不读时钟、不写死数字。
     */
    fun dailyBuckets(
        records: List<Record>,
        range: DateRange,
        today: String,
        zone: ZoneId,
    ): List<DayBucket> {
        val byDay = records
            .filter { it.kind == Record.KIND_FOCUS && plausible(it) }
            .groupingBy { recordDate(it, zone) }
            .eachCount()
        fun bucket(iso: String) = DayBucket(iso, byDay[iso] ?: 0)
        return when (range) {
            // 顺序与 MONTH 一致：最旧一天在左、今天在右。
            DateRange.WEEK -> (0..6).map { offset -> bucket(shiftDay(today, -(6 - offset), zone)) }
            DateRange.LAST_10 -> (0..9).map { offset -> bucket(shiftDay(today, -(9 - offset), zone)) }
            DateRange.MONTH -> {
                val prefix = today.substring(0, 7)
                (1..daysInMonth(today)).map { d ->
                    bucket(String.format(Locale.ROOT, "%s-%02d", prefix, d))
                }
            }
            else -> emptyList()
        }
    }

    /**
     * R25 柱图口径：按「专注分钟」聚合的日桶（与 [rangeStats] 的分钟同源：sum(sec) / 60）。
     * - [alignedWeekMinutes]：按周起始偏好对齐的本周 7 天（下标 0 = 锚点日），未来日恒 0；
     * - [dailyBucketMinutes]：WEEK 滚动 7 天 / LAST_10 10 天 / MONTH 当月每天。
     * 纯函数，不读时钟。
     */
    fun alignedWeekMinutes(
        records: List<Record>,
        today: String,
        zone: ZoneId,
        weekStart: Int,
    ): List<DayBucket> {
        val anchor = weekAnchorIso(today, weekStart, zone)
        val secByDay = records
            .filter { it.kind == Record.KIND_FOCUS && plausible(it) }
            .groupBy { recordDate(it, zone) }
            .mapValues { e -> e.value.sumOf { it.sec } }
        return (0..6).map { offset ->
            val day = shiftDay(anchor, offset, zone)
            DayBucket(day, if (day > today) 0 else (secByDay[day] ?: 0) / 60)
        }
    }

    /** 按周起始日对齐的本周统计（时段数 + 专注分钟 + 秒）：窗口 = 锚点日 .. min(锚点+6, today)。 */
    fun alignedWeekStats(
        records: List<Record>,
        today: String,
        zone: ZoneId,
        weekStart: Int,
    ): Stats {
        val anchor = weekAnchorIso(today, weekStart, zone)
        val end = shiftDay(anchor, 6, zone).let { if (it > today) today else it }
        val f = records.filter {
            it.kind == Record.KIND_FOCUS && plausible(it) &&
                recordDate(it, zone).let { d -> d >= anchor && d <= end }
        }
        val sec = f.sumOf { it.sec }
        return Stats(f.size, sec / 60, sec)
    }

    fun dailyBucketMinutes(
        records: List<Record>,
        range: DateRange,
        today: String,
        zone: ZoneId,
    ): List<DayBucket> {
        val secByDay = records
            .filter { it.kind == Record.KIND_FOCUS && plausible(it) }
            .groupBy { recordDate(it, zone) }
            .mapValues { e -> e.value.sumOf { it.sec } }
        fun bucket(iso: String) = DayBucket(iso, if (iso > today) 0 else (secByDay[iso] ?: 0) / 60)
        return when (range) {
            DateRange.WEEK -> (0..6).map { offset -> bucket(shiftDay(today, -(6 - offset), zone)) }
            DateRange.LAST_10 -> (0..9).map { offset -> bucket(shiftDay(today, -(9 - offset), zone)) }
            DateRange.MONTH -> {
                val prefix = today.substring(0, 7)
                (1..daysInMonth(today)).map { d -> bucket(String.format(Locale.ROOT, "%s-%02d", prefix, d)) }
            }
            else -> emptyList()
        }
    }

    /** 区间起始 ISO 日期（区间文案用；MONTH 回到当月 1 日）。 */
    fun rangeStartIso(range: DateRange, today: String, zone: ZoneId): String = when (range) {
        DateRange.WEEK -> shiftDay(today, -6, zone)
        DateRange.LAST_10 -> shiftDay(today, -9, zone)
        DateRange.MONTH -> today.substring(0, 7) + "-01"
        DateRange.TODAY -> today
        DateRange.ALL -> today
    }

    /** 今日时间轴胶囊（休息 / 读书同样入轴）；不可信时长剔除；跨午夜记录 endMin 顺延到次日。 */
    fun timelineToday(records: List<Record>, today: String, zone: ZoneId): List<TimelineSegment> =
        records.filter { plausible(it) && recordDate(it, zone) == today }.map { r ->
            val startMin = minuteOfDay(r.startMs, zone)
            var endMin = minuteOfDay(r.endMs, zone)
            // 跨午夜：endMin 回绕到当天清晨（如 1410 → 30），顺延 24h 避免画出 20dp 切片。
            if (endMin <= startMin) endMin += 1440
            TimelineSegment(
                startMin = startMin,
                endMin = endMin,
                sec = r.sec,
                top = timelineTop(startMin),
                height = timelineHeight(r.sec),
                kind = r.kind,
                label = r.label,
            )
        }

    /** 指定年度 12 个月的专注分钟合计，下标 0 = 一月；先汇总秒数再整除 60，避免逐条截断丢分钟。 */
    fun yearMonths(records: List<Record>, year: Int, zone: ZoneId): List<Int> {
        val secByMonth = IntArray(12)
        records.forEach { r ->
            if (r.kind != Record.KIND_FOCUS || !plausible(r)) return@forEach
            val d = recordDate(r, zone)
            val y = d.substring(0, 4).toIntOrNull() ?: return@forEach
            if (y != year) return@forEach
            val m = d.substring(5, 7).toIntOrNull() ?: return@forEach
            if (m in 1..12) secByMonth[m - 1] += r.sec
        }
        return secByMonth.map { it / 60 }
    }

    /** 计时器 mm:ss，与语言无关；核心侧唯一格式化出口（Locale.ROOT，防非 ASCII 数字方言）。 */
    fun formatClock(sec: Int): String = formatClockSec(sec)

    /** 秒 → 专注分钟（向下取整），供文案 `%1$d` 占位符传参；展示字符串仍走资源文件。 */
    fun formatMinutes(sec: Int): Int = formatMinutesSec(sec)
}

/** 跨页统一派生视图：总览计数 / 列表 / 活动摘要 / 区间统计全部从同一记录快照纯函数计算。 */
data class TaskOverviewCounts(
    val today: Int,
    val due: Int,
    val all: Int,
    val done: Int,
    val deleted: Int,
)

/** 活动跨页摘要：活动页各卡、仪表板概要/柱图、分享导出共用同一组纯派生值。 */
data class ActivityDigest(
    val today: Summary,
    val todayStats: Stats,
    val weekStats: Stats,
    val monthStats: Stats,
    val weekBars: List<DayBucket>,
    val weekMinuteBars: List<DayBucket>,
    val timeline: List<TimelineSegment>,
)

/**
 * 单一快照之上的唯一 selector 入口：页面不得各自 filter/sum 拼数。
 * 全部纯函数，无 Android 依赖，可直接单测。
 */
object AppSelectors {
    fun taskCounts(tasks: List<Task>, deletedCount: Int, today: String): TaskOverviewCounts =
        TaskOverviewCounts(
            today = Repo.count(tasks, TaskKind.TODAY, deletedCount, today),
            due = Repo.count(tasks, TaskKind.DUE, deletedCount, today),
            all = Repo.count(tasks, TaskKind.ALL, deletedCount, today),
            done = Repo.count(tasks, TaskKind.DONE, deletedCount, today),
            deleted = deletedCount,
        )

    fun activityDigest(records: List<Record>, today: String, zone: ZoneId, weekStart: Int = 0): ActivityDigest =
        ActivityDigest(
            today = Repo.summarize(records) { Repo.inRange(it, DateRange.TODAY, today, zone) },
            todayStats = Repo.rangeStats(records, DateRange.TODAY, today, zone),
            // 周统计与周柱图同一对齐窗口（周起始偏好），避免滚动 7 天与对齐周混用口径。
            weekStats = Repo.alignedWeekStats(records, today, zone, weekStart),
            monthStats = Repo.rangeStats(records, DateRange.MONTH, today, zone),
            weekBars = Repo.alignedWeekBars(records, today, zone, weekStart),
            weekMinuteBars = Repo.alignedWeekMinutes(records, today, zone, weekStart),
            timeline = Repo.timelineToday(records, today, zone),
        )
}

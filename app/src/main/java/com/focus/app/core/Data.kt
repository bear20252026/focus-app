package com.focus.app.core

import java.time.ZoneId
import java.util.Calendar

/**
 * 数据层：模型、纯派生计算与持久化快照。
 * 生产首启为空数据；原型示例任务 / 记录 / 回收站条目只放在测试 fixtures
 * （`app/src/test/java/com/focus/app/shot/Fixtures.kt`），不进入生产路径。
 */

/** 任务：id/title/note/due/slot/segments/min/done/deleted/color，对齐原型 tasks 条目。 */
data class Task(
    val id: String,
    val title: String,
    val note: String = "",
    val due: String? = null,
    val slot: String? = null,
    val segments: Int = 0,
    val minutes: Int = 25,
    val done: Boolean = false,
    val deleted: Boolean = false,
    val color: String? = null,
)

/**
 * 活动记录（schema v2）。
 * - [kind]：`focus` / `short` / `long` / `reading`；
 * - [label]：kind=reading 时为用户输入的活动名（如「读书」），其余为 null；
 * - [taskId]：kind=focus 时关联任务；休息 / 读书为 null；
 * - [startMs]/[endMs]：epoch 毫秒，日期由时钟时区推导；[sec] 为实际已过秒数。
 */
data class Record(
    val id: String,
    val kind: String,
    val label: String? = null,
    val taskId: String? = null,
    val startMs: Long,
    val endMs: Long,
    val sec: Int,
) {
    /** v1 兼容构造：旧测试 / fixtures 按 taskId/startMin/endMin/sec/date 位置传入；缺失 kind 迁移为 focus。 */
    constructor(taskId: String, startMin: Int, endMin: Int, sec: Int, date: String? = null) : this(
        id = "v1-$taskId-$startMin-$endMin-$sec-$date",
        kind = KIND_FOCUS,
        label = null,
        taskId = taskId,
        startMs = isoToMs(date ?: "1970-01-01", ZoneId.systemDefault()) + startMin * 60_000L,
        endMs = isoToMs(date ?: "1970-01-01", ZoneId.systemDefault()) + endMin * 60_000L,
        sec = sec,
    )

    companion object {
        const val KIND_FOCUS = "focus"
        const val KIND_SHORT = "short"
        const val KIND_LONG = "long"
        const val KIND_READING = "reading"
    }
}

/** 已删除任务（回收站条目）；[snapshot] 保留被删前的任务字段，用于恢复。 */
data class DeletedTask(
    val id: String,
    val title: String,
    val whenLabel: String,
    val snapshot: Task? = null,
)

/** 汇总统计：时段数 / 专注分钟 / 专注秒（仅统计 focus 记录）。 */
data class Stats(val sessions: Int, val focusMinutes: Int, val focusSec: Int)

/** 单类活动计数：条数 + 累计秒数。 */
data class KindStat(val count: Int, val sec: Int)

/** 分 kind 汇总；屏幕侧只准取这里，不得自己 filter 拼数。 */
data class Summary(
    val focus: KindStat,
    val short: KindStat,
    val long: KindStat,
    val reading: KindStat,
) {
    /** 各 kind 累计分钟（向下取整），供屏幕直接展示。 */
    val focusMinutes: Int get() = focus.sec / 60
    val shortMinutes: Int get() = short.sec / 60
    val longMinutes: Int get() = long.sec / 60
    val readingMinutes: Int get() = reading.sec / 60
}

/** 单日聚合桶：ISO 日期 + 当日 focus 时段数（柱图按日取数，不写死任何计数）。 */
data class DayBucket(val iso: String, val count: Int)

/** 时间轴胶囊：top/height 为原型几何比例，数值由真实记录算出。 */
data class TimelineSegment(
    val startMin: Int,
    val endMin: Int,
    val sec: Int,
    val top: Float,
    val height: Float,
    val kind: String = Record.KIND_FOCUS,
    val label: String? = null,
)

/** 排序方式；展示文案由屏幕按资源翻译，状态层只存枚举。 */
enum class SortMode { MANUAL, EARLIEST, LATEST, NAME }

/** 活动页统计区间；是否命中由记录日期与时钟当天比较得出，不写死边界。 */
enum class DateRange { TODAY, WEEK, LAST_10, MONTH, ALL }

/** 计时阶段快照（冷启动恢复用）。 */
data class TimerSnapshot(
    val phaseIndex: Int,
    val totalSec: Int,
    val elapsedBeforePauseMs: Long,
    val runningSinceMs: Long?,
    val running: Boolean,
    val taskId: String = "",
)

/**
 * 可注入的持久化初始数据。测试用 `AppState(clock = FixedClock(...), initial = Fixtures.xxx)`
 * 把示例数据灌进去；生产路径不传，首启为空。
 */
data class Persisted(
    val tasks: List<Task> = emptyList(),
    val records: List<Record> = emptyList(),
    val deleted: List<DeletedTask> = emptyList(),
    val themeIndex: Int = 0,
    val lang: Lang? = null,
    val appIcon: Int = 0,
    val goal: Int = Repo.GOAL_DEFAULT,
    val weekStart: Int = 0,
    val reminders: Boolean = false,
    val shortBreakMin: Int = 5,
    val longBreakMin: Int = 20,
    val timer: TimerSnapshot? = null,
)

/** 纯派生计算与固定常量；AppState 持有可变列表并读写本层模型。 */
object Repo {

    /** 每日目标默认值（原型固定 3）。这是可配置项，不是统计结果。 */
    const val GOAL_DEFAULT: Int = 3

    /** 存储 schema 版本号：v3 = JSON 数组对象；读到旧 v1/v2 `|` 文本按字段数校验迁移，不丢数据。 */
    const val SCHEMA_VERSION: String = "3"

    /** 今日时间轴胶囊 top：(start-480)/60*56（原型第 487 行）。 */
    fun timelineTop(startMin: Int): Float = (startMin - 480) / 60f * 56f

    /** 今日时间轴胶囊高度：max(24, sec/60/60*56)（原型第 488 行）。 */
    fun timelineHeight(sec: Int): Float = maxOf(24f, sec / 60f / 60f * 56f)

    /** 七日柱图柱高：max(4, v/maxW*88)，maxW = max(1, ...week)（原型第 641–642 行）。 */
    fun weekBarHeight(value: Int, max: Int): Float =
        maxOf(4f, value.toFloat() / max.coerceAtLeast(1) * 88f)

    /** 记录所属 ISO 日期（由 startMs 按时钟时区推导）。 */
    fun recordDate(r: Record, zone: ZoneId): String =
        isoDate(calendarOf(r.startMs, zone))

    /** 按分类计数（原型第 541–544 行）；DELETED 计数走回收站列表。 */
    fun count(tasks: List<Task>, kind: TaskKind, deletedCount: Int, today: String): Int =
        when (kind) {
            TaskKind.ALL -> tasks.size
            TaskKind.TODAY -> tasks.count { !it.done && it.due == today }
            TaskKind.DUE -> tasks.count { !it.done && it.due != null && it.due > today }
            TaskKind.DONE -> tasks.count { it.done }
            TaskKind.DELETED -> deletedCount
        }

    /** 按分类过滤（原型第 573–577 行）。 */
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

    /** 记录是否落在指定区间；ISO 日期零填充，字典序比较即时间序。 */
    fun inRange(r: Record, range: DateRange, today: String, zone: ZoneId): Boolean {
        val d = recordDate(r, zone)
        return when (range) {
            DateRange.TODAY -> d == today
            DateRange.WEEK -> d >= shiftDay(today, -6, zone)
            DateRange.LAST_10 -> d >= shiftDay(today, -9, zone)
            DateRange.MONTH -> d.startsWith(today.substring(0, 7))
            DateRange.ALL -> true
        }
    }

    /** 区间内的 focus 记录。 */
    private fun focusRecords(
        records: List<Record>,
        range: DateRange,
        today: String,
        zone: ZoneId,
    ): List<Record> = records.filter { it.kind == Record.KIND_FOCUS && inRange(it, range, today, zone) }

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

    /** 按 kind 汇总；[predicate] 为区间 / 当日过滤条件，屏幕侧不得自行 filter 拼数。 */
    fun summarize(records: List<Record>, predicate: (Record) -> Boolean): Summary {
        val by = HashMap<String, KindStat>()
        records.filter(predicate).forEach { r ->
            val cur = by[r.kind] ?: KindStat(0, 0)
            by[r.kind] = KindStat(cur.count + 1, cur.sec + r.sec)
        }
        fun stat(k: String) = by[k] ?: KindStat(0, 0)
        return Summary(
            stat(Record.KIND_FOCUS), stat(Record.KIND_SHORT),
            stat(Record.KIND_LONG), stat(Record.KIND_READING),
        )
    }

    /** 近 7 天时段数，下标 0 = 今天，1 = 昨天……由真实记录按日聚合。口径与 rangeStats/sessions 对齐：仅统计 focus。 */
    fun weekBars(records: List<Record>, today: String, zone: ZoneId): List<Int> =
        (0..6).map { offset ->
            val day = shiftDay(today, -offset, zone)
            records.count { it.kind == Record.KIND_FOCUS && recordDate(it, zone) == day }
        }

    /** 当月天数（按 today 的 yyyy-MM 推导；跨年 / 闰月由日历实例给出，不写死 30/31）。 */
    fun daysInMonth(today: String): Int {
        val cal = Calendar.getInstance()
        val y = today.substring(0, 4).toIntOrNull() ?: cal.get(Calendar.YEAR)
        val m = today.substring(5, 7).toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)
        return cal.apply { set(y, m - 1, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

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
            .filter { it.kind == Record.KIND_FOCUS }
            .groupingBy { recordDate(it, zone) }
            .eachCount()
        fun bucket(iso: String) = DayBucket(iso, byDay[iso] ?: 0)
        return when (range) {
            DateRange.WEEK -> (0..6).map { bucket(shiftDay(today, -it, zone)) }
            DateRange.LAST_10 -> (0..9).map { bucket(shiftDay(today, -it, zone)) }
            DateRange.MONTH -> {
                val prefix = today.substring(0, 7)
                (1..daysInMonth(today)).map { d ->
                    bucket("%s-%02d".format(prefix, d))
                }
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

    /** 今日时间轴胶囊（休息 / 读书同样入轴）。 */
    fun timelineToday(records: List<Record>, today: String, zone: ZoneId): List<TimelineSegment> =
        records.filter { recordDate(it, zone) == today }.map { r ->
            val startMin = minuteOfDay(r.startMs, zone)
            TimelineSegment(
                startMin = startMin,
                endMin = minuteOfDay(r.endMs, zone),
                sec = r.sec,
                top = timelineTop(startMin),
                height = timelineHeight(r.sec),
                kind = r.kind,
                label = r.label,
            )
        }

    /** 指定年度 12 个月的专注分钟合计，下标 0 = 一月。 */
    fun yearMonths(records: List<Record>, year: Int, zone: ZoneId): List<Int> {
        val buckets = IntArray(12)
        records.forEach { r ->
            if (r.kind != Record.KIND_FOCUS) return@forEach
            val d = recordDate(r, zone)
            val y = d.substring(0, 4).toIntOrNull() ?: return@forEach
            if (y != year) return@forEach
            val m = d.substring(5, 7).toIntOrNull() ?: return@forEach
            if (m in 1..12) buckets[m - 1] += r.sec / 60
        }
        return buckets.toList()
    }

    /** 计时器 mm:ss，与语言无关；核心侧唯一格式化出口。 */
    fun formatClock(sec: Int): String {
        val s = sec.coerceAtLeast(0)
        return "%02d:%02d".format(s / 60, s % 60)
    }

    /** 秒 → 专注分钟（向下取整），供文案 `%1$d` 占位符传参；展示字符串仍走资源文件。 */
    fun formatMinutes(sec: Int): Int = sec.coerceAtLeast(0) / 60
}

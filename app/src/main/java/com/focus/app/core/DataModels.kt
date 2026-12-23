package com.focus.app.core

import java.time.ZoneId

/**
 * 数据层模型（与 [DataAggregations.kt] / [DataFormat.kt] 同包）。
 * 生产首启为空数据；原型示例任务 / 记录 / 回收站条目只放在测试 fixtures，不进入生产路径。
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
    /** 计划投入总分钟（AllocSheet Time 模式直编；旧数据缺省 0，由 Repo.legacyPlannedMinutes 迁移）。 */
    val plannedMinutes: Int = 0,
    val done: Boolean = false,
    val deleted: Boolean = false,
    val color: String? = null,
)

/**
 * 活动记录（schema v2）。
 * - [kind]：`focus` / `short` / `long` / `reading`；
 * - [label]：kind=reading 时为用户输入的活动名（如「读书」），其余为 null；
 * - [taskId]：kind=focus 时关联任务；休息 / 读书为 null；
 * - [detail]：手动补录的「工作内容」多行文本（行间以换行分隔）；旧记录缺该字段时为 null；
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
    val detail: String? = null,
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

/**
 * 写入闸门结果：[Accepted] 表示记录已落库并持久化；[Rejected] 携带稳定提示键
 * （UI 层映射到 strings 资源，中英成对），记录未入库、调用方应留在页内反馈原因。
 */
sealed class RecordResult {
    /** 闸门放行：记录已写入并持久化。 */
    data object Accepted : RecordResult()

    /** 闸门拒绝：[reason] 为稳定提示键（`record_invalid` / `record_overlong` / `record_overlap`）。 */
    data class Rejected(val reason: String) : RecordResult()
}

/** 闸门拒绝原因键（与 strings_hint.xml 一一对应；UI 经 showHint 透传）。 */
object RecordGateReason {
    /** 区间倒挂 / 空时长 / 非法秒数。 */
    const val INVALID = "record_invalid"

    /** 墙钟区间超过 24h。 */
    const val OVERLONG = "record_overlong"

    /** 与既有记录区间相交（相邻相切不算重叠）。 */
    const val OVERLAP = "record_overlap"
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

/** 月度补充统计：时段数 + 活跃天数（分钟数由 [Repo.yearMonths] 聚合）。 */
data class MonthExtra(val sessions: Int, val activeDays: Int)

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

/** 任务分类纯谓词（纯 Kotlin，供筛选与纯 JVM 单测共用）。 */
object TaskPredicates {
    /** 今天到期或已逾期：未完成、有到期日，且到期日 <= 今天（ISO 字典序可比）。 */
    fun isDueTodayOrOverdue(t: Task, today: String): Boolean {
        val due = t.due ?: return false
        return !t.done && due <= today
    }

    /** 已逾期：未完成、到期日早于今天。 */
    fun isOverdue(t: Task, today: String): Boolean {
        val due = t.due ?: return false
        return !t.done && due < today
    }

    /** 是否应在完成后提供撤销：仅「未完成 → 完成」可撤销；取消完成不弹撤销。 */
    fun shouldOfferDoneUndo(wasDone: Boolean): Boolean = !wasDone
}

/** 排序方式；展示文案由屏幕按资源翻译，状态层只存枚举。 */
enum class SortMode { MANUAL, EARLIEST, LATEST, NAME }

/** 活动页统计区间；是否命中由记录日期与时钟当天比较得出，不写死边界。 */
enum class DateRange { TODAY, WEEK, LAST_10, MONTH, ALL }

/** R27 活动页卡片键：默认 5 张 + 可新增的「本周」「时段」卡。 */
val ACT_ALL_CARD_KEYS: List<String> = listOf("goal", "summary", "recent", "task", "timeline", "week", "slots", "focusTime")
val ACT_DEFAULT_CARD_KEYS: List<String> = listOf("goal", "summary", "recent", "task", "timeline")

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
 * 自然走完一段相位后的完成事件（core 门面 DTO）；领域事件见
 * [com.focus.app.domain.timer.PhaseCompletion]。仅相位跑满触发，手动切段不产生事件。
 */
data class PhaseCompletion(
    val completedPhase: Int,
    val completedKind: String,
    val nextPhase: Int,
    val nextKind: String,
    val seq: Long,
)

/**
 * 可注入的持久化初始数据。测试用 会话状态(clock = FixedClock(...), initial = Fixtures.xxx)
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
    val notifications: Boolean = true,
    val shortBreakMin: Int = 5,
    val longBreakMin: Int = 20,
    val timer: TimerSnapshot? = null,
)

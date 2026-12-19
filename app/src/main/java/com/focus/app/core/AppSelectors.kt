package com.focus.app.core

import java.time.ZoneId

/** 跨页统一派生视图：总览计数 / 列表 / 活动摘要 / 区间统计全部从同一 state 快照纯函数计算。 */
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
 * 单一数据源（AppState）之上的唯一 selector 入口：页面不得各自 filter/sum 拼数。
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

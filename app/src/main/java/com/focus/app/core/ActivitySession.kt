package com.focus.app.core

/**
 * 活动会话 facade：记录落库 + 跨页统计派生（柱图 / 区间 / 时间线 / 概要）。
 * 派生口径在 [ActivityRepository] / [Repo] 纯函数，门面只做委托转发。
 */
internal class ActivitySession(private val activities: ActivityRepository) {

    val records: List<Record> get() = activities.records
    val recordsVersion: Int get() = activities.recordsVersion

    fun addRecord(r: Record) = activities.addRecord(r)
    fun monthExtras(year: Int): List<MonthExtra> = activities.monthExtras(year)
    fun addReadingActivity(label: String, minutes: Int): RecordResult =
        activities.addReadingActivity(label, minutes)
    fun addManualRecord(
        kind: String,
        startMs: Long,
        endMs: Long,
        taskId: String? = null,
        detail: String? = null,
    ): RecordResult = activities.addManualRecord(kind, startMs, endMs, taskId, detail)

    val stats: Stats get() = activities.stats
    fun segmentsToday(): Int = activities.segmentsToday()
    fun minutes(range: DateRange): Int = activities.minutes(range)
    fun weekBars(): List<Int> = activities.weekBars()
    val week: List<Int> get() = activities.week
    fun alignedWeekBars(): List<DayBucket> = activities.alignedWeekBars()
    fun timelineToday(): List<TimelineSegment> = activities.timelineToday()
    fun yearMonths(year: Int): List<Int> = activities.yearMonths(year)
    fun rangeSummary(range: DateRange): Summary = activities.rangeSummary(range)
    fun summaryOf(day: DayInfo): Summary = activities.summaryOf(day)
    fun rangeStats(range: DateRange): Stats = activities.rangeStats(range)
    fun dailyBuckets(range: DateRange): List<DayBucket> = activities.dailyBuckets(range)
    fun alignedWeekMinuteBars(): List<DayBucket> = activities.alignedWeekMinuteBars()
    fun dailyMinuteBuckets(range: DateRange): List<DayBucket> = activities.dailyMinuteBuckets(range)
    fun alignedWeekStats(): Stats = activities.alignedWeekStats()
    fun rangeStartIso(range: DateRange): String = activities.rangeStartIso(range)
}

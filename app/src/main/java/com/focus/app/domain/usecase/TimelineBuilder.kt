package com.focus.app.domain.usecase

import com.focus.app.domain.model.ActivityRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 时间轴胶囊几何数据（领域不可变模型）。 */
data class TimelineSegment(
    val startMin: Int,
    val endMin: Int,
    val sec: Int,
    val top: Float,
    val height: Float,
    val kind: String,
    val label: String?,
)

/**
 * 今日时间轴构建器（纯 Kotlin 领域用例）。
 * 休息 / 读书同样入轴；不可信时长剔除；跨午夜记录 endMin 顺延到次日。
 */
object TimelineBuilder {

    /** 今日时间轴胶囊（[today] 为 ISO `yyyy-MM-dd`）。 */
    fun today(
        records: List<ActivityRecord>,
        today: String,
        zone: ZoneId,
    ): List<TimelineSegment> = records
        .filter { it.sec in 1..RecordValidator.MAX_SEC && recordDate(it, zone) == today }
        .map { r ->
            val startMin = minuteOfDay(r.startMs, zone)
            var endMin = minuteOfDay(r.endMs, zone)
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

    private fun recordDate(r: ActivityRecord, zone: ZoneId): String =
        LocalDate.ofInstant(Instant.ofEpochMilli(r.startMs), zone).toString()

    private fun minuteOfDay(ms: Long, zone: ZoneId): Int {
        val zdt = java.time.ZonedDateTime.ofInstant(Instant.ofEpochMilli(ms), zone)
        return zdt.hour * 60 + zdt.minute
    }

    /** 今日时间轴胶囊 top：(start-480)/60*56。 */
    private fun timelineTop(startMin: Int): Float = (startMin - 480) / 60f * 56f

    /** 今日时间轴胶囊高度：max(24, sec/60/60*56)。 */
    private fun timelineHeight(sec: Int): Float = maxOf(24f, sec / 60f / 60f * 56f)
}

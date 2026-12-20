package com.focus.app.domain.usecase

import com.focus.app.domain.model.ActivityRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** [TimelineBuilder] 今日时间轴几何纯 JVM 回归。 */
class TimelineBuilderTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val today = "2026-06-15"

    private fun epoch(h: Int, min: Int): Long =
        ZonedDateTime.of(2026, 6, 15, h, min, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun todaySegmentsComputeTopAndHeight() {
        val records = listOf(
            ActivityRecord(
                id = "r1",
                kind = ActivityRecord.KIND_FOCUS,
                startMs = epoch(10, 0),
                endMs = epoch(10, 25),
                sec = 25 * 60,
            ),
        )

        val segments = TimelineBuilder.today(records, today, zone)

        assertEquals(1, segments.size)
        val segment = segments.first()
        assertEquals(600, segment.startMin)
        assertEquals(625, segment.endMin)
        // top = (600 - 480) / 60 * 56 = 112
        assertEquals(112f, segment.top, 0.001f)
        // height = max(24, 1500 / 60 / 60 * 56) = 24
        assertEquals(24f, segment.height, 0.001f)
    }

    @Test
    fun otherDayRecordsAreExcluded() {
        val records = listOf(
            ActivityRecord(
                id = "r1",
                kind = ActivityRecord.KIND_FOCUS,
                startMs = epoch(10, 0),
                endMs = epoch(10, 25),
                sec = 25 * 60,
            ),
        )
        val segments = TimelineBuilder.today(records, "2026-06-16", zone)
        assertEquals(0, segments.size)
    }
}

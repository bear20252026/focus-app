package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** R27 仪表板时间线：自适应窗口 / 半小时对齐 / 最小 1 小时 / 默认窗 / 高度上限 / 重叠分道。 */
class R27TimelineLayoutTest {

    @Test fun example_1148_to_1156_gives_1100_to_1200() {
        val w = TimelineLayout.windowFor(11 * 60 + 48, 11 * 60 + 56, 12 * 60)
        assertEquals(11 * 60, w.startMin) // 11:00
        assertEquals(12 * 60, w.endMin)   // 12:00
        assertEquals(60, w.spanMin)
    }

    @Test fun short_record_inside_half_hour_still_gets_full_hour() {
        val w = TimelineLayout.windowFor(9 * 60 + 10, 9 * 60 + 20, 9 * 60 + 30)
        assertEquals(60, w.spanMin)
        // raw 9:00–9:30 → 以 end 9:30 往前补满 60 = 8:30–9:30
        assertEquals(8 * 60 + 30, w.startMin)
        assertEquals(9 * 60 + 30, w.endMin)
        assertEquals(0, w.startMin % TimelineLayout.HALF_MIN)
    }

    @Test fun multi_hour_span_gets_30min_padding_and_half_hour_alignment() {
        val w = TimelineLayout.windowFor(9 * 60 + 10, 11 * 60 + 20, 11 * 60 + 30)
        assertEquals(8 * 60 + 30, w.startMin) // 9:10-30 → 8:40 → 8:30
        assertEquals(12 * 60, w.endMin)       // 11:20+30 → 11:50 → 12:00
        assertEquals(0, w.startMin % 30)
        assertEquals(0, w.endMin % 30)
        assertTrue(w.spanMin > 60)
    }

    @Test fun no_records_gives_compact_one_hour_default_window() {
        val w = TimelineLayout.windowFor(null, null, 11 * 60 + 12)
        assertEquals(11 * 60, w.startMin)
        assertEquals(12 * 60, w.endMin)
        // 23:45 不越出 24:00
        val late = TimelineLayout.windowFor(null, null, 23 * 60 + 45)
        assertEquals(23 * 60, late.startMin)
        assertEquals(24 * 60, late.endMin)
        assertEquals(60, late.spanMin)
    }

    @Test fun geometry_maps_minutes_linearly_with_400dp_per_hour() {
        val w = TimelineLayout.windowFor(11 * 60 + 48, 11 * 60 + 56, 12 * 60)
        assertEquals(400f, TimelineLayout.HOUR_DP, 0.01f)
        assertEquals(400f, TimelineLayout.contentHeightDp(w), 0.01f)
        assertEquals(400f, TimelineLayout.viewportHeightDp(w), 0.01f)
        assertFalse(TimelineLayout.needsScroll(w))
        assertEquals(320f, TimelineLayout.yDp(11 * 60 + 48, w.startMin), 0.01f)
        assertEquals(20f, TimelineLayout.pillHeightDp(11 * 60 + 48, 11 * 60 + 51, w.endMin), 0.01f)
        assertEquals(100f / 3f, TimelineLayout.pillHeightDp(11 * 60 + 51, 11 * 60 + 56, w.endMin), 0.05f)
        assertEquals(TimelineLayout.MIN_PILL_DP, TimelineLayout.pillHeightDp(11 * 60 + 51, 11 * 60 + 51, w.endMin), 0.01f)
    }

    @Test fun max_viewport_caps_height_and_enables_inner_scroll() {
        val w = TimelineLayout.windowFor(8 * 60, 14 * 60, 12 * 60)
        assertTrue(TimelineLayout.contentHeightDp(w) > TimelineLayout.MAX_VIEWPORT_DP)
        assertEquals(TimelineLayout.MAX_VIEWPORT_DP, TimelineLayout.viewportHeightDp(w), 0.01f)
        assertTrue(TimelineLayout.needsScroll(w))
        assertEquals(420f, TimelineLayout.MAX_VIEWPORT_DP, 0.01f)
    }

    @Test fun ticks_every_30_minutes_including_both_edges() {
        val w = TimelineLayout.windowFor(11 * 60 + 48, 11 * 60 + 56, 12 * 60)
        assertEquals(listOf(11 * 60, 11 * 60 + 30, 12 * 60), TimelineLayout.ticks(w))
    }

    @Test fun lanes_keep_non_overlapping_segments_full_width_and_split_overlaps() {
        val a = TimelineSegment(11 * 60 + 48, 11 * 60 + 51, 208, 0f, 0f)
        val b = TimelineSegment(11 * 60 + 51, 11 * 60 + 56, 300, 0f, 0f)
        val (lanes1, n1) = TimelineLayout.assignLanes(listOf(a, b))
        assertEquals(listOf(0, 0), lanes1)
        assertEquals(1, n1)
        val c = TimelineSegment(11 * 60 + 50, 11 * 60 + 58, 480, 0f, 0f)
        val (lanes2, n2) = TimelineLayout.assignLanes(listOf(a, c, b))
        assertEquals(2, n2)
        assertEquals(2, lanes2.toSet().size)
        assertEquals(0, lanes2[0])
        assertEquals(1, lanes2[1])
    }
}

package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「添加活动」保存闭环：
 *  - 按所选 kind 与起止时间落记录，sec 按时长换算；
 *  - short / long 一律不写 taskId；focus 手动新建未选任务，taskId 同样为 null；
 *  - 持久化后冷启动仍在；活动页时间线 / 概要 / 年度概览均可由该记录聚合到。
 */
class AddActivityTest {

    private fun clock() = FixedClock(epoch("2026-12-14T11:56:00"))

    @Test
    fun focusRecordSavesKindAndDuration() {
        val st = AppState(clock())
        val start = epoch("2026-12-14T11:56:00")
        val end = epoch("2026-12-14T12:21:00")
        st.addManualRecord(Record.KIND_FOCUS, start, end)

        assertEquals(1, st.records.size)
        val r = st.records.first()
        assertEquals(Record.KIND_FOCUS, r.kind)
        assertEquals(25 * 60, r.sec)
        assertEquals(start, r.startMs)
        assertEquals(end, r.endMs)
        assertNull(r.taskId)
        assertNull(r.label)
    }

    @Test
    fun shortAndLongRecordsNeverCarryTaskId() {
        val st = AppState(clock())
        val start = epoch("2026-12-14T11:56:00")

        st.addManualRecord(Record.KIND_SHORT, start, start + 5 * 60_000L)
        st.addManualRecord(Record.KIND_LONG, start + 5 * 60_000L, start + 25 * 60_000L)

        assertEquals(2, st.records.size)
        val short = st.records.first { it.kind == Record.KIND_SHORT }
        val long = st.records.first { it.kind == Record.KIND_LONG }
        assertEquals(5 * 60, short.sec)
        assertEquals(20 * 60, long.sec)
        assertNull(short.taskId)
        assertNull(long.taskId)
    }

    @Test
    fun manualRecordSurvivesColdStart() {
        val store = MemoryStore()
        val c = FixedClock(epoch("2026-12-14T11:56:00"))
        val a = AppState(store, c)
        val start = epoch("2026-12-14T11:56:00")
        a.addManualRecord(Record.KIND_FOCUS, start, start + 25 * 60_000L)

        // 冷启动重建：记录一条不丢，kind / 时长 / 起止时间一致。
        val b = AppState(store, FixedClock(epoch("2026-12-14T12:30:00")))
        assertEquals(1, b.records.size)
        val r = b.records.first()
        assertEquals(Record.KIND_FOCUS, r.kind)
        assertEquals(25 * 60, r.sec)
        assertEquals(start, r.startMs)
    }

    @Test
    fun recordFeedsActivityTimelineSummaryAndYearOverview() {
        val st = AppState(clock())
        val start = epoch("2026-12-14T11:56:00")
        // 保存前：当日时间线 / 概要 / 年度专注分钟均为 0。
        assertTrue(st.timelineToday().isEmpty())
        assertEquals(0, st.summaryOf(st.nowDate).focus.count)
        assertEquals(0, st.yearMonths(st.nowDate.year).sum())

        st.addManualRecord(Record.KIND_FOCUS, start, start + 25 * 60_000L)

        // 保存后：时间线条数 +1，当日 Focus 概要 +1 条 / 25 分钟，年度概览专注分钟 +25。
        assertEquals(1, st.timelineToday().size)
        val today = st.summaryOf(st.nowDate)
        assertEquals(1, today.focus.count)
        assertEquals(25, today.focusMinutes)
        assertEquals(25, st.yearMonths(st.nowDate.year).sum())
    }
}

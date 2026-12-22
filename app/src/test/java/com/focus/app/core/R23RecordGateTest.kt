package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * R23-P2 记录写入闸门回归锁（纯 JVM，注入 [FixedClock] + [MemoryStore]）。
 *
 * 口径（见 [ActivityRepository.addRecord] KDoc）：
 * - 区间倒挂 / 空时长 / 超 24h：拒绝入库并 WarnLog；
 * - 与既有记录区间相交：拒绝新记录，保留先写入的前者；相邻相切不算重叠，放行。
 */
class R23RecordGateTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun reversedInterval_isRejected() {
        val st = SessionHarness(clock())
        val base = st.now
        st.addManualRecord(Record.KIND_FOCUS, base + 60_000L, base) // 起止倒挂
        assertEquals(0, st.records.size)
    }

    @Test
    fun nonPositiveAndOverlongSec_isRejected() {
        val st = SessionHarness(clock())
        val base = st.now
        st.addRecord(Record("zero", Record.KIND_FOCUS, null, null, base, base + 60_000L, 0))
        st.addRecord(Record("overlong", Record.KIND_FOCUS, null, null,
            base, base + 25 * 3_600_000L, 90_000))
        assertEquals(0, st.records.size)
    }

    @Test
    fun overlappingSecondRecord_isRejected_keepsFirst() {
        val st = SessionHarness(clock())
        val base = st.now
        st.addRecord(Record("a", Record.KIND_FOCUS, null, null, base, base + 20 * 60_000L, 20 * 60))
        st.addRecord(Record("b", Record.KIND_FOCUS, null, null,
            base + 10 * 60_000L, base + 30 * 60_000L, 20 * 60))

        assertEquals("重叠的第二条被拒绝，只保留前者", 1, st.records.size)
        assertEquals("a", st.records.first().id)
    }

    @Test
    fun adjacentTouchingRecords_areAllowed() {
        val st = SessionHarness(clock())
        val base = st.now
        st.addRecord(Record("a", Record.KIND_FOCUS, null, null, base, base + 20 * 60_000L, 20 * 60))
        st.addRecord(Record("b", Record.KIND_FOCUS, null, null,
            base + 20 * 60_000L, base + 40 * 60_000L, 20 * 60))

        assertEquals("相切（既有 end == 新 start）不算重叠", 2, st.records.size)
    }
}

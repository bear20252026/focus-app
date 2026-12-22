package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * R23-P2 相位切段落记录语义回归锁（纯 JVM，注入 [FixedClock] + [MemoryStore]）。
 *
 * 口径定版：
 * - [TimerCoordinator.prev]：不落库，直接回退切段，当前段已累计时长丢弃；
 * - [TimerCoordinator.setPhase]：与 [TimerCoordinator.next] 一致，先按实际已过秒数落当前段再切；
 * - [TimerCoordinator.next]：先落当前段，再进下一相位。
 */
class R23PhaseSemanticsTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    private fun focusState(c: FixedClock): SessionHarness {
        val st = SessionHarness(c)
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        st.setPhase(1) // focus 25 分钟 = 1500s
        return st
    }

    @Test
    fun prev_doesNotWriteRecord_andMovesBack() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()
        c.ms += 60_000L

        st.prev()

        assertEquals("回退切段不得落库", 0, st.records.size)
        assertEquals(0, st.timerPhase)
    }

    @Test
    fun setPhase_recordsCurrentBeforeSwitch() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()
        c.ms += 60_000L

        st.setPhase(0)

        assertEquals("显式切段视同跳过当前相位，先落当前段", 1, st.records.size)
        assertEquals(60, st.records.first().sec)
        assertEquals(Record.KIND_FOCUS, st.records.first().kind)
        assertEquals(0, st.timerPhase)
    }

    @Test
    fun next_recordsCurrentBeforeSwitch() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()
        c.ms += 90_000L

        st.next()

        assertEquals(1, st.records.size)
        assertEquals(90, st.records.first().sec)
        assertEquals(Record.KIND_FOCUS, st.records.first().kind)
        assertEquals(2, st.timerPhase)
    }
}

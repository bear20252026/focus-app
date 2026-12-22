package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.requireNotNull

/**
 * R30-P0 issue #6 回归：自然完成事件只由相位跑满触发，完成相位与真正的下一相位一致；
 * 手动 prev/next/setPhase/finishEarly 不产生完成事件。
 */
class R30PhaseCompletionTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    private fun focusState(c: FixedClock): SessionHarness {
        val st = SessionHarness(c)
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        st.setPhase(1) // focus 25 分钟
        return st
    }

    @Test
    fun finishingFocusEmitsCompletionWithActualNextPhase() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()
        c.ms += 25 * 60_000L
        st.tick()

        val event = requireNotNull(st.pollCompletion())
        assertEquals(1, event.completedPhase)
        assertEquals("focus", event.completedKind)
        assertEquals(2, event.nextPhase)
        assertEquals("short", event.nextKind)
        // 事件一次性消费：再次取为 null。
        assertNull(st.pollCompletion())
    }

    @Test
    fun manualNavigationDoesNotEmitCompletion() {
        val st = focusState(clock())
        st.next()
        st.prev()
        st.setPhase(3)
        st.finishEarly()
        assertNull(st.pollCompletion())
    }

    @Test
    fun shortBreakCompletionReportsNextLong() {
        val c = clock()
        val st = focusState(c)
        st.setPhase(2) // 短休 5 分钟
        st.toggleTimer()
        c.ms += 5 * 60_000L
        st.tick()

        val event = requireNotNull(st.pollCompletion())
        assertEquals("short", event.completedKind)
        assertEquals("long", event.nextKind)
    }
}

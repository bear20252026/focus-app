package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30-P0 issue #6 回归：记录闸门结果回传、任务时长口径统一与上界钳制、绑定任务校验。
 */
class R30RecordGateAndDurationTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun readingActivityReturnsAcceptedOrRejectedWithReason() {
        val st = SessionHarness(clock())
        val ok = st.addReadingActivity("读书", 30)
        assertTrue(ok is RecordResult.Accepted)
        assertEquals(1, st.records.size)

        val bad = st.addReadingActivity("   ", 10)
        assertTrue(bad is RecordResult.Rejected)
        assertEquals(RecordGateReason.INVALID, (bad as RecordResult.Rejected).reason)
        assertEquals(1, st.records.size)
    }

    @Test
    fun missingTaskIdIsClearedInsteadOfLeftDangling() {
        val st = SessionHarness(clock())
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        assertEquals("t1", st.timerTaskId)

        st.setTimerTaskId("ghost")
        assertEquals("stale task id must be cleared", "", st.timerTaskId)
    }

    @Test
    fun focusDurationUsesTaskMinutesAndClampsUpperBound() {
        val st = SessionHarness(clock())
        st.addTask(Task(id = "t1", title = "A", minutes = 999))
        st.setTimerTaskId("t1")
        st.setPhase(1)
        assertEquals(180 * 60, st.timerTotalSec)

        st.setCustomDuration(999)
        assertEquals(180 * 60, st.timerTotalSec)
        st.addMinutes(999)
        assertEquals(180 * 60, st.timerTotalSec)
    }

    @Test
    fun freshInstallOpensOnFocusPhase() {
        val st = SessionHarness(clock())
        assertEquals(1, st.timerPhase)
        assertEquals("focus", st.phaseKind(st.timerPhase))
    }
}

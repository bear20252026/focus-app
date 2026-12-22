package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R18 计时控制器回归锁（纯 JVM，注入 FixedClock + MemoryStore）：
 * 1) 暂停态脉冲零重组；运行中整秒节流；2) 反复开关面板不落库；3) 运行中改自定义时长不卡死。
 */
class TimerCoordinatorFacadeTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    private fun focusState(c: FixedClock): SessionHarness {
        val st = SessionHarness(c)
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        st.setPhase(1) // focus 25 分钟 = 1500s
        return st
    }

    @Test
    fun pausedTickDoesNotAdvanceTimerTick() {
        val c = clock()
        val st = focusState(c)
        val before = st.timerTick
        repeat(10) { st.tick() }
        assertEquals("暂停态连调 10 次 tick，timerTick 不得变化", before, st.timerTick)
    }

    @Test
    fun runningTickThrottlesToWholeSecond() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()
        val started = st.timerTick
        c.ms += 1000L
        repeat(5) { st.tick() }
        assertEquals("运行中同一整秒内 5 次 tick 只 +1", started + 1, st.timerTick)
        c.ms += 1000L
        st.tick()
        assertEquals("跨过 1 秒后再 +1", started + 2, st.timerTick)
    }

    @Test
    fun repeatedOpenCloseDoesNotWriteRecords() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()
        c.ms += 60_000L
        val segBefore = st.tasks.first { it.id == "t1" }.segments
        repeat(3) {
            st.openTimer()
            assertTrue(st.timerOpen)
            st.closeTimer()
            assertFalse(st.timerOpen)
        }
        assertEquals("反复开关面板不得写入专注记录", 0, st.records.size)
        assertEquals("反复开关面板不得增加任务 segments", segBefore, st.tasks.first { it.id == "t1" }.segments)
        // 显式提前结束才落库，且只落一条。
        st.finishEarly()
        assertEquals(1, st.records.size)
        assertEquals(60, st.records.first().sec)
        assertEquals(segBefore + 1, st.tasks.first { it.id == "t1" }.segments)
    }

    @Test
    fun setCustomDurationWhileRunningDoesNotStall() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()
        c.ms += 1000L
        st.setCustomDuration(10) // 10 分钟 = 600s，保持运行态并重置运行起点
        assertTrue(st.timerRunning)
        c.ms += 3000L
        assertEquals(597, st.timerLeftSec)
    }
}

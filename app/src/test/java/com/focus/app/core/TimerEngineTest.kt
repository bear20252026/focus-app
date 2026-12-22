package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 计时引擎：时间戳重算、自动切相位、后台校准、暂停累计、延长 / 自定义时长。 */
class TimerEngineTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun phaseAdvancesAutomaticallyAndKeepsRunning() {
        val c = clock()
        val st = SessionHarness(c)
        assertEquals(1, st.timerPhase) // 新装默认 Focus
        assertEquals(25 * 60, st.timerTotalSec)
        st.toggleTimer()
        assertTrue(st.timerRunning)

        c.ms += 25 * 60_000L // 一个 focus 相位跑完
        st.tick()
        assertEquals(2, st.timerPhase) // 进入短休
        assertEquals(300, st.timerTotalSec)
        assertTrue(st.timerRunning) // 运行态自动进入下一相位并继续跑
    }

    @Test
    fun backgroundCalibrationByStartTimestamp() {
        val c = clock()
        val st = SessionHarness(c)
        st.setPhase(1) // focus 25 分钟
        st.toggleTimer()

        c.ms += 10 * 60_000L // 模拟后台 10 分钟再回来
        assertEquals(25 * 60 - 600, st.timerLeftSec)
        assertEquals(0.4f, st.timerProgress, 1e-3f)
    }

    @Test
    fun pauseFreezesElapsedAndResumeContinues() {
        val c = clock()
        val st = SessionHarness(c)
        st.setPhase(0) // break 5 分钟 = 300s
        st.toggleTimer()
        c.ms += 120_000L
        st.toggleTimer() // 暂停
        assertEquals(180, st.timerLeftSec)

        c.ms += 60_000L // 暂停期间流逝不计入
        assertEquals(180, st.timerLeftSec)

        st.toggleTimer() // 继续
        c.ms += 60_000L
        assertEquals(120, st.timerLeftSec)
    }

    @Test
    fun addMinutesExtendsAndCustomDurationResets() {
        val st = SessionHarness(clock())
        st.setPhase(0) // break 5 分钟 = 300s
        st.addMinutes(10)
        assertEquals(300 + 600, st.timerTotalSec)
        st.setCustomDuration(45)
        assertEquals(45 * 60, st.timerTotalSec)
        assertEquals(45 * 60, st.timerLeftSec)
    }

    @Test
    fun focusFinishRecordsSessionWithTodayDate() {
        val c = clock()
        val st = SessionHarness(c)
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        st.setPhase(1)
        st.toggleTimer()

        c.ms += 25 * 60_000L
        st.tick()
        assertEquals(1, st.records.size)
        assertEquals(25 * 60, st.records.first().sec)
        assertEquals(st.today, Repo.recordDate(st.records.first(), st.clock.zone()))
    }

    @Test
    fun nextPrevCyclePhases() {
        val st = SessionHarness(clock()) // 默认 phase 1（focus）
        st.next()
        assertEquals(2, st.timerPhase)
        st.next()
        assertEquals(3, st.timerPhase)
        st.prev()
        assertEquals(2, st.timerPhase)
    }

    @Test
    fun formatClockIsMmSs() {
        assertEquals("05:00", Repo.formatClock(300))
        assertEquals("25:00", Repo.formatClock(1500))
        assertEquals("00:07", Repo.formatClock(7))
    }

    @Test
    fun shortAndLongPhasesAlsoRecordActualElapsed() {
        val c = clock()
        val st = SessionHarness(c)

        st.setPhase(2) // 短暂休息 5 分钟
        st.toggleTimer()
        c.ms += 5 * 60_000L
        st.tick()
        assertEquals(1, st.records.size)
        assertEquals(Record.KIND_SHORT, st.records.first().kind)
        assertEquals(5 * 60, st.records.first().sec)

        st.setPhase(3) // 长时间休息 20 分钟
        st.toggleTimer()
        c.ms += 20 * 60_000L
        st.tick()
        assertEquals(2, st.records.size)
        assertEquals(Record.KIND_LONG, st.records[1].kind)
        assertEquals(20 * 60, st.records[1].sec)
    }

    @Test
    fun skipRecordsActualElapsedThenAdvance() {
        val c = clock()
        val st = SessionHarness(c)
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        st.setPhase(1) // focus
        st.toggleTimer()
        c.ms += 2 * 60_000L // 只跑了 2 分钟就跳过

        st.next()
        assertEquals(1, st.records.size)
        assertEquals(Record.KIND_FOCUS, st.records.first().kind)
        assertEquals(2 * 60, st.records.first().sec)
        assertEquals(2, st.timerPhase)
    }
}

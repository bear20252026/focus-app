package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 计时结束 → 数据联动全链路证据（注入 [FixedClock] + [MemoryStore]，纯 JVM 无 Android 依赖）：
 *
 * 一条 25 分钟 focus 走完后：记录落库、今日专注分钟 +25、关联任务 segments +1、
 * 近 7 天柱图当日 +1、年度当月分钟 +25、今日 stats 时段数 / 分钟同步；
 * 另覆盖暂停 / 继续累计正确、提前结束按实际秒数入库、脉冲计数可观察自增。
 */
class TimerLinkageTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    private fun focusTask(st: SessionHarness, id: String = "t1") {
        st.addTask(Task(id = id, title = "A", minutes = 25))
        st.setTimerTaskId(id)
        st.setPhase(1) // focus 25 分钟 = 1500s
    }

    @Test
    fun finishedFocusSessionSyncsRecordsMinutesSegmentsBarsAndYear() {
        val c = clock()
        val st = SessionHarness(c)
        focusTask(st)

        val todayMinutesBefore = st.minutes(DateRange.TODAY)
        val weekBefore = st.weekBars()[0]
        val day = st.nowDate
        val yearBefore = st.yearMonths(day.year)[day.month - 1]
        val segBefore = st.tasks.first { it.id == "t1" }.segments

        st.toggleTimer()
        assertTrue(st.timerRunning)
        c.ms += 25 * 60_000L // 跑满 25 分钟
        st.tick()

        // 走完自动切到下一相位（短休），仍在运行。
        assertEquals(2, st.timerPhase)
        assertTrue(st.timerRunning)

        // 记录落库：一条 focus，sec = 1500。
        assertEquals(1, st.records.size)
        val rec = st.records.first()
        assertEquals(Record.KIND_FOCUS, rec.kind)
        assertEquals(1500, rec.sec)

        // 今日专注分钟 +25。
        assertEquals(todayMinutesBefore + 25, st.minutes(DateRange.TODAY))
        // 关联任务 segments +1。
        assertEquals(segBefore + 1, st.tasks.first { it.id == "t1" }.segments)
        // 近 7 天柱图当日 +1。
        assertEquals(weekBefore + 1, st.weekBars()[0])
        // 年度当月专注分钟 +25。
        assertEquals(yearBefore + 25, st.yearMonths(day.year)[day.month - 1])

        // 今日 stats：1 个 focus 时段、25 专注分钟、1500 专注秒。
        val stats = st.rangeStats(DateRange.TODAY)
        assertEquals(1, stats.sessions)
        assertEquals(25, stats.focusMinutes)
        assertEquals(1500, stats.focusSec)
        assertEquals(1, st.segmentsToday())
    }

    @Test
    fun pauseResumeKeepsTotalElapsedCorrect() {
        val c = clock()
        val st = SessionHarness(c)
        focusTask(st)
        val total = st.timerTotalSec

        st.toggleTimer()
        c.ms += 6 * 60_000L // 跑 6 分钟
        st.toggleTimer() // 暂停
        assertEquals(total - 360, st.timerLeftSec)

        c.ms += 5 * 60_000L // 暂停期间流逝不计入
        assertEquals(total - 360, st.timerLeftSec)

        st.toggleTimer() // 继续
        c.ms += 4 * 60_000L // 再跑 4 分钟
        assertEquals(total - 600, st.timerLeftSec)
    }

    @Test
    fun earlyStopRecordsActualElapsedSeconds() {
        val c = clock()
        val st = SessionHarness(c)
        focusTask(st)
        st.toggleTimer()
        c.ms += 3 * 60_000L + 20_000L // 只跑 3 分 20 秒就提前结束

        st.finishEarly() // 显式「提前结束当前阶段」才结算落库（R18：closeTimer 不再落库）
        assertEquals(1, st.records.size)
        assertEquals(Record.KIND_FOCUS, st.records.first().kind)
        assertEquals(200, st.records.first().sec)
    }

    @Test
    fun tickAdvancesOnlyOnWholeSecondChangeWhileRunning() {
        val c = clock()
        val st = SessionHarness(c)
        focusTask(st)

        // 暂停态：再多次脉冲也不得推进 timerTick（R18 整秒节流）。
        val paused = st.timerTick
        repeat(10) { st.tick() }
        assertEquals("暂停态 tick 不得推进 timerTick", paused, st.timerTick)

        st.toggleTimer()
        val started = st.timerTick
        c.ms += 1000L
        repeat(5) { st.tick() }
        assertEquals("同一整秒内 5 次脉冲只推进 1 次", started + 1, st.timerTick)
        c.ms += 1000L
        st.tick()
        assertEquals("跨过整秒再推进 1 次", started + 2, st.timerTick)
    }
}

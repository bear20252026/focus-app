package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 计时三条关键语义的可复现纯 JVM 证据（注入 [FixedClock] + [MemoryStore]，无 Android 依赖）：
 *
 * 1. 暂停 / 继续不重置：已消耗时长接着算，暂停期间流逝不计入，也不回到满值；
 * 2. 后台 / 锁屏恢复按时间戳重算：冻结期间没有 tick 回调，回来一次脉冲按真实流逝重算，不跳秒、不多扣；
 * 3. 杀进程恢复：持久化快照冷启重建后，相位 / 总时长 / 剩余量与"未被杀直接推进到同一时刻"一致。
 *
 * 口径沿用既有 [TimerEngineTest] / [MigrationPersistenceTest]：AppState(clock) 内存存储，
 * 时间全部从注入时钟取，不触达系统墙钟。
 */
class TimerResumeTest {

    private fun focusState(clock: Clock) = AppState(clock).apply { setPhase(1) } // focus 25 分钟 = 1500s

    // ---------- 语义 1：暂停继续不重置 ----------

    @Test
    fun pauseResumeKeepsAccumulatedElapsedWithoutReset() {
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val st = focusState(c)
        val total = st.timerTotalSec
        assertEquals(1500, total)

        st.toggleTimer()
        assertTrue(st.timerRunning)

        c.ms += 600_000L // 跑 600s
        st.toggleTimer() // 暂停
        assertEquals(total - 600, st.timerLeftSec)

        c.ms += 300_000L // 暂停期间流逝 300s，不应计入
        assertEquals(total - 600, st.timerLeftSec)

        st.toggleTimer() // 继续
        // 不回到满值，也不把暂停的 300s 算进去：已消耗仍为 600s。
        assertEquals(total - 600, st.timerLeftSec)

        c.ms += 60_000L // 继续再跑 60s，接着累计
        assertEquals(total - 660, st.timerLeftSec)
    }

    // ---------- 语义 2：后台 / 锁屏按时间戳重算，不跳秒不多扣 ----------

    @Test
    fun backgroundJumpRecomputesByTimestampNoSkipNoOvercharge() {
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val st = focusState(c)
        val total = st.timerTotalSec
        st.toggleTimer()

        // 进程被冻结 / 后台约 2 分钟，期间没有任何 tick 回调；时钟直接跳到 +125s。
        c.ms += 125_000L
        st.pulse() // 服务入口：回来一次脉冲，按时间戳重算剩余

        // 接受范围 [total-125, total-124]：timerLeftSec 用 floor(elapsed/1000) 截断到整秒，
        // 脉冲在任意毫秒偏移触发时 floor 取值为 124 或 125，剩余不会比 total-125 更少（不多扣），
        // 也不会比 total-124 更多（不漏计）。本测试注入整 125000ms，精确值为 total-125。
        val left = st.timerLeftSec
        assertTrue("left=$left 不在 [${total - 125}, ${total - 124}] 区间", left in (total - 125)..(total - 124))
        assertEquals(total - 125, left)
    }

    /** 服务脉冲入口 [AppState.pulse] 与 UI 驱动入口 [AppState.tick] 行为必须一致。 */
    @Test
    fun pulseAndTickBehaveIdentically() {
        val c1 = FixedClock(epoch("2026-12-13T10:00:00"))
        val a = focusState(c1)
        a.toggleTimer()
        c1.ms += 90_000L
        a.pulse()

        val c2 = FixedClock(epoch("2026-12-13T10:00:00"))
        val b = focusState(c2)
        b.toggleTimer()
        c2.ms += 90_000L
        b.tick()

        assertEquals(a.timerPhase, b.timerPhase)
        assertEquals(a.timerTotalSec, b.timerTotalSec)
        assertEquals(a.timerLeftSec, b.timerLeftSec)
        assertEquals(a.timerRunning, b.timerRunning)
    }

    // ---------- 语义 3：杀进程恢复一致状态 ----------

    @Test
    fun killedProcessRestoresConsistentRunningState() {
        val store = MemoryStore()
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val a = AppState(store, c)
        a.setPhase(1)
        a.setTimerTaskId("t1")
        a.toggleTimer()
        c.ms += 360_000L // 未被杀、一直推进到 10:06:00 的对照态

        // 模拟杀进程后冷启动：同一持久化快照 + 同一墙钟时刻。
        val b = AppState(store, FixedClock(epoch("2026-12-13T10:06:00")))

        assertEquals(a.timerPhase, b.timerPhase)
        assertEquals(a.timerTotalSec, b.timerTotalSec)
        assertEquals(a.timerLeftSec, b.timerLeftSec)
        assertEquals(a.timerRunning, b.timerRunning)
        assertEquals(a.timerTaskId, b.timerTaskId)
        assertEquals(a.timerTotalSec - 360, b.timerLeftSec)
    }

    @Test
    fun killedProcessWhilePausedRestoresAccumulatedElapsed() {
        val store = MemoryStore()
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val a = AppState(store, c)
        a.setPhase(1)
        a.toggleTimer()
        c.ms += 200_000L
        a.toggleTimer() // 暂停，累计 200s
        assertEquals(1500 - 200, a.timerLeftSec)

        // 进程在暂停态被杀；5 分钟后冷启动，死亡期间不计入。
        val b = AppState(store, FixedClock(epoch("2026-12-13T10:05:00")))
        assertFalse(b.timerRunning)
        assertEquals(1500 - 200, b.timerLeftSec)
        assertEquals(a.timerPhase, b.timerPhase)
        assertEquals(a.timerTotalSec, b.timerTotalSec)
    }

    // ---------- 反自减计数器证据 ----------

    /** 时钟不动时重复脉冲，剩余量不得自减；存在 `left -= 1` 式计数器时本测试会失败。 */
    @Test
    fun repeatedTickWithoutClockMoveDoesNotDecrementLeft() {
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val st = focusState(c)
        st.toggleTimer()
        c.ms += 100_000L
        val leftBefore = st.timerLeftSec
        repeat(20) { st.tick() }
        assertEquals(leftBefore, st.timerLeftSec)
    }
}

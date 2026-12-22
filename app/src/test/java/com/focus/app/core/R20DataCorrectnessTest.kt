package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R20-A「线A 数据正确性」回归锁（纯 JVM，注入 [FixedClock]，无 Android 依赖）。
 *
 * 对应 R19 附录 B：
 * 1. 杀进程 / 跨夜长间隔恢复：落库秒数封顶到相位总时长，不污染统计；
 * 2. 正常跑满相位仍记满 totalSec（封顶不回归）。
 *
 * 损坏快照归一化由 [TimerCoordinator] 检查点恢复路径覆盖；旧逐行容错 helper 随旧存储删除。
 */
class R20DataCorrectnessTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    private fun focusState(c: FixedClock): SessionHarness {
        val st = SessionHarness(c)
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        st.setPhase(1) // focus 25 分钟 = 1500s
        return st
    }

    @Test
    fun longGapRecovery_recordsSecCappedToTotalSec() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()

        // 进程被回收 / 跨夜 10 小时未 tick；回来一次脉冲按墙钟对账并结算。
        c.ms += 10 * 3_600_000L
        st.tick()

        assertEquals(1, st.records.size)
        val sec = st.records.first().sec
        assertTrue("记录 sec=$sec 不得超过 totalSec=1500", sec <= 1500)
        // 封顶到满额相位时长，超出部分不计入。
        assertEquals(1500, sec)
    }

    @Test
    fun fullRunStillRecordsFullTotalSec() {
        val c = clock()
        val st = focusState(c)
        st.toggleTimer()
        c.ms += 25 * 60_000L // 跑满 25 分钟
        st.tick()

        assertEquals(1, st.records.size)
        assertEquals(1500, st.records.first().sec)
        assertEquals(Record.KIND_FOCUS, st.records.first().kind)
    }
}

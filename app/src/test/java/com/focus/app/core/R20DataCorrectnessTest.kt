package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R20-A「线A 数据正确性」回归锁（纯 JVM，注入 [FixedClock] + [MemoryStore]，无 Android 依赖）。
 *
 * 对应 R19 附录 B：
 * 1. 快照 `running=true && runningSinceMs=null` 归一化：不假卡死、降级暂停、已累计值保留；
 * 2. 杀进程 / 跨夜长间隔恢复：落库秒数封顶到相位总时长，不污染统计；
 * 3. 正常跑满相位仍记满 totalSec（封顶不回归）；
 * 4. [decodeLinesLenient] 逐行容错：坏行跳过、好行保留，整包不清空。
 */
class R20DataCorrectnessTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    private fun focusState(c: FixedClock): AppState {
        val st = AppState(c)
        st.addTask(Task(id = "t1", title = "A", minutes = 25))
        st.setTimerTaskId("t1")
        st.setPhase(1) // focus 25 分钟 = 1500s
        return st
    }

    // ---------- 1. 不一致快照归一化 ----------

    @Test
    fun restoreRunningWithMissingSince_normalizesToPausedWithoutStall() {
        val store = MemoryStore()
        val c = clock()
        val snap = mapOf(
            "phaseIndex" to 1,
            "totalSec" to 1500,
            "elapsedBeforePauseMs" to 300_000L,
            "runningSinceMs" to null,
            "running" to true,
            "taskId" to "t1",
        )
        store.putString("timer", KotlinJsonCodec.encodeObject(snap))

        val st = AppState(store, c)
        // 锚点缺失：降级为暂停，不得保持「图标像在跑、时间不动」的假活态。
        assertFalse(st.timerRunning)
        // 已累计 300s 保留，剩余 1200s，计时可继续。
        assertEquals(1200, st.timerLeftSec)
        assertEquals("t1", st.timerTaskId)
    }

    @Test
    fun restoreAbnormalElapsed_isClampedToTotalSec() {
        val store = MemoryStore()
        val c = clock()
        val snap = mapOf(
            "phaseIndex" to 1,
            "totalSec" to 1500,
            // 损坏快照里越界的累计时长：封顶到相位总时长，不落入记录。
            "elapsedBeforePauseMs" to 999_999_999L,
            "runningSinceMs" to null,
            "running" to false,
            "taskId" to "",
        )
        store.putString("timer", KotlinJsonCodec.encodeObject(snap))

        val st = AppState(store, c)
        assertFalse(st.timerRunning)
        assertEquals(0, st.timerLeftSec)
    }

    // ---------- 2. 长间隔恢复落库封顶 ----------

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

    // ---------- 3. 正常跑满不回归 ----------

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

    // ---------- 4. 逐行容错纯函数 ----------

    @Test
    fun decodeLinesLenient_skipsBadLinesKeepsGoodOnes() {
        val raw = buildString {
            appendLine("good|a|1")
            appendLine("@@@broken line@@@")
            appendLine("good|b|2")
            appendLine("")
            appendLine("   ")
        }
        val items = decodeLinesLenient(raw) { line, index ->
            val f = line.split("|")
            if (f.size >= 3 && f[0].isNotBlank()) index else null
        }
        assertEquals(2, items.size)
        assertEquals(0, items[0])
        assertEquals(2, items[1])
    }

    @Test
    fun decodeLinesLenient_emptyInput_returnsEmpty() {
        assertTrue(decodeLinesLenient("") { _, _ -> "x" }.isEmpty())
        assertTrue(decodeLinesLenient("\n\n  \n") { _, _ -> "x" }.isEmpty())
    }
}

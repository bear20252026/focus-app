package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30-P0 issue #6 回归：进程死亡恢复时，已跑完的相位按锚点 + 总时长补记一次；
 * 仅在记录 Accepted 时 bump 任务段数；被重叠闸门拒绝不 bump。
 */
class R30RestoreRecordTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun restoreAfterDeathRecordsOnceAndBumpsOnAccepted() {
        val store = MemoryStore()
        val c = clock()
        val a = AppState(store, c)
        a.addTask(Task(id = "t1", title = "A", minutes = 25))
        a.setTimerTaskId("t1")
        a.setPhase(1)
        a.toggleTimer()
        val segBefore = a.tasks.first { it.id == "t1" }.segments

        // 模拟进程死亡：跨到完成时刻，期间未经过 tick。
        val c2 = FixedClock(epoch("2026-12-13T10:25:00"))
        val b = AppState(store, c2)

        assertEquals(1, b.records.size)
        val r = b.records.first()
        assertEquals(Record.KIND_FOCUS, r.kind)
        assertEquals(1500, r.sec)
        assertEquals(segBefore + 1, b.tasks.first { it.id == "t1" }.segments)
        // 补记后落到下一相位并挂起，不假活。
        assertFalse(b.timerRunning)
        assertEquals(2, b.timerPhase)
    }

    @Test
    fun restoreCompletionRejectedOverlapDoesNotBump() {
        val store = MemoryStore()
        val c = clock()
        val a = AppState(store, c)
        a.addTask(Task(id = "t1", title = "A", minutes = 25))
        a.setTimerTaskId("t1")
        a.setPhase(1)
        a.toggleTimer()
        val start = a.now
        // 预存一条与即将补记区间重叠的记录。
        a.addRecord(
            Record("ov", Record.KIND_FOCUS, null, "t1",
                start + 300_000L, start + 600_000L, 300),
        )
        val segBefore = a.tasks.first { it.id == "t1" }.segments

        val c2 = FixedClock(epoch("2026-12-13T10:25:00"))
        val b = AppState(store, c2)

        // 重叠被拒：满额 focus 记录不入库，段数不 bump。
        assertTrue(b.records.none { it.sec == 1500 })
        assertEquals(segBefore, b.tasks.first { it.id == "t1" }.segments)
    }
}

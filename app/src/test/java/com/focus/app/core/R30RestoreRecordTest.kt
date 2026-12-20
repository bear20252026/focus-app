package com.focus.app.core

import com.focus.app.domain.timer.TestCheckpointStore
import com.focus.app.domain.timer.TimerCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30-P0 issue #6 回归：进程死亡恢复时，已跑完的相位按锚点 + 总时长补记一次；
 * 仅在记录 Accepted 时 bump 任务段数；被重叠闸门拒绝不 bump。
 *
 * 两个协调器共享同一组内存持有者与检查点存储，模拟「杀进程后冷启动」路径。
 */
class R30RestoreRecordTest {

    private fun clock(iso: String) = FixedClock(epoch(iso))

    private fun harness(clock: FixedClock): Harness {
        val settings = SettingsRepository()
        val tasks = TaskRepository(clock = clock)
        val activities = ActivityRepository(clock = clock, settings = settings)
        val checkpoint = TestCheckpointStore()
        val coordinator = TimerCoordinator(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            clock = clock,
            settings = settings,
            tasks = tasks,
            activities = activities,
            checkpoint = checkpoint,
            tickerEnabled = false,
        )
        return Harness(settings, tasks, activities, checkpoint, coordinator)
    }

    private data class Harness(
        val settings: SettingsRepository,
        val tasks: TaskRepository,
        val activities: ActivityRepository,
        val checkpoint: TestCheckpointStore,
        val coordinator: TimerCoordinator,
    )

    @Test
    fun restoreAfterDeathRecordsOnceAndBumpsOnAccepted() {
        val c1 = clock("2026-12-13T10:00:00")
        val h = harness(c1)
        h.tasks.addTask(Task(id = "t1", title = "A", minutes = 25))
        h.coordinator.setPhase(1)
        h.coordinator.setLinkedTask("t1")
        h.coordinator.toggleStartPause()
        val segBefore = h.tasks.tasks.first { it.id == "t1" }.segments

        // 模拟进程死亡：跨到完成时刻，期间未经过 tick。
        val c2 = clock("2026-12-13T10:25:00")
        val second = TimerCoordinator(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            clock = c2,
            settings = h.settings,
            tasks = h.tasks,
            activities = h.activities,
            checkpoint = h.checkpoint,
            tickerEnabled = false,
        )
        runBlocking { second.ensureRestored() }

        assertEquals(1, h.activities.records.size)
        val r = h.activities.records.first()
        assertEquals(Record.KIND_FOCUS, r.kind)
        assertEquals(1500, r.sec)
        assertEquals(segBefore + 1, h.tasks.tasks.first { it.id == "t1" }.segments)
        // 补记后落到下一相位并挂起，不假活。
        assertFalse(second.state.value.running)
        assertEquals(2, second.state.value.phaseIndex)
    }

    @Test
    fun restoreCompletionRejectedOverlapDoesNotBump() {
        val c1 = clock("2026-12-13T10:00:00")
        val h = harness(c1)
        h.tasks.addTask(Task(id = "t1", title = "A", minutes = 25))
        h.coordinator.setPhase(1)
        h.coordinator.setLinkedTask("t1")
        h.coordinator.toggleStartPause()
        val start = c1.ms
        // 预存一条与即将补记区间重叠的记录。
        h.activities.addRecord(
            Record("ov", Record.KIND_FOCUS, null, "t1",
                start + 300_000L, start + 600_000L, 300),
        )
        val segBefore = h.tasks.tasks.first { it.id == "t1" }.segments

        val c2 = clock("2026-12-13T10:25:00")
        val second = TimerCoordinator(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            clock = c2,
            settings = h.settings,
            tasks = h.tasks,
            activities = h.activities,
            checkpoint = h.checkpoint,
            tickerEnabled = false,
        )
        runBlocking { second.ensureRestored() }

        // 重叠被拒：满额 focus 记录不入库，段数不 bump。
        assertTrue(h.activities.records.none { it.sec == 1500 })
        assertEquals(segBefore, h.tasks.tasks.first { it.id == "t1" }.segments)
    }
}

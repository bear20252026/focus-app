package com.focus.app.core

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.Task
import com.focus.app.domain.repository.FakeActivityRepository
import com.focus.app.domain.repository.FakeSettingsRepository
import com.focus.app.domain.repository.FakeTaskRepository
import com.focus.app.domain.timer.TestCheckpointStore
import com.focus.app.domain.timer.TimerCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30-P0 issue #6 回归：进程死亡恢复时，已跑完的相位按锚点 + 总时长补记一次；
 * 仅在记录 Accepted 时 bump 任务段数；被重叠闸门拒绝不 bump。
 *
 * 两个协调器共享同一组领域仓库（Fake）与检查点存储，模拟「杀进程后冷启动」路径。
 */
class R30RestoreRecordTest {

    private fun clock(iso: String) = FixedClock(epoch(iso))

    private fun harness(): Harness {
        val settings = FakeSettingsRepository()
        val tasks = FakeTaskRepository()
        val activities = FakeActivityRepository()
        val checkpoint = TestCheckpointStore()
        val coordinator = buildCoordinator(FixedClock(epoch("2026-12-13T10:00:00")), settings, tasks, activities, checkpoint)
        return Harness(settings, tasks, activities, checkpoint, coordinator)
    }

    private fun buildCoordinator(
        clock: FixedClock,
        settings: FakeSettingsRepository,
        tasks: FakeTaskRepository,
        activities: FakeActivityRepository,
        checkpoint: TestCheckpointStore,
    ) = TimerCoordinator(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        clock = clock,
        settings = settings,
        tasks = tasks,
        activities = activities,
        checkpoint = checkpoint,
        tickerEnabled = false,
    )

    private data class Harness(
        val settings: FakeSettingsRepository,
        val tasks: FakeTaskRepository,
        val activities: FakeActivityRepository,
        val checkpoint: TestCheckpointStore,
        val coordinator: TimerCoordinator,
    )

    private fun segments(tasks: FakeTaskRepository): Int = runBlocking {
        tasks.observeActiveTasks().first().first { it.id == "t1" }.segments
    }

    @Test
    fun restoreAfterDeathRecordsOnceAndBumpsOnAccepted() {
        val c1 = clock("2026-12-13T10:00:00")
        val h = harness()
        runBlocking { h.tasks.upsert(Task(id = "t1", title = "A", minutes = 25)) }
        h.coordinator.setPhase(1)
        h.coordinator.setLinkedTask("t1")
        h.coordinator.toggleStartPause()
        val segBefore = segments(h.tasks)

        val c2 = clock("2026-12-13T10:25:00")
        val second = buildCoordinator(c2, h.settings, h.tasks, h.activities, h.checkpoint)
        runBlocking { second.ensureRestored() }

        assertEquals(1, h.activities.all().size)
        val r = h.activities.all().first()
        assertEquals(ActivityRecord.KIND_FOCUS, r.kind)
        assertEquals(1500, r.sec)
        assertEquals(segBefore + 1, segments(h.tasks))
        assertFalse(second.state.value.running)
        assertEquals(2, second.state.value.phaseIndex)
    }

    @Test
    fun restoreCompletionRejectedOverlapDoesNotBump() {
        val c1 = clock("2026-12-13T10:00:00")
        val h = harness()
        runBlocking { h.tasks.upsert(Task(id = "t1", title = "A", minutes = 25)) }
        h.coordinator.setPhase(1)
        h.coordinator.setLinkedTask("t1")
        h.coordinator.toggleStartPause()
        val start = c1.ms
        runBlocking {
            h.activities.addValidated(
                ActivityRecord("ov", ActivityRecord.KIND_FOCUS, null, "t1",
                    start + 300_000L, start + 600_000L, 300),
            )
        }
        val segBefore = segments(h.tasks)

        val c2 = clock("2026-12-13T10:25:00")
        val second = buildCoordinator(c2, h.settings, h.tasks, h.activities, h.checkpoint)
        runBlocking { second.ensureRestored() }

        assertTrue(h.activities.all().none { it.sec == 1500 })
        assertEquals(segBefore, segments(h.tasks))
    }
}

package com.focus.app.domain.timer

import com.focus.app.core.FixedClock
import com.focus.app.core.epoch
import com.focus.app.domain.clock.Clock
import com.focus.app.domain.model.Task
import com.focus.app.domain.repository.ActivityRepository
import com.focus.app.domain.repository.FakeActivityRepository
import com.focus.app.domain.repository.FakeSettingsRepository
import com.focus.app.domain.repository.FakeTaskRepository
import com.focus.app.domain.repository.SettingsRepository
import com.focus.app.domain.repository.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TimerCoordinator] 进程级所有权与恢复语义回归锁（纯 JVM，注入 [Clock] + 内存检查点 + 领域假仓库）。
 */
class TimerCoordinatorTest {

    private fun build(
        clock: Clock,
        settings: SettingsRepository,
        tasks: TaskRepository,
        activities: ActivityRepository,
        checkpoint: TimerCheckpointStore,
    ) = TimerCoordinator(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        clock = clock,
        settings = settings,
        tasks = tasks,
        activities = activities,
        checkpoint = checkpoint,
        tickerEnabled = false,
    )

    private fun repos(): Triple<SettingsRepository, TaskRepository, ActivityRepository> {
        val settings = FakeSettingsRepository()
        val tasks = FakeTaskRepository()
        val activities = FakeActivityRepository()
        return Triple(settings, tasks, activities)
    }

    @Test
    fun pauseStopsTicking_noStateWorkAfterPause() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        coordinator.setPhase(1)
        coordinator.toggleStartPause()
        clock.ms += 60_000L
        coordinator.step()
        val runningLeft = coordinator.state.value.leftSec

        coordinator.toggleStartPause()
        assertFalse(coordinator.state.value.running)
        val pausedLeft = coordinator.state.value.leftSec
        val pausedTick = coordinator.tick

        repeat(10) { coordinator.step() }
        assertEquals("暂停后反复 step 不推进剩余", pausedLeft, coordinator.state.value.leftSec)
        assertEquals("暂停后不新增脉冲", pausedTick, coordinator.tick)
        assertEquals(runningLeft, pausedLeft)
    }

    @Test
    fun restoresActiveCountdownFromCheckpointAfterSimulatedProcessDeath() {
        val checkpoint = TestCheckpointStore()
        val c1 = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings1, tasks1, activities1) = repos()
        runBlocking { tasks1.upsert(Task(id = "t1", title = "A", minutes = 25)) }
        val first = build(c1, settings1, tasks1, activities1, checkpoint)

        first.setPhase(1)
        first.setLinkedTask("t1")
        first.toggleStartPause()
        c1.ms += 360_000L

        // 模拟杀进程后冷启动：同一持久化快照 + 同一墙钟时刻，全新协调器、无 MainActivity。
        val c2 = FixedClock(epoch("2026-12-13T10:06:00"))
        val (settings2, tasks2, activities2) = repos()
        runBlocking { tasks2.upsert(Task(id = "t1", title = "A", minutes = 25)) }
        val second = build(c2, settings2, tasks2, activities2, checkpoint)
        runBlocking { second.ensureRestored() }

        assertTrue("恢复后应处于运行态", second.state.value.running)
        assertEquals(1, second.state.value.phaseIndex)
        assertEquals(1500, second.state.value.totalSec)
        assertEquals(1500 - 360, second.state.value.leftSec)
        assertEquals("t1", second.state.value.linkedTaskId)

        c2.ms += 60_000L
        second.step()
        assertEquals(1500 - 420, second.state.value.leftSec)
    }

    @Test
    fun pausedRestoreKeepsAccumulatedElapsed() {
        val checkpoint = TestCheckpointStore()
        val c1 = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings1, tasks1, activities1) = repos()
        val first = build(c1, settings1, tasks1, activities1, checkpoint)

        first.setPhase(1)
        first.toggleStartPause()
        c1.ms += 200_000L
        first.toggleStartPause()
        assertEquals(1500 - 200, first.state.value.leftSec)

        val c2 = FixedClock(epoch("2026-12-13T10:05:00"))
        val (settings2, tasks2, activities2) = repos()
        val second = build(c2, settings2, tasks2, activities2, checkpoint)
        runBlocking { second.ensureRestored() }

        assertFalse(second.state.value.running)
        assertEquals(1500 - 200, second.state.value.leftSec)
        assertEquals(first.state.value.phaseIndex, second.state.value.phaseIndex)
        assertEquals(first.state.value.totalSec, second.state.value.totalSec)
    }
}

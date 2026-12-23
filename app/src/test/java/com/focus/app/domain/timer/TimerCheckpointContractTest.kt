package com.focus.app.domain.timer

import com.focus.app.core.FixedClock
import com.focus.app.core.epoch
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 检查点契约与计时完成语义回归锁（纯 JVM，注入 [FixedClock] + 内存检查点 + 领域假仓库）。
 */
class TimerCheckpointContractTest {

    private fun build(
        clock: FixedClock,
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

    private fun allRecords(activities: ActivityRepository) = (activities as FakeActivityRepository).all()

    @Test
    fun emptyCheckpoint_restoresFocusDefaults() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        runBlocking { coordinator.ensureRestored() }

        val snap = coordinator.state.value
        assertEquals(1, snap.phaseIndex)
        assertFalse(snap.running)
        assertEquals(1500, snap.totalSec)
        assertEquals(1500, snap.leftSec)
        assertNull(snap.linkedTaskId)
    }

    @Test
    fun corruptCheckpoint_fallsBackToDefaultsWithoutThrow() {
        val checkpoint = TestCheckpointStore()
        checkpoint.raw = "##not-a-checkpoint##"
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        runBlocking { coordinator.ensureRestored() }

        val snap = coordinator.state.value
        assertEquals(1, snap.phaseIndex)
        assertEquals(1500, snap.totalSec)
        assertFalse(snap.running)
    }

    @Test
    fun ensureRestored_isIdempotent_doesNotDuplicateRecords() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val first = build(clock, settings, tasks, activities, checkpoint)
        first.setPhase(1)
        first.toggleStartPause()
        clock.ms += 120_000L
        first.toggleStartPause()

        val second = build(clock, settings, tasks, activities, checkpoint)
        runBlocking { second.ensureRestored() }
        val recordsAfterFirstRestore = allRecords(activities).size
        val leftAfterFirstRestore = second.state.value.leftSec

        runBlocking { second.ensureRestored() }
        runBlocking { second.ensureRestored() }

        assertEquals(recordsAfterFirstRestore, allRecords(activities).size)
        assertEquals(leftAfterFirstRestore, second.state.value.leftSec)
        assertFalse(second.state.value.running)
    }

    @Test
    fun liveLeftSec_reflectsClockBetweenTicks() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        coordinator.setPhase(1)
        coordinator.toggleStartPause()
        clock.ms += 5_000L
        assertEquals(1495, coordinator.liveLeftSec())

        clock.ms += 10_000L
        assertEquals(1485, coordinator.liveLeftSec())
    }

    @Test
    fun liveProgress_advancesWithElapsedTime() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        coordinator.setPhase(1)
        coordinator.toggleStartPause()
        assertEquals(0f, coordinator.liveProgress(), 0.001f)

        clock.ms += 750_000L
        assertEquals(0.5f, coordinator.liveProgress(), 0.001f)
    }

    @Test
    fun naturalFinish_emitsCompletionAndRecordsSession() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        runBlocking { tasks.upsert(Task(id = "t1", title = "A", minutes = 25)) }
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        coordinator.setPhase(1)
        coordinator.setLinkedTask("t1")
        coordinator.toggleStartPause()
        clock.ms += 1_500_000L
        coordinator.step()

        val event = coordinator.pollCompletion()
        assertTrue("自然跑满应产生完成事件", event != null)
        assertEquals(1, event?.completedPhase)
        assertEquals("focus", event?.completedKind)
        assertEquals(2, event?.nextPhase)
        assertEquals(1, allRecords(activities).size)
        assertEquals("t1", allRecords(activities).first().taskId)
    }

    @Test
    fun finishEarly_doesNotEmitCompletionEvent() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        coordinator.setPhase(1)
        coordinator.toggleStartPause()
        clock.ms += 300_000L
        coordinator.finishEarly()

        assertNull("提前结束不应产生完成事件", coordinator.pollCompletion())
    }

    @Test
    fun prevPhase_doesNotEmitCompletionEvent() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        coordinator.setPhase(1)
        coordinator.toggleStartPause()
        clock.ms += 180_000L
        coordinator.prevPhase()

        assertNull("上一段不应产生完成事件", coordinator.pollCompletion())
    }

    @Test
    fun nextPhase_doesNotEmitCompletionEvent() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        coordinator.setPhase(1)
        coordinator.toggleStartPause()
        clock.ms += 180_000L
        coordinator.nextPhase()

        assertNull("跳段不应产生完成事件", coordinator.pollCompletion())
    }

    @Test
    fun setPhase_jump_doesNotEmitCompletionEvent() {
        val checkpoint = TestCheckpointStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos()
        val coordinator = build(clock, settings, tasks, activities, checkpoint)

        coordinator.setPhase(1)
        coordinator.toggleStartPause()
        clock.ms += 180_000L
        coordinator.setPhase(3)

        assertNull("手动切段不应产生完成事件", coordinator.pollCompletion())
    }

    @Test
    fun pausedRestore_keepsAccumulatedElapsed() {
        val checkpoint = TestCheckpointStore()
        val c1 = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings1, tasks1, activities1) = repos()
        val first = build(c1, settings1, tasks1, activities1, checkpoint)

        first.setPhase(1)
        first.toggleStartPause()
        c1.ms += 200_000L
        first.toggleStartPause()
        assertEquals(1300, first.state.value.leftSec)

        val c2 = FixedClock(epoch("2026-12-13T10:05:00"))
        val (settings2, tasks2, activities2) = repos()
        val second = build(c2, settings2, tasks2, activities2, checkpoint)
        runBlocking { second.ensureRestored() }

        assertFalse(second.state.value.running)
        assertEquals(1300, second.state.value.leftSec)
    }
}

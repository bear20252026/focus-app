package com.focus.app

import com.focus.app.core.FixedClock
import com.focus.app.core.epoch
import com.focus.app.domain.model.Task
import com.focus.app.domain.repository.FakeActivityRepository
import com.focus.app.domain.repository.FakeSettingsRepository
import com.focus.app.domain.repository.FakeTaskRepository
import com.focus.app.domain.timer.TestCheckpointStore
import com.focus.app.domain.timer.TimerCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 状态所有权回归测试（#13 §1.4 / §4.1，纯 JVM 可测部分）。
 *
 * 锁定进程级唯一 [TimerCoordinator] 直接基于 `domain.repository` 工作：启停 / 切相位 / 任务绑定
 * 作用在注入的共享协调器与领域仓库上，无需任何 core 内存镜像层。
 */
class AppStateOwnershipTest {

    private fun buildHarness(clock: FixedClock): Harness {
        val settings = FakeSettingsRepository()
        val tasks = FakeTaskRepository()
        val activities = FakeActivityRepository()
        val coordinator = TimerCoordinator(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            clock = clock,
            settings = settings,
            tasks = tasks,
            activities = activities,
            checkpoint = TestCheckpointStore(),
            tickerEnabled = false,
        )
        return Harness(tasks, coordinator)
    }

    private data class Harness(val tasks: FakeTaskRepository, val coordinator: TimerCoordinator)

    @Test
    fun injectedSharedCoordinatorReceivesToggleAndPhase() {
        val h = buildHarness(FixedClock(epoch("2026-12-15T10:00:00")))

        h.coordinator.toggleStartPause()
        assertTrue(h.coordinator.state.value.running)

        h.coordinator.setPhase(1)
        assertEquals(1, h.coordinator.state.value.phaseIndex)
    }

    @Test
    fun injectedCoordinatorReceivesTaskLinkAndRunningState() {
        val h = buildHarness(FixedClock(epoch("2026-12-15T10:00:00")))

        runBlocking { h.tasks.upsert(Task(id = "t1", title = "A", minutes = 25)) }
        h.coordinator.setLinkedTask("t1")
        h.coordinator.toggleStartPause()

        assertTrue(h.coordinator.state.value.running)
        assertEquals("t1", h.coordinator.state.value.linkedTaskId)
    }
}

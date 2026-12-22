package com.focus.app

import com.focus.app.core.ActivityRepository
import com.focus.app.core.FixedClock
import com.focus.app.core.SettingsRepository
import com.focus.app.core.Task
import com.focus.app.core.TaskRepository
import com.focus.app.core.epoch
import com.focus.app.domain.timer.TestCheckpointStore
import com.focus.app.domain.timer.TimerCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 状态所有权回归测试（#13 §1.4 / §4.1，纯 JVM 可测部分）。
 *
 * 覆盖新所有权模型：
 * - 计时引擎是进程级 `AppContainer` 持有的唯一 [TimerCoordinator]；
 * - 特性 ViewModel / 外壳不构造第二份计时器，读写都落在注入的共享协调器与同一组仓库上；
 * - 旧的静态镜像 `AppHolder` 已删除，不再存在静态 Activity / 状态桥接。
 *
 * 这里直接装配共享仓库与协调器，锁定协调器接收任务绑定 / 运行态；门面委托链路已下沉到特性 VM。
 */
class AppStateOwnershipTest {

    private fun buildHarness(clock: FixedClock): Harness {
        val settings = SettingsRepository()
        val tasks = TaskRepository(clock = clock)
        val activities = ActivityRepository(clock = clock, settings = settings)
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

    private data class Harness(val tasks: TaskRepository, val coordinator: TimerCoordinator)

    @Test
    fun injectedSharedCoordinatorReceivesToggleAndPhase() {
        val h = buildHarness(FixedClock(epoch("2026-12-15T10:00:00")))

        // 协调器是注入的共享实例：启停 / 切相位直接作用在它内部状态上。
        h.coordinator.toggleStartPause()
        assertTrue(h.coordinator.state.value.running)

        h.coordinator.setPhase(1)
        assertEquals(1, h.coordinator.state.value.phaseIndex)
    }

    @Test
    fun injectedCoordinatorReceivesTaskLinkAndRunningState() {
        val h = buildHarness(FixedClock(epoch("2026-12-15T10:00:00")))

        h.tasks.addTask(Task(id = "t1", title = "A", minutes = 25))
        h.coordinator.setLinkedTask("t1")
        h.coordinator.toggleStartPause()

        assertTrue(h.coordinator.state.value.running)
        assertEquals("t1", h.coordinator.state.value.linkedTaskId)
    }
}

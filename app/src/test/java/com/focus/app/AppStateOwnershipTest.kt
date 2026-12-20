package com.focus.app

import com.focus.app.core.ActivityRepository
import com.focus.app.core.AppState
import com.focus.app.core.FixedClock
import com.focus.app.core.KotlinJsonCodec
import com.focus.app.core.MemoryStore
import com.focus.app.core.SettingsRepository
import com.focus.app.core.Task
import com.focus.app.core.TaskRepository
import com.focus.app.core.epoch
import com.focus.app.domain.timer.TimerCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 状态所有权回归测试（#13 §1.4 / §4.1，纯 JVM 可测部分）。
 *
 * 覆盖新所有权模型：
 * - 计时引擎是进程级 `AppContainer` 持有的唯一 [TimerCoordinator]；
 * - [AppState] / ViewModel 不构造第二份计时器，门面读写都落在注入的共享协调器与同一组仓库上；
 * - 旧的静态镜像 `AppHolder` 已删除，不再存在静态 Activity / 状态桥接。
 *
 * 不在 JVM 单测内覆盖的部分（需仪器化 / CI 真机验证）：
 * - [AppStateViewModel] 构造依赖 Android [android.app.Application]，纯 JVM 环境无法实例化；
 * - 配置变更 / `recreate()` 后 ViewModelStore 是否原样保留 ViewModel、协调器是否不重建；
 * - START_STICKY 重建服务在无 MainActivity 时的 checkpoint 恢复（由 TimerCoordinator 恢复单测锁定口径）。
 */
class AppStateOwnershipTest {

    private fun buildHarness(clock: FixedClock): Harness {
        val store = MemoryStore()
        val settings = SettingsRepository(store, KotlinJsonCodec)
        val tasks = TaskRepository(store, KotlinJsonCodec, clock)
        val activities = ActivityRepository(store, KotlinJsonCodec, clock, settings)
        val coordinator = TimerCoordinator(
            scope = CoroutineScope(SupervisorJob()),
            clock = clock,
            settings = settings,
            tasks = tasks,
            activities = activities,
            store = store,
            codec = KotlinJsonCodec,
            tickerEnabled = false,
        )
        val st = AppState(
            store = store,
            clock = clock,
            coordinator = coordinator,
            settings = settings,
            tasks = tasks,
            activities = activities,
        )
        return Harness(st, coordinator)
    }

    private data class Harness(val st: AppState, val coordinator: TimerCoordinator)

    @Test
    fun appStateDelegatesTimerToInjectedSharedCoordinator() {
        val h = buildHarness(FixedClock(epoch("2026-12-15T10:00:00")))

        assertFalse(h.coordinator.state.value.running)
        // 门面操作直接作用在注入的共享协调器上，而不是 AppState 内部第二份计时器。
        h.st.toggleTimer()
        assertTrue(h.coordinator.state.value.running)
        assertEquals(h.st.timerRunning, h.coordinator.state.value.running)

        h.st.setPhase(1)
        assertEquals(h.coordinator.state.value.phaseIndex, h.st.timerPhase)
    }

    @Test
    fun injectedCoordinatorReceivesTaskLinkAndRunningState() {
        val h = buildHarness(FixedClock(epoch("2026-12-15T10:00:00")))

        h.st.addTask(Task(id = "t1", title = "A", minutes = 25))
        h.st.setTimerTaskId("t1")
        h.st.toggleTimer()

        assertTrue(h.coordinator.state.value.running)
        assertEquals("t1", h.coordinator.state.value.linkedTaskId)
        assertEquals(h.st.timerTaskId, h.coordinator.state.value.linkedTaskId)
    }
}

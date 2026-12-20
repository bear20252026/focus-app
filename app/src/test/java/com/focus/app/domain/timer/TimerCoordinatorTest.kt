package com.focus.app.domain.timer

import com.focus.app.core.ActivityRepository
import com.focus.app.core.FixedClock
import com.focus.app.core.KotlinJsonCodec
import com.focus.app.core.MemoryStore
import com.focus.app.core.SettingsRepository
import com.focus.app.core.Task
import com.focus.app.core.TaskRepository
import com.focus.app.core.epoch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TimerCoordinator] 进程级所有权与恢复语义回归锁（纯 JVM，注入 [FixedClock] + [MemoryStore]）。
 *
 * 覆盖 #15 验收：
 * - 暂停后节拍停止：不再推进剩余时长、不再产生新脉冲；
 * - 模拟进程死亡后，全新协调器经 checkpoint 恢复活跃倒计时并继续走表（START_STICKY 路径，无 MainActivity）；
 * - 暂停态被杀恢复：累计已过时长保留，死亡期间流逝不计入。
 */
class TimerCoordinatorTest {

    private fun build(
        store: MemoryStore,
        clock: FixedClock,
        settings: SettingsRepository,
        tasks: TaskRepository,
        activities: ActivityRepository,
    ) = TimerCoordinator(
        scope = CoroutineScope(SupervisorJob()),
        clock = clock,
        settings = settings,
        tasks = tasks,
        activities = activities,
        store = store,
        codec = KotlinJsonCodec,
        tickerEnabled = false,
    )

    private fun repos(store: MemoryStore, clock: FixedClock): Triple<SettingsRepository, TaskRepository, ActivityRepository> {
        val settings = SettingsRepository(store, KotlinJsonCodec)
        val tasks = TaskRepository(store, KotlinJsonCodec, clock)
        val activities = ActivityRepository(store, KotlinJsonCodec, clock, settings)
        return Triple(settings, tasks, activities)
    }

    @Test
    fun pauseStopsTicking_noStateWorkAfterPause() {
        val store = MemoryStore()
        val clock = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings, tasks, activities) = repos(store, clock)
        val coordinator = build(store, clock, settings, tasks, activities)

        coordinator.setPhase(1) // focus 25 分钟 = 1500s
        coordinator.toggleStartPause()
        clock.ms += 60_000L
        coordinator.step()
        val runningLeft = coordinator.state.value.leftSec
        val runningTick = coordinator.tick

        coordinator.toggleStartPause() // 暂停
        assertFalse(coordinator.state.value.running)
        val pausedLeft = coordinator.state.value.leftSec

        repeat(10) { coordinator.step() }
        assertEquals("暂停后反复 step 不推进剩余", pausedLeft, coordinator.state.value.leftSec)
        assertEquals("暂停后不新增脉冲", runningTick, coordinator.tick)
        assertEquals(runningLeft, pausedLeft)
    }

    @Test
    fun restoresActiveCountdownFromCheckpointAfterSimulatedProcessDeath() {
        val store = MemoryStore()
        val c1 = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings1, tasks1, activities1) = repos(store, c1)
        tasks1.addTask(Task(id = "t1", title = "A", minutes = 25))
        val first = build(store, c1, settings1, tasks1, activities1)

        first.setPhase(1)
        first.setLinkedTask("t1")
        first.toggleStartPause()
        c1.ms += 360_000L // 未被杀、一直推进到 10:06:00 的对照态

        // 模拟杀进程后冷启动：同一持久化快照 + 同一墙钟时刻，全新协调器、无 MainActivity。
        val c2 = FixedClock(epoch("2026-12-13T10:06:00"))
        val (settings2, tasks2, activities2) = repos(store, c2)
        val second = build(store, c2, settings2, tasks2, activities2)
        runBlocking { second.ensureRestored() }

        assertTrue("恢复后应处于运行态", second.state.value.running)
        assertEquals(1, second.state.value.phaseIndex)
        assertEquals(1500, second.state.value.totalSec)
        assertEquals(1500 - 360, second.state.value.leftSec)
        assertEquals("t1", second.state.value.linkedTaskId)

        // 恢复后继续走表：再跑 60s，剩余接着扣减。
        c2.ms += 60_000L
        second.step()
        assertEquals(1500 - 420, second.state.value.leftSec)
    }

    @Test
    fun pausedRestoreKeepsAccumulatedElapsed() {
        val store = MemoryStore()
        val c1 = FixedClock(epoch("2026-12-13T10:00:00"))
        val (settings1, tasks1, activities1) = repos(store, c1)
        val first = build(store, c1, settings1, tasks1, activities1)

        first.setPhase(1)
        first.toggleStartPause()
        c1.ms += 200_000L
        first.toggleStartPause() // 暂停，累计 200s
        assertEquals(1500 - 200, first.state.value.leftSec)

        // 进程在暂停态被杀；5 分钟后冷启动，死亡期间不计入。
        val c2 = FixedClock(epoch("2026-12-13T10:05:00"))
        val (settings2, tasks2, activities2) = repos(store, c2)
        val second = build(store, c2, settings2, tasks2, activities2)
        runBlocking { second.ensureRestored() }

        assertFalse(second.state.value.running)
        assertEquals(1500 - 200, second.state.value.leftSec)
        assertEquals(first.state.value.phaseIndex, second.state.value.phaseIndex)
        assertEquals(first.state.value.totalSec, second.state.value.totalSec)
    }
}

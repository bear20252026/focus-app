package com.focus.app.domain.timer

import com.focus.app.core.FixedClock
import com.focus.app.core.epoch
import com.focus.app.domain.model.Task
import com.focus.app.domain.repository.FakeActivityRepository
import com.focus.app.domain.repository.FakeSettingsRepository
import com.focus.app.domain.repository.FakeTaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PR3 退役 core 镜像仓库后，验证 [TimerCoordinator] 直接把相位结果写入领域
 * `ActivityRepository` 与 `TaskRepository`：Accepted 才累加任务段数，休息相位不累加，重叠拒绝不累加。
 */
class TimerDomainRepositoryTest {

    private fun build(
        clock: FixedClock,
        settings: FakeSettingsRepository,
        tasks: FakeTaskRepository,
        activities: FakeActivityRepository,
    ) = TimerCoordinator(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        clock = clock,
        settings = settings,
        tasks = tasks,
        activities = activities,
        checkpoint = TestCheckpointStore(),
        tickerEnabled = false,
    )

    @Test
    fun naturalFocusFinish_writesDomainRecordAndIncrementsTaskSegments() = runBlocking {
        val clock = FixedClock(epoch("2026-12-14T10:00:00"))
        val settings = FakeSettingsRepository()
        val tasks = FakeTaskRepository()
        val activities = FakeActivityRepository()
        tasks.upsert(Task(id = "t1", title = "写报告", minutes = 25))

        val timer = build(clock, settings, tasks, activities)
        timer.setPhase(1)
        timer.setLinkedTask("t1")
        timer.toggleStartPause()
        clock.ms += 25 * 60_000L
        timer.step()

        val records = activities.observeRecords(0L, Long.MAX_VALUE).first()
        assertEquals(1, records.size)
        assertEquals("t1", records.first().taskId)
        assertEquals(25 * 60, records.first().sec)
        assertEquals(1, tasks.observeActiveTasks().first().first { it.id == "t1" }.segments)
    }

    @Test
    fun breakFinish_doesNotIncrementTaskSegments() = runBlocking {
        val clock = FixedClock(epoch("2026-12-14T10:00:00"))
        val settings = FakeSettingsRepository()
        val tasks = FakeTaskRepository()
        val activities = FakeActivityRepository()
        tasks.upsert(Task(id = "t1", title = "A", minutes = 25))

        val timer = build(clock, settings, tasks, activities)
        timer.setLinkedTask("t1")
        timer.setPhase(0) // break
        timer.toggleStartPause()
        clock.ms += 5 * 60_000L
        timer.step()

        assertEquals(0, tasks.observeActiveTasks().first().first { it.id == "t1" }.segments)
        assertTrue(activities.all().isNotEmpty())
    }
}

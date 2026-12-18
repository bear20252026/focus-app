package com.focus.app.core

import java.time.ZoneId
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class R27TasksFabTest {

    @JvmField
    @Rule
    val tz = FixedTimezoneRule()

    private val zone: ZoneId get() = TEST_ZONE

    @Test fun overviewTapExpandsFlower() {
        assertEquals(TasksFabAction.ExpandFlower, TasksFab.tap(Route.Tasks))
    }

    @Test fun subpageTapCreatesWithSeededDue() {
        assertEquals(TasksFabAction.NewTask("today"), TasksFab.tap(Route.TaskList(TaskKind.TODAY)))
        assertEquals(TasksFabAction.NewTask("tomorrow"), TasksFab.tap(Route.TaskList(TaskKind.DUE)))
        assertEquals(TasksFabAction.NewTask(null), TasksFab.tap(Route.TaskList(TaskKind.ALL)))
        assertEquals(TasksFabAction.NewTask(null), TasksFab.tap(Route.TaskList(TaskKind.DONE)))
        assertEquals(TasksFabAction.NewTask(null), TasksFab.tap(Route.TaskList(TaskKind.DELETED)))
        assertEquals(TasksFabAction.Ignore, TasksFab.tap(Route.Dashboard))
    }

    @Test fun seedDueResolvesTodayTomorrowAndNone() {
        assertEquals("2026-12-17", TasksFab.seedDue("2026-12-17", TasksFab.SEED_TODAY, zone))
        assertEquals("2026-12-18", TasksFab.seedDue("2026-12-17", TasksFab.SEED_TOMORROW, zone))
        assertNull(TasksFab.seedDue("2026-12-17", null, zone))
    }

    @Test fun createdTaskKeepsDueSegmentsMinutesAcrossRestart() {
        val store = MemoryStore()
        val clock = FixedClock(epoch("2026-12-17T10:00:00"))
        val repo = TaskRepository(store, clock = clock)
        val dueMs = isoToMs("2026-12-18", zone)
        val created = repo.create("写周报", note = "n", dueMs = dueMs, estMin = 40)
        repo.updateTask(created.id, created.copy(segments = 3))
        val reopened = TaskRepository(store, clock = clock)
        val t = reopened.tasks.first { it.id == created.id }
        assertEquals("2026-12-18", t.due)
        assertEquals(3, t.segments)
        assertEquals(40, t.minutes)
    }
}

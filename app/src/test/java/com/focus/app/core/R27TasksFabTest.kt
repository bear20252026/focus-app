package com.focus.app.core
import com.focus.app.domain.model.TaskKind
import com.focus.app.ui.navigation.FocusRoute

import kotlinx.coroutines.flow.first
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
        assertEquals(TasksFabAction.ExpandFlower, TasksFab.tap(FocusRoute.Tasks))
    }

    @Test fun subpageTapCreatesWithSeededDue() {
        assertEquals(TasksFabAction.NewTask("today"), TasksFab.tap(FocusRoute.TaskList(TaskKind.TODAY)))
        assertEquals(TasksFabAction.NewTask("tomorrow"), TasksFab.tap(FocusRoute.TaskList(TaskKind.DUE)))
        assertEquals(TasksFabAction.NewTask(null), TasksFab.tap(FocusRoute.TaskList(TaskKind.ALL)))
        assertEquals(TasksFabAction.NewTask(null), TasksFab.tap(FocusRoute.TaskList(TaskKind.DONE)))
        assertEquals(TasksFabAction.NewTask(null), TasksFab.tap(FocusRoute.TaskList(TaskKind.DELETED)))
        assertEquals(TasksFabAction.Ignore, TasksFab.tap(FocusRoute.Dashboard))
    }

    @Test fun seedDueResolvesTodayTomorrowAndNone() {
        assertEquals("2026-12-17", TasksFab.seedDue("2026-12-17", TasksFab.SEED_TODAY, zone))
        assertEquals("2026-12-18", TasksFab.seedDue("2026-12-17", TasksFab.SEED_TOMORROW, zone))
        assertNull(TasksFab.seedDue("2026-12-17", null, zone))
    }

    @Test fun createdTaskKeepsDueSegmentsMinutes() = kotlinx.coroutines.runBlocking {
        val repo = com.focus.app.domain.repository.FakeTaskRepository()
        val created = com.focus.app.domain.model.Task(
            id = "t-week", title = "写周报", note = "n", due = "2026-12-18", minutes = 40,
        )
        repo.upsert(created)
        repo.upsert(created.copy(segments = 3))
        val t = repo.observeActiveTasks().first { it.any { task -> task.id == created.id } }
            .first { it.id == created.id }
        assertEquals("2026-12-18", t.due)
        assertEquals(3, t.segments)
        assertEquals(40, t.minutes)
    }
}

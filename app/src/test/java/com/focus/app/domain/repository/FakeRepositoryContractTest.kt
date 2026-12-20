package com.focus.app.domain.repository

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.RecordResult
import com.focus.app.domain.model.Task
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 内存假仓库对领域契约的行为回归（替代旧 MemoryStore 仓库测试口径）。 */
class FakeRepositoryContractTest {

    @Test
    fun taskLifecycle_upsertSoftDeleteRestorePurge() = runTest {
        val repo = FakeTaskRepository()
        repo.upsert(Task(id = "t1", title = "写报告", minutes = 25))

        val active = repo.observeActiveTasks().first()
        assertEquals("t1", active.first().id)

        repo.softDelete("t1")
        assertEquals(0, repo.observeActiveTasks().first().size)
        val deleted = repo.observeDeletedTasks().first()
        assertEquals("t1", deleted.first().id)

        repo.restore("t1")
        assertEquals("t1", repo.observeActiveTasks().first().first().id)

        repo.softDelete("t1")
        repo.purge("t1")
        assertEquals(0, repo.observeDeletedTasks().first().size)
        assertNull(repo.observeTask("t1").first())
    }

    @Test
    fun reorder_preservesGivenOrder() = runTest {
        val repo = FakeTaskRepository()
        repo.upsert(Task(id = "a", title = "A"))
        repo.upsert(Task(id = "b", title = "B"))
        repo.upsert(Task(id = "c", title = "C"))

        repo.reorder(listOf("c", "a", "b"))
        val ids = repo.observeActiveTasks().first().map { it.id }
        assertEquals(listOf("c", "a", "b"), ids)
    }

    @Test
    fun activityAddValidated_rejectsOverlapThenAcceptsAdjacent() = runTest {
        val repo = FakeActivityRepository()
        val first = ActivityRecord(
            id = "r1", kind = ActivityRecord.KIND_FOCUS,
            startMs = 1_000, endMs = 61_000, sec = 60,
        )
        assertEquals(RecordResult.Accepted, repo.addValidated(first))

        val overlap = ActivityRecord(
            id = "r2", kind = ActivityRecord.KIND_FOCUS,
            startMs = 30_000, endMs = 90_000, sec = 60,
        )
        assertEquals(RecordResult.Rejected(com.focus.app.domain.model.RecordGateReason.OVERLAP), repo.addValidated(overlap))

        val adjacent = ActivityRecord(
            id = "r3", kind = ActivityRecord.KIND_FOCUS,
            startMs = 61_000, endMs = 121_000, sec = 60,
        )
        assertEquals(RecordResult.Accepted, repo.addValidated(adjacent))
        assertEquals(2, repo.all().size)

        repo.delete("r1")
        assertEquals(1, repo.all().size)
    }
}

package com.focus.app.domain.repository

import com.focus.app.domain.model.DeletedTask
import com.focus.app.domain.model.Task
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** 内存假任务仓库：JVM 单测 / 协调器测试注入，行为对齐领域契约。 */
class FakeTaskRepository : TaskRepository {

    private val active = MutableStateFlow<List<Task>>(emptyList())
    private val deleted = MutableStateFlow<List<DeletedTask>>(emptyList())

    override fun observeActiveTasks(): Flow<List<Task>> = active

    override fun observeDeletedTasks(): Flow<List<DeletedTask>> = deleted

    override fun observeTask(id: String): Flow<Task?> =
        active.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun upsert(task: Task) {
        active.value = active.value.filterNot { it.id == task.id } + task
    }

    override suspend fun toggleDone(id: String) {
        active.value = active.value.map {
            if (it.id == id) it.copy(done = !it.done) else it
        }
    }

    override suspend fun softDelete(id: String) {
        val task = active.value.firstOrNull { it.id == id } ?: return
        active.value = active.value.filterNot { it.id == id }
        deleted.value = deleted.value + DeletedTask(
            id = task.id,
            title = task.title,
            whenLabel = "",
            snapshot = task,
        )
    }

    override suspend fun restore(id: String) {
        val entry = deleted.value.firstOrNull { it.id == id } ?: return
        deleted.value = deleted.value.filterNot { it.id == id }
        entry.snapshot?.let { upsert(it.copy(deleted = false)) }
    }

    override suspend fun purge(id: String) {
        deleted.value = deleted.value.filterNot { it.id == id }
    }

    override suspend fun clearTrash() {
        deleted.value = emptyList()
    }

    override suspend fun reorder(orderedIds: List<String>) {
        active.value = active.value.sortedBy { orderedIds.indexOf(it.id) }
    }

    override suspend fun incrementCompletedSegment(taskId: String, minutes: Int) {
        active.value = active.value.map {
            if (it.id == taskId) it.copy(segments = it.segments + 1) else it
        }
    }
}

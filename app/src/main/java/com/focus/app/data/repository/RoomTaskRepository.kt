package com.focus.app.data.repository

import com.focus.app.data.local.TaskDao
import com.focus.app.data.local.TaskEntity
import com.focus.app.data.local.DeletedTaskEntity
import com.focus.app.domain.clock.Clock
import com.focus.app.domain.model.DeletedTask
import com.focus.app.domain.model.Task
import com.focus.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Room 后端的任务 / 回收站领域仓库实现。 */
class RoomTaskRepository(
    private val dao: TaskDao,
    private val clock: Clock,
) : TaskRepository {

    override fun observeActiveTasks(): Flow<List<Task>> =
        dao.observeActive().map { list -> list.map(TaskEntity::toDomain) }

    override fun observeDeletedTasks(): Flow<List<DeletedTask>> =
        dao.observeDeleted().map { list -> list.map(DeletedTaskEntity::toDomain) }

    override fun observeTask(id: String): Flow<Task?> =
        dao.observeTask(id).map { it?.toDomain() }

    override suspend fun upsert(task: Task) {
        val existing = dao.getTask(task.id)
        val order = existing?.orderIndex ?: dao.countActive()
        dao.upsert(task.toEntity(order))
    }

    override suspend fun toggleDone(id: String) {
        val current = dao.getTask(id) ?: return
        dao.setDone(id, !current.done)
    }

    override suspend fun softDelete(id: String) {
        val current = dao.getTask(id) ?: return
        val whenLabel = todayIso()
        dao.upsertDeleted(
            DeletedTaskEntity(
                id = current.id,
                title = current.title,
                whenLabel = whenLabel,
                snapshotNote = current.note,
                snapshotDue = current.due,
                snapshotSlot = current.slot,
                snapshotSegments = current.segments,
                snapshotMinutes = current.minutes,
                snapshotPlannedMinutes = current.plannedMinutes,
                snapshotDone = current.done,
                snapshotColor = current.color,
            ),
        )
        dao.deleteActive(id)
    }

    override suspend fun restore(id: String) {
        val deleted = dao.getDeleted(id) ?: return
        val snapshot = deleted.toDomain().snapshot
        val restored = snapshot?.copy(deleted = false) ?: Task(id = deleted.id, title = deleted.title)
        if (dao.getTask(id) == null) {
            dao.upsert(restored.toEntity(dao.countActive()))
        }
        dao.purgeDeleted(id)
    }

    override suspend fun purge(id: String) = dao.purgeDeleted(id)

    override suspend fun clearTrash() = dao.clearTrash()

    override suspend fun reorder(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id -> dao.setOrderIndex(id, index) }
    }

    override suspend fun incrementCompletedSegment(taskId: String, minutes: Int) {
        dao.incrementSegment(taskId)
    }

    private fun todayIso(): String =
        LocalDate.ofInstant(java.time.Instant.ofEpochMilli(clock.nowMs()), clock.zone()).toString()

    private fun Task.toEntity(orderIndex: Int): TaskEntity = TaskEntity(
        id = id,
        title = title,
        note = note,
        due = due,
        slot = slot,
        segments = segments,
        minutes = minutes,
        plannedMinutes = plannedMinutes,
        done = done,
        deleted = deleted,
        color = color,
        orderIndex = orderIndex,
    )

    private fun TaskEntity.toDomain(): Task = Task(
        id = id,
        title = title,
        note = note,
        due = due,
        slot = slot,
        segments = segments,
        minutes = minutes,
        plannedMinutes = plannedMinutes,
        done = done,
        deleted = deleted,
        color = color,
    )

    private fun DeletedTaskEntity.toDomain(): DeletedTask {
        val snapshot = Task(
            id = id,
            title = title,
            note = snapshotNote ?: "",
            due = snapshotDue,
            slot = snapshotSlot,
            segments = snapshotSegments,
            minutes = snapshotMinutes,
            plannedMinutes = snapshotPlannedMinutes,
            done = snapshotDone,
            deleted = true,
            color = snapshotColor,
        )
        return DeletedTask(id = id, title = title, whenLabel = whenLabel, snapshot = snapshot)
    }
}

package com.focus.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 活动任务 Room 实体（对应领域 [com.focus.app.domain.model.Task]）。
 * [orderIndex] 维护手动排序；回收站条目见 [DeletedTaskEntity]。
 */
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val note: String,
    val due: String?,
    val slot: String?,
    val segments: Int,
    val minutes: Int,
    val plannedMinutes: Int,
    val done: Boolean,
    val deleted: Boolean,
    val color: String?,
    val orderIndex: Int,
)

/**
 * 回收站条目实体。被删前任务快照以冗余列保存（[snapshotTitle] 等），
 * 恢复时还原为领域 [com.focus.app.domain.model.Task]。
 */
@Entity(tableName = "deleted_tasks")
data class DeletedTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val whenLabel: String,
    val snapshotNote: String?,
    val snapshotDue: String?,
    val snapshotSlot: String?,
    val snapshotSegments: Int,
    val snapshotMinutes: Int,
    val snapshotPlannedMinutes: Int,
    val snapshotDone: Boolean,
    val snapshotColor: String?,
)

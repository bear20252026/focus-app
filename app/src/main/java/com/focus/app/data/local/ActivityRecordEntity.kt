package com.focus.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 活动记录 Room 实体（对应领域 [com.focus.app.domain.model.ActivityRecord]）。 */
@Entity(tableName = "activity_records")
data class ActivityRecordEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val label: String?,
    val taskId: String?,
    val startMs: Long,
    val endMs: Long,
    val sec: Int,
    val detail: String?,
)

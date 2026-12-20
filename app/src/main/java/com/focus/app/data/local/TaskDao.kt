package com.focus.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** 任务 / 回收站 Room 数据访问。 */
@Dao
interface TaskDao {

    @Query("SELECT * FROM tasks WHERE deleted = 0 ORDER BY orderIndex ASC")
    fun observeActive(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE deleted = 0 ORDER BY orderIndex ASC")
    suspend fun getActive(): List<TaskEntity>

    @Query("SELECT * FROM deleted_tasks ORDER BY rowid ASC")
    fun observeDeleted(): Flow<List<DeletedTaskEntity>>

    @Query("SELECT * FROM deleted_tasks ORDER BY rowid ASC")
    suspend fun getDeletedAll(): List<DeletedTaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    fun observeTask(id: String): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getTask(id: String): TaskEntity?

    @Query("SELECT * FROM deleted_tasks WHERE id = :id LIMIT 1")
    suspend fun getDeleted(id: String): DeletedTaskEntity?

    @Query("SELECT COUNT(*) FROM tasks WHERE deleted = 0")
    suspend fun countActive(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeleted(deleted: DeletedTaskEntity)

    @Query("UPDATE tasks SET segments = segments + 1 WHERE id = :id")
    suspend fun incrementSegment(id: String)

    @Query("UPDATE tasks SET done = :done WHERE id = :id")
    suspend fun setDone(id: String, done: Boolean)

    @Query("UPDATE tasks SET orderIndex = :index WHERE id = :id")
    suspend fun setOrderIndex(id: String, index: Int)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteActive(id: String)

    @Query("DELETE FROM deleted_tasks WHERE id = :id")
    suspend fun purgeDeleted(id: String)

    @Query("DELETE FROM deleted_tasks")
    suspend fun clearTrash()
}

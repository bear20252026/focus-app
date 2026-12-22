package com.focus.app.domain.repository

import com.focus.app.domain.model.DeletedTask
import com.focus.app.domain.model.Task
import kotlinx.coroutines.flow.Flow

/**
 * 任务 / 回收站领域仓库契约（#13 §4.2）。
 *
 * 实现可以扩展额外成员，但不得弱化下列签名；所有变更经可观察流对外暴露，
 * 写操作挂起并在后台线程执行，不在主线程做磁盘 IO。
 */
interface TaskRepository {
    /** 活动任务列表（不含回收站）的可观察流。 */
    fun observeActiveTasks(): Flow<List<Task>>

    /** 回收站条目列表的可观察流。 */
    fun observeDeletedTasks(): Flow<List<DeletedTask>>

    /** 单任务观察流；不存在或已被清空时发 null。 */
    fun observeTask(id: String): Flow<Task?>

    /** 插入或全量更新任务（按 id 主键冲突替换）。 */
    suspend fun upsert(task: Task)

    /** 切换完成态。 */
    suspend fun toggleDone(id: String)

    /** 软删：移入回收站并保留被删前快照。 */
    suspend fun softDelete(id: String)

    /** 从回收站恢复到活动列表。 */
    suspend fun restore(id: String)

    /** 彻底清除回收站条目。 */
    suspend fun purge(id: String)

    /** 清空回收站。 */
    suspend fun clearTrash()

    /** 手动排序：按给定 id 顺序重排活动任务。 */
    suspend fun reorder(orderedIds: List<String>)

    /** 专注相位结束后累加该任务完成时段数；[minutes] 为本次相位时长（分钟）预留字段。 */
    suspend fun incrementCompletedSegment(taskId: String, minutes: Int)
}

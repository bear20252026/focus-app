package com.focus.app.core

/**
 * 任务会话 facade：任务 / 回收站的增改完成删恢复 + 计数 / 过滤 / 排序。
 * 只读集合经仓库 [ReadOnlyList] 包装对外暴露；变更口径在 [TaskRepository]。
 */
internal class TaskSession(private val repo: TaskRepository) {

    val tasks: List<Task> get() = repo.tasks
    val deleted: List<DeletedTask> get() = repo.deleted

    fun addTask(t: Task) = repo.addTask(t)

    fun create(title: String, note: String = "", dueMs: Long? = null, slot: String? = null, estMin: Int = 25): Task =
        repo.create(title, note, dueMs, slot, estMin)

    fun toggleTaskDone(id: String) = repo.toggleTaskDone(id)
    fun toggleDone(id: String) = repo.toggleDone(id)
    fun complete(id: String) = repo.complete(id)
    fun uncomplete(id: String) = repo.uncomplete(id)
    fun softDeleteTask(id: String) = repo.softDeleteTask(id)
    fun softDelete(id: String) = repo.softDelete(id)
    fun restoreTask(id: String) = repo.restoreTask(id)
    fun restore(id: String) = repo.restore(id)
    fun purgeTask(id: String) = repo.purgeTask(id)
    fun purge(id: String) = repo.purge(id)
    fun clearDeleted() = repo.clearDeleted()
    fun updateTask(id: String, patch: Task) = repo.updateTask(id, patch)
    fun updateTitle(id: String, title: String) = repo.updateTitle(id, title)
    fun move(id: String, targetIndex: Int) = repo.move(id, targetIndex)
    fun taskById(id: String): Task? = repo.taskById(id)

    fun count(kind: TaskKind): Int = repo.count(kind)
    fun filter(kind: TaskKind): List<Task> = repo.filter(kind)
    fun sortedFor(kind: TaskKind, mode: SortMode): List<Task> = repo.sortedFor(kind, mode)
}

package com.focus.app.core

/**
 * 任务会话 facade：任务 / 回收站的增改完成删恢复 + 计数 / 过滤 / 排序。
 * 只读集合经仓库 [ReadOnlyList] 包装对外暴露；变更口径在 [TaskRepository]。
 */
internal class TaskSession(private val tasks: TaskRepository) {

    val tasks: List<Task> get() = tasks.tasks
    val deleted: List<DeletedTask> get() = tasks.deleted

    fun addTask(t: Task) = tasks.addTask(t)

    fun create(title: String, note: String = "", dueMs: Long? = null, slot: String? = null, estMin: Int = 25): Task =
        tasks.create(title, note, dueMs, slot, estMin)

    fun toggleTaskDone(id: String) = tasks.toggleTaskDone(id)
    fun toggleDone(id: String) = tasks.toggleDone(id)
    fun complete(id: String) = tasks.complete(id)
    fun uncomplete(id: String) = tasks.uncomplete(id)
    fun softDeleteTask(id: String) = tasks.softDeleteTask(id)
    fun softDelete(id: String) = tasks.softDelete(id)
    fun restoreTask(id: String) = tasks.restoreTask(id)
    fun restore(id: String) = tasks.restore(id)
    fun purgeTask(id: String) = tasks.purgeTask(id)
    fun purge(id: String) = tasks.purge(id)
    fun clearDeleted() = tasks.clearDeleted()
    fun updateTask(id: String, patch: Task) = tasks.updateTask(id, patch)
    fun updateTitle(id: String, title: String) = tasks.updateTitle(id, title)
    fun move(id: String, targetIndex: Int) = tasks.move(id, targetIndex)
    fun taskById(id: String): Task? = tasks.taskById(id)

    fun count(kind: TaskKind): Int = tasks.count(kind)
    fun filter(kind: TaskKind): List<Task> = tasks.filter(kind)
    fun sortedFor(kind: TaskKind, mode: SortMode): List<Task> = tasks.sortedFor(kind, mode)
}

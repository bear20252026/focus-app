package com.focus.app.core

import androidx.compose.runtime.mutableStateListOf
import com.focus.app.domain.model.TaskKind
import com.focus.app.domain.repository.TaskRepository as DomainTaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 任务 / 回收站内存持有者（UI 与计时引擎的同步读侧）。
 *
 * WO-3 起不再持有文件存储 / JSON 编解码：本地 Compose 状态列表即唯一内存态；
 * - 生产路径绑定领域仓库（Room 后端）：变更先乐观更新本地列表，再在后台协程
 *   转发到领域仓库；领域流回灌后以持久化侧为准刷新本地列表；
 * - 纯 JVM / 测试路径不传领域仓库，列表完全驻留内存。
 */
class TaskRepository(
    private val clock: Clock = SystemClock,
    private val initial: Persisted? = null,
    private val scope: CoroutineScope? = null,
    private val domain: DomainTaskRepository? = null,
) {
    /** 内部可变列表；对外只读快照见 [tasks] / [deleted]，写操作一律走本仓库方法。 */
    private val _tasks = mutableStateListOf<Task>()
    private val _deleted = mutableStateListOf<DeletedTask>()

    /** 对外暴露同一份可变列表的只读视图；句柄身份稳定，写入经仓库方法。 */
    val tasks: List<Task> get() = _tasks
    val deleted: List<DeletedTask> get() = _deleted

    init {
        if (initial != null) {
            _tasks.addAll(initial.tasks)
            _deleted.addAll(initial.deleted)
        }
        bindDomain()
    }

    /** 订阅领域流：回灌持久化侧的活动任务与回收站列表。 */
    private fun bindDomain() {
        val repo = domain ?: return
        val s = scope ?: return
        s.launch {
            repo.observeActiveTasks().collect { list ->
                _tasks.clear()
                _tasks.addAll(list.map { it.toCore() })
            }
        }
        s.launch {
            repo.observeDeletedTasks().collect { list ->
                _deleted.clear()
                _deleted.addAll(list.map { it.toCore() })
            }
        }
    }

    // ---------- 查询 ----------
    fun taskById(id: String): Task? = _tasks.firstOrNull { it.id == id }

    fun count(kind: TaskKind): Int = when (kind) {
        TaskKind.DELETED -> _deleted.size
        TaskKind.TODAY -> filter(TaskKind.TODAY).size
        else -> Repo.count(_tasks, kind, _deleted.size, today)
    }

    /**
     * 按分类过滤。TODAY 口径 = 今天到期 **或已逾期**（`!done && due <= today`），
     * 与「Due today or overdue」文案一致；其余分类沿用 [Repo.filter]。
     */
    fun filter(kind: TaskKind): List<Task> = when (kind) {
        TaskKind.TODAY -> _tasks.filter { TaskPredicates.isDueTodayOrOverdue(it, today) }
        else -> Repo.filter(_tasks, kind, today)
    }

    /** 按分类过滤后再按排序模式出结果；排序规则留在 core，屏幕只读取结果。 */
    fun sortedFor(kind: TaskKind, mode: SortMode): List<Task> = Repo.sort(filter(kind), mode)

    private val today: String get() {
        val cal = calendarOf(clock.nowMs(), clock.zone())
        return isoDate(cal)
    }

    // ---------- 变更 ----------
    fun addTask(t: Task) {
        _tasks.add(0, t)
        forward { upsert(t.toDomain()) }
    }

    /**
     * 新建任务：标题 / 备注 / 到期日（毫秒）/ 时段槽位 / 预估时长（分钟）。
     * 落库后列表与计数即时刷新。
     */
    fun create(title: String, note: String = "", dueMs: Long? = null, slot: String? = null, estMin: Int = 25): Task {
        val due = dueMs?.let { isoDate(calendarOf(it, clock.zone())) }
        val t = Task(
            id = newTaskId(), title = title.trim(), note = note, due = due, slot = slot,
            segments = 0, minutes = estMin.coerceAtLeast(1),
        )
        addTask(t)
        return t
    }

    fun toggleTaskDone(id: String) {
        val i = _tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        _tasks[i] = _tasks[i].copy(done = !_tasks[i].done)
        forward { toggleDone(id) }
    }

    /** 标记完成。 */
    fun complete(id: String) = setDone(id, true)

    /** 取消完成。 */
    fun uncomplete(id: String) = setDone(id, false)

    private fun setDone(id: String, done: Boolean) {
        val i = _tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        _tasks[i] = _tasks[i].copy(done = done)
        forward { toggleDone(id) }
    }

    fun softDeleteTask(id: String) {
        val t = taskById(id) ?: return
        val today = today
        _tasks.removeAll { it.id == id }
        _deleted.add(DeletedTask(t.id, t.title, today, t.copy(deleted = true)))
        forward { softDelete(id) }
    }

    /** 从回收站恢复；优先保留被删前快照（含完成态），仅清除 deleted 标记。 */
    fun restoreTask(id: String) {
        val d = _deleted.firstOrNull { it.id == id } ?: return
        _deleted.removeAll { it.id == id }
        val restored = d.snapshot?.copy(deleted = false)
            ?: Task(id = d.id, title = d.title)
        if (_tasks.none { it.id == id }) _tasks.add(0, restored)
        forward { restore(id) }
    }

    /** 彻底清除回收站条目。 */
    fun purgeTask(id: String) {
        _deleted.removeAll { it.id == id }
        forward { purge(id) }
    }

    fun clearDeleted() {
        _deleted.clear()
        forward { clearTrash() }
    }

    /** 全量更新任务（详情表单保存）。补丁 id 必须与目标一致；找不到 / id 不符不落库。 */
    fun updateTask(id: String, patch: Task) {
        val i = _tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        if (patch.id != id) {
            WarnLog.w(TAG, "updateTask id 不一致：目标=$id 补丁=${patch.id}，拒绝覆盖")
            return
        }
        _tasks[i] = patch
        forward { upsert(patch.toDomain()) }
    }

    /** 改标题；落库后列表与计数即时刷新。 */
    fun updateTitle(id: String, title: String) {
        val i = _tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        _tasks[i] = _tasks[i].copy(title = title.trim())
        forward { upsert(_tasks[i].toDomain()) }
    }

    /** 手动排序：把任务移到目标下标；落库后列表与计数即时刷新。 */
    fun move(id: String, targetIndex: Int) {
        val i = _tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        val t = _tasks.removeAt(i)
        val to = targetIndex.coerceIn(0, _tasks.size)
        _tasks.add(to, t)
        forward { reorder(_tasks.map { it.id }) }
    }

    /** 专注相位结束后累加该任务的完成时段数（由计时控制器回调）。 */
    fun bumpSegments(taskId: String) {
        val i = _tasks.indexOfFirst { it.id == taskId }
        if (i < 0) return
        _tasks[i] = _tasks[i].copy(segments = _tasks[i].segments + 1)
        forward { incrementCompletedSegment(taskId, _tasks[i].minutes) }
    }

    private fun forward(action: suspend DomainTaskRepository.() -> Unit) {
        val repo = domain ?: return
        val s = scope ?: return
        s.launch { action(repo) }
    }

    private fun newTaskId(): String = UUID.randomUUID().toString()

    private companion object {
        const val TAG = "TaskRepository"
    }
}

/** 任务分类纯谓词（不依赖 Compose / Android，供 JVM 单测锁定）。 */
object TaskPredicates {
    /** 今天到期或已逾期：未完成、有到期日，且到期日 <= 今天（ISO 字典序可比）。 */
    fun isDueTodayOrOverdue(t: Task, today: String): Boolean {
        val due = t.due ?: return false
        return !t.done && due <= today
    }

    /** 已逾期：未完成、到期日早于今天。 */
    fun isOverdue(t: Task, today: String): Boolean {
        val due = t.due ?: return false
        return !t.done && due < today
    }

    /** 是否应在完成后提供撤销：仅「未完成 → 完成」可撤销；取消完成不弹撤销。 */
    fun shouldOfferDoneUndo(wasDone: Boolean): Boolean = !wasDone
}

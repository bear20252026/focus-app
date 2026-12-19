package com.focus.app.core

import androidx.compose.runtime.mutableStateListOf
import java.util.UUID

/**
 * 任务仓库：持有活动任务列表与回收站列表，负责增删改查与持久化。
 *
 * 持久化格式（C2）：
 * - v3：JSON 数组对象（[JsonCodec]），标题可含任意字符，不再受 `|` 分隔破坏；
 * - v1/v2：旧 `|` 分隔文本，读回时按字段数校验并补齐默认值；
 * - 单条解析失败：跳过该条并记日志，整包不崩、不闪退。
 */
class TaskRepository(
    private val store: Store,
    private val codec: JsonCodec = KotlinJsonCodec,
    private val clock: Clock = SystemClock,
    initial: Persisted? = null,
) {
    /** 内部可变列表；对外只读快照见 [tasks] / [deleted]，写操作一律走本仓库方法。 */
    private val _tasks = mutableStateListOf<Task>()
    private val _deleted = mutableStateListOf<DeletedTask>()

    /** 对外只读视图：稳定包装对象，读操作转发到源状态列表（保留 Compose 订阅）；运行期不可经此句柄 add/remove，强转 MutableList 被拒。 */
    private val tasksView: List<Task> by lazy { readOnlyView(_tasks) }
    private val deletedView: List<DeletedTask> by lazy { readOnlyView(_deleted) }

    val tasks: List<Task> get() = tasksView
    val deleted: List<DeletedTask> get() = deletedView

    init {
        if (initial != null) {
            _tasks.addAll(initial.tasks)
            _deleted.addAll(initial.deleted)
        } else {
            restoreTasks()
            restoreDeleted()
        }
    }

    // ---------- 任务：对象 ↔ JSON ----------
    private fun taskToObj(t: Task): JsonObj = mapOf(
        "id" to t.id,
        "title" to t.title,
        "note" to t.note,
        "due" to t.due,
        "slot" to t.slot,
        "segments" to t.segments,
        "minutes" to t.minutes,
        "plannedMinutes" to t.plannedMinutes,
        "done" to t.done,
        "deleted" to t.deleted,
        "color" to t.color,
    )

    private fun num(o: JsonObj, key: String, def: Int): Int =
        (o[key] as? Number)?.toInt() ?: def

    private fun objToTask(o: JsonObj): Task? {
        val id = o["id"] as? String ?: return null
        val title = (o["title"] as? String).orEmpty()
        if (title.isBlank()) return null
        val segments = num(o, "segments", 0)
        val minutes = num(o, "minutes", 25)
        // 旧载荷缺 plannedMinutes：按 segments × minutes 迁移；存在字段时钳制原始值。
        val planned = if (o.containsKey("plannedMinutes")) {
            Repo.clampPlannedMinutes(num(o, "plannedMinutes", 0))
        } else {
            Repo.legacyPlannedMinutes(segments, minutes)
        }
        return Task(
            id = id,
            title = title,
            note = (o["note"] as? String).orEmpty(),
            due = o["due"] as? String,
            slot = o["slot"] as? String,
            segments = segments,
            minutes = minutes,
            plannedMinutes = planned,
            done = o["done"] as? Boolean ?: false,
            deleted = o["deleted"] as? Boolean ?: false,
            color = (o["color"] as? String)?.ifEmpty { null },
        )
    }

    private fun persistTasks() {
        store.putString("tasks", codec.encodeArray(_tasks.map(::taskToObj)))
        store.putString("schema", Repo.SCHEMA_VERSION)
    }

    private fun restoreTasks() {
        val raw = store.getString("tasks") ?: return
        val v3 = runCatching { codec.decodeArray(raw) }.getOrNull()
        if (v3 != null) {
            v3.forEach { obj -> objToTask(obj)?.let { _tasks.add(it) } }
            return
        }
        if (looksLikeJson(raw)) {
            // JSON 载荷损坏：先回退 .bak；主备都坏则隔离，绝不用 [] 覆盖写回。
            val backup = store.getBackupString("tasks")
            val bakParsed = backup?.let { runCatching { codec.decodeArray(it) }.getOrNull() }
            if (bakParsed != null) {
                bakParsed.forEach { obj -> objToTask(obj)?.let { _tasks.add(it) } }
                return
            }
            store.quarantine("tasks")
            WarnLog.w(TAG, "tasks JSON 主备均损坏，已隔离损坏文件")
            return
        }
        // 旧 v1/v2：`|` 分隔逐行迁移；坏行跳过并记日志，好行保留，整包不清空。
        _tasks.addAll(decodeLinesLenient(raw) { line, _ -> decodeLegacyTask(line) })
        persistTasks()
        store.putString("schema", Repo.SCHEMA_VERSION)
    }

    // ---------- 回收站：对象 ↔ JSON ----------
    private fun deletedToObj(d: DeletedTask): JsonObj = mapOf(
        "id" to d.id,
        "title" to d.title,
        "whenLabel" to d.whenLabel,
        "snapshot" to d.snapshot?.let(::taskToObj),
    )

    private fun objToDeleted(o: JsonObj): DeletedTask? {
        val id = o["id"] as? String ?: return null
        val snapshot = (o["snapshot"] as? JsonObj)?.let(::objToTask)
        return DeletedTask(
            id = id,
            title = (o["title"] as? String).orEmpty(),
            whenLabel = (o["whenLabel"] as? String).orEmpty(),
            snapshot = snapshot,
        )
    }

    private fun persistDeleted() {
        store.putString("deleted", codec.encodeArray(_deleted.map(::deletedToObj)))
    }

    private fun restoreDeleted() {
        val raw = store.getString("deleted") ?: return
        val v3 = runCatching { codec.decodeArray(raw) }.getOrNull()
        if (v3 != null) {
            v3.forEach { obj -> objToDeleted(obj)?.let { _deleted.add(it) } }
            return
        }
        if (looksLikeJson(raw)) {
            val backup = store.getBackupString("deleted")
            val bakParsed = backup?.let { runCatching { codec.decodeArray(it) }.getOrNull() }
            if (bakParsed != null) {
                bakParsed.forEach { obj -> objToDeleted(obj)?.let { _deleted.add(it) } }
                return
            }
            store.quarantine("deleted")
            WarnLog.w(TAG, "deleted JSON 主备均损坏，已隔离损坏文件")
            return
        }
        _deleted.addAll(decodeLinesLenient(raw) { line, _ -> decodeLegacyDeleted(line) })
        persistDeleted()
    }

    // ---------- 旧格式解码（v1/v2 `|` 分隔；字段缺失给默认值） ----------
    private fun decodeLegacyTask(line: String): Task? {
        val f = line.split("|")
        if (f.size < 7) return null
        val title = f[1]
        if (title.isBlank()) return null
        val segments = f[5].toIntOrNull() ?: 0
        val minutes = f[6].toIntOrNull() ?: 25
        return Task(
            id = f[0],
            title = title,
            note = f[2],
            due = f[3].ifEmpty { null },
            slot = f.getOrNull(4)?.ifEmpty { null },
            segments = segments,
            minutes = minutes,
            plannedMinutes = Repo.legacyPlannedMinutes(segments, minutes),
            done = f.getOrNull(7) == "true",
            deleted = f.getOrNull(8) == "true",
            color = f.getOrNull(9)?.ifEmpty { null },
        )
    }

    private fun decodeLegacyDeleted(line: String): DeletedTask? {
        val f = line.split("|", limit = 4)
        if (f.size < 3) return null
        val snapshot = if (f.size == 4 && f[3].isNotEmpty()) decodeLegacyTask(f[3]) else null
        return DeletedTask(f[0], f[1], f[2], snapshot)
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
        persistTasks()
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
        persistTasks()
    }

    /** 标记完成。 */
    fun complete(id: String) = setDone(id, true)

    /** 取消完成。 */
    fun uncomplete(id: String) = setDone(id, false)

    private fun setDone(id: String, done: Boolean) {
        val i = _tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        _tasks[i] = _tasks[i].copy(done = done)
        persistTasks()
    }

    fun softDeleteTask(id: String) {
        val t = taskById(id) ?: return
        val today = today
        _tasks.removeAll { it.id == id }
        _deleted.add(DeletedTask(t.id, t.title, today, t.copy(deleted = true)))
        persistTasks(); persistDeleted()
    }

    /** 从回收站恢复；优先保留被删前快照（含完成态），仅清除 deleted 标记。 */
    fun restoreTask(id: String) {
        val d = _deleted.firstOrNull { it.id == id } ?: return
        _deleted.removeAll { it.id == id }
        val restored = d.snapshot?.copy(deleted = false)
            ?: Task(id = d.id, title = d.title)
        if (_tasks.none { it.id == id }) _tasks.add(0, restored)
        persistTasks(); persistDeleted()
    }

    /** 彻底清除回收站条目。 */
    fun purgeTask(id: String) {
        _deleted.removeAll { it.id == id }
        persistDeleted()
    }

    fun clearDeleted() {
        _deleted.clear()
        persistDeleted()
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
        persistTasks()
    }

    /** 改标题；落库后列表与计数即时刷新。 */
    fun updateTitle(id: String, title: String) {
        val i = _tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        _tasks[i] = _tasks[i].copy(title = title.trim())
        persistTasks()
    }

    /** 手动排序：把任务移到目标下标；落库后列表与计数即时刷新。 */
    fun move(id: String, targetIndex: Int) {
        val i = _tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        val t = _tasks.removeAt(i)
        val to = targetIndex.coerceIn(0, _tasks.size)
        _tasks.add(to, t)
        persistTasks()
    }

    /** 专注相位结束后累加该任务的完成时段数（由计时控制器回调）。 */
    fun bumpSegments(taskId: String) {
        val i = _tasks.indexOfFirst { it.id == taskId }
        if (i < 0) return
        _tasks[i] = _tasks[i].copy(segments = _tasks[i].segments + 1)
        persistTasks()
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

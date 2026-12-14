package com.focus.app.core

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import java.util.Calendar

/** 计时阶段定义（原型 PHASES，L990–L995）：休息 5 / Focus 25 / 短暂休息 5 / 长时间休息 20。 */
private data class PhaseDef(val kind: String, val min: Int)

/** 当天日期派生信息；屏幕取数只读，不得再自行取系统时间 / 建日历。 */
data class DayInfo(
    val ms: Long,
    val iso: String,
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
    val weekdayIndex: Int, // 0 = 周日 … 6 = 周六
)

/**
 * 全局唯一状态容器；屏幕内不得再建业务状态。
 *
 * @param store 持久化层；生产用 [PrefsStore]，测试可传 [MemoryStore]
 * @param clock 唯一时间源；生产默认 [SystemClock]，测试注入 [FixedClock]
 * @param initial 测试 fixtures 灌入的初始数据；生产不传，首启为空
 */
class AppState(
    private val store: Store,
    val clock: Clock = SystemClock,
    initial: Persisted? = null,
) {
    /** Android 入口：走 SharedPreferences + 系统时钟。 */
    constructor(context: Context, clock: Clock = SystemClock) : this(PrefsStore(context), clock, null)

    /** 纯 JVM / 测试入口：内存存储 + 可注入时钟 + fixtures。 */
    constructor(clock: Clock = SystemClock, initial: Persisted? = null) : this(MemoryStore(), clock, initial)

    /** 生产首启：0 任务 0 记录 默认设置；不引用任何测试 seed 数据。 */
    companion object {
        fun empty(store: Store, clock: Clock = SystemClock): AppState = AppState(store, clock, null)
    }

    // ---------- 设置：休息时长（冷启动读回；相位时长随设置生效） ----------
    private val _shortBreakMin = mutableStateOf(initial?.shortBreakMin ?: store.getInt("shortBreakMin", 5))
    val shortBreakMin: Int get() = _shortBreakMin.value
    fun setShortBreakMin(min: Int) {
        _shortBreakMin.value = min.coerceAtLeast(1)
        store.putInt("shortBreakMin", _shortBreakMin.value)
    }

    private val _longBreakMin = mutableStateOf(initial?.longBreakMin ?: store.getInt("longBreakMin", 20))
    val longBreakMin: Int get() = _longBreakMin.value
    fun setLongBreakMin(min: Int) {
        _longBreakMin.value = min.coerceAtLeast(1)
        store.putInt("longBreakMin", _longBreakMin.value)
    }

    /** 计时阶段定义（原型 PHASES，L990–L995）：短休 / Focus / 短休 / 长休；休息时长来自设置项。 */
    private fun phases(): List<PhaseDef> = listOf(
        PhaseDef("break", _shortBreakMin.value),
        PhaseDef("focus", 25),
        PhaseDef("short", _shortBreakMin.value),
        PhaseDef("long", _longBreakMin.value),
    )

    // 计时引擎状态（声明在 init 之前，保证 restoreTimer 可读可写）。
    private val _phaseIndex = mutableStateOf(0)
    private val _totalSec = mutableStateOf(phases()[0].min * 60)
    private val _elapsedBeforePauseMs = mutableStateOf(0L)
    private val _runningSinceMs = mutableStateOf<Long?>(null)
    private val _running = mutableStateOf(false)
    private val _taskId = mutableStateOf("")
    private val _open = mutableStateOf(false)

    // ---------- 主题 ----------
    private val _themeIndex = mutableStateOf(
        (initial?.themeIndex ?: store.getInt("theme", 0))
            .coerceIn(0, Palette.THEMES.size - 1),
    )
    val themeIndex: Int get() = _themeIndex.value
    val palette: Palette get() = Palette.THEMES[_themeIndex.value]

    fun setTheme(i: Int) {
        _themeIndex.value = i.coerceIn(0, Palette.THEMES.size - 1)
        store.putInt("theme", _themeIndex.value)
    }

    // ---------- 语言 ----------
    private val _lang = mutableStateOf(initial?.lang ?: readSavedLang())
    val lang: Lang get() = _lang.value
    fun setLang(l: Lang) {
        _lang.value = l
        store.putString("lang", l.name)
    }

    private fun readSavedLang(): Lang {
        val v = store.getString("lang") ?: return Lang.ZH
        return runCatching { Lang.valueOf(v) }.getOrDefault(Lang.ZH)
    }

    // ---------- 时钟派生（每次读取都从时钟现算，跨天自动变） ----------
    val now: Long get() = clock.nowMs()

    private val calendar: Calendar get() = calendarOf(now, clock.zone())

    /** 今天，ISO `yyyy-MM-dd`；不缓存成常量。 */
    val today: String get() = isoDate(calendar)

    val weekdayIndex: Int get() = calendar.get(Calendar.DAY_OF_WEEK) - 1

    val nowDate: DayInfo get() {
        val cal = calendar
        return DayInfo(
            ms = now,
            iso = isoDate(cal),
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            weekdayIndex = cal.get(Calendar.DAY_OF_WEEK) - 1,
        )
    }

    /** 本月第一天 ISO。 */
    val monthStart: String get() = today.substring(0, 7) + "-01"

    // ---------- 每日目标（可配置项，非统计结果） ----------
    private val _goal = mutableStateOf(initial?.goal ?: store.getInt("goal", Repo.GOAL_DEFAULT))
    val goal: Int get() = _goal.value
    fun setGoal(n: Int) {
        _goal.value = n.coerceAtLeast(1)
        store.putInt("goal", _goal.value)
    }

    // ---------- 周起始日（0 = 周日 … 6 = 周六） ----------
    private val _weekStart = mutableStateOf(initial?.weekStart ?: store.getInt("weekStart", 0))
    val weekStart: Int get() = _weekStart.value
    fun setWeekStart(i: Int) {
        _weekStart.value = i.coerceIn(0, 6)
        store.putInt("weekStart", _weekStart.value)
    }

    // ---------- 提醒开关 ----------
    private val _reminders = mutableStateOf(initial?.reminders ?: store.getBoolean("reminders", false))
    val reminders: Boolean get() = _reminders.value
    fun setReminders(b: Boolean) {
        _reminders.value = b
        store.putBoolean("reminders", b)
    }

    // ---------- 业务数据（生产首启为空；种子只在测试 fixtures） ----------
    val tasks = mutableStateListOf<Task>()
    val records = mutableStateListOf<Record>()
    val deleted = mutableStateListOf<DeletedTask>()

    init {
        if (initial != null) {
            tasks.addAll(initial.tasks)
            records.addAll(initial.records)
            deleted.addAll(initial.deleted)
        } else {
            restoreTasks()
            restoreRecords()
            restoreDeleted()
        }
        restoreTimer(initial?.timer)
    }

    // ----- 序列化：任务 -----
    private fun encodeTask(t: Task): String = listOf(
        t.id, t.title, t.note, t.due ?: "", t.slot ?: "", t.segments, t.minutes,
        t.done, t.deleted, t.color ?: "",
    ).joinToString("|")

    private fun decodeTask(line: String): Task? {
        val f = line.split("|")
        if (f.size < 7) return null
        return Task(
            id = f[0], title = f[1], note = f[2], due = f[3].ifEmpty { null },
            slot = f.getOrNull(4)?.ifEmpty { null },
            segments = f[5].toIntOrNull() ?: 0, minutes = f[6].toIntOrNull() ?: 25,
            done = f.getOrNull(7) == "true", deleted = f.getOrNull(8) == "true",
            color = f.getOrNull(9),
        )
    }

    private fun restoreTasks() {
        val saved = store.getString("tasks") ?: return
        saved.split("\n").filter { it.isNotEmpty() }.forEach { decodeTask(it)?.let { t -> tasks.add(t) } }
    }

    private fun persistTasks() {
        store.putString("tasks", tasks.joinToString("\n") { encodeTask(it) })
    }

    // ----- 序列化：记录（v2：id|kind|label|taskId|startMs|endMs|sec；v1 行兼容迁移） -----
    private fun encodeRecord(r: Record): String = listOf(
        r.id, r.kind, r.label ?: "", r.taskId ?: "",
        r.startMs, r.endMs, r.sec,
    ).joinToString("|")

    private fun decodeRecord(line: String, zone: java.time.ZoneId, index: Int): Record? {
        val f = line.split("|", limit = 8)
        if (f.size == 5) {
            // v1：taskId|startMin|endMin|sec|date → 迁移 kind=focus；时间按当日分钟还原，不丢数据。
            val taskId = f[0].ifEmpty { null }
            val startMin = f[1].toIntOrNull() ?: 0
            val endMin = f[2].toIntOrNull() ?: 0
            val sec = f[3].toIntOrNull() ?: 0
            val date = f[4].ifEmpty { today }
            val startMs = isoToMs(date, zone) + startMin * 60_000L
            val endMs = isoToMs(date, zone) + endMin * 60_000L
            return Record(
                id = "v1-$index", kind = Record.KIND_FOCUS, label = null, taskId = taskId,
                startMs = startMs, endMs = endMs, sec = sec,
            )
        }
        if (f.size < 7) return null
        return Record(
            id = f[0].ifEmpty { "r$index" },
            kind = f[1].ifEmpty { Record.KIND_FOCUS },
            label = f[2].ifEmpty { null },
            taskId = f[3].ifEmpty { null },
            startMs = f[4].toLongOrNull() ?: 0L,
            endMs = f[5].toLongOrNull() ?: 0L,
            sec = f[6].toIntOrNull() ?: 0,
        )
    }

    private fun restoreRecords() {
        val saved = store.getString("records") ?: return
        val isV2 = store.getString("schema") == Repo.SCHEMA_VERSION
        val zone = clock.zone()
        val list = saved.split("\n").filter { it.isNotEmpty() }
            .mapIndexedNotNull { i, line -> decodeRecord(line, zone, i) }
        records.addAll(list)
        if (!isV2) {
            // v1→v2 迁移：回填 v2 行并写入版本号，已有记录一条不丢。
            persistRecords()
            store.putString("schema", Repo.SCHEMA_VERSION)
        }
    }

    private fun persistRecords() {
        store.putString("records", records.joinToString("\n") { encodeRecord(it) })
    }

    /** 新增专注记录并即时持久化；统计由记录列表现算。 */
    fun addRecord(r: Record) {
        records.add(r)
        persistRecords()
    }

    // ----- 序列化：回收站 -----
    private fun encodeDeleted(d: DeletedTask): String = listOf(
        d.id, d.title, d.whenLabel, d.snapshot?.let { encodeTask(it) } ?: "",
    ).joinToString("|")

    private fun decodeDeleted(line: String): DeletedTask? {
        val f = line.split("|", limit = 4)
        if (f.size < 3) return null
        val snapshot = if (f.size == 4 && f[3].isNotEmpty()) decodeTask(f[3]) else null
        return DeletedTask(f[0], f[1], f[2], snapshot)
    }

    private fun restoreDeleted() {
        val saved = store.getString("deleted") ?: return
        saved.split("\n").filter { it.isNotEmpty() }.forEach { decodeDeleted(it)?.let { d -> deleted.add(d) } }
    }

    private fun persistDeleted() {
        store.putString("deleted", deleted.joinToString("\n") { encodeDeleted(it) })
    }

    // ---------- 统计（全部由 tasks / records 现算，无写死计数） ----------
    val stats: Stats get() = Repo.rangeStats(records, DateRange.ALL, today, clock.zone())

    fun count(kind: TaskKind): Int = Repo.count(tasks, kind, deleted.size, today)

    /** 按分类过滤（分组规则由 core 按当前时钟重算，屏幕不得再自行比较 due 与 today）。 */
    fun filter(kind: TaskKind): List<Task> = Repo.filter(tasks, kind, today)
    fun taskById(id: String): Task? = tasks.firstOrNull { it.id == id }

    /** 今日时段数。 */
    fun segmentsToday(): Int = Repo.sessions(records, DateRange.TODAY, today, clock.zone())

    /** 指定区间的专注分钟。 */
    fun minutes(range: DateRange): Int = Repo.minutes(records, range, today, clock.zone())

    /** 近 7 天时段数，下标 0 = 今天；供柱图读取。 */
    fun weekBars(): List<Int> = Repo.weekBars(records, today, clock.zone())
    val week: List<Int> get() = weekBars()

    /** 今日时间轴胶囊。 */
    fun timelineToday(): List<TimelineSegment> = Repo.timelineToday(records, today, clock.zone())

    /** 指定年度 12 个月的专注分钟合计。 */
    fun yearMonths(year: Int): List<Int> = Repo.yearMonths(records, year, clock.zone())

    /** 指定区间汇总（focus / short / long / reading 分类）。 */
    fun rangeSummary(range: DateRange): Summary =
        Repo.summarize(records) { Repo.inRange(it, range, today, clock.zone()) }

    /** 指定单日汇总。 */
    fun summaryOf(day: DayInfo): Summary =
        Repo.summarize(records) { Repo.recordDate(it, clock.zone()) == day.iso }

    /** 指定区间统计（仅 focus，兼容旧入口）。 */
    fun rangeStats(range: DateRange): Stats = Repo.rangeStats(records, range, today, clock.zone())

    /**
     * 添加非专注活动（读书等）：落库为 kind="reading"，label 为用户输入的活动名；
     * 时长按分钟换算成 sec，起止时间由当前时钟推导。
     */
    fun addReadingActivity(label: String, minutes: Int) {
        val name = label.trim()
        if (name.isEmpty()) return
        val mins = minutes.coerceAtLeast(1)
        val end = now
        val start = end - mins * 60_000L
        addRecord(Record(
            id = newRecordId(),
            kind = Record.KIND_READING,
            label = name,
            taskId = null,
            startMs = start,
            endMs = end,
            sec = mins * 60,
        ))
    }

    /**
     * 手动添加活动记录（「添加活动」页保存）：按所选 kind 与起止毫秒落库并即时持久化。
     * - [kind]：focus / short / long；
     * - [taskId]：仅 focus 可关联任务，休息类一律写 null（core 兜底过滤）；
     * - [sec] 按起止差换算；起止倒挂时钳制为 1 秒，不写空记录。
     */
    fun addManualRecord(kind: String, startMs: Long, endMs: Long, taskId: String? = null) {
        val clampedEnd = maxOf(startMs, endMs)
        val sec = ((clampedEnd - startMs) / 1000).toInt().coerceAtLeast(1)
        addRecord(Record(
            id = newRecordId(),
            kind = kind,
            label = null,
            taskId = taskId?.takeIf { kind == Record.KIND_FOCUS },
            startMs = startMs,
            endMs = clampedEnd,
            sec = sec,
        ))
    }

    // ---------- 任务操作闭环 ----------
    fun addTask(t: Task) {
        tasks.add(0, t)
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
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) tasks[i] = tasks[i].copy(done = !tasks[i].done)
        persistTasks()
    }

    /** 别名：规范命名。 */
    fun toggleDone(id: String) = toggleTaskDone(id)

    /** 标记完成。 */
    fun complete(id: String) = setDone(id, true)

    /** 取消完成。 */
    fun uncomplete(id: String) = setDone(id, false)

    private fun setDone(id: String, done: Boolean) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        tasks[i] = tasks[i].copy(done = done)
        persistTasks()
    }

    fun softDeleteTask(id: String) {
        val t = taskById(id) ?: return
        tasks.removeAll { it.id == id }
        deleted.add(DeletedTask(t.id, t.title, today, t.copy(deleted = true)))
        persistTasks(); persistDeleted()
    }

    fun softDelete(id: String) = softDeleteTask(id)

    /** 从回收站恢复；优先保留被删前快照。 */
    fun restoreTask(id: String) {
        val d = deleted.firstOrNull { it.id == id } ?: return
        deleted.removeAll { it.id == id }
        val restored = d.snapshot?.copy(done = false, deleted = false)
            ?: Task(id = d.id, title = d.title)
        if (tasks.none { it.id == id }) tasks.add(0, restored)
        persistTasks(); persistDeleted()
    }

    /** 别名：规范命名。 */
    fun restore(id: String) = restoreTask(id)

    /** 彻底清除回收站条目。 */
    fun purgeTask(id: String) {
        deleted.removeAll { it.id == id }
        persistDeleted()
    }

    /** 别名：规范命名。 */
    fun purge(id: String) = purgeTask(id)

    fun clearDeleted() {
        deleted.clear()
        persistDeleted()
    }

    /** 全量更新任务（详情表单保存）。 */
    fun updateTask(id: String, patch: Task) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) tasks[i] = patch
        persistTasks()
    }

    /** 改标题；落库后列表与计数即时刷新。 */
    fun updateTitle(id: String, title: String) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        tasks[i] = tasks[i].copy(title = title.trim())
        persistTasks()
    }

    /** 手动排序：把任务移到目标下标；落库后列表与计数即时刷新。 */
    fun move(id: String, targetIndex: Int) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        val t = tasks.removeAt(i)
        val to = targetIndex.coerceIn(0, tasks.size)
        tasks.add(to, t)
        persistTasks()
    }

    val timerPhase: Int get() = _phaseIndex.value
    val timerTotalSec: Int get() = _totalSec.value
    val timerLeftSec: Int get() =
        (timerTotalSec - elapsedMs() / 1000).toInt().coerceAtLeast(0)
    val timerRunning: Boolean get() = _running.value
    val timerTaskId: String get() = _taskId.value
    val timerOpen: Boolean get() = _open.value
    val timerMode: String get() = if (phases()[_phaseIndex.value].kind == "focus") "focus" else "break"

    /** 进度比例：1 - left/total，圆环与胶囊共用。 */
    val timerProgress: Float
        get() {
            val total = _totalSec.value.coerceAtLeast(1)
            return (1 - timerLeftSec.toFloat() / total).coerceIn(0f, 1f)
        }

    /** 已进行毫秒：暂停前累计 + 运行中从时间戳推导；后台回来按真实流逝校准。 */
    private fun elapsedMs(): Long {
        val since = _runningSinceMs.value ?: return _elapsedBeforePauseMs.value
        val extra = (now - since).coerceAtLeast(0L)
        return _elapsedBeforePauseMs.value + extra
    }

    fun phaseKind(index: Int): String = phases()[((index % phases().size) + phases().size) % phases().size].kind

    fun openTimer() { _open.value = true }
    fun closeTimer() {
        // 提前结束同样按实际已过秒数落库（sec<1 内部跳过），再关闭面板。
        recordCurrentPhase()
        _open.value = false
    }

    /** 暂停 / 继续。 */
    fun toggleTimer() {
        if (_running.value) {
            _elapsedBeforePauseMs.value = elapsedMs()
            _runningSinceMs.value = null
            _running.value = false
        } else {
            _runningSinceMs.value = now
            _running.value = true
        }
        persistTimer()
    }

    /** 下一段（跳过当前相位：按实际已过秒数落库后再切换）。 */
    fun next() { recordCurrentPhase(); movePhase(_phaseIndex.value + 1) }

    /** 上一段。 */
    fun prev() = movePhase(_phaseIndex.value - 1)

    /** 切到指定段（旧入口保留）。 */
    fun setPhase(i: Int) = movePhase(i)

    private fun movePhase(target: Int) {
        val i = ((target % phases().size) + phases().size) % phases().size
        _phaseIndex.value = i
        applyPhase(i)
    }

    private fun applyPhase(i: Int) {
        val p = phases()[i]
        _totalSec.value = p.min * 60
        _elapsedBeforePauseMs.value = 0
        _runningSinceMs.value = null
        _running.value = false
        persistTimer()
    }

    /** 延长 min 分钟（5 / 10 / 15 / 20）。 */
    fun addMinutes(min: Int) {
        _totalSec.value += min.coerceAtLeast(0) * 60
        persistTimer()
    }

    /** 自定义当前相位时长（分钟）。 */
    fun setCustomDuration(min: Int) {
        _totalSec.value = min.coerceAtLeast(1) * 60
        _elapsedBeforePauseMs.value = 0
        _runningSinceMs.value = null
        persistTimer()
    }

    fun setTimerTaskId(id: String) {
        _taskId.value = id
        persistTimer()
    }

    /** 旧入口：focus <-> break 切换。 */
    fun toggleMode() {
        if (timerMode == "focus") {
            movePhase(0)
        } else {
            val mins = taskById(_taskId.value)?.minutes ?: phases()[1].min
            _phaseIndex.value = 1
            _totalSec.value = mins * 60
            _elapsedBeforePauseMs.value = 0
            _runningSinceMs.value = null
            _running.value = false
            persistTimer()
        }
    }

    /** 驱动脉冲：运行中按真实经过时间判断是否走完；不做每秒自减。internal 供单测拨动后同步。 */
    internal fun tick() {
        if (!_running.value) return
        if (elapsedMs() >= _totalSec.value * 1000L) onFinish()
    }

    private fun onFinish() {
        recordCurrentPhase()
        val nextIdx = (_phaseIndex.value + 1) % phases().size
        val wasRunning = _running.value
        _phaseIndex.value = nextIdx
        _totalSec.value = phases()[nextIdx].min * 60
        _elapsedBeforePauseMs.value = 0
        _runningSinceMs.value = if (wasRunning) now else null
        _running.value = wasRunning
        persistTimer()
    }

    /** 结束当前相位并按实际已过秒数落库：focus / short / long 均写记录；sec<1 不写。 */
    private fun recordCurrentPhase() {
        val elapsedSec = (elapsedMs() / 1000).toInt()
        if (elapsedSec < 1) return
        val phase = phases()[_phaseIndex.value]
        val kind = when (phase.kind) {
            "focus" -> Record.KIND_FOCUS
            "long" -> Record.KIND_LONG
            else -> Record.KIND_SHORT
        }
        val end = now
        val start = end - elapsedSec * 1000L
        addRecord(Record(
            id = newRecordId(),
            kind = kind,
            label = null,
            taskId = if (kind == Record.KIND_FOCUS) _taskId.value.ifEmpty { null } else null,
            startMs = start,
            endMs = end,
            sec = elapsedSec,
        ))
        if (phase.kind == "focus") {
            val i = tasks.indexOfFirst { it.id == _taskId.value }
            if (i >= 0) tasks[i] = tasks[i].copy(segments = tasks[i].segments + 1)
            persistTasks()
        }
    }

    private fun newRecordId(): String = java.util.UUID.randomUUID().toString()
    private fun newTaskId(): String = java.util.UUID.randomUUID().toString()

    // ----- 计时状态持久化 -----
    private fun persistTimer() {
        val since = _runningSinceMs.value ?: 0L
        val s = listOf(
            _phaseIndex.value, _totalSec.value, _elapsedBeforePauseMs.value,
            since, if (_running.value) 1 else 0, _taskId.value,
        ).joinToString("|")
        store.putString("timer", s)
    }

    private fun restoreTimer(snapshot: TimerSnapshot?) {
        val snap = snapshot ?: store.getString("timer")?.let { line ->
            val f = line.split("|", limit = 6)
            if (f.size < 5) return@let null
            TimerSnapshot(
                phaseIndex = f[0].toIntOrNull() ?: 0,
                totalSec = f[1].toIntOrNull() ?: phases()[0].min * 60,
                elapsedBeforePauseMs = f[2].toLongOrNull() ?: 0L,
                runningSinceMs = f[3].toLongOrNull()?.takeIf { it != 0L },
                running = f[4] == "1",
                taskId = f.getOrNull(5).orEmpty(),
            )
        } ?: return
        _phaseIndex.value = snap.phaseIndex.coerceIn(0, phases().size - 1)
        _totalSec.value = snap.totalSec.coerceAtLeast(1)
        _elapsedBeforePauseMs.value = snap.elapsedBeforePauseMs.coerceAtLeast(0L)
        _runningSinceMs.value = snap.runningSinceMs
        _running.value = snap.running
        _taskId.value = snap.taskId
    }

    /** 唯一计时驱动；由 MainActivity 挂载一次，屏幕不得另建循环。 */
    @Composable
    fun TimerDriver() {
        LaunchedEffect(Unit) { while (true) { delay(200); tick() } }
    }

    // ---------- 导航 ----------
    private val _route = mutableStateOf<Route>(
        if (store.getBoolean("onboarded", false)) Route.Dashboard else Route.Onboarding,
    )
    private val _prev = mutableStateOf<Route?>(null)
    /** 后退栈；push 压入，setTab 清空，pop 回退。供转场动画读 [prevRoute]。 */
    private val backStack = mutableStateListOf<Route>()

    val route: Route get() = _route.value
    val prevRoute: Route? get() = _prev.value
    val backStackList: List<Route> get() = backStack.toList()

    fun push(r: Route) { backStack.add(_route.value); _prev.value = _route.value; _route.value = r }
    fun setTab(r: Route) { backStack.clear(); _prev.value = null; _route.value = r }

    fun pop() {
        val t = backTarget(_prev.value, _route.value)
        if (backStack.isNotEmpty()) backStack.removeAt(backStack.size - 1)
        _route.value = t; _prev.value = backPrev(t)
    }

    // ---------- 其它屏幕态 ----------
    private val _sort = mutableStateMapOf<TaskKind, SortMode>()
    init {
        _sort[TaskKind.ALL] = SortMode.MANUAL
        _sort[TaskKind.TODAY] = SortMode.EARLIEST
        _sort[TaskKind.DUE] = SortMode.EARLIEST
    }

    fun sortFor(kind: TaskKind): SortMode = _sort[kind] ?: SortMode.MANUAL
    fun setSort(kind: TaskKind, mode: SortMode) { _sort[kind] = mode }

    private val _onboardStep = mutableStateOf(0)
    val onboardStep: Int get() = _onboardStep.value
    fun setOnboardStep(i: Int) { _onboardStep.value = i }

    /** 引导完成后置 true 并持久化；再次启动不再进引导页。 */
    fun markOnboarded() { store.putBoolean("onboarded", true) }

    // ---------- 活动页弹层（添加活动 / 分享活动） ----------
    private val _actSheet = mutableStateOf(ActSheet.NONE)
    val actSheet: ActSheet get() = _actSheet.value
    fun openActSheet(s: ActSheet) { _actSheet.value = s }
    fun closeActSheet() { _actSheet.value = ActSheet.NONE }

    private val _appIcon = mutableStateOf(initial?.appIcon ?: store.getInt("appIcon", 0))
    val appIcon: Int get() = _appIcon.value
    fun setAppIcon(i: Int) {
        _appIcon.value = i
        store.putInt("appIcon", i)
    }

    // ---------- 未接入入口提示 ----------
    /**
     * 暂未接入功能的提示键（稳定 id，不直接存文案；UI 层把键映射到 string 资源，中英成对）。
     * 原型里没有落地的入口（订阅 / iCloud / 评价等）一律走这里给出明确反馈，禁止静默无反应。
     */
    private val _hint = mutableStateOf<String?>(null)
    val hint: String? get() = _hint.value

    /** 触发一条暂未接入提示；重复点击同一键也会刷新展示。 */
    fun showHint(feature: String) { _hint.value = feature }

    /** 提示行自动消失 / 手动关闭。 */
    fun clearHint() { _hint.value = null }
}

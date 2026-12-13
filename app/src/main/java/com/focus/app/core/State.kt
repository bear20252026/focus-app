package com.focus.app.core

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import java.util.Date

/** 任务模型（DEV_SPEC §4）。 */
data class Task(
    val id: String,
    val title: String,
    val note: String = "",
    val due: String? = null,
    val segments: Int = 0,
    val minutes: Int = 25,
    val done: Boolean = false,
)

/** 专注记录：startMin/endMin 为当日分钟数，sec 为实际秒数。 */
data class Record(val taskId: String, val startMin: Int, val endMin: Int, val sec: Int)

/** 已删除任务（回收站条目）。 */
data class DeletedTask(val id: String, val title: String, val whenLabel: String)

/** 汇总统计。 */
data class Stats(val sessions: Int, val focusMinutes: Int, val focusSec: Int)

/** 排序方式；展示文案由屏幕按资源翻译，状态层只存枚举。 */
enum class SortMode { MANUAL, EARLIEST, LATEST, NAME }

private data class Phase(val kind: String, val min: Int)

/** 全局唯一状态容器；屏幕内不得再建业务状态。 */
class AppState(context: Context) {
    private val prefs = context.getSharedPreferences("focus", Context.MODE_PRIVATE)

    // ---------- 主题 ----------
    private val _themeIndex = mutableStateOf(prefs.getInt("theme", 0).coerceIn(0, Palette.THEMES.size - 1))
    val themeIndex: Int get() = _themeIndex.value
    val palette: Palette get() = Palette.THEMES[_themeIndex.value]

    fun setTheme(i: Int) {
        _themeIndex.value = i.coerceIn(0, Palette.THEMES.size - 1)
        prefs.edit().putInt("theme", _themeIndex.value).apply()
    }

    // ---------- 语言 ----------
    private val _lang = mutableStateOf(LocaleHelper.readSavedLang(context))
    val lang: Lang get() = _lang.value

    fun setLang(l: Lang) {
        _lang.value = l
        prefs.edit().putString("lang", l.name).apply()
    }

    // ---------- 业务数据 ----------
    val tasks = mutableStateListOf<Task>()
    val records = mutableStateListOf<Record>()
    val deleted = mutableStateListOf<DeletedTask>()
    val week = mutableStateListOf(1, 0, 0, 0, 0, 0, 0)
    val goal: Int = 3

    init { restoreTasks() }

    private fun restoreTasks() {
        val saved = prefs.getString("tasks", null)
        if (saved.isNullOrEmpty()) {
            tasks.add(Task(id = "t1", title = "", note = "", due = LocaleHelper.isoDate(Date()), minutes = 25))
            tasks.add(Task(id = "t2", title = "", note = "", due = null, minutes = 25))
            records.add(Record("t1", 719, 721, 105)); deleted.add(DeletedTask("d1", "", ""))
            return
        }
        saved.split("\n").forEach { line ->
            val f = line.split("|")
            if (f.size >= 7) tasks.add(
                Task(f[0], f[1], f[2], f[3].ifEmpty { null }, f[4].toIntOrNull() ?: 0,
                    f[5].toIntOrNull() ?: 25, f[6] == "true"),
            )
        }
    }

    private fun saveTasks() {
        val s = tasks.joinToString("\n") {
            listOf(it.id, it.title, it.note, it.due ?: "", it.segments, it.minutes, it.done).joinToString("|")
        }
        prefs.edit().putString("tasks", s).apply()
    }

    val stats: Stats get() {
        val sec = records.sumOf { it.sec }
        return Stats(records.size, sec / 60, sec)
    }

    fun count(kind: TaskKind): Int {
        val today = LocaleHelper.isoDate(Date())
        return when (kind) {
            TaskKind.ALL -> tasks.size
            TaskKind.TODAY -> tasks.count { !it.done && it.due == today }
            TaskKind.DUE -> tasks.count { val d = it.due; !it.done && d != null && d > today }
            TaskKind.DONE -> tasks.count { it.done }
            TaskKind.DELETED -> deleted.size
        }
    }

    fun taskById(id: String): Task? = tasks.firstOrNull { it.id == id }

    fun addTask(t: Task) { tasks.add(0, t); saveTasks() }

    fun toggleTaskDone(id: String) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) tasks[i] = tasks[i].copy(done = !tasks[i].done)
        saveTasks()
    }

    fun softDeleteTask(id: String) {
        val t = taskById(id) ?: return
        tasks.removeAll { it.id == id }
        deleted.add(DeletedTask(t.id, t.title, ""))
        saveTasks()
    }

    fun clearDeleted() { deleted.clear(); saveTasks() }

    // ---------- 计时引擎（单点，时间戳重算，禁止递减） ----------
    private val PHASES = listOf(
        Phase("break", 5), Phase("focus", 25), Phase("short", 5), Phase("long", 20))
    private val _mode = mutableStateOf("break")
    private val _running = mutableStateOf(false)
    private val _total = mutableStateOf(300)
    private val _left = mutableStateOf(prefs.getInt("timerLeft", 300))
    private val _taskId = mutableStateOf("t1")
    private val _open = mutableStateOf(false)
    private val _phase = mutableStateOf(0)
    private var stamp = 0L

    val timerMode: String get() = _mode.value
    val timerRunning: Boolean get() = _running.value
    val timerTotalSec: Int get() = _total.value
    val timerLeftSec: Int get() = _left.value
    val timerTaskId: String get() = _taskId.value
    val timerOpen: Boolean get() = _open.value
    val timerPhase: Int get() = _phase.value

    fun phaseKind(index: Int): String = PHASES[index % PHASES.size].kind

    fun openTimer() { _open.value = true }
    fun closeTimer() { _open.value = false }

    fun toggleTimer() {
        if (_running.value) {
            val elapsed = ((System.currentTimeMillis() - stamp) / 1000).toInt()
            _left.value = (_total.value - elapsed).coerceAtLeast(0)
            _running.value = false
            persistLeft()
        } else {
            stamp = System.currentTimeMillis()
            _running.value = true
        }
    }

    fun toggleMode() {
        if (_mode.value == "focus") {
            _mode.value = "break"; _total.value = 300; _left.value = 300
        } else {
            val mins = taskById(_taskId.value)?.minutes ?: 25
            _mode.value = "focus"; _total.value = mins * 60; _left.value = _total.value
        }
        _running.value = false
    }

    fun setPhase(i: Int) {
        _phase.value = ((i % PHASES.size) + PHASES.size) % PHASES.size
        applyPhase(_phase.value)
    }

    fun addMinutes(min: Int) {
        _total.value += min * 60
        _left.value += min * 60
    }

    private fun applyPhase(i: Int) {
        val p = PHASES[i]
        _mode.value = if (p.kind == "focus") "focus" else "break"
        _total.value = p.min * 60
        _left.value = _total.value
        _running.value = false
    }

    private fun tick() {
        if (!_running.value) return
        val elapsed = ((System.currentTimeMillis() - stamp) / 1000).toInt()
        val remain = (_total.value - elapsed).coerceAtLeast(0)
        _left.value = remain
        if (remain == 0) onFinish()
    }

    private fun onFinish() {
        if (_mode.value == "focus") {
            val nowMin = Date().let { it.hours * 60 + it.minutes }
            records.add(Record(_taskId.value, nowMin - (_total.value / 60).coerceAtLeast(1), nowMin, _total.value))
            week[0] = week[0] + 1
        }
        setPhase(_phase.value + 1)
    }

    private fun persistLeft() { prefs.edit().putInt("timerLeft", _left.value).apply() }

    /** 唯一计时驱动；由 MainActivity 挂载一次，屏幕不得另建循环。 */
    @Composable
    fun TimerDriver() {
        LaunchedEffect(Unit) {
            while (true) {
                delay(200)
                tick()
            }
        }
    }

    // ---------- 导航 ----------
    private val _route = mutableStateOf<Route>(
        if (prefs.getBoolean("onboarded", false)) Route.Dashboard else Route.Onboarding,
    )
    private val _prev = mutableStateOf<Route?>(null)
    val route: Route get() = _route.value
    val prevRoute: Route? get() = _prev.value

    fun push(r: Route) { _prev.value = _route.value; _route.value = r }
    fun setTab(r: Route) { _prev.value = null; _route.value = r }
    fun pop() {
        val t = backTarget(_prev.value, _route.value)
        _route.value = t
        _prev.value = backPrev(t)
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

    /** 引导完成后置 true 并持久化（键 `onboarded`）；再次启动不再进引导页。 */
    fun markOnboarded() { prefs.edit().putBoolean("onboarded", true).apply() }

    private val _appIcon = mutableStateOf(0)
    val appIcon: Int get() = _appIcon.value
    fun setAppIcon(i: Int) { _appIcon.value = i }
}

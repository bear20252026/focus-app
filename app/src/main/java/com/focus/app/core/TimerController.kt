package com.focus.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 计时控制器：相位 / 剩余时长 / 开始暂停继续跳过重置，时间戳模型。
 *
 * 计时准确性（C3）：只记录 `startedAtMs` + 累计暂停时长，剩余由真实流逝时间重算，
 * 不靠 `Handler.postDelayed` 递减——切后台 / 锁屏不会停；暂停再继续按累计值校准，不重置。
 */
class TimerController(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val activities: ActivityRepository,
    private val tasks: TaskRepository,
    private val store: Store,
    private val codec: JsonCodec = KotlinJsonCodec,
    snapshot: TimerSnapshot? = null,
) {
    // 计时引擎状态（声明在 restore 之前，保证 restore 可读可写）。
    private var _phaseIndex by mutableStateOf(0)
    private var _totalSec by mutableStateOf(phases()[0].min * 60)
    private var _elapsedBeforePauseMs by mutableStateOf(0L)
    private var _runningSinceMs by mutableStateOf<Long?>(null)
    private var _running by mutableStateOf(false)
    private var _taskId by mutableStateOf("")
    private var _open by mutableStateOf(false)

    /**
     * 可观察脉冲计数：[tick] 每次驱动都自增并写状态。
     * 运行中剩余时长由时间戳重算、本身不写状态；界面读 [timerLeftSec] 时订阅本计数，
     * 脉冲到达即触发重组，胶囊时间 / 圆环 / 相位点随之刷新（否则 200ms 脉冲不产生可观察变化，界面静止）。
     */
    private var _tick by mutableLongStateOf(0L)

    init {
        restoreTimer(snapshot)
    }

    /** 计时阶段定义：短休 / Focus / 短休 / 长休；休息时长来自设置项。 */
    private fun phases(): List<PhaseDef> = listOf(
        PhaseDef("break", settings.shortBreakMin),
        PhaseDef("focus", 25),
        PhaseDef("short", settings.shortBreakMin),
        PhaseDef("long", settings.longBreakMin),
    )

    private data class PhaseDef(val kind: String, val min: Int)

    // ---------- 只读状态 ----------
    val timerPhase: Int get() = _phaseIndex
    val timerTotalSec: Int get() = _totalSec

    /** 脉冲计数（对外只读）：每次 [tick] 自增，供界面订阅驱动重组。 */
    val timerTick: Long get() = _tick

    val timerLeftSec: Int get() {
        // 读一次 _tick 建立状态订阅：剩余时长虽由时间戳现算，但脉冲到达要能唤醒重组。
        _tick
        return (timerTotalSec - elapsedMs() / 1000).toInt().coerceAtLeast(0)
    }
    val timerRunning: Boolean get() = _running
    val timerTaskId: String get() = _taskId
    val timerOpen: Boolean get() = _open
    val timerMode: String get() = if (phases()[_phaseIndex].kind == "focus") "focus" else "break"

    /** 进度比例：1 - left/total，圆环与胶囊共用。 */
    val timerProgress: Float
        get() {
            val total = _totalSec.coerceAtLeast(1)
            return (1 - timerLeftSec.toFloat() / total).coerceIn(0f, 1f)
        }

    /** 已进行毫秒：暂停前累计 + 运行中从时间戳推导；后台回来按真实流逝校准。 */
    private fun elapsedMs(): Long {
        val since = _runningSinceMs ?: return _elapsedBeforePauseMs
        val extra = (clock.nowMs() - since).coerceAtLeast(0L)
        return _elapsedBeforePauseMs + extra
    }

    fun phaseKind(index: Int): String =
        phases()[((index % phases().size) + phases().size) % phases().size].kind

    // ---------- 操作 ----------
    fun openTimer() { _open = true }

    fun closeTimer() {
        // 提前结束同样按实际已过秒数落库（sec<1 内部跳过），再关闭面板。
        recordCurrentPhase()
        _open = false
    }

    /** 暂停 / 继续。 */
    fun toggleTimer() {
        if (_running) {
            _elapsedBeforePauseMs = elapsedMs()
            _runningSinceMs = null
            _running = false
        } else {
            _runningSinceMs = clock.nowMs()
            _running = true
        }
        persistTimer()
    }

    /** 下一段（跳过当前相位：按实际已过秒数落库后再切换）。 */
    fun next() { recordCurrentPhase(); movePhase(_phaseIndex + 1) }

    /** 上一段。 */
    fun prev() = movePhase(_phaseIndex - 1)

    /** 切到指定段（旧入口保留）。 */
    fun setPhase(i: Int) = movePhase(i)

    private fun movePhase(target: Int) {
        val i = ((target % phases().size) + phases().size) % phases().size
        _phaseIndex = i
        applyPhase(i)
    }

    private fun applyPhase(i: Int) {
        val p = phases()[i]
        _totalSec = p.min * 60
        _elapsedBeforePauseMs = 0
        _runningSinceMs = null
        _running = false
        persistTimer()
    }

    /** 延长 min 分钟（5 / 10 / 15 / 20）。 */
    fun addMinutes(min: Int) {
        _totalSec += min.coerceAtLeast(0) * 60
        persistTimer()
    }

    /** 自定义当前相位时长（分钟）。 */
    fun setCustomDuration(min: Int) {
        _totalSec = min.coerceAtLeast(1) * 60
        _elapsedBeforePauseMs = 0
        _runningSinceMs = null
        persistTimer()
    }

    fun setTimerTaskId(id: String) {
        _taskId = id
        persistTimer()
    }

    /** 旧入口：focus <-> break 切换。 */
    fun toggleMode() {
        if (timerMode == "focus") {
            movePhase(0)
        } else {
            val mins = tasks.taskById(_taskId)?.minutes ?: phases()[1].min
            _phaseIndex = 1
            _totalSec = mins * 60
            _elapsedBeforePauseMs = 0
            _runningSinceMs = null
            _running = false
            persistTimer()
        }
    }

    /** 驱动脉冲：运行中按真实经过时间判断是否走完；不做每秒自减。internal 供单测拨动后同步。 */
    internal fun tick() {
        // 每脉冲写一次可观察计数：即便暂停态也保持计数新鲜，唤醒订阅了计时值的界面重组。
        _tick += 1
        if (!_running) return
        if (elapsedMs() >= _totalSec * 1000L) onFinish()
    }

    private fun onFinish() {
        recordCurrentPhase()
        val nextIdx = (_phaseIndex + 1) % phases().size
        val wasRunning = _running
        _phaseIndex = nextIdx
        _totalSec = phases()[nextIdx].min * 60
        _elapsedBeforePauseMs = 0
        _runningSinceMs = if (wasRunning) clock.nowMs() else null
        _running = wasRunning
        persistTimer()
    }

    /** 结束当前相位并按实际已过秒数落库：focus / short / long 均写记录；sec<1 不写。 */
    private fun recordCurrentPhase() {
        val elapsedSec = (elapsedMs() / 1000).toInt()
        if (elapsedSec < 1) return
        val phase = phases()[_phaseIndex]
        val kind = when (phase.kind) {
            "focus" -> Record.KIND_FOCUS
            "long" -> Record.KIND_LONG
            else -> Record.KIND_SHORT
        }
        val end = clock.nowMs()
        val start = end - elapsedSec * 1000L
        activities.addRecord(Record(
            id = java.util.UUID.randomUUID().toString(),
            kind = kind,
            label = null,
            taskId = if (kind == Record.KIND_FOCUS) _taskId.ifEmpty { null } else null,
            startMs = start,
            endMs = end,
            sec = elapsedSec,
        ))
        if (phase.kind == "focus") {
            tasks.bumpSegments(_taskId)
        }
    }

    // ---------- 计时快照持久化（v3 JSON；旧 `|` 文本迁移） ----------
    private fun persistTimer() {
        val obj: JsonObj = mapOf(
            "phaseIndex" to _phaseIndex,
            "totalSec" to _totalSec,
            "elapsedBeforePauseMs" to _elapsedBeforePauseMs,
            "runningSinceMs" to _runningSinceMs,
            "running" to _running,
            "taskId" to _taskId,
        )
        store.putString("timer", codec.encodeObject(obj))
    }

    private fun restoreTimer(snapshot: TimerSnapshot?) {
        val snap = snapshot ?: store.getString("timer")?.let { line ->
            runCatching { codec.decodeObject(line) }.getOrNull()?.let { obj ->
                TimerSnapshot(
                    phaseIndex = (obj["phaseIndex"] as? Number)?.toInt() ?: 0,
                    totalSec = (obj["totalSec"] as? Number)?.toInt() ?: phases()[0].min * 60,
                    elapsedBeforePauseMs = (obj["elapsedBeforePauseMs"] as? Number)?.toLong() ?: 0L,
                    runningSinceMs = (obj["runningSinceMs"] as? Number)?.toLong(),
                    running = obj["running"] as? Boolean ?: false,
                    taskId = (obj["taskId"] as? String).orEmpty(),
                )
            } ?: decodeLegacyTimer(line)
        } ?: return
        _phaseIndex = snap.phaseIndex.coerceIn(0, phases().size - 1)
        _totalSec = snap.totalSec.coerceAtLeast(1)
        _elapsedBeforePauseMs = snap.elapsedBeforePauseMs.coerceAtLeast(0L)
        _runningSinceMs = snap.runningSinceMs
        _running = snap.running
        _taskId = snap.taskId
    }

    /** 旧 v1/v2 计时快照：`phaseIndex|totalSec|elapsedBeforePauseMs|runningSinceMs|running|taskId`。 */
    private fun decodeLegacyTimer(line: String): TimerSnapshot? {
        val f = line.split("|", limit = 6)
        if (f.size < 5) return null
        return TimerSnapshot(
            phaseIndex = f[0].toIntOrNull() ?: 0,
            totalSec = f[1].toIntOrNull() ?: phases()[0].min * 60,
            elapsedBeforePauseMs = f[2].toLongOrNull() ?: 0L,
            runningSinceMs = f[3].toLongOrNull()?.takeIf { it != 0L },
            running = f[4] == "1",
            taskId = f.getOrNull(5).orEmpty(),
        )
    }
}

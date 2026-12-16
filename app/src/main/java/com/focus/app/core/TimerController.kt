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

    /**
     * 上一次对外暴露的整秒剩余值（R18 节流）：只有整秒变化 / 阶段切换 / 显式操作才推进 [_tick]，
     * 暂停态与同一秒内的 5 次 200ms 脉冲不再写状态（避免整条底栏 + 玻璃每秒被强制重组 5 次）。
     */
    private var lastReportedSec: Int = -1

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
        // 读一次 _tick 建立状态订阅：剩余时长虽由时间戳现算，但整秒跳变要能唤醒重组。
        _tick
        return currentLeftSec()
    }

    /** 当前剩余整秒（纯计算，不建立状态订阅）。 */
    private fun currentLeftSec(): Int =
        (_totalSec - elapsedMs() / 1000).toInt().coerceAtLeast(0)

    /** 任何显式改时长 / 暂停继续 / 切段操作后同步：刷新整秒基线并写一次可观察脉冲。 */
    private fun syncReported() {
        lastReportedSec = currentLeftSec()
        _tick += 1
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

    /** 收起全屏面板：仅切 UI 可见性，不结算、不落库（反复开关面板不得刷出重复记录）。 */
    fun closeTimer() {
        _open = false
    }

    /** 显式「提前结束当前阶段」：按实际已过秒数落库，随后归零并暂停，防止重复记账。 */
    fun finishEarly() {
        recordCurrentPhase()
        val i = _phaseIndex
        _phaseIndex = i
        _totalSec = phases()[i].min * 60
        _elapsedBeforePauseMs = 0L
        _runningSinceMs = null
        _running = false
        persistTimer()
        syncReported()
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
        syncReported()
    }

    /**
     * 下一段（跳过当前相位）：口径定版——先按实际已过秒数落当前段，再切到下一相位。
     * 已过时长必须记账，不得静默丢弃；sec<1 时 [recordCurrentPhase] 不写记录。
     */
    fun next() { recordCurrentPhase(); movePhase(_phaseIndex + 1) }

    /**
     * 上一段：**不落库**，直接回退切段。当前段尚未完成，已累计时长丢弃，不产生新记录；
     * 与 [next] / [setPhase] 的「显式切段先记账」口径区分开。
     */
    fun prev() = movePhase(_phaseIndex - 1)

    /**
     * 切到指定段（旧入口保留）：口径与 [next] 一致——先按实际已过秒数落当前段，再切到目标段；
     * 显式切段视同跳过当前相位，已过时长记账。
     */
    fun setPhase(i: Int) { recordCurrentPhase(); movePhase(i) }

    /** 纯切段：只换相位索引并复位运行态，本身不写记录；记账由调用方在切段前显式完成。 */
    private fun movePhase(target: Int) {
        val i = ((target % phases().size) + phases().size) % phases().size
        _phaseIndex = i
        applyPhase(i)
    }

    private fun applyPhase(i: Int) {
        val p = phases()[i]
        _totalSec = p.min * 60
        resetRuntime()
    }

    /** 相位运行态归零：累计暂停时长 / 运行锚点 / 运行标志复位并落库、刷新脉冲；不动 _totalSec。 */
    private fun resetRuntime() {
        _elapsedBeforePauseMs = 0
        _runningSinceMs = null
        _running = false
        persistTimer()
        syncReported()
    }

    /** 延长 min 分钟（5 / 10 / 15 / 20）。 */
    fun addMinutes(min: Int) {
        _totalSec += min.coerceAtLeast(0) * 60
        persistTimer()
        syncReported()
    }

    /**
     * 自定义当前相位时长（分钟）。
     * 运行中改时长必须同步重置运行起点：否则 _running=true 而 _runningSinceMs=null，
     * elapsedMs() 恒为 0，倒计时卡死（R18 修复）。
     */
    fun setCustomDuration(min: Int) {
        _totalSec = min.coerceAtLeast(1) * 60
        _elapsedBeforePauseMs = 0
        _runningSinceMs = if (_running) clock.nowMs() else null
        persistTimer()
        syncReported()
    }

    fun setTimerTaskId(id: String) {
        _taskId = id
        persistTimer()
    }

    /**
     * 旧入口：focus <-> break 切换。
     * 运行态复位统一走 [resetRuntime]，与 [applyPhase] / [movePhase] 保持同一套字段语义，不再手工拼装。
     */
    fun toggleMode() {
        if (timerMode == "focus") {
            movePhase(0)
        } else {
            val mins = tasks.taskById(_taskId)?.minutes ?: phases()[1].min
            _phaseIndex = 1
            _totalSec = mins * 60
            resetRuntime()
        }
    }

    /**
     * 驱动脉冲（每 200ms）：不做每秒自减。暂停态直接返回、不写任何状态；
     * 运行中仅在剩余整秒值真正变化时才推进 [_tick]（每秒最多 1 次重组），走完则结算并切段。
     */
    internal fun tick() {
        if (!_running) return
        if (elapsedMs() >= _totalSec * 1000L) {
            onFinish()
            return
        }
        val left = currentLeftSec()
        if (left != lastReportedSec) {
            lastReportedSec = left
            _tick += 1
        }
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
        syncReported()
    }

    /** 结束当前相位并按实际已过秒数落库：focus / short / long 均写记录；sec<1 不写。 */
    private fun recordCurrentPhase() {
        // R19-P1：杀进程 / 跨夜长间隔恢复时，落库秒数封顶到相位总时长，避免超长记录污染统计。
        val elapsedSec = (elapsedMs() / 1000).toInt().coerceAtMost(_totalSec)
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
        // R19-P1：running 与 runningSinceMs 互斥——未运行时不写运行锚点，避免恢复后假活。
        val since = if (_running) _runningSinceMs else null
        val obj: JsonObj = mapOf(
            "phaseIndex" to _phaseIndex,
            "totalSec" to _totalSec,
            "elapsedBeforePauseMs" to _elapsedBeforePauseMs,
            "runningSinceMs" to since,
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
        // R19-P1：快照一致性归一 + 与墙钟对账。
        var running = snap.running
        var since = snap.runningSinceMs
        // 累计暂停时长先封顶到相位总时长，异常值（损坏快照 / 旧版本越界）不落入记录。
        var elapsed = snap.elapsedBeforePauseMs.coerceIn(0L, _totalSec * 1000L)
        if (running && since == null) {
            // running=true 但锚点缺失：无法按时间戳模型继续跑，降级为暂停，保留已累计值。
            running = false
        }
        if (running) {
            val anchor = since
            if (anchor != null) {
                val extra = (clock.nowMs() - anchor).coerceAtLeast(0L)
                if (elapsed + extra >= _totalSec * 1000L) {
                    // 恢复时已跑满相位：超出部分不计入记录；记满总时长后挂起，避免假活 / 超长落库。
                    elapsed = _totalSec * 1000L
                    running = false
                    since = null
                }
            }
        }
        _elapsedBeforePauseMs = elapsed
        _runningSinceMs = since
        _running = running
        _taskId = snap.taskId
        lastReportedSec = currentLeftSec()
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

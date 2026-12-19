package com.focus.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

/**
 * 自然走完一段相位后对外暴露的完成事件（仅 [TimerController.onFinish] 触发；
 * 手动 prev/next/setPhase/reset/提前结束都不产生完成事件）。
 */
data class PhaseCompletion(
    val completedPhase: Int,
    val completedKind: String,
    val nextPhase: Int,
    val nextKind: String,
    val seq: Long,
)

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
    // 相位索引：0=break, 1=focus, 2=short, 3=long（与既有相位表 / 通知文案映射保持一致）。
    private companion object {
        const val FOCUS_PHASE_INDEX = 1
        const val DEFAULT_FOCUS_MIN = 25
        const val MAX_FOCUS_MIN = 180
        const val TAG = "TimerController"
    }

    // 计时引擎状态（声明在 restore 之前，保证 restore 可读可写）。
    private var _phaseIndex by mutableStateOf(FOCUS_PHASE_INDEX)
    private var _totalSec by mutableStateOf(DEFAULT_FOCUS_MIN * 60)
    private var _elapsedBeforePauseMs by mutableStateOf(0L)
    private var _runningSinceMs by mutableStateOf<Long?>(null)
    private var _running by mutableStateOf(false)
    private var _taskId by mutableStateOf("")
    private var _open by mutableStateOf(false)

    /** 当前相位首次进入运行态的时间戳（暂停间隔不计入；落库起止以时间戳模型为准）。 */
    private var _firstStartedMs: Long? = null

    /**
     * 可观察脉冲计数：[tick] 每次驱动都自增并写状态。
     * 运行中剩余时长由时间戳模型重算、本身不写状态；界面读 [timerLeftSec] 时订阅本计数，
     * 脉冲到达即触发重组，胶囊时间 / 圆环 / 相位点随之刷新（否则 200ms 脉冲不产生可观察变化，界面静止）。
     */
    private var _tick by mutableLongStateOf(0L)

    /**
     * 上一次对外暴露的整秒剩余值（R18 节流）：只有整秒变化 / 阶段切换 / 显式操作才推进 [_tick]，
     * 暂停态与同一秒内的 5 次 200ms 脉冲不再写状态（避免整条底栏 + 玻璃每秒被强制重组 5 次）。
     */
    private var lastReportedSec: Int = -1

    // 完成事件：自然走完一段后置位，由服务侧一次性取走播报。
    private var _completion: PhaseCompletion? = null
    private var _completionSeq by mutableLongStateOf(0L)

    init {
        restoreTimer(snapshot)
    }

    /** 计时阶段定义：break / Focus / 短休 / 长休；休息时长来自设置项，Focus 时长取绑定任务分钟。 */
    private fun phases(): List<PhaseDef> = listOf(
        PhaseDef("break", settings.shortBreakMin),
        PhaseDef("focus", focusMinutes()),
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

    // ---------- 完成事件 ----------

    /** 最近一次自然完成事件的相位（无则 null）；供回归测试锁定播报口径。 */
    val lastCompletedPhase: Int? get() = _completion?.completedPhase

    /** 完成事件单调序号；取走事件后用于判断是否为新事件。 */
    val lastCompletedSeq: Long get() = _completionSeq

    /** 取走最近一次自然完成事件（一次性）；无新事件返回 null。 */
    fun pollCompletion(): PhaseCompletion? {
        val e = _completion ?: return null
        _completion = null
        return e
    }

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
        _totalSec = phases()[i].min * 60
        _elapsedBeforePauseMs = 0L
        _runningSinceMs = null
        _firstStartedMs = null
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
            if (_firstStartedMs == null) _firstStartedMs = clock.nowMs()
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
        _firstStartedMs = null
        _running = false
        persistTimer()
        syncReported()
    }

    /** 延长 min 分钟（5 / 10 / 15 / 20）；上界 180 分钟，防止 min*60 在 Int 内溢出。 */
    fun addMinutes(min: Int) {
        val add = min.coerceIn(0, MAX_FOCUS_MIN) * 60
        _totalSec = (_totalSec + add).coerceAtMost(MAX_FOCUS_MIN * 60)
        persistTimer()
        syncReported()
    }

    /**
     * 自定义当前相位时长（分钟）。
     * 运行中改时长必须同步重置运行起点：否则 _running=true 而 _runningSinceMs=null，
     * elapsedMs() 恒为 0，倒计时卡死（R18 修复）。上界 180 分钟防 Int 溢出。
     */
    fun setCustomDuration(min: Int) {
        _totalSec = min.coerceIn(1, MAX_FOCUS_MIN) * 60
        _elapsedBeforePauseMs = 0
        _runningSinceMs = if (_running) clock.nowMs() else null
        _firstStartedMs = if (_running) clock.nowMs() else null
        persistTimer()
        syncReported()
    }

    /**
     * 绑定任务 id；软删 / 不存在的任务不留悬空 id：传入空串清空，任务不存在时同样清空。
     */
    fun setTimerTaskId(id: String) {
        val clean = id.ifBlank { "" }
        val exists = clean.isEmpty() || tasks.taskById(clean) != null
        _taskId = if (exists) clean else ""
        persistTimer()
    }

    /**
     * 旧入口：focus <-> break 切换。
     * 运行态复位统一走 [resetRuntime]，与 [applyPhase] / [movePhase] 保持同一套字段语义，不再手工拼装。
     * Focus 时长统一取 [focusMinutes()]（绑定任务分钟，缺省 25，钳制 1..180）。
     */
    fun toggleMode() {
        if (timerMode == "focus") {
            movePhase(0)
        } else {
            _phaseIndex = FOCUS_PHASE_INDEX
            _totalSec = focusMinutes() * 60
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
        val completedIdx = _phaseIndex
        val completedKind = phases()[completedIdx].kind
        // 先落当前段；记录被拒绝（重叠 / 非法）时不 bump 任务段数。
        recordCurrentPhase()
        val nextIdx = (_phaseIndex + 1) % phases().size
        val wasRunning = _running
        _phaseIndex = nextIdx
        _totalSec = phases()[nextIdx].min * 60
        _elapsedBeforePauseMs = 0
        _runningSinceMs = if (wasRunning) clock.nowMs() else null
        _firstStartedMs = if (wasRunning) clock.nowMs() else null
        _running = wasRunning
        _completionSeq += 1
        _completion = PhaseCompletion(
            completedPhase = completedIdx,
            completedKind = completedKind,
            nextPhase = nextIdx,
            nextKind = phases()[nextIdx].kind,
            seq = _completionSeq,
        )
        persistTimer()
        syncReported()
    }

    /**
     * 结束当前相位并按实际已过秒数落库：focus / short / long 均写记录；sec<1 不写。
     * @return 写入闸门结果；只有 [RecordResult.Accepted] 才允许 bump 任务段数。
     */
    private fun recordCurrentPhase(): RecordResult {
        // R19-P1：杀进程 / 跨夜长间隔恢复时，落库秒数封顶到相位总时长，避免超长记录污染统计。
        val elapsedSec = (elapsedMs() / 1000).toInt().coerceAtMost(_totalSec)
        if (elapsedSec < 1) return RecordResult.Rejected(RecordGateReason.INVALID)
        val phase = phases()[_phaseIndex]
        val kind = when (phase.kind) {
            "focus" -> Record.KIND_FOCUS
            "long" -> Record.KIND_LONG
            else -> Record.KIND_SHORT
        }
        val end = clock.nowMs()
        // 起止以时间戳模型为准：结束时刻减实际已过毫秒；暂停间隔已被 elapsedMs 排除，不造成假重叠。
        val start = end - elapsedSec * 1000L
        val result = activities.addRecord(Record(
            id = UUID.randomUUID().toString(),
            kind = kind,
            label = null,
            taskId = if (kind == Record.KIND_FOCUS) _taskId.ifEmpty { null } else null,
            startMs = start,
            endMs = end,
            sec = elapsedSec,
        ))
        if (result == RecordResult.Accepted && phase.kind == "focus") {
            tasks.bumpSegments(_taskId)
        }
        return result
    }

    /**
     * 绑定任务的 Focus 时长（分钟）：任务分钟缺省 25，钳制 1..[MAX_FOCUS_MIN]，
     * 所有切段 / 完成 / 模式切换口径统一走这里。
     */
    private fun focusMinutes(): Int =
        (tasks.taskById(_taskId)?.minutes ?: DEFAULT_FOCUS_MIN).coerceIn(1, MAX_FOCUS_MIN)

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
            val decoded = runCatching { codec.decodeObject(line) }.getOrNull()
            if (decoded == null && line.isNotBlank()) {
                WarnLog.w(TAG, "corrupt timer snapshot, falling back to legacy: $line")
            }
            decoded?.let { obj ->
                TimerSnapshot(
                    phaseIndex = (obj["phaseIndex"] as? Number)?.toInt() ?: FOCUS_PHASE_INDEX,
                    totalSec = (obj["totalSec"] as? Number)?.toInt() ?: phases()[FOCUS_PHASE_INDEX].min * 60,
                    elapsedBeforePauseMs = (obj["elapsedBeforePauseMs"] as? Number)?.toLong() ?: 0L,
                    runningSinceMs = (obj["runningSinceMs"] as? Number)?.toLong(),
                    running = obj["running"] as? Boolean ?: false,
                    taskId = (obj["taskId"] as? String).orEmpty(),
                )
            } ?: decodeLegacyTimer(line)
        } ?: return
        _phaseIndex = snap.phaseIndex.coerceIn(0, phases().size - 1)
        _totalSec = snap.totalSec.coerceAtLeast(1)
        // 先恢复绑定任务，供死亡期间跑完的补记记录携带 taskId 并 bump 段数。
        _taskId = snap.taskId
        // R19-P1：快照一致性归一 + 与墙钟对账。
        var running = snap.running
        var since = snap.runningSinceMs
        // 累计暂停时长先封顶到相位总时长，异常值（损坏快照 / 旧版本越界）不落入记录。
        var elapsed = snap.elapsedBeforePauseMs.coerceIn(0L, _totalSec * 1000L)
        if (running && since == null) {
            // running=true 但锚点缺失：无法按时间戳模型继续跑，降级为暂停，保留已累计值。
            running = false
        }
        if (running && since != null) {
            val extra = (clock.nowMs() - since).coerceAtLeast(0L)
            if (elapsed + extra >= _totalSec * 1000L) {
                // 恢复时相位已在死亡期间跑完：按锚点 + 总时长算出真实完成时刻，补记一次；
                // 仅在记录 Accepted 时 bump 段数；随后落到下一相位并挂起，避免假活 / 超长落库。
                val completedPhase = _phaseIndex
                val endMs = since + _totalSec * 1000L
                val startMs = endMs - _totalSec * 1000L
                recordRestoredCompletion(completedPhase, startMs, endMs)
                val nextIdx = (_phaseIndex + 1) % phases().size
                _phaseIndex = nextIdx
                _totalSec = phases()[nextIdx].min * 60
                elapsed = 0L
                running = false
                since = null
                _firstStartedMs = null
            }
        }
        _elapsedBeforePauseMs = elapsed
        _runningSinceMs = since
        _running = running
        lastReportedSec = currentLeftSec()
        persistTimer()
    }

    /** 进程死亡后恢复：把已跑完的相位补记一次；拒绝（重叠 / 非法）不 bump 任务段数。 */
    private fun recordRestoredCompletion(phaseIndex: Int, startMs: Long, endMs: Long) {
        val phase = phases()[phaseIndex]
        val kind = when (phase.kind) {
            "focus" -> Record.KIND_FOCUS
            "long" -> Record.KIND_LONG
            else -> Record.KIND_SHORT
        }
        val sec = _totalSec
        val result = activities.addRecord(Record(
            id = UUID.randomUUID().toString(),
            kind = kind,
            label = null,
            taskId = if (kind == Record.KIND_FOCUS) _taskId.ifEmpty { null } else null,
            startMs = startMs,
            endMs = endMs,
            sec = sec,
        ))
        if (result == RecordResult.Accepted && phase.kind == "focus") {
            tasks.bumpSegments(_taskId)
        }
    }

    /** 旧 v1/v2 计时快照：`phaseIndex|totalSec|elapsedBeforePauseMs|runningSinceMs|running|taskId`。 */
    private fun decodeLegacyTimer(line: String): TimerSnapshot? {
        val f = line.split("|", limit = 6)
        if (f.size < 5) return null
        return TimerSnapshot(
            phaseIndex = f[0].toIntOrNull() ?: FOCUS_PHASE_INDEX,
            totalSec = f[1].toIntOrNull() ?: phases()[FOCUS_PHASE_INDEX].min * 60,
            elapsedBeforePauseMs = f[2].toLongOrNull() ?: 0L,
            runningSinceMs = f[3].toLongOrNull()?.takeIf { it != 0L },
            running = f[4] == "1",
            taskId = f.getOrNull(5).orEmpty(),
        )
    }
}

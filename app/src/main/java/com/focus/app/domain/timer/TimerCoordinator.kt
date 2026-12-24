package com.focus.app.domain.timer

import com.focus.app.domain.clock.Clock
import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.Task
import com.focus.app.domain.model.RecordResult
import com.focus.app.domain.repository.ActivityRepository
import com.focus.app.domain.repository.SettingsRepository
import com.focus.app.domain.repository.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import java.util.UUID

/**
 * 进程级计时协调器：相位 / 剩余时长 / 开始暂停 / 切段 / 延长 / 任务绑定的唯一引擎。
 *
 * 所有权（#13 §1.4 / §4.3）：由 `FocusApplication` 持有的 `AppContainer` 构造并持有，
 * MainActivity / ViewModel / TimerService 都只读本协调器，不再自建第二份计时实例。
 *
 * 计时准确性（C3）：只记录 `startedAtMs` + 累计暂停时长，剩余由真实流逝时间重算，
 * 不靠 `Handler.postDelayed` 递减——切后台 / 锁屏不会停；暂停再继续按累计值校准，不重置。
 *
 * 领域纯度（#13 §1.3）：本文件不引用 Android 框架或 Compose 状态类型；
 * 对外状态只暴露 Kotlin `StateFlow` / `SharedFlow` 与不可变数据类。检查点经
 * [TimerCheckpointStore] 契约持久化，不直接持有文件存储 / JSON 编解码。
 *
 * @param scope 进程级协程作用域；内部节拍器在其上运行
 * @param clock 唯一时间源（领域 Clock）
 * @param settings 领域设置仓库（`settings` StateFlow 同步读休息时长）
 * @param tasks 领域任务仓库（绑定任务分钟数 / 段数累加）
 * @param activities 领域活动记录仓库（相位落库经 `addValidated` 闸门）
 * @param checkpoint 检查点持久化契约（生产为 DataStore 后端，测试为内存实现）
 * @param tickerEnabled 是否启动内部节拍协程；纯引擎单测可关闭，由测试直接驱动 [step]
 */
class TimerCoordinator(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val tasks: TaskRepository,
    private val activities: ActivityRepository,
    private val checkpoint: TimerCheckpointStore,
    private val tickerEnabled: Boolean = true,
) {
    private companion object {
        const val FOCUS_PHASE_INDEX = 1
        const val DEFAULT_FOCUS_MIN = 25
        const val MAX_FOCUS_MIN = 180
        const val TICK_MS = 200L
        const val TAG = "TimerCoordinator"
    }

    // ---------- 引擎内部状态 ----------

    private var phaseIndex = FOCUS_PHASE_INDEX
    private var totalSec = DEFAULT_FOCUS_MIN * 60
    private var elapsedBeforePauseMs = 0L
    private var runningSinceMs: Long? = null
    private var running = false
    private var taskId = ""
    private var open = false
    private var firstStartedMs: Long? = null
    private var lastReportedSec = -1

    /** 可观察脉冲计数：每次状态推进自增，供 UI 叶子节点订阅重组。 */
    private var tickCounter = 0L

    /** 一次性自然完成事件（兼容门面 poll 取走口径）；同时流向 [completions]。 */
    private var pendingCompletion: PhaseCompletion? = null
    private var completionSeq = 0L

    private var restored = false

    /** 活动任务纯 Kotlin 快照缓存（Flow 回灌，@Volatile 跨线程可见；非 Compose Snapshot）。 */
    @Volatile
    private var activeTasksCache: List<Task> = emptyList()

    // ---------- 对外可观察状态 ----------
    // 注意：状态流初始化在引擎字段之后，buildSnapshot 读取的相位 / 任务字段均已就绪。

    private val _state = MutableStateFlow(buildSnapshot())
    val state: StateFlow<TimerSnapshot> = _state.asStateFlow()

    private val _completions = MutableSharedFlow<PhaseCompletion>(extraBufferCapacity = 4)
    val completions: SharedFlow<PhaseCompletion> = _completions.asSharedFlow()

    init {
        scope.launch { tasks.observeActiveTasks().collect { activeTasksCache = it } }
        if (tickerEnabled) startTicker()
        scope.launch { restoreFromCheckpoint() }
    }

    // ---------- 相位定义 ----------

    private data class PhaseDef(val kind: String, val min: Int)

    /** 计时阶段定义：break / Focus / 短休 / 长休；休息时长来自设置项，Focus 时长取绑定任务分钟。 */
    private fun phases(): List<PhaseDef> = listOf(
        PhaseDef("break", settings.settings.value.shortBreakMin),
        PhaseDef("focus", focusMinutes()),
        PhaseDef("short", settings.settings.value.shortBreakMin),
        PhaseDef("long", settings.settings.value.longBreakMin),
    )

    /** 绑定任务的 Focus 时长（分钟）：任务分钟缺省 25，钳制 1..[MAX_FOCUS_MIN]。 */
    private fun focusMinutes(): Int =
        (activeTasksCache.firstOrNull { it.id == taskId }?.minutes ?: DEFAULT_FOCUS_MIN)
            .coerceIn(1, MAX_FOCUS_MIN)

    fun phaseKind(index: Int): String =
        phases()[((index % phases().size) + phases().size) % phases().size].kind

    // ---------- 状态计算 ----------

    /** 已进行毫秒：暂停前累计 + 运行中从时间戳推导；后台回来按真实流逝校准。 */
    private fun elapsedMs(): Long {
        val since = runningSinceMs ?: return elapsedBeforePauseMs
        val extra = (clock.nowMs() - since).coerceAtLeast(0L)
        return elapsedBeforePauseMs + extra
    }

    /** 当前剩余整秒（纯计算，不建立状态订阅）。 */
    private fun currentLeftSec(): Int =
        (totalSec - elapsedMs() / 1000).toInt().coerceAtLeast(0)

    /** 实时剩余整秒：不经快照缓存，按当前时钟现算（门面 / 测试在两次脉冲之间读取也拿到最新值）。 */
    fun liveLeftSec(): Int = currentLeftSec()

    /** 实时进度：按当前时钟现算，不读取上次脉冲冻结的快照。 */
    fun liveProgress(): Float {
        val total = totalSec.coerceAtLeast(1)
        return (1 - currentLeftSec().toFloat() / total).coerceIn(0f, 1f)
    }

    private fun buildSnapshot(): TimerSnapshot {
        val total = totalSec.coerceAtLeast(1)
        val left = currentLeftSec()
        val progress = (1 - left.toFloat() / total).coerceIn(0f, 1f)
        return TimerSnapshot(
            phaseIndex = phaseIndex,
            phaseKind = PhaseKind.fromKind(phases().getOrElse(phaseIndex) { phases().first() }.kind),
            mode = TimerMode.POMODORO,
            totalSec = totalSec,
            leftSec = left,
            progress = progress,
            running = running,
            linkedTaskId = taskId.ifEmpty { null },
        )
    }

    /** 任何显式改时长 / 暂停继续 / 切段操作后同步：刷新整秒基线并写一次可观察脉冲。 */
    private fun syncReported() {
        lastReportedSec = currentLeftSec()
        tickCounter += 1
        emitSnapshot()
    }

    private fun emitSnapshot() {
        _state.value = buildSnapshot()
    }

    // ---------- 恢复 ----------

    /**
     * 幂等恢复：安全地在 `FocusApplication`、`MainActivity` 或 TimerService START_STICKY 重建时调用。
     * 重复调用不重复补记、不重置已恢复状态。
     */
    suspend fun ensureRestored() {
        if (restored) return
        restored = true
        restoreFromCheckpoint()
    }

    private suspend fun restoreFromCheckpoint() {
        restored = true
        val raw = runCatching { checkpoint.loadCheckpoint() }.getOrNull()
        restoreTimer(raw)
    }

    private suspend fun restoreTimer(raw: String?) {
        val snap = raw?.let(::decodeCheckpoint) ?: run { emitSnapshot(); return }

        phaseIndex = snap.phaseIndex.coerceIn(0, phases().size - 1)
        totalSec = snap.totalSec.coerceAtLeast(1)
        // 先恢复绑定任务，供死亡期间跑完的补记记录携带 taskId 并 bump 段数。
        taskId = snap.taskId
        // R19-P1：快照一致性归一 + 与墙钟对账。
        var running = snap.running
        var since = snap.runningSinceMs
        // 累计暂停时长先封顶到相位总时长，异常值（损坏快照 / 旧版本越界）不落入记录。
        var elapsed = snap.elapsedBeforePauseMs.coerceIn(0L, totalSec * 1000L)
        if (running && since == null) {
            // running=true 但锚点缺失：无法按时间戳模型继续跑，降级为暂停，保留已累计值。
            running = false
        }
        if (running && since != null) {
            val extra = (clock.nowMs() - since).coerceAtLeast(0L)
            if (elapsed + extra >= totalSec * 1000L) {
                // 恢复时相位已在死亡期间跑完：按锚点 + 总时长算出真实完成时刻，补记一次；
                // 仅在记录 Accepted 时 bump 段数；随后落到下一相位并挂起，避免假活 / 超长落库。
                val completedPhase = phaseIndex
                val endMs = since + totalSec * 1000L
                val startMs = endMs - totalSec * 1000L
                recordRestoredCompletion(completedPhase, startMs, endMs)
                val nextIdx = (phaseIndex + 1) % phases().size
                phaseIndex = nextIdx
                totalSec = phases()[nextIdx].min * 60
                elapsed = 0L
                running = false
                since = null
                firstStartedMs = null
            }
        }
        elapsedBeforePauseMs = elapsed
        runningSinceMs = since
        this.running = running
        lastReportedSec = currentLeftSec()
        persistTimer()
        emitSnapshot()
    }

    private data class TimerCheckpoint(
        val phaseIndex: Int,
        val totalSec: Int,
        val elapsedBeforePauseMs: Long,
        val runningSinceMs: Long?,
        val running: Boolean,
        val taskId: String,
    )

    /**
     * 紧凑纯文本检查点解码（`;` 分隔的 `key=value`）。缺失 / 损坏字段回退默认值；
     * 不承担旧 v1/v2 `|` 文本或旧 JSON 的迁移解析（那部分归 [LegacyV3Migrator]）。
     */
    private fun decodeCheckpoint(raw: String): TimerCheckpoint? {
        val fields = raw.split(';').mapNotNull { entry ->
            val eq = entry.indexOf('=')
            if (eq <= 0) null else entry.substring(0, eq) to entry.substring(eq + 1)
        }.toMap()
        return TimerCheckpoint(
            phaseIndex = fields["phaseIndex"]?.toIntOrNull() ?: FOCUS_PHASE_INDEX,
            totalSec = fields["totalSec"]?.toIntOrNull() ?: phases()[FOCUS_PHASE_INDEX].min * 60,
            elapsedBeforePauseMs = fields["elapsed"]?.toLongOrNull() ?: 0L,
            runningSinceMs = fields["since"]?.toLongOrNull()?.takeIf { it != 0L },
            running = fields["running"] == "true",
            taskId = fields["taskId"].orEmpty(),
        )
    }

    // ---------- 操作 ----------

    /** 面板可见性：仅切 UI 可见性，不结算、不落库。 */
    fun openTimer() { open = true }

    fun closeTimer() { open = false }

    /** 当前面板是否展开（UI 态，不参与引擎结算）。 */
    val isOpen: Boolean get() = open

    /** 暂停 / 继续。 */
    fun toggleStartPause() {
        if (running) {
            elapsedBeforePauseMs = elapsedMs()
            runningSinceMs = null
            running = false
        } else {
            runningSinceMs = clock.nowMs()
            if (firstStartedMs == null) firstStartedMs = clock.nowMs()
            running = true
        }
        persistTimer()
        syncReported()
    }

    /** 显式「提前结束当前阶段」：按实际已过秒数落库，随后归零并暂停，防止重复记账。 */
    fun finishEarly() {
        recordCurrentPhase()
        val i = phaseIndex
        totalSec = phases()[i].min * 60
        elapsedBeforePauseMs = 0L
        runningSinceMs = null
        firstStartedMs = null
        running = false
        persistTimer()
        syncReported()
    }

    /** 下一段（跳过当前相位）：先按实际已过秒数落当前段，再切到下一相位。 */
    fun nextPhase() { recordCurrentPhase(); movePhase(phaseIndex + 1) }

    /** 上一段：不落库，直接回退切段；当前段已累计时长丢弃。 */
    fun prevPhase() = movePhase(phaseIndex - 1)

    /** 切到指定段：先按实际已过秒数落当前段，再切到目标段。 */
    fun setPhase(index: Int) { recordCurrentPhase(); movePhase(index) }

    /** 纯切段：只换相位索引并复位运行态，本身不写记录。 */
    private fun movePhase(target: Int) {
        val i = ((target % phases().size) + phases().size) % phases().size
        phaseIndex = i
        applyPhase(i)
    }

    private fun applyPhase(i: Int) {
        val p = phases()[i]
        totalSec = p.min * 60
        resetRuntime()
    }

    /** 相位运行态归零：累计暂停时长 / 运行锚点 / 运行标志复位并落库、刷新脉冲。 */
    private fun resetRuntime() {
        elapsedBeforePauseMs = 0
        runningSinceMs = null
        firstStartedMs = null
        running = false
        persistTimer()
        syncReported()
    }

    /** 延长 min 分钟；上界 180 分钟，防止 min*60 在 Int 内溢出。 */
    fun addMinutes(minutes: Int) {
        val add = minutes.coerceIn(0, MAX_FOCUS_MIN) * 60
        totalSec = (totalSec + add).coerceAtMost(MAX_FOCUS_MIN * 60)
        persistTimer()
        syncReported()
    }

    /**
     * 自定义当前相位时长（分钟）。运行中改时长必须同步重置运行起点：
     * 否则 running=true 而 runningSinceMs=null，elapsedMs() 恒为 0，倒计时卡死。
     */
    fun setCustomDuration(minutes: Int) {
        totalSec = minutes.coerceIn(1, MAX_FOCUS_MIN) * 60
        elapsedBeforePauseMs = 0
        runningSinceMs = if (running) clock.nowMs() else null
        firstStartedMs = if (running) clock.nowMs() else null
        persistTimer()
        syncReported()
    }

    /** 绑定任务 id；软删 / 不存在的任务不留悬空 id：传入空串清空，任务不存在时同样清空。 */
    fun setLinkedTask(taskId: String?) {
        val clean = taskId.orEmpty().ifBlank { "" }
        if (clean.isEmpty() || activeTasksCache.any { it.id == clean }) {
            applyLinkedTask(clean)
        } else {
            scope.launch {
                val exists = tasks.observeTask(clean).first() != null
                applyLinkedTask(if (exists) clean else "")
            }
        }
    }

    private fun applyLinkedTask(clean: String) {
        this.taskId = clean
        persistTimer()
        syncReported()
    }

    /** focus <-> break 切换；运行态复位统一走 [resetRuntime]。 */
    fun toggleMode() {
        if (phaseKind(phaseIndex) == "focus") {
            movePhase(0)
        } else {
            phaseIndex = FOCUS_PHASE_INDEX
            totalSec = focusMinutes() * 60
            resetRuntime()
        }
    }

    // ---------- 节拍 ----------

    /**
     * 内部节拍协程：仅在运行态推进；暂停后停止消费工作，回到运行态再恢复节拍。
     * 节拍间隔沿用既有 200ms 口径，剩余仍由时间戳模型重算，不做每秒自减。
     */
    private fun startTicker() {
        scope.launch {
            while (isActive) {
                state.first { it.running }
                while (isActive && state.value.running) {
                    delay(TICK_MS)
                    step()
                }
            }
        }
    }

    /**
     * 驱动一次引擎节拍（内部节拍协程与测试 / 服务脉冲共用同一入口）。
     * 暂停态直接返回、不写任何状态；运行中仅在剩余整秒值真正变化时才推进脉冲。
     */
    internal fun step() {
        if (!running) return
        if (elapsedMs() >= totalSec * 1000L) {
            onFinish()
            return
        }
        val left = currentLeftSec()
        if (left != lastReportedSec) {
            lastReportedSec = left
            tickCounter += 1
            emitSnapshot()
        }
    }

    /** 对外脉冲计数（只读）：供门面 / 测试锁定重组口径。 */
    val tick: Long get() = tickCounter

    /** 取走最近一次自然完成事件（一次性）；无新事件返回 null。 */
    fun pollCompletion(): PhaseCompletion? {
        val e = pendingCompletion ?: return null
        pendingCompletion = null
        return e
    }

    private fun onFinish() {
        val completedIdx = phaseIndex
        val completedKind = phases()[completedIdx].kind
        // 先落当前段；记录被拒绝（重叠 / 非法）时不 bump 任务段数。
        recordCurrentPhase()
        val nextIdx = (phaseIndex + 1) % phases().size
        val wasRunning = running
        phaseIndex = nextIdx
        totalSec = phases()[nextIdx].min * 60
        elapsedBeforePauseMs = 0
        runningSinceMs = if (wasRunning) clock.nowMs() else null
        firstStartedMs = if (wasRunning) clock.nowMs() else null
        running = wasRunning
        completionSeq += 1
        val event = PhaseCompletion(
            completedPhase = completedIdx,
            completedKind = completedKind,
            nextPhase = nextIdx,
            nextKind = phases()[nextIdx].kind,
            seq = completionSeq,
        )
        pendingCompletion = event
        _completions.tryEmit(event)
        persistTimer()
        syncReported()
    }

    // ---------- 落库 ----------

    /**
     * 结束当前相位并按实际已过秒数落库：focus / short / long 均写记录；sec<1 不写。
     * 计时状态迁移保持同步即时生效；写库与段数累加经领域仓库挂起接口在 scope 后台执行
     * （测试注入 Unconfined + 内存假仓库时立即完成）。只有 Accepted 才允许 bump 任务段数。
     */
    private fun recordCurrentPhase() {
        // R19-P1：杀进程 / 跨夜长间隔恢复时，落库秒数封顶到相位总时长，避免超长记录污染统计。
        val elapsedSec = (elapsedMs() / 1000).toInt().coerceAtMost(totalSec)
        if (elapsedSec < 1) return
        val phase = phases()[phaseIndex]
        val kind = when (phase.kind) {
            "focus" -> ActivityRecord.KIND_FOCUS
            "long" -> ActivityRecord.KIND_LONG
            else -> ActivityRecord.KIND_SHORT
        }
        val end = clock.nowMs()
        // 起止以时间戳模型为准：结束时刻减实际已过毫秒；暂停间隔已被 elapsedMs 排除，不造成假重叠。
        val start = end - elapsedSec * 1000L
        val record = ActivityRecord(
            id = UUID.randomUUID().toString(),
            kind = kind,
            label = null,
            taskId = if (kind == ActivityRecord.KIND_FOCUS) taskId.ifEmpty { null } else null,
            startMs = start,
            endMs = end,
            sec = elapsedSec,
        )
        val bumpTaskId = if (phase.kind == "focus") taskId else ""
        val phaseMin = phase.min
        scope.launch {
            val result = activities.addValidated(record)
            if (result == RecordResult.Accepted && bumpTaskId.isNotEmpty()) {
                tasks.incrementCompletedSegment(bumpTaskId, phaseMin)
            }
        }
    }

    /** 进程死亡后恢复：把已跑完的相位补记一次；拒绝（重叠 / 非法）不 bump 任务段数。 */
    private suspend fun recordRestoredCompletion(phaseIndex: Int, startMs: Long, endMs: Long) {
        val phase = phases()[phaseIndex]
        val kind = when (phase.kind) {
            "focus" -> ActivityRecord.KIND_FOCUS
            "long" -> ActivityRecord.KIND_LONG
            else -> ActivityRecord.KIND_SHORT
        }
        val result = activities.addValidated(ActivityRecord(
            id = UUID.randomUUID().toString(),
            kind = kind,
            label = null,
            taskId = if (kind == ActivityRecord.KIND_FOCUS) taskId.ifEmpty { null } else null,
            startMs = startMs,
            endMs = endMs,
            sec = totalSec,
        ))
        if (result == RecordResult.Accepted && phase.kind == "focus" && taskId.isNotEmpty()) {
            tasks.incrementCompletedSegment(taskId, phase.min)
        }
    }

    private fun persistTimer() {
        // R19-P1：running 与 runningSinceMs 互斥——未运行时不写运行锚点，避免恢复后假活。
        val since = if (running) runningSinceMs else ""
        val line = buildString {
            append("phaseIndex=").append(phaseIndex)
            append(";totalSec=").append(totalSec)
            append(";elapsed=").append(elapsedBeforePauseMs)
            append(";since=").append(since ?: "")
            append(";running=").append(running)
            append(";taskId=").append(taskId)
        }
        scope.launch { runCatching { checkpoint.saveCheckpoint(line) } }
    }
}

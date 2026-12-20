package com.focus.app.core

import com.focus.app.domain.timer.PhaseKind
import com.focus.app.domain.timer.TimerCoordinator

/**
 * 计时会话门面：相位 / 剩余时长 / 开关 / 切段 / 延长 / 任务绑定。
 * 时间戳模型与落库口径在 [TimerCoordinator]；门面只做委托转发，保留既有 AppState 调用口径。
 */
internal class TimerSession(private val timer: TimerCoordinator) {

    val timerPhase: Int get() = timer.state.value.phaseIndex
    val timerTotalSec: Int get() = timer.state.value.totalSec
    val timerTick: Long get() = timer.tick
    val timerLeftSec: Int get() = timer.state.value.leftSec
    val timerRunning: Boolean get() = timer.state.value.running
    val timerTaskId: String get() = timer.state.value.linkedTaskId.orEmpty()
    val timerOpen: Boolean get() = timer.isOpen
    val timerMode: String
        get() = if (timer.state.value.phaseKind == PhaseKind.FOCUS) "focus" else "break"
    val timerProgress: Float get() = timer.state.value.progress

    fun phaseKind(index: Int): String = timer.phaseKind(index)

    /** 取走最近一次自然完成事件（一次性）；无新事件返回 null。 */
    fun pollCompletion(): PhaseCompletion? = timer.pollCompletion()?.let {
        PhaseCompletion(
            completedPhase = it.completedPhase,
            completedKind = it.completedKind,
            nextPhase = it.nextPhase,
            nextKind = it.nextKind,
            seq = it.seq,
        )
    }

    fun openTimer() = timer.openTimer()
    fun closeTimer() = timer.closeTimer()
    fun finishEarly() = timer.finishEarly()
    fun toggleTimer() = timer.toggleStartPause()
    fun next() = timer.nextPhase()
    fun prev() = timer.prevPhase()
    fun setPhase(i: Int) = timer.setPhase(i)
    fun addMinutes(min: Int) = timer.addMinutes(min)

    /**
     * 自定义当前相位时长（分钟）。控制器保留该能力供回归锁测试；
     * UI 延长口径唯一为 [addMinutes]，本方法无界面入口。
     */
    fun setCustomDuration(min: Int) = timer.setCustomDuration(min)

    fun setTimerTaskId(id: String) = timer.setLinkedTask(id)
    fun toggleMode() = timer.toggleMode()

    internal fun tick() = timer.step()

    /** 对外脉冲：前台服务在后台也按时间戳模型推进相位（不做自减）。 */
    fun pulse() = timer.step()
}

package com.focus.app.core

/**
 * 计时会话 facade：相位 / 剩余时长 / 开关 / 切段 / 延长 / 任务绑定。
 * 时间戳模型与落库口径在 [TimerController]；门面只做委托转发。
 */
internal class TimerSession(private val timer: TimerController) {

    val timerPhase: Int get() = timer.timerPhase
    val timerTotalSec: Int get() = timer.timerTotalSec
    val timerTick: Long get() = timer.timerTick
    val timerLeftSec: Int get() = timer.timerLeftSec
    val timerRunning: Boolean get() = timer.timerRunning
    val timerTaskId: String get() = timer.timerTaskId
    val timerOpen: Boolean get() = timer.timerOpen
    val timerMode: String get() = timer.timerMode
    val timerProgress: Float get() = timer.timerProgress

    fun phaseKind(index: Int): String = timer.phaseKind(index)

    /** 取走最近一次自然完成事件（一次性）；无新事件返回 null。 */
    fun pollCompletion(): PhaseCompletion? = timer.pollCompletion()

    fun openTimer() = timer.openTimer()
    fun closeTimer() = timer.closeTimer()
    fun finishEarly() = timer.finishEarly()
    fun toggleTimer() = timer.toggleTimer()
    fun next() = timer.next()
    fun prev() = timer.prev()
    fun setPhase(i: Int) = timer.setPhase(i)
    fun addMinutes(min: Int) = timer.addMinutes(min)

    /**
     * 自定义当前相位时长（分钟）。控制器保留该能力供回归锁测试；
     * UI 延长口径唯一为 [addMinutes]，本方法无界面入口。
     */
    fun setCustomDuration(min: Int) = timer.setCustomDuration(min)

    fun setTimerTaskId(id: String) = timer.setTimerTaskId(id)
    fun toggleMode() = timer.toggleMode()

    internal fun tick() = timer.tick()

    /** 对外脉冲：前台服务在后台也按时间戳模型推进相位（不做自减）。 */
    fun pulse() = timer.tick()
}

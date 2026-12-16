package com.focus.app.core

/**
 * 前台服务生命周期纯判定（不触达 Android），供 JVM 单测固定 FGS 兜底与相位通知语义。
 */
object ServicePolicy {
    /** 与 [com.focus.app.TimerService] companion 保持一致的停止动作名。 */
    const val ACTION_STOP = "com.focus.app.action.STOP"

    /**
     * FGS 兜底：被 startForegroundService 拉起后必须在 5 秒内前台化（API 31+ 否则抛
     * ForegroundServiceDidNotStartInTimeException）。除显式 STOP 动作外，任何拉起路径
     * （含状态为空、进程重启后的重建）都应先挂通知完成前台化，之后再判断是否自停。
     */
    fun shouldStartForeground(action: String?): Boolean = action != ACTION_STOP

    /** 两次刷新间相位是否发生变化；变化即按当前相位发一条相位完成通知。 */
    fun shouldPostFinish(previousPhase: Int, currentPhase: Int): Boolean =
        previousPhase != currentPhase

    /**
     * 两次刷新间跨过多相位时的相位步数（模 [phaseCount]）。0 表示未跨；
     * 大于 1 表示刷新循环跳过了中间相位——当前实现只按当前相位发一条合并通知，
     * 不逐段补发（产品口径待定，见 r19 审计 B 线「通知不补发」项）。
     */
    fun crossedPhases(previousPhase: Int, currentPhase: Int, phaseCount: Int): Int {
        val n = phaseCount.coerceAtLeast(1)
        return ((currentPhase - previousPhase) % n + n) % n
    }
}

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
     * 大于 1 表示刷新循环跳过了中间相位。
     *
     * 通知口径（R23-P2 定版）：刷新间无论跨几段，只合并**一条**完成通知——展示当前相位
     * （沿用 `timer_finish_*` 文案），不逐段补发被跳过的中间相位；`crossedPhases` 仅用于
     * 判定 / 计数，不据此生成多条通知。
     */
    fun crossedPhases(previousPhase: Int, currentPhase: Int, phaseCount: Int): Int {
        val n = phaseCount.coerceAtLeast(1)
        return ((currentPhase - previousPhase) % n + n) % n
    }

    /** 两次刷新间是否跳过了中间相位（跨 >1 段）；false 表示未跨或只跨一段。 */
    fun skippedMultiplePhases(previousPhase: Int, currentPhase: Int, phaseCount: Int): Boolean =
        crossedPhases(previousPhase, currentPhase, phaseCount) > 1
}

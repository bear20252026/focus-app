package com.focus.app.core

/**
 * 前台服务启动命令的纯逻辑判定（不触达 Android / 框架），便于 JVM 单测固定语义。
 *
 * 输入只取两个布尔：状态容器是否有值、计时器是否在运行；输出决策枚举 + 是否需要替换已有刷新 job。
 * 服务侧按 [ServiceDecisionKind] 分支：
 * - [TICK]：先 startForeground 挂通知，再取消旧 job、启动唯一一个新的刷新循环；
 * - [STOP_SELF]：先 startForeground 挂最小通知（满足拉起后 5 秒内前台化的要求），再 stopSelf，不启动 job。
 */
enum class ServiceDecisionKind {
    TICK,
    STOP_SELF,
}

data class ServiceDecision(
    val kind: ServiceDecisionKind,
    val shouldReplaceJob: Boolean,
) {
    companion object {
        /**
         * @param statePresent [com.focus.app.AppHolder.state] 是否非空
         * @param timerRunning 计时器是否处于运行态；[statePresent] 为 false 时该入参被忽略
         */
        fun decide(statePresent: Boolean, timerRunning: Boolean): ServiceDecision {
            return if (statePresent && timerRunning) {
                ServiceDecision(ServiceDecisionKind.TICK, shouldReplaceJob = true)
            } else {
                ServiceDecision(ServiceDecisionKind.STOP_SELF, shouldReplaceJob = false)
            }
        }
    }
}

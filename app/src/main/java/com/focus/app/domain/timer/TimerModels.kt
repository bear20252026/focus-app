package com.focus.app.domain.timer

/**
 * 计时相位种类。对齐既有相位表的字符串口径：focus / short / long / break。
 *
 * 纯 Kotlin 领域模型：不引用 Android 框架或 Compose 状态类型。
 */
enum class PhaseKind {
    FOCUS,
    SHORT_BREAK,
    LONG_BREAK,
    BREAK,
    ;

    companion object {
        /** 从既有相位字符串映射到枚举；未知值归一为 [BREAK]。 */
        fun fromKind(kind: String): PhaseKind = when (kind) {
            "focus" -> FOCUS
            "short" -> SHORT_BREAK
            "long" -> LONG_BREAK
            else -> BREAK
        }
    }
}

/** 计时模式；当前版本仅使用 [POMODORO]，[STOPWATCH] 为后续模式预留。 */
enum class TimerMode {
    POMODORO,
    STOPWATCH,
}

/**
 * 计时引擎对外快照（不可变）。UI / 服务只读本快照，变更经 [TimerCoordinator.state] 流出。
 *
 * @param phaseIndex 相位下标（0=break, 1=focus, 2=short, 3=long，与既有相位表一致）
 * @param phaseKind 当前相位种类
 * @param mode 计时模式
 * @param totalSec 当前相位总时长（秒）
 * @param leftSec 当前剩余整秒（秒，保底 0）
 * @param progress 已走比例 0f..1f
 * @param running 是否处于运行态
 * @param linkedTaskId 绑定任务 id；未绑定为 null
 */
data class TimerSnapshot(
    val phaseIndex: Int,
    val phaseKind: PhaseKind,
    val mode: TimerMode,
    val totalSec: Int,
    val leftSec: Int,
    val progress: Float,
    val running: Boolean,
    val linkedTaskId: String?,
)

/**
 * 自然走完一段相位后的完成事件。仅相位跑满触发；
 * 手动 prev / next / setPhase / finishEarly 不产生事件。
 */
data class PhaseCompletion(
    val completedPhase: Int,
    val completedKind: String,
    val nextPhase: Int,
    val nextKind: String,
    val seq: Long,
)

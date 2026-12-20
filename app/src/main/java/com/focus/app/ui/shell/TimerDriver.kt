package com.focus.app.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.focus.app.core.AppState
import kotlinx.coroutines.delay

/**
 * 唯一计时驱动；由 MainActivity 挂载一次，屏幕不得另建循环。
 *
 * 从 core/State.kt 迁出：core 只持有时间戳模型与 [AppState.tick] 脉冲，
 * 组合期的轮询协程归 shell 层，避免 core 反向承担 Compose 驱动职责。
 */
@Composable
fun TimerDriver(state: AppState) {
    // 以 timerRunning 为键：空闲（暂停 / 未启动）时不挂轮询协程；进入运行态才重启 200ms 节拍。
    LaunchedEffect(state.timerRunning) {
        if (!state.timerRunning) return@LaunchedEffect
        while (true) {
            delay(200)
            state.tick()
        }
    }
}

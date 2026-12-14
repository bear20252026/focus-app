package com.focus.app

import com.focus.app.core.AppState

/**
 * 进程级状态持有者：前台服务在独立组件里读取当前 [AppState]，
 * 用于常驻通知刷新与相位到点提醒。MainActivity 启动时写入，服务不另建状态机。
 */
object AppHolder {
    @Volatile
    var state: AppState? = null
}

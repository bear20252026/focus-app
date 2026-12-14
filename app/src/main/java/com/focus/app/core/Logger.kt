package com.focus.app.core

import android.util.Log

/**
 * 轻量日志出口：本地 JVM 单测里 `android.util.Log` 是 Stub!（调用即抛 “not mocked”），
 * 这里用 [runCatching] 吞掉桩异常，保证坏数据跳过路径在测试环境不崩；设备上照常打 warning。
 */
internal object WarnLog {
    fun w(tag: String, msg: String) {
        runCatching { Log.w(tag, msg) }
    }
}

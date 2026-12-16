package com.focus.app.core

import android.util.Log

/**
 * 轻量日志出口：本地 JVM 单测里 `android.util.Log` 是 Stub!（调用即抛 “not mocked”），
 * 这里用 [runCatching] 吞掉桩异常，保证坏数据跳过路径在测试环境不崩；设备上照常打 warning。
 *
 * 隐私守卫：本工程未开启 BuildConfig 生成（见 Glass.kt 注释），调试开关由可注入的
 * [debugEnabled] 承担；关闭（release / 测试默认）时只输出脱敏摘要（长度 + 稳定哈希），
 * 不回显标题、任务名、原始行内容等可识别信息。
 */
internal object WarnLog {
    /** 调试开关：默认关闭；仅调试入口显式打开后才回显完整原始消息。 */
    var debugEnabled: Boolean = false

    fun w(tag: String, msg: String) {
        val out = if (debugEnabled) msg else sanitize(msg)
        runCatching { Log.w(tag, out) }
    }

    /** 脱敏：丢弃可识别原文，只保留长度与稳定哈希，避免原始行进入日志。 */
    internal fun sanitize(msg: String): String {
        val len = msg.length
        val hash = msg.hashCode().toUInt().toString(16)
        return "[sanitized len=$len hash=$hash]"
    }
}

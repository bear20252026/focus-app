package com.focus.app.core

// Fixture A：内部异常 / 日志消息里允许出现中文（不面向用户、不渲染到界面）。
// 规则 15 不应把这些判为中文泄漏。

fun parse(raw: String): Nothing {
    throw IllegalArgumentException("数字损坏: $raw")
}

fun fail(msg: String): Nothing = throw IllegalStateException("JSON 解析失败: $msg")

fun logBroken(tag: String, line: String) {
    WarnLog.w(tag, "跳过损坏记录: $line")
}

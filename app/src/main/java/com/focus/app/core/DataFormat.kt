package com.focus.app.core

import java.util.Locale

/**
 * 核心侧纯文案格式化（与 Compose 无关，便于纯 JVM 单测）。
 * 口径：Locale.ROOT，防非 ASCII 数字方言；屏幕层分钟-of-day 文案见 [com.focus.app.ui.components.clockMinOfDay]。
 */

/** 计时器 mm:ss，与语言无关；核心侧唯一格式化出口。 */
internal fun formatClockSec(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60)
}

/** 秒 → 专注分钟（向下取整，负值按 0），供文案 `%1$d` 占位符传参；展示字符串仍走资源文件。 */
internal fun formatMinutesSec(sec: Int): Int = sec.coerceAtLeast(0) / 60

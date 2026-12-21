package com.focus.app.ui.components


/**
 * 与 Compose 无关的轻量时间文案格式化工具（UI 层单点复用）。
 * 数值口径与核心 [com.focus.app.core.Repo.formatClock] 对齐：Locale.ROOT，防非 ASCII 数字方言。
 */

/** 分钟数（自当日 00:00 起）→ `HH:mm`；负值归一到 0。 */
internal fun clockMinOfDay(min: Int): String {
    val m = min.coerceAtLeast(0)
    return String.format(java.util.Locale.ROOT, "%02d:%02d", m / 60, m % 60)
}

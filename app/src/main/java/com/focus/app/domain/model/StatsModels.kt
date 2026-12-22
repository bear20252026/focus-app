package com.focus.app.domain.model

/**
 * 单月专注汇总（年度概览 / 月度趋势用）。
 *
 * @param month 月份 1..12
 * @param focusMinutes 当月 focus 专注分钟（秒数合计后整除 60）
 * @param sessions 当月 focus 时段数
 * @param activeDays 当月有 focus 记录的活跃天数
 */
data class MonthTotal(
    val month: Int,
    val focusMinutes: Int,
    val sessions: Int,
    val activeDays: Int,
)

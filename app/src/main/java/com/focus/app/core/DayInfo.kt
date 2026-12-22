package com.focus.app.core

/** 当天日期派生信息；屏幕取数只读，不得再自行取系统时间 / 建日历。 */
data class DayInfo(
    val ms: Long,
    val iso: String,
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
    val weekdayIndex: Int,
)

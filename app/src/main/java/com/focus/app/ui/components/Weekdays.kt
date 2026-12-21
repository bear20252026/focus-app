package com.focus.app.ui.components


import com.focus.app.R

/**
 * 星期资源族：dash / act / task 三族资源键；顺序固定 周日=0 … 周六=6（A-17 单点复用）。
 * 新增星期文案 / 调整顺序只改这一处，各屏按族取本地资源。
 */
internal enum class WeekdayFamily { Dash, Act, Task }

/** 周日=0 … 周六=6 的星期下标总数。 */
internal const val WEEKDAY_COUNT = 7

/** 某一族的星期资源 id 列表（下标 0=周日 … 6=周六）。 */
internal fun weekdayResList(family: WeekdayFamily): List<Int> = when (family) {
    WeekdayFamily.Dash -> listOf(
        R.string.dash_week_sun, R.string.dash_week_mon, R.string.dash_week_tue,
        R.string.dash_week_wed, R.string.dash_week_thu, R.string.dash_week_fri,
        R.string.dash_week_sat,
    )
    WeekdayFamily.Act -> listOf(
        R.string.act_week_sun, R.string.act_week_mon, R.string.act_week_tue,
        R.string.act_week_wed, R.string.act_week_thu, R.string.act_week_fri,
        R.string.act_week_sat,
    )
    WeekdayFamily.Task -> listOf(
        R.string.task_week_sun, R.string.task_week_mon, R.string.task_week_tue,
        R.string.task_week_wed, R.string.task_week_thu, R.string.task_week_fri,
        R.string.task_week_sat,
    )
}

/** 取某一族、某下标（0=周日 … 6=周六）的星期资源 id；越界归一到末位。 */
internal fun weekdayRes(family: WeekdayFamily, index: Int): Int =
    weekdayResList(family)[index.coerceIn(0, WEEKDAY_COUNT - 1)]

package com.focus.app.core

/** 任务总览四宫格 + 已删除，五个任务子页共用一套骨架。 */
enum class TaskKind { ALL, TODAY, DUE, DONE, DELETED }

/** 全部路由（DEV_SPEC §4）；Detail 保留定义，本轮 AppShell 不渲染。 */
sealed interface Route {
    data object Onboarding : Route
    data object Dashboard : Route
    data object Tasks : Route
    data object Activity : Route
    data class TaskList(val kind: TaskKind) : Route
    data class Detail(val taskId: String) : Route
    data object Settings : Route
}

/** 底部三个 tab；其余路由（子页 / 设置 / 引导 / 详情）不属于 tab。 */
enum class Tab { DASHBOARD, TASKS, ACTIVITY }

/** 当前路由是否属于底部 tab 页。 */
fun Route.isTab(): Boolean = when (this) {
    is Route.Dashboard, is Route.Tasks, is Route.Activity -> true
    else -> false
}

/** 路由对应的底部 tab；非 tab 返回 null。 */
fun Route.tab(): Tab? = when (this) {
    is Route.Dashboard -> Tab.DASHBOARD
    is Route.Tasks, is Route.TaskList -> Tab.TASKS
    is Route.Activity -> Tab.ACTIVITY
    else -> null
}

/**
 * 后退目标，对齐原型 goBack：优先回上一页；上一页为空时回任务总览。
 * 从任务子页返回后，上一级记录清空，避免二级页面反复回弹。
 */
fun backTarget(prev: Route?, current: Route): Route {
    val target = prev ?: Route.Tasks
    return if (target is Route.TaskList) Route.Tasks else target
}

/** goBack 后应保留的 prevRoute：目标为任务子页时收束回任务总览。 */
fun backPrev(target: Route): Route? = if (target is Route.TaskList) Route.Tasks else null

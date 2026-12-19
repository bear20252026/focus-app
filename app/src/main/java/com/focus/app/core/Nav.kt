package com.focus.app.core

/** 任务总览四宫格 + 已删除，五个任务子页共用一套骨架。 */
enum class TaskKind { ALL, TODAY, DUE, DONE, DELETED }

/** 全部路由（对齐原型 S.route）；Detail 携带任务 id 与「是否新建」标记。 */
sealed interface Route {
    data object Onboarding : Route
    data object Dashboard : Route
    data object Tasks : Route
    data object Activity : Route
    data class TaskList(val kind: TaskKind) : Route
    data object Settings : Route
    data object Appearance : Route
    data object Accent : Route
    data object Search : Route
    /** 详情页；[taskId] 为 null 时是新建草稿，[isNew] 标记草稿态。 */
    data class Detail(val taskId: String? = null, val isNew: Boolean = false, val dueSeed: String? = null) : Route
    /** 活动扩展：添加活动弹层。 */
    data object ActivityAdd : Route
    /** 活动扩展：分享活动弹层。 */
    data object ActivityShare : Route
    /** 活动扩展：年度概览整页。 */
    data object YearOverview : Route
}

/** 活动页弹层状态：无 / 添加活动 / 分享活动。 */
enum class ActSheet { NONE, ADD, SHARE }

/**
 * 导航转场方向：外壳 [AnimatedContent] 据此选择推入 / 退回 / 切 Tab 三种转场，
 * 避免把 pop 误判成正向 push（父层从右侧滑入）。
 */
enum class NavDirection { PUSH, POP, TAB }

/** 底部三个 tab；其余路由（子页 / 设置 / 搜索 / 引导 / 详情）不属于 tab。 */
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
 * 栈空兜底：当前为非 tab 根页且栈空时，收束到其归属 tab。
 * 任务子页归任务总览；tab 页本身与无归属根页返回 null，交系统返回，不再用单层 prev 猜目标。
 */
fun fallbackRoute(route: Route): Route? = when (route) {
    is Route.TaskList -> Route.Tasks
    else -> null
}

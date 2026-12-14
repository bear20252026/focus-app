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
    data object Search : Route
    /** 详情页；[taskId] 为 null 时是新建草稿，[isNew] 标记草稿态。 */
    data class Detail(val taskId: String? = null, val isNew: Boolean = false) : Route
    /** 活动扩展：添加活动弹层。 */
    data object ActivityAdd : Route
    /** 活动扩展：分享活动弹层。 */
    data object ActivityShare : Route
    /** 活动扩展：年度概览整页。 */
    data object YearOverview : Route
}

/** 活动页弹层状态：无 / 添加活动 / 分享活动。 */
enum class ActSheet { NONE, ADD, SHARE }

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
 * 后退目标，对齐原型 goBack：优先回上一页；上一页为空时回任务总览。
 * 从任务子页返回后，上一级记录清空，避免二级页面反复回弹。
 */
fun backTarget(prev: Route?, current: Route): Route {
    val target = prev ?: Route.Tasks
    return if (target is Route.TaskList) Route.Tasks else target
}

/** goBack 后应保留的 prevRoute：目标为任务子页时收束回任务总览。 */
fun backPrev(target: Route): Route? = if (target is Route.TaskList) Route.Tasks else null

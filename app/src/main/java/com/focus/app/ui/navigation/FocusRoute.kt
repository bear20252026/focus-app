package com.focus.app.ui.navigation

import com.focus.app.domain.model.TaskKind
import kotlinx.serialization.Serializable

/**
 * 底部导航三页签（其余路由：子页 / 设置 / 搜索 / 引导 / 详情均不属于 tab）。
 */
@Serializable
enum class NavTab { DASHBOARD, TASKS, ACTIVITY }

/**
 * 活动页弹层状态：无 / 添加活动 / 分享活动。
 */
@Serializable
enum class ActSheet { NONE, ADD, SHARE }

/**
 * 类型安全导航路由（#13 §3 `ui/navigation/FocusRoute.kt`，WO-6）。
 *
 * 全部条目经 kotlinx-serialization 序列化为 Navigation Compose 的路由键；
 * 屏幕只经 `onNavigate: (FocusRoute) -> Unit` 表达跳转意图，不在屏幕内持有 NavController。
 *
 * 与旧 `core/Nav.kt` 的 `FocusRoute` 对齐：
 *  - Dashboard / Tasks / Activity 为底部根 tab；
 *  - TaskList(kind) 为任务分类子页；
 *  - TaskDetail(id, isNew, dueSeed) 为任务详情 / 新建草稿；
 *  - Appearance / Accent / Search / YearOverview / ActivityAdd / ActivityShare 为推入子页；
 *  - Onboarding 为冷启动未完成引导页。
 */
@Serializable
sealed interface FocusRoute {

    /** 引导页（冷启动未完成 onboard 时为起始目标）。 */
    @Serializable
    data object Onboarding : FocusRoute

    /** 仪表板根 tab。 */
    @Serializable
    data object Dashboard : FocusRoute

    /** 任务总览根 tab。 */
    @Serializable
    data object Tasks : FocusRoute

    /** 活动根 tab。 */
    @Serializable
    data object Activity : FocusRoute

    /** 任务分类子页（全部 / 今日 / 到期 / 已完成 / 回收站）。 */
    @Serializable
    data class TaskList(val kind: TaskKind) : FocusRoute

    /** 任务详情；[taskId] 为 null 时是新建草稿，[isNew] 标记草稿态，[dueSeed] 为默认到期日种子。 */
    @Serializable
    data class TaskDetail(
        val taskId: String? = null,
        val isNew: Boolean = false,
        val dueSeed: String? = null,
    ) : FocusRoute

    /** 设置根页。 */
    @Serializable
    data object Settings : FocusRoute

    /** 外观子页。 */
    @Serializable
    data object Appearance : FocusRoute

    /** 强调色子页。 */
    @Serializable
    data object Accent : FocusRoute

    /** 搜索子页。 */
    @Serializable
    data object Search : FocusRoute

    /** 添加活动子页。 */
    @Serializable
    data object ActivityAdd : FocusRoute

    /** 活动分享子页。 */
    @Serializable
    data object ActivityShare : FocusRoute

    /** 年度概览整页。 */
    @Serializable
    data object YearOverview : FocusRoute
}

/** 当前路由是否属于底部 tab 页。 */
fun FocusRoute.isTab(): Boolean = when (this) {
    is FocusRoute.Dashboard, is FocusRoute.Tasks, is FocusRoute.Activity -> true
    else -> false
}

/** 路由对应的底部 tab；非 tab 返回 null。 */
fun FocusRoute.tab(): NavTab? = when (this) {
    is FocusRoute.Dashboard -> NavTab.DASHBOARD
    is FocusRoute.Tasks, is FocusRoute.TaskList -> NavTab.TASKS
    is FocusRoute.Activity -> NavTab.ACTIVITY
    else -> null
}

/**
 * 栈空兜底：当前为非 tab 根页且栈空时，收束到其归属 tab。
 * 任务子页归任务总览；tab 页本身与无归属根页返回 null，交系统返回。
 */
fun fallbackRoute(route: FocusRoute): FocusRoute? = when (route) {
    is FocusRoute.TaskList -> FocusRoute.Tasks
    else -> null
}

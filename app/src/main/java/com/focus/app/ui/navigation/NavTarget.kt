package com.focus.app.ui.navigation

/**
 * WO-6 前的最小路由占位（#13 §4.5）。
 *
 * 特性 ViewModel / 屏幕只经 `onNavigate: (FocusRoute) -> Unit` 表达跳转意图，
 * 不在 WO-5 引入 Navigation Compose / NavHost；WO-6 落地类型安全路由时，
 * 本占位将替换为 `ui/navigation/FocusRoute.kt` 的 sealed 路由，屏幕签名保持不变。
 */
enum class NavTarget {
    Dashboard,
    Tasks,
    TaskList,
    TaskDetail,
    Activity,
    AddActivity,
    YearOverview,
    Timer,
    Settings,
    Appearance,
    Accent,
    Search,
    Onboarding,
}

/** 路由类型别名：WO-6 切换到 sealed `FocusRoute` 时只改本别名解析。 */
typealias FocusRoute = NavTarget

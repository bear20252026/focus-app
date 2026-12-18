package com.focus.app.core

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf

/**
 * 导航域：路由 / 上一屏提示 / 真后退栈。
 *
 * 与业务仓库解耦：只负责栈与当前路由；能否返回由门面把「计时面板 / 浮层」等附加状态
 * 作为 [canGoBack] 的附加参数传入，导航域不反向持有业务会话。
 */
internal class Navigator(store: Store) {

    private val _route = mutableStateOf<Route>(
        if (store.getBoolean("onboarded", false)) Route.Dashboard else Route.Onboarding,
    )

    /** 仅作转场动画读的“上一屏”提示；不参与回退目标计算，回退目标只能取自 [backStack]。 */
    private val _prev = mutableStateOf<Route?>(null)

    /** 真后退栈：push 压入当前页，pop 出栈末位；setTab 清空。 */
    private val backStack = mutableStateListOf<Route>()

    val route: Route get() = _route.value
    val prevRoute: Route? get() = _prev.value
    val backStackList: List<Route> get() = backStack.toList()

    fun push(r: Route) {
        backStack.add(_route.value)
        _prev.value = _route.value
        _route.value = r
    }

    fun setTab(r: Route) {
        backStack.clear()
        _prev.value = null
        _route.value = r
    }

    /**
     * 返回键是否需要被应用收掉：真栈非空（子页逐层回退），或附加浮层 / 计时面板打开。
     * 判定只此一处，UI 层不得另写一份枚举。
     *
     * @param hasOverlay 计时面板 / 活动弹层 / 外壳桥接浮层任一打开时为 true
     */
    fun canGoBack(hasOverlay: Boolean): Boolean = backStack.isNotEmpty() || hasOverlay

    /**
     * 真栈 pop：回退目标从 [backStack] 末位取出；栈空防御：非 tab 根页按 [fallbackRoute]
     * 收束到归属 tab；tab 页栈空不动，交系统退出。
     */
    fun pop() {
        val target = backStack.removeLastOrNull()
        if (target != null) {
            _prev.value = _route.value
            _route.value = target
        } else {
            val fallback = fallbackRoute(_route.value)
            if (fallback != null) {
                _prev.value = _route.value
                _route.value = fallback
            } else {
                _prev.value = null
            }
        }
    }
}

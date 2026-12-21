package com.focus.app.ui.shell

import com.focus.app.core.Route

/**
 * 外壳瞬态 / 导航状态持有（#18 最终收口）。
 *
 * 只归外壳负责：路由栈（route + backStack）、选中 tab 入口、提示消息、页内编辑态与
 * 各瞬态浮层开关。领域数据（任务 / 活动 / 设置 / 计时 / 会话草稿）仍留在 7 个特性
 * ViewModel 与 `AppContainer` 仓库内，本持有者不持有任何表单草稿或落库数据。
 *
 * 纯 JVM 可测：不依赖 Compose / Android 框架；后续由 `AppShell` 替换 `AppState` /
 * `UiBridge` 的外壳部分时，路由与瞬态开关改读本持有者。
 */
internal class FocusShell(initial: Route = Route.Activity) {

    /** 当前路由；栈内其余条目经 [backStack] 保留。 */
    var route: Route = initial
        private set

    /** 返回栈：栈底在前，栈顶在末位；[pop] 取末位回到上一路由。 */
    var backStack: List<Route> = emptyList()
        private set

    /** 全局提示消息（如保存被拒原因）；null 表示无提示。 */
    var hint: String? = null
        private set

    /** 仪表板页内编辑态。 */
    var dashEditing: Boolean = false
        private set

    /** 活动顶栏「更多」入口态。 */
    var actMenuOpen: Boolean = false
        private set

    /** 活动页编辑态。 */
    var actEditing: Boolean = false
        private set

    /** 活动「添加卡片」二级 Sheet 态。 */
    var addCardOpen: Boolean = false
        private set

    /** 添加活动草稿是否有改动。 */
    var dirty: Boolean = false
        private set

    /** 添加活动「放弃更改」确认态。 */
    var discardAsked: Boolean = false
        private set

    /** 计时面板是否展开。 */
    var timerSheetOpen: Boolean = false
        private set

    /** 推入路由：当前路由压入返回栈。 */
    fun push(route: Route) {
        backStack = backStack + this.route
        this.route = route
    }

    /** 返回上一路由；栈空返回 false（调用方继续走系统返回）。 */
    fun pop(): Boolean {
        if (backStack.isEmpty()) return false
        route = backStack.last()
        backStack = backStack.dropLast(1)
        return true
    }

    /** 切到根 tab 路由：清空返回栈。 */
    fun selectTab(route: Route) {
        backStack = emptyList()
        this.route = route
    }

    fun showHint(text: String) { hint = text }
    fun clearHint() { hint = null }

    fun toggleDashEditing() { dashEditing = !dashEditing }
    fun setActMenu(open: Boolean) { actMenuOpen = open }
    fun setActEditing(open: Boolean) { actEditing = open }
    fun setAddCardOpen(open: Boolean) { addCardOpen = open }
    fun setDirty(open: Boolean) { dirty = open }
    fun setDiscardAsked(open: Boolean) { discardAsked = open }
    fun setTimerSheet(open: Boolean) { timerSheetOpen = open }

    /** 路由切换后复位瞬态浮层 / 编辑开关；导航栈与提示不在此清。 */
    fun resetTransient() {
        dashEditing = false
        actMenuOpen = false
        actEditing = false
        addCardOpen = false
        dirty = false
        discardAsked = false
        timerSheetOpen = false
    }
}

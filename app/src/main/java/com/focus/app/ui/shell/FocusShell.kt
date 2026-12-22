package com.focus.app.ui.shell

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.focus.app.ui.navigation.ActSheet
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.navigation.fallbackRoute

/**
 * 外壳导航 / 瞬态状态持有者（#18 最终收口）。
 *
 * 只归外壳负责：路由栈（route + backStack）、转场方向、提示消息、计时面板 / 活动弹层开关、
 * 页内编辑态与各瞬态浮层开关。领域数据（任务 / 活动 / 设置 / 计时 / 会话草稿）留在 7 个
 * 特性 ViewModel 与 `AppContainer` 仓库内，本持有者不持有任何表单草稿或落库数据。
 *
 * 路由 / 栈 / 方向 / 弹层开关用 Compose 快照状态持有，导航动作集中在本类，外壳与转场
 * 直接读本持有者；不再经 core 状态门面。
 */
internal class FocusShell(initial: FocusRoute = FocusRoute.Activity) {

    private val _route = mutableStateOf(initial)
    /** 当前路由；栈内其余条目经 [backStack] 保留。 */
    var route: FocusRoute
        get() = _route.value
        private set(value) { _route.value = value }

    private val _backStack = mutableStateListOf<FocusRoute>()

    /** 返回栈：栈底在前，栈顶在末位；[pop] 取末位回到上一路由。 */
    val backStack: List<FocusRoute> get() = _backStack.toList()

    private val _hint = mutableStateOf<String?>(null)
    /** 全局提示消息（如保存被拒原因）；null 表示无提示。 */
    var hint: String?
        get() = _hint.value
        private set(value) { _hint.value = value }

    private val _timerSheetOpen = mutableStateOf(false)
    /** 计时面板是否展开。 */
    var timerSheetOpen: Boolean
        get() = _timerSheetOpen.value
        private set(value) { _timerSheetOpen.value = value }

    private val _actSheet = mutableStateOf(ActSheet.NONE)
    /** 活动扩展弹层：无 / 添加活动 / 分享活动。 */
    var actSheet: ActSheet
        get() = _actSheet.value
        private set(value) { _actSheet.value = value }

    // ---------- 页内编辑态 / 瞬态浮层（纯界面态，不落库） ----------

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

    // ---------- 导航 ----------

    /** 推入路由：当前路由压入返回栈。 */
    fun push(route: FocusRoute) {
        _backStack.add(this.route)
        this.route = route
    }

    /**
     * 返回上一路由；栈空按 [fallbackRoute] 收束到归属 tab。
     * @return true 表示真栈弹出成功；false 表示栈空（调用方继续走系统返回）。
     */
    fun pop(): Boolean {
        val target = _backStack.removeLastOrNull()
        if (target != null) {
            route = target
        } else {
            val fallback = fallbackRoute(route)
            if (fallback != null) route = fallback
        }
        return target != null
    }

    /** 切到根 tab 路由：清空返回栈。 */
    fun selectTab(route: FocusRoute) {
        _backStack.clear()
        this.route = route
    }

    /**
     * 以 NavHostController 的返回栈为准回写镜像状态（系统 Predictive Back / 进程重建恢复）。
     * 目标在本地镜像栈内则裁剪到该层，否则清空镜像栈；避免双栈漂移。
     */
    fun syncFromNav(target: FocusRoute) {
        if (target == route) return
        val index = _backStack.indexOf(target)
        if (index >= 0) {
            while (_backStack.size > index) _backStack.removeAt(_backStack.lastIndex)
        } else {
            _backStack.clear()
        }
        this.route = target
    }

    /**
     * 返回键是否需要被应用收掉：真栈非空，或附加浮层（计时面板 / 活动弹层 / 控制器栈）打开。
     * 判定与旧 core `Navigator.canGoBack` 同口径。
     */
    fun canGoBack(hasOverlay: Boolean): Boolean =
        _backStack.isNotEmpty() || hasOverlay || timerSheetOpen || actSheet != ActSheet.NONE

    // ---------- 计时 / 活动弹层 / 提示 ----------

    fun openTimer() { _timerSheetOpen.value = true }
    fun closeTimer() { _timerSheetOpen.value = false }

    fun openActSheet(sheet: ActSheet) { _actSheet.value = sheet }
    fun closeActSheet() { _actSheet.value = ActSheet.NONE }

    fun showHint(text: String) { _hint.value = text }
    fun clearHint() { _hint.value = null }

    // ---------- 编辑态 / 瞬态开关 ----------

    fun toggleDashEditing() { dashEditing = !dashEditing }
    fun setActMenu(open: Boolean) { actMenuOpen = open }
    fun setActEditing(open: Boolean) { actEditing = open }
    fun setAddCardOpen(open: Boolean) { addCardOpen = open }
    fun setDirty(open: Boolean) { dirty = open }
    fun setDiscardAsked(open: Boolean) { discardAsked = open }
    fun setTimerSheet(open: Boolean) { _timerSheetOpen.value = open }

    /** 路由切换后复位瞬态浮层 / 编辑开关；导航栈与提示不在此清。 */
    fun resetTransient() {
        dashEditing = false
        actMenuOpen = false
        actEditing = false
        addCardOpen = false
        dirty = false
        discardAsked = false
        _timerSheetOpen.value = false
        _actSheet.value = ActSheet.NONE
    }
}

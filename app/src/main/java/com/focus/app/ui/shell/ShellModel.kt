package com.focus.app.ui.shell

/**
 * R25 导航外壳纯 JVM 状态机模型（可测摘要，规则与 AppShell / OverlayController / BottomCluster 同构）：
 * 路由栈 + tab + 各路由 ScrollState 摘要（value/max/inProgress）+ 浮层集合 + 编辑态 + 手势锁
 * （inEdge / dragX / 转场进度 / prevRoute）+ 旧转场 slot 存活集合。
 *
 * 用途：单测对「动作序列」做有界穷举 + 随机 fuzz，锁定不变量（回到某路由可滚、无残余全屏拦截、
 * 无卡住的转场/手势锁、旧 slot 已释放、滚动值永不越界/为负）。仅描述外壳不变量，不驱动 Compose。
 */
internal enum class ShellTab { DASHBOARD, TASKS, ACTIVITY }

internal data class ScreenScroll(val value: Int = 0, val max: Int = 0, val inProgress: Boolean = false)

internal enum class ShellOp {
    TAB_DASHBOARD, TAB_TASKS, TAB_ACTIVITY,
    PUSH_SETTINGS, PUSH_DETAIL, PUSH_ADD, POP, BACK,
    OPEN_SHEET, CLOSE_SHEET, OPEN_ADD_OVERLAY, CLOSE_ADD_OVERLAY, OPEN_MENU, CLOSE_MENU,
    EDIT_DASH_ON, EDIT_DASH_OFF, EDIT_ACT_ON, EDIT_ACT_OFF,
    SCROLL_START, SCROLL_MOVE, SCROLL_END, EDGE_START, EDGE_END, TRANSITION_SETTLE,
}

internal data class ShellModel(
    val tab: ShellTab = ShellTab.ACTIVITY,
    val route: String = "Activity",
    val backStack: List<String> = emptyList(),
    val scrolls: Map<String, ScreenScroll> = defaultScrolls(),
    val overlays: Set<String> = emptySet(),
    val dashEditing: Boolean = false,
    val actEditing: Boolean = false,
    val inEdge: Boolean = false,
    val dragX: Float = 0f,
    val transition: Float = 1f,
    val prevRoute: String? = null,
    val oldSlots: Set<String> = emptySet(),
)

/** 路由 → 可滚余量（dp→px 略）。Tasks 总览 R25 取消滚动 → max=0；Settings/Search 固定页 max=0。 */
internal fun routeMax(r: String): Int = when (r) {
    "Activity" -> 1400
    "Dashboard" -> 900
    "Add" -> 1600
    "Detail" -> 800
    else -> 0
}

private fun defaultScrolls(): Map<String, ScreenScroll> = ShellTab.values().flatMap { tabRoutes(it) }
    .associateWith { ScreenScroll(0, routeMax(it), false) }

internal fun tabRoutes(t: ShellTab): List<String> = when (t) {
    ShellTab.DASHBOARD -> listOf("Dashboard")
    ShellTab.TASKS -> listOf("Tasks")
    ShellTab.ACTIVITY -> listOf("Activity")
}

internal fun tabRoot(t: ShellTab): String = tabRoutes(t).first()

private fun flushAll(m: ShellModel): Map<String, ScreenScroll> =
    m.scrolls.mapValues { (_, s) -> s.copy(value = s.value.coerceIn(0, s.max.coerceAtLeast(0)), inProgress = false) }

/** 转场/切页全局复位：取消 fling、清手势锁、关全部弹层、退编辑态、清旧槽位、转场置完成。 */
private fun settle(m: ShellModel): ShellModel = m.copy(
    scrolls = flushAll(m),
    overlays = emptySet(),
    dashEditing = false,
    actEditing = false,
    inEdge = false,
    dragX = 0f,
    transition = 1f,
    oldSlots = emptySet(),
)

/** 打开浮层/编辑态时取消当前路由的 inProgress 残留（不改 overlays 时 key 传空串）。 */
private fun openOverlay(m: ShellModel, key: String): ShellModel {
    val s = m.scrolls[m.route] ?: ScreenScroll(0, routeMax(m.route), false)
    return m.copy(
        overlays = if (key.isEmpty()) m.overlays else m.overlays + key,
        scrolls = m.scrolls + (m.route to s.copy(inProgress = false)),
    )
}

internal fun shellStep(m: ShellModel, op: ShellOp): ShellModel {
    fun goTab(tab: ShellTab): ShellModel {
        val prev = m.route
        val root = tabRoot(tab)
        val base = settle(m).copy(tab = tab, route = root, backStack = emptyList(), prevRoute = prev)
        return base.copy(scrolls = base.scrolls + (root to ScreenScroll(0, routeMax(root), false)))
    }
    fun goPush(r: String): ShellModel {
        val prev = m.route
        val b = settle(m)
        return b.copy(
            route = r, backStack = b.backStack + prev, prevRoute = prev,
            scrolls = b.scrolls + (r to (b.scrolls[r] ?: ScreenScroll(0, routeMax(r), false))),
            oldSlots = setOf(prev), transition = 0f,
        )
    }
    return when (op) {
        ShellOp.TAB_DASHBOARD -> goTab(ShellTab.DASHBOARD)
        ShellOp.TAB_TASKS -> goTab(ShellTab.TASKS)
        ShellOp.TAB_ACTIVITY -> goTab(ShellTab.ACTIVITY)
        ShellOp.PUSH_SETTINGS -> goPush("Settings")
        ShellOp.PUSH_DETAIL -> goPush("Detail")
        ShellOp.PUSH_ADD -> goPush("Add")
        ShellOp.POP, ShellOp.BACK -> {
            if (m.backStack.isNotEmpty()) {
                val prevRoute = m.backStack.last()
                val b = settle(m)
                b.copy(route = prevRoute, backStack = b.backStack.dropLast(1), prevRoute = m.route,
                    oldSlots = setOf(m.route), transition = 0f)
            } else if (m.overlays.isNotEmpty()) settle(m).copy(overlays = m.overlays - m.overlays.last())
            else m
        }
        // 开全屏弹层/编辑态即取消内容列进行中的滚动（弹层吃触摸，不留 inProgress 残留）。
        ShellOp.OPEN_SHEET -> openOverlay(m, "sheet")
        ShellOp.CLOSE_SHEET -> m.copy(overlays = m.overlays - "sheet")
        ShellOp.OPEN_ADD_OVERLAY -> openOverlay(m, "addOverlay")
        ShellOp.CLOSE_ADD_OVERLAY -> m.copy(overlays = m.overlays - "addOverlay")
        ShellOp.OPEN_MENU -> openOverlay(m, "menu")
        ShellOp.CLOSE_MENU -> m.copy(overlays = m.overlays - "menu")
        ShellOp.EDIT_DASH_ON -> openOverlay(m, "").copy(dashEditing = true)
        ShellOp.EDIT_DASH_OFF -> m.copy(dashEditing = false)
        ShellOp.EDIT_ACT_ON -> openOverlay(m, "").copy(actEditing = true)
        ShellOp.EDIT_ACT_OFF -> m.copy(actEditing = false)
        ShellOp.SCROLL_START -> {
            // 全屏弹层/编辑浮层打开时内容列不可滚；开始滚动即解除残留手势锁。
            if (m.overlays.isEmpty() && m.transition >= 1f) {
                val s = m.scrolls[m.route] ?: ScreenScroll(0, routeMax(m.route), false)
                m.copy(scrolls = m.scrolls + (m.route to s.copy(inProgress = true)))
            } else m
        }
        ShellOp.SCROLL_MOVE -> {
            val s = m.scrolls[m.route] ?: return m
            val nv = (s.value + 120).coerceIn(0, s.max)
            m.copy(scrolls = m.scrolls + (m.route to s.copy(value = nv)))
        }
        ShellOp.SCROLL_END -> {
            val s = m.scrolls[m.route] ?: return m
            m.copy(scrolls = m.scrolls + (m.route to s.copy(value = s.value.coerceIn(0, s.max), inProgress = false)))
        }
        ShellOp.EDGE_START -> m.copy(inEdge = true, dragX = 12f)
        ShellOp.EDGE_END -> m.copy(inEdge = false, dragX = 0f)
        // 转场落定：旧 slot 释放，且边缘手势锁一并复位（不允许转场结束还挂着 inEdge/dragX）。
        ShellOp.TRANSITION_SETTLE -> m.copy(transition = 1f, oldSlots = emptySet(), inEdge = false, dragX = 0f)
    }
}

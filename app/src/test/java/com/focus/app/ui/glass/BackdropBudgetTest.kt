package com.focus.app.ui.glass

import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.domain.model.TaskKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 屏内录制层预算锁定（R23 #5 · R21-C 三屏嵌套 LayerBackdrop 收敛收尾）。
 *
 * 拓扑：外壳 [AppShell] 恒有 1 层录制；屏内自录层预算由 [innerBackdropBudget] 按路由给出。
 * 本测试锁定：
 *  - 所有路由屏内预算为 0——固定头 / 顶栏 / 活动页固定 band 的玻璃消费者均在外壳浮层兄弟子树，
 *    直接采样外壳录制层，屏内不再自建录制层；
 *  - 任一路由一帧录制层数 = 外壳 1 层 + 屏内 0 层，上限 ≤ 1；浮层兄弟读外壳采样源，不另建层。
 */
class BackdropBudgetTest {

    @Test
    fun everyRoute_innerBudgetZero_totalAtMostOne() {
        val routes: List<FocusRoute> = listOf(
            FocusRoute.Onboarding,
            FocusRoute.Dashboard,
            FocusRoute.Tasks,
            FocusRoute.Activity,
            FocusRoute.TaskList(TaskKind.TODAY),
            FocusRoute.Settings,
            FocusRoute.Search,
            FocusRoute.TaskDetail(null, false),
            FocusRoute.ActivityAdd,
            FocusRoute.ActivityShare,
            FocusRoute.YearOverview,
        )
        routes.forEach { route ->
            val inner = innerBackdropBudget(route)
            assertEquals("屏内录制层预算必须为 0（$route）", 0, inner)
            // 一帧录制层数 = 外壳 1 层 + 屏内层；浮层兄弟读外壳采样源，不另建层。
            assertTrue("一帧录制层数上限 1，实际 ${1 + inner}（$route）", 1 + inner <= 1)
        }
    }
}

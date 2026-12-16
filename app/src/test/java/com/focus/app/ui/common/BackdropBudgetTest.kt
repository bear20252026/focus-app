package com.focus.app.ui.common

import com.focus.app.core.Route
import com.focus.app.core.TaskKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 屏内录制层预算锁定（R21-C · #5 三屏嵌套 LayerBackdrop 收敛）。
 *
 * 拓扑：外壳 [AppShell] 恒有 1 层录制；屏内自录层预算由 [innerBackdropBudget] 按路由给出。
 * 本测试锁定：
 *  - Tasks / ActivityAdd 的固定头玻璃控件已提升到外壳浮层，屏内预算为 0；
 *  - Activity 保留 1 层屏内录制（固定 band 含非玻璃结构件，暂不整 band 提升）；
 *  - 任一路由一帧录制层数 = 外壳 1 + 屏内预算，上限 ≤ 2。
 */
class BackdropBudgetTest {

    @Test
    fun liftedScreens_haveZeroInnerBackdrop() {
        assertEquals(0, innerBackdropBudget(Route.Tasks))
        assertEquals(0, innerBackdropBudget(Route.ActivityAdd))
    }

    @Test
    fun activityScreen_retainsSingleInnerBackdrop() {
        assertEquals(1, innerBackdropBudget(Route.Activity))
    }

    @Test
    fun everyRoute_innerBudgetAtMostOne_totalAtMostTwo() {
        val routes: List<Route> = listOf(
            Route.Onboarding,
            Route.Dashboard,
            Route.Tasks,
            Route.Activity,
            Route.TaskList(TaskKind.TODAY),
            Route.Settings,
            Route.Search,
            Route.Detail(null, false),
            Route.ActivityAdd,
            Route.ActivityShare,
            Route.YearOverview,
        )
        routes.forEach { route ->
            val inner = innerBackdropBudget(route)
            assertTrue("屏内预算不得为负（$route）", inner >= 0)
            assertTrue("屏内预算上限 1，实际 $inner（$route）", inner <= 1)
            // 一帧录制层数 = 外壳 1 层 + 屏内层。
            assertTrue("一帧录制层数上限 2，实际 ${1 + inner}（$route）", 1 + inner <= 2)
        }
    }
}

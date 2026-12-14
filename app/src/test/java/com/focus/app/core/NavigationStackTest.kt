package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导航矩阵锁定：真栈 pop 必须逐层回退——深度 N 连按 N 次回到对应 tab，第 N+1 次放行系统。
 * 纯 JVM：MemoryStore + FixedClock，不依赖 Android Context / 真实回退栈 / 反射黑盒。
 *
 * 矩阵约定：
 *  - 栈内条目 = 当前页被 push 时压入的上一页；pop 目标只能取栈末位。
 *  - canGoBack() = 栈非空 || 计时面板打开 || 活动弹层打开；false 即放行系统退出。
 */
class NavigationStackTest {

    private fun state(): AppState {
        val store = MemoryStore()
        store.putBoolean("onboarded", true)
        return AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
    }

    /** 断言一：深度 1（Dashboard → TaskList(TODAY)）：1 次返回回 tab，第 2 次放行。 */
    @Test
    fun depth1_dashboardToList_onceBackToTab_secondReleases() {
        val st = state()
        assertEquals(Route.Dashboard, st.route)

        st.push(Route.TaskList(TaskKind.TODAY))
        assertTrue(st.canGoBack())
        assertEquals(Route.TaskList(TaskKind.TODAY), st.route)

        st.pop() // 第 1 次返回：TaskList -> Dashboard
        assertEquals(Route.Dashboard, st.route)
        assertFalse(st.canGoBack()) // 第 2 次：栈空，放行系统退出

        st.pop() // 防御：tab 页栈空再 pop 不应改动路由
        assertEquals(Route.Dashboard, st.route)
        assertFalse(st.canGoBack())
    }

    /** 断言二：深度 2（Tasks → TaskList → Detail）：2 次回 tab，第 3 次放行。 */
    @Test
    fun depth2_tasksToListToDetail_twoPopsBackToTab_thirdReleases() {
        val st = state()
        st.setTab(Route.Tasks)

        st.push(Route.TaskList(TaskKind.TODAY))
        st.push(Route.Detail("t1", false))
        assertTrue(st.canGoBack())

        st.pop() // 1: Detail -> TaskList
        assertEquals(Route.TaskList(TaskKind.TODAY), st.route)
        assertTrue(st.canGoBack())

        st.pop() // 2: TaskList -> Tasks tab
        assertEquals(Route.Tasks, st.route)
        assertFalse(st.canGoBack()) // 3: 放行系统

        st.pop() // 防御：栈空 tab 页不动
        assertEquals(Route.Tasks, st.route)
    }

    /** 断言三-A：深度 3（Tasks → TaskList → Detail → Search）：3 次逐层回 tab，第 4 次放行。 */
    @Test
    fun depth3_tasksChain_threePopsBackToTab_fourthReleases() {
        val st = state()
        st.setTab(Route.Tasks)

        st.push(Route.TaskList(TaskKind.TODAY))
        st.push(Route.Detail("t1", false))
        st.push(Route.Search)
        assertTrue(st.canGoBack())

        st.pop() // 1: Search -> Detail
        assertEquals(Route.Detail("t1", false), st.route)
        st.pop() // 2: Detail -> TaskList
        assertEquals(Route.TaskList(TaskKind.TODAY), st.route)
        st.pop() // 3: TaskList -> Tasks tab
        assertEquals(Route.Tasks, st.route)
        assertFalse(st.canGoBack()) // 4: 放行系统
    }

    /** 断言三-B：活动侧深度 3（Activity → ActivityAdd → YearOverview）：3 次逐层回 tab。 */
    @Test
    fun depth3_activityChain_threePopsBackToTab() {
        val st = state()
        st.setTab(Route.Activity)

        st.push(Route.ActivityAdd)
        st.push(Route.YearOverview)
        st.push(Route.Search)
        assertTrue(st.canGoBack())

        st.pop() // 1: Search -> YearOverview
        assertEquals(Route.YearOverview, st.route)
        st.pop() // 2: YearOverview -> ActivityAdd
        assertEquals(Route.ActivityAdd, st.route)
        st.pop() // 3: ActivityAdd -> Activity tab
        assertEquals(Route.Activity, st.route)
        assertFalse(st.canGoBack())
    }

    /** 断言四：setTab 清空 backStack，返回放行；子页内切 tab 不残留脏栈。 */
    @Test
    fun setTab_clearsStack_backReleases() {
        val st = state()
        st.setTab(Route.Tasks)
        st.push(Route.TaskList(TaskKind.ALL))
        st.push(Route.Detail("t2", false))
        assertTrue(st.canGoBack())

        st.setTab(Route.Activity) // 子页内切 tab：清栈 + 清 prev
        assertEquals(Route.Activity, st.route)
        assertTrue(st.backStackList.isEmpty())
        assertFalse(st.canGoBack())

        st.pop() // 防御：栈空不动
        assertEquals(Route.Activity, st.route)
    }

    /** 浮层打开同样计入可返回：计时面板 / 活动弹层各占一次拦截，关闭后放行。 */
    @Test
    fun overlayOpen_countsAsCanGoBack() {
        val st = state()
        assertFalse(st.canGoBack())

        st.openTimer()
        assertTrue(st.canGoBack())
        st.closeTimer()
        assertFalse(st.canGoBack())

        st.openActSheet(ActSheet.ADD)
        assertTrue(st.canGoBack())
        st.closeActSheet()
        assertFalse(st.canGoBack())
    }
}

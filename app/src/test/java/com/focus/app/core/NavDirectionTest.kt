package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导航转场方向锁定（纯 JVM）：push 标 PUSH、pop 标 POP、setTab 标 TAB；
 * 外壳 AnimatedContent 据此选推入 / 退回 / 切页签转场，避免 pop 被当正向 push。
 */
class NavDirectionTest {

    private fun state(): AppState {
        val store = MemoryStore()
        store.putBoolean("onboarded", true)
        return AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
    }

    @Test
    fun push_marksPushDirection() {
        val st = state()
        st.push(Route.TaskList(TaskKind.TODAY))
        assertEquals(NavDirection.PUSH, st.navDirection)
        assertTrue(st.canGoBack())
    }

    @Test
    fun pop_marksPopDirection_notPush() {
        val st = state()
        st.push(Route.TaskList(TaskKind.TODAY))
        st.pop()
        assertEquals(NavDirection.POP, st.navDirection)
        assertFalse(st.canGoBack())
    }

    @Test
    fun setTab_marksTabDirection() {
        val st = state()
        st.push(Route.Detail("t1", false))
        st.setTab(Route.Activity)
        assertEquals(NavDirection.TAB, st.navDirection)
        assertTrue(st.backStackList.isEmpty())
    }

    @Test
    fun popOnEmptyStack_stillMarksPop() {
        val st = state()
        st.pop()
        assertEquals(NavDirection.POP, st.navDirection)
        assertEquals(Route.Dashboard, st.route)
    }
}

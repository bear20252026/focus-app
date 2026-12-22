package com.focus.app.ui.shell

import com.focus.app.ui.navigation.FocusRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FocusShell] 路由栈与瞬态开关契约（#18）。纯 JVM，不依赖 Compose / Context。
 */
class FocusShellTest {

    @Test
    fun `push keeps current route on backStack and pop returns to it`() {
        val shell = FocusShell(FocusRoute.Activity)
        shell.push(FocusRoute.Settings)
        assertEquals(FocusRoute.Settings, shell.route)
        assertEquals(listOf(FocusRoute.Activity), shell.backStack)

        assertTrue(shell.pop())
        assertEquals(FocusRoute.Activity, shell.route)
        assertTrue(shell.backStack.isEmpty())
    }

    @Test
    fun `pop on empty stack returns false and keeps route`() {
        val shell = FocusShell(FocusRoute.Tasks)
        assertFalse(shell.pop())
        assertEquals(FocusRoute.Tasks, shell.route)
    }

    @Test
    fun `selectTab clears backStack and switches root route`() {
        val shell = FocusShell(FocusRoute.Activity)
        shell.push(FocusRoute.TaskDetail("t-1", false))
        shell.push(FocusRoute.Settings)
        shell.selectTab(FocusRoute.Tasks)
        assertEquals(FocusRoute.Tasks, shell.route)
        assertTrue(shell.backStack.isEmpty())
    }

    @Test
    fun `hint and transient flags set and read back`() {
        val shell = FocusShell()
        shell.showHint("需要 1 分钟以上")
        assertEquals("需要 1 分钟以上", shell.hint)
        shell.toggleDashEditing()
        assertTrue(shell.dashEditing)
        shell.setActMenu(true)
        shell.setDirty(true)
        shell.setDiscardAsked(true)
        shell.setTimerSheet(true)
        assertTrue(shell.actMenuOpen)
        assertTrue(shell.dirty)
        assertTrue(shell.discardAsked)
        assertTrue(shell.timerSheetOpen)
    }

    @Test
    fun `resetTransient clears overlay and edit flags but keeps route and hint`() {
        val shell = FocusShell(FocusRoute.Activity)
        shell.push(FocusRoute.TaskDetail("t-2", false))
        shell.showHint("提示")
        shell.toggleDashEditing()
        shell.setActEditing(true)
        shell.setAddCardOpen(true)
        shell.setDirty(true)

        shell.resetTransient()

        assertFalse(shell.dashEditing)
        assertFalse(shell.actEditing)
        assertFalse(shell.addCardOpen)
        assertFalse(shell.dirty)
        assertEquals(FocusRoute.TaskDetail("t-2", false), shell.route)
        assertEquals(listOf(FocusRoute.Activity), shell.backStack)
        assertEquals("提示", shell.hint)
    }

    @Test
    fun `syncFromNav mirrors system back pop to previous route`() {
        val shell = FocusShell(FocusRoute.Activity)
        shell.push(FocusRoute.Settings)
        shell.syncFromNav(FocusRoute.Activity)
        assertEquals(FocusRoute.Activity, shell.route)
        assertTrue(shell.backStack.isEmpty())
    }

    @Test
    fun `syncFromNav replaces stack when restored destination is outside mirror`() {
        val shell = FocusShell(FocusRoute.Onboarding)
        shell.syncFromNav(FocusRoute.TaskDetail("t1", false))
        assertEquals(FocusRoute.TaskDetail("t1", false), shell.route)
        assertTrue(shell.backStack.isEmpty())
    }
}

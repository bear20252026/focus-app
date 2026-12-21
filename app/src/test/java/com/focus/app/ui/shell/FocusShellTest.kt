package com.focus.app.ui.shell

import com.focus.app.core.Route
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
        val shell = FocusShell(Route.Activity)
        shell.push(Route.Settings)
        assertEquals(Route.Settings, shell.route)
        assertEquals(listOf(Route.Activity), shell.backStack)

        assertTrue(shell.pop())
        assertEquals(Route.Activity, shell.route)
        assertTrue(shell.backStack.isEmpty())
    }

    @Test
    fun `pop on empty stack returns false and keeps route`() {
        val shell = FocusShell(Route.Tasks)
        assertFalse(shell.pop())
        assertEquals(Route.Tasks, shell.route)
    }

    @Test
    fun `selectTab clears backStack and switches root route`() {
        val shell = FocusShell(Route.Activity)
        shell.push(Route.Detail("t-1", false))
        shell.push(Route.Settings)
        shell.selectTab(Route.Tasks)
        assertEquals(Route.Tasks, shell.route)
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
        val shell = FocusShell(Route.Activity)
        shell.push(Route.Detail("t-2", false))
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
        assertEquals(Route.Detail("t-2", false), shell.route)
        assertEquals(listOf(Route.Activity), shell.backStack)
        assertEquals("提示", shell.hint)
    }
}

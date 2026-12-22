package com.focus.app.ui.shell

import com.focus.app.core.SortMode
import com.focus.app.domain.model.TaskKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [OverlayController] 栈序与返回键优先级契约（#13 §4.4）。纯 JVM，不依赖 Compose / Context。
 */
class OverlayControllerTest {

    private val sortMenu = GlassOverlay.TaskSortMenu(TaskKind.TODAY, SortMode.EARLIEST)
    private val trashConfirm = GlassOverlay.ConfirmClearTrash(3)
    private val deletedSheet = GlassOverlay.DeletedTaskSheet("t-9", "待恢复任务")
    private val settingsModal = GlassOverlay.SettingsModal(SettingsSheetKind.THEME)

    @Test
    fun `push appends to stack and top is last`() {
        val c = OverlayController()
        c.show(sortMenu)
        c.show(trashConfirm)
        assertEquals(listOf(sortMenu, trashConfirm), c.stack.value)
        assertSame(trashConfirm, c.top)
        assertTrue(c.hasOverlay())
    }

    @Test
    fun `dismissTop pops last and reports removal`() {
        val c = OverlayController()
        c.show(sortMenu)
        c.show(trashConfirm)

        assertTrue(c.dismissTop())
        assertEquals(listOf(sortMenu), c.stack.value)
        assertTrue(c.dismissTop())
        assertEquals(emptyList<GlassOverlay>(), c.stack.value)

        // 栈空再弹：无可收浮层，返回 false，调用方应继续走 sheet / 路由返回链。
        assertFalse(c.dismissTop())
        assertNull(c.top)
    }

    @Test
    fun `replaceTop swaps last overlay or shows when empty`() {
        val c = OverlayController()
        c.replaceTop(sortMenu)
        assertEquals(listOf(sortMenu), c.stack.value)

        c.show(trashConfirm)
        c.replaceTop(deletedSheet)
        assertEquals(listOf(sortMenu, deletedSheet), c.stack.value)
        assertSame(deletedSheet, c.top)
    }

    @Test
    fun `dismiss predicate removes outermost match and reports flag`() {
        val c = OverlayController()
        c.show(sortMenu)
        c.show(trashConfirm)
        c.show(deletedSheet)

        // 匹配排序菜单（非栈顶）：移除它，其余保持顺序。
        assertTrue(c.dismiss { it is GlassOverlay.TaskSortMenu })
        assertEquals(listOf(trashConfirm, deletedSheet), c.stack.value)

        // 无匹配：返回 false，栈不变。
        assertFalse(c.dismiss { it is GlassOverlay.SettingsModal })
        assertEquals(listOf(trashConfirm, deletedSheet), c.stack.value)

        // 多个匹配时只移除最外层（最后一个）：栈顶 SESSION 弹层被收，THEME 弹层保留。
        c.show(settingsModal)
        c.show(GlassOverlay.SettingsModal(SettingsSheetKind.SESSION))
        assertTrue(c.dismiss { it is GlassOverlay.SettingsModal })
        assertEquals(3, c.stack.value.size)
        assertEquals(settingsModal, c.top)
    }

    @Test
    fun `clear empties whole stack`() {
        val c = OverlayController()
        c.show(sortMenu)
        c.show(trashConfirm)
        c.show(deletedSheet)
        c.clear()
        assertEquals(emptyList<GlassOverlay>(), c.stack.value)
        assertFalse(c.hasOverlay())
    }

    @Test
    fun `back press priority consumes top overlay first then falls through`() {
        // 返回键优先级链：栈顶浮层 → sheet / 路由返回 → 标签页。
        // 控制器只负责第一段：栈非空时 dismissTop 收最外层；栈空返回 false 交外层链。
        val c = OverlayController()
        c.show(sortMenu)
        c.show(trashConfirm)

        // 第一次返回：收栈顶（确认胶囊），排序菜单仍在。
        assertTrue(c.dismissTop())
        assertEquals(listOf(sortMenu), c.stack.value)

        // 第二次返回：收排序菜单。
        assertTrue(c.dismissTop())
        assertEquals(emptyList<GlassOverlay>(), c.stack.value)

        // 栈空：控制器不再消费，外层走 sheet / 路由 / 标签页返回。
        assertFalse(c.dismissTop())
    }

    @Test
    fun `dismiss predicate can target concrete overlay by identity`() {
        val c = OverlayController()
        c.show(deletedSheet)
        c.show(trashConfirm)

        assertTrue(c.dismiss { it == deletedSheet })
        assertEquals(listOf(trashConfirm), c.stack.value)
    }
}

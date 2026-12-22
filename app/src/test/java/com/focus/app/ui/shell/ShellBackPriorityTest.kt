package com.focus.app.ui.shell

import com.focus.app.core.SortMode
import com.focus.app.core.TaskKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 外壳返回键浮层优先级契约（#13 §4.4）：控制器栈顶浮层 → 桥接浮层 → sheet / 路由 / 标签页。
 * 纯 JVM，不依赖 Compose / Context；锁定 [shellBackConsumed] 的先后顺序。
 * 桥接收起动作以 lambda 注入，控制器不再直接持有 [UiBridge]。
 */
class ShellBackPriorityTest {

    private val sortMenu = GlassOverlay.TaskSortMenu(TaskKind.TODAY, SortMode.EARLIEST)
    private val trashConfirm = GlassOverlay.ConfirmClearTrash(3)

    @Test
    fun `controller top overlay dismisses before bridge fallback`() {
        val controller = OverlayController()
        val bridge = UiBridge()
        controller.show(sortMenu)
        controller.show(trashConfirm)
        bridge.showSort.value = true

        // 第一次返回：先收控制器栈顶（清空确认胶囊），桥接排序气泡保持展开。
        assertTrue(shellBackConsumed(controller, bridge::dismissTopmost))
        assertEquals(listOf(sortMenu), controller.stack.value)
        assertTrue("控制器未空前桥接浮层不应被收", bridge.showSort.value)

        // 第二次返回：收控制器排序菜单。
        assertTrue(shellBackConsumed(controller, bridge::dismissTopmost))
        assertEquals(emptyList<GlassOverlay>(), controller.stack.value)
        assertTrue(bridge.showSort.value)

        // 控制器空：回退桥接浮层。
        assertTrue(shellBackConsumed(controller, bridge::dismissTopmost))
        assertFalse(bridge.showSort.value)

        // 两者皆空：不再消费，外层走 sheet / 路由 / 标签页返回。
        assertFalse(shellBackConsumed(controller, bridge::dismissTopmost))
    }

    @Test
    fun `empty controller delegates to bridge overlay`() {
        val controller = OverlayController()
        val bridge = UiBridge()
        bridge.showDeleteConfirm.value = true

        assertTrue(shellBackConsumed(controller, bridge::dismissTopmost))
        assertFalse(bridge.showDeleteConfirm.value)
        assertFalse(shellBackConsumed(controller, bridge::dismissTopmost))
    }

    @Test
    fun `both empty reports not consumed`() {
        val controller = OverlayController()
        val bridge = UiBridge()
        assertFalse(shellBackConsumed(controller, bridge::dismissTopmost))
    }
}

package com.focus.app.ui.shell

import com.focus.app.core.SortMode
import com.focus.app.domain.model.TaskKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 外壳返回键浮层优先级契约（#13 §4.4）：控制器栈顶浮层 → 桥接浮层 → sheet / 路由 / 标签页。
 * 纯 JVM，不依赖 Compose / Context；锁定 [shellBackConsumed] 的先后顺序。
 * 桥接收起动作以 lambda 注入，控制器与桥接类型解耦；下方 [FakeBridge] 仅作测试替身。
 */
class ShellBackPriorityTest {

    /** 测试替身：等价旧 UiBridge 的「有浮层 / 收起最外层」判定，桥接类型不进控制器。 */
    private class FakeBridge(var open: Boolean = false) {
        fun hasOverlay(): Boolean = open
        fun dismissTopmost(): Boolean = if (open) { open = false; true } else false
    }

    private val sortMenu = GlassOverlay.TaskSortMenu(TaskKind.TODAY, SortMode.EARLIEST)
    private val trashConfirm = GlassOverlay.ConfirmClearTrash(3)

    @Test
    fun `controller top overlay dismisses before bridge fallback`() {
        val controller = OverlayController()
        val bridge = FakeBridge()
        controller.show(sortMenu)
        controller.show(trashConfirm)
        bridge.open = true

        // 第一次返回：先收控制器栈顶（清空确认胶囊），桥接排序气泡保持展开。
        assertTrue(shellBackConsumed(controller, bridge::dismissTopmost))
        assertEquals(listOf(sortMenu), controller.stack.value)
        assertTrue("控制器未空前桥接浮层不应被收", bridge.open)

        // 第二次返回：收控制器排序菜单。
        assertTrue(shellBackConsumed(controller, bridge::dismissTopmost))
        assertEquals(emptyList<GlassOverlay>(), controller.stack.value)
        assertTrue(bridge.open)

        // 控制器空：回退桥接浮层。
        assertTrue(shellBackConsumed(controller, bridge::dismissTopmost))
        assertFalse(bridge.open)

        // 两者皆空：不再消费，外层走 sheet / 路由 / 标签页返回。
        assertFalse(shellBackConsumed(controller, bridge::dismissTopmost))
    }

    @Test
    fun `empty controller delegates to bridge overlay`() {
        val controller = OverlayController()
        val bridge = FakeBridge(open = true)

        assertTrue(shellBackConsumed(controller, bridge::dismissTopmost))
        assertFalse(bridge.open)
        assertFalse(shellBackConsumed(controller, bridge::dismissTopmost))
    }

    @Test
    fun `both empty reports not consumed`() {
        val controller = OverlayController()
        val bridge = FakeBridge()
        assertFalse(shellBackConsumed(controller, bridge::dismissTopmost))
    }
}

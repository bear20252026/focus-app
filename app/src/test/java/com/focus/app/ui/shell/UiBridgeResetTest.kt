package com.focus.app.ui.shell

import com.focus.app.ui.navigation.ActSheet
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.core.SortMode
import com.focus.app.domain.model.TaskKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 外壳瞬态浮层态复位契约（纯 JVM，不依赖 Compose 运行时 / Android Context）。
 *
 * #18 / PR2 收口后的归属：
 * - 计时面板 / 活动弹层归 [FocusShell]，路由切换由 [FocusShell.resetTransient] 复位；
 * - 一次性弹起容器（sheet / 气泡 / 确认胶囊）归 [OverlayController] 栈，路由切换由 [OverlayController.clear] 复位；
 * - 页内编辑态、草稿脏标记、气泡开关归所属特性 ViewModel（Dashboard / Activity），不在外壳重复持有。
 */
class UiBridgeResetTest {

    private val sortMenu = GlassOverlay.TaskSortMenu(TaskKind.TODAY, SortMode.EARLIEST)
    private val trashConfirm = GlassOverlay.ConfirmClearTrash(3)
    private val settingsModal = GlassOverlay.SettingsModal(SettingsSheetKind.SESSION)

    /** 把外壳瞬态开关与控制器浮层栈全部置成「已展开 / 非默认」状态。 */
    private fun seedOpen(shell: FocusShell, controller: OverlayController) {
        shell.openTimer()
        shell.openActSheet(ActSheet.ADD)
        controller.show(sortMenu)
        controller.show(trashConfirm)
        controller.show(settingsModal)
    }

    /** 复位后逐字段断言：计时面板 / 活动弹层关闭，浮层栈清空，路由与提示保留。 */
    @Test
    fun reset_clearsEveryPopupField() {
        val shell = FocusShell(FocusRoute.Activity)
        val controller = OverlayController()
        shell.showHint("提示")
        seedOpen(shell, controller)

        shell.resetTransient()
        controller.clear()

        assertFalse("计时面板必须复位", shell.timerSheetOpen)
        assertEquals(ActSheet.NONE, shell.actSheet)
        assertTrue("复位后控制器浮层栈应为空", controller.stack.value.isEmpty())
        assertFalse(controller.hasOverlay())
        assertEquals("提示", shell.hint)
    }

    /** 任务总览 → 子页（带脏浮层）→ 返回：外壳钩子复位后不留任何展开浮层。 */
    @Test
    fun enterTaskListThenBack_bridgeHasNoOpenPopup() {
        val shell = FocusShell(FocusRoute.Tasks)
        val controller = OverlayController()

        seedOpen(shell, controller)

        // 与 AppShell LaunchedEffect(route) 等价：resetTransient + controller.clear。
        shell.resetTransient()
        controller.clear()

        assertFalse(shell.timerSheetOpen)
        assertEquals(ActSheet.NONE, shell.actSheet)
        assertTrue(controller.stack.value.isEmpty())
    }
}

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
 * 背景：旧 `UiBridge` 自持全部弹层 / 草稿字段，路由切换由 `reset()` 统一复位。#18 拆分后：
 * - 外壳瞬态编辑态 / 气泡 / 计时面板 / 活动弹层归 [FocusShell]，路由切换由 [FocusShell.resetTransient] 复位；
 * - 一次性弹起容器（sheet / 气泡 / 确认胶囊）归 [OverlayController] 栈，路由切换由 [OverlayController.clear] 复位；
 * - 表单草稿（任务草稿 / 添加活动草稿及其 kind / 时间 / 关联任务 / 工作内容行）归所属特性 ViewModel，
 *   经 SavedStateHandle 存活，不在外壳复位链内（持久化 / 回填契约见 TaskDraftSavedStateTest /
 *   AddActivityDraftSavedStateTest）。
 *
 * 本测试锁定：复位必须清掉外壳侧**全部**瞬态浮层 / 编辑开关与整段浮层栈，不允许只收一部分。
 */
class UiBridgeResetTest {

    private val sortMenu = GlassOverlay.TaskSortMenu(TaskKind.TODAY, SortMode.EARLIEST)
    private val trashConfirm = GlassOverlay.ConfirmClearTrash(3)
    private val settingsModal = GlassOverlay.SettingsModal(SettingsSheetKind.SESSION)

    /** 把外壳瞬态开关与控制器浮层栈全部置成「已展开 / 非默认」脏状态。 */
    private fun seedOpen(shell: FocusShell, controller: OverlayController) {
        shell.toggleDashEditing()
        shell.setActMenu(true)
        shell.setActEditing(true)
        shell.setAddCardOpen(true)
        shell.setDirty(true)
        shell.setDiscardAsked(true)
        shell.setTimerSheet(true)
        shell.openActSheet(ActSheet.ADD)
        controller.show(sortMenu)
        controller.show(trashConfirm)
        controller.show(settingsModal)
    }

    /** 复位后逐字段断言：编辑态 / 气泡 / 丢弃确认 / 计时面板 / 活动弹层回到关闭 / 默认，浮层栈清空。 */
    @Test
    fun reset_clearsEveryPopupField() {
        val shell = FocusShell(FocusRoute.Activity)
        val controller = OverlayController()
        seedOpen(shell, controller)

        shell.resetTransient()
        controller.clear()

        // 外壳编辑态 / 气泡 / 草稿脏标记 / 丢弃确认
        assertFalse("仪表板编辑态必须复位", shell.dashEditing)
        assertFalse("活动更多菜单态必须复位", shell.actMenuOpen)
        assertFalse("活动编辑态必须复位", shell.actEditing)
        assertFalse("添加卡片二级 Sheet 态必须复位", shell.addCardOpen)
        assertFalse("草稿脏标记必须复位", shell.dirty)
        assertFalse("放弃更改确认态必须复位", shell.discardAsked)
        // 计时面板 / 活动弹层
        assertFalse("计时面板必须复位", shell.timerSheetOpen)
        assertEquals(ActSheet.NONE, shell.actSheet)
        // 控制器浮层栈整段清空
        assertTrue("复位后控制器浮层栈应为空", controller.stack.value.isEmpty())
        assertFalse(controller.hasOverlay())
    }

    /**
     * 路由场景：任务总览 → 进「今日」子页（期间可展开任意气泡 / sheet）→ 返回总览。
     * 外壳在路由切换时调用的复位钩子即 [FocusShell.resetTransient] 与 [OverlayController.clear]；
     * 这里模拟该链路，断言返回后外壳不留任何展开态（遮罩宿主再挂回总览时不会读到脏状态）。
     */
    @Test
    fun enterTaskListThenBack_bridgeHasNoOpenPopup() {
        val shell = FocusShell(FocusRoute.Tasks)
        val controller = OverlayController()

        // 进子页前：先把各瞬态开关 / 浮层置脏，模拟子页内操作过气泡 / 滚轮 / 确认框。
        seedOpen(shell, controller)

        // 路由切换（AppShell LaunchedEffect(route) 触发的等价复位）。
        shell.resetTransient()
        controller.clear()

        // 外壳瞬态开关
        assertFalse(shell.dashEditing)
        assertFalse(shell.actMenuOpen)
        assertFalse(shell.actEditing)
        assertFalse(shell.addCardOpen)
        assertFalse(shell.dirty)
        assertFalse(shell.discardAsked)
        assertFalse(shell.timerSheetOpen)
        assertEquals(ActSheet.NONE, shell.actSheet)
        // 控制器浮层栈
        assertTrue(controller.stack.value.isEmpty())
    }
}

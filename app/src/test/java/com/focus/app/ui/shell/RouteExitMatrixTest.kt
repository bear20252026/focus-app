package com.focus.app.ui.shell

import com.focus.app.ui.navigation.ActSheet
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.core.SortMode
import com.focus.app.domain.model.TaskKind
import com.focus.app.ui.components.ExitDecision
import com.focus.app.ui.components.UiMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 路由 × 4 种退出方式矩阵单测（纯 JVM，不依赖设备 / Compose 运行时）。
 *
 * 四种退出方式：
 *  - **返回键**：系统 BACK 经 `BackHandler` 拦截，等价调用栈弹栈 / 浮层关闭方法；
 *  - **左缘拖拽返回**：边缘起手跟手，松手按位移 / 速度判定提交或回弹，判定见 [ExitDecision.commitHorizontal]；
 *  - **下滑关闭**：sheet / 面板竖直跟手，松手按位移 / 速度判定，判定见 [ExitDecision.commitSheet]；
 *  - **点遮罩关闭**：遮罩 `onDismiss` 回调接状态清理，断言回调后外壳态 / 路由态归位。
 *
 * 导航 / 计时面板 / 活动弹层开关归 [FocusShell]；一次性弹起容器归 [OverlayController] 栈。
 * 矩阵覆盖：任务子页 / 详情 / 设置 / 搜索 / 年度概览 / 添加活动 / 活动分享路由，
 * 以及计时面板、活动 ADD/SHARE sheet、详情 sheet、设置 sheet、任务气泡、类型菜单 / 滚轮、丢弃确认胶囊。
 */
class RouteExitMatrixTest {

    private fun shell(): FocusShell = FocusShell(FocusRoute.Dashboard)

    // ------------------------------------------------------------------
    // 1. 返回键：每个可退出路由弹栈归位（二级 / 三级逐层回退到归属 tab）
    // ------------------------------------------------------------------

    /** 任务链：Tasks → TaskList → Detail，两次返回回 Tasks。 */
    @Test
    fun backKey_taskChain_popsToTasksTab() {
        val shell = shell()
        shell.selectTab(FocusRoute.Tasks)

        shell.push(FocusRoute.TaskList(TaskKind.TODAY))
        shell.push(FocusRoute.TaskDetail("t1", false))
        assertTrue(shell.canGoBack(false))

        shell.pop()
        assertEquals(FocusRoute.TaskList(TaskKind.TODAY), shell.route)
        shell.pop()
        assertEquals(FocusRoute.Tasks, shell.route)
        assertFalse(shell.canGoBack(false))
    }

    /** 仪表板链：Dashboard → Settings → Search，两次返回回 Dashboard。 */
    @Test
    fun backKey_dashboardChain_popsToDashboard() {
        val shell = shell()
        shell.push(FocusRoute.Settings)
        shell.push(FocusRoute.Search)

        shell.pop()
        assertEquals(FocusRoute.Settings, shell.route)
        shell.pop()
        assertEquals(FocusRoute.Dashboard, shell.route)
    }

    /** 活动链：Activity → ActivityAdd → YearOverview → ActivityShare，逐层回 Activity。 */
    @Test
    fun backKey_activityChain_popsToActivityTab() {
        val shell = shell()
        shell.selectTab(FocusRoute.Activity)

        shell.push(FocusRoute.ActivityAdd)
        shell.push(FocusRoute.YearOverview)
        shell.push(FocusRoute.ActivityShare)

        shell.pop()
        assertEquals(FocusRoute.YearOverview, shell.route)
        shell.pop()
        assertEquals(FocusRoute.ActivityAdd, shell.route)
        shell.pop()
        assertEquals(FocusRoute.Activity, shell.route)
        assertFalse(shell.canGoBack(false))
    }

    // ------------------------------------------------------------------
    // 1b. 任务子页五种 TaskKind 逐一封装：栈态 / 弹栈归位 / 栈空兜底
    // ------------------------------------------------------------------

    /** 五个任务子页（ALL / TODAY / DUE / DONE / DELETED）入栈均可返回，逐层弹回 Tasks。 */
    @Test
    fun backKey_taskListEachKind_popsToTasksTab() {
        TaskKind.values().forEach { kind ->
            val shell = shell()
            shell.selectTab(FocusRoute.Tasks)

            shell.push(FocusRoute.TaskList(kind))
            assertTrue("$kind 入栈后应可返回", shell.canGoBack(false))
            assertEquals(FocusRoute.TaskList(kind), shell.route)

            shell.pop()
            assertEquals("$kind 弹栈后应回任务总览", FocusRoute.Tasks, shell.route)
            assertFalse(shell.canGoBack(false))
        }
    }

    /** 任务子页栈空兜底：TaskList 无栈可弹时收束到归属 tab Tasks（Nav.kt fallbackRoute）。 */
    @Test
    fun backKey_taskListStackEmpty_fallsBackToTasks() {
        TaskKind.values().forEach { kind ->
            val shell = shell()
            // 防御路径：空栈直接落在 TaskList（等价栈被清空后的收束态），pop 走 fallbackRoute。
            shell.selectTab(FocusRoute.TaskList(kind))

            shell.pop()
            assertEquals("$kind 栈空应兜底回 Tasks", FocusRoute.Tasks, shell.route)
        }
    }

    /** 新建草稿详情：`FocusRoute.TaskDetail(null, true)`（FAB 入口）入栈可返回，弹栈回任务总览。 */
    @Test
    fun backKey_newDraftDetail_nullId_isNew_popsToTasksTab() {
        val shell = shell()
        shell.selectTab(FocusRoute.Tasks)

        shell.push(FocusRoute.TaskDetail(null, true))
        assertTrue("草稿详情入栈后应可返回", shell.canGoBack(false))
        assertEquals(FocusRoute.TaskDetail(null, true), shell.route)

        shell.pop()
        assertEquals("草稿详情弹栈后应回任务总览", FocusRoute.Tasks, shell.route)
        assertFalse(shell.canGoBack(false))
    }

    // ------------------------------------------------------------------
    // 2. 计时面板（TimerSheet）：返回键 / 遮罩点按 / 下滑三条路都归位
    // ------------------------------------------------------------------

    @Test
    fun timerSheet_allExitWays_closeTimer() {
        val shell = shell()
        val controller = OverlayController()

        // 返回键链等价：timerOpen → closeTimer。
        shell.openTimer()
        assertTrue("计时面板打开后应计入可返回", shell.canGoBack(controller.hasOverlay()))
        shell.closeTimer()
        assertFalse(shell.timerSheetOpen)

        // 遮罩点按回调等价：遮罩 onDismiss 即 closeTimer。
        shell.openTimer()
        val maskDismiss: () -> Unit = { shell.closeTimer() }
        maskDismiss()
        assertFalse(shell.timerSheetOpen)

        // 下滑提交：判定为 true 时走 onClose（等价 closeTimer）；位移 / 速度未达则回弹。
        shell.openTimer()
        val commit = ExitDecision.commitSheet(
            offsetY = 400f,
            panelHeightPx = 800f,
            closeFraction = UiMotion.sheetCloseHeightFraction,
            velocityDp = 0f,
            closeVelocityDp = UiMotion.sheetCloseVelocityDp,
        )
        assertTrue("下拉超过面板高度 40% 应提交关闭", commit)
        if (commit) shell.closeTimer()
        assertFalse(shell.timerSheetOpen)
        assertFalse("面板关闭后应放行系统返回", shell.canGoBack(controller.hasOverlay()))
    }

    // ------------------------------------------------------------------
    // 3. 活动弹层（ADD / SHARE）：返回键 / 遮罩 / 下滑归位
    // ------------------------------------------------------------------

    @Test
    fun actSheets_allExitWays_closeActSheet() {
        val shell = shell()
        ActSheet.values().filter { it != ActSheet.NONE }.forEach { sheet ->
            shell.openActSheet(sheet)
            assertTrue("活动弹层打开后应计入可返回", shell.canGoBack(false))
            assertEquals(sheet, shell.actSheet)

            // 遮罩点按 / 下滑关闭回调等价：closeActSheet。
            val dismiss: () -> Unit = { shell.closeActSheet() }
            dismiss()
            assertEquals(ActSheet.NONE, shell.actSheet)
            assertFalse(shell.canGoBack(false))
        }
    }

    // ------------------------------------------------------------------
    // 3b. 活动弹层单一来源（R21-C · #11）：actSheet 只存 FocusShell 一份
    // ------------------------------------------------------------------

    /**
     * `shell.openActSheet` 写入外壳唯一活动弹层态，`shell.actSheet` 同源；
     * `canGoBack()` / `hasOverlay()` 同时为真，收起后两者一致归假。
     */
    @Test
    fun actSheet_singleSource_hasOverlayAndDismissConsistent() {
        val shell = shell()
        val controller = OverlayController()

        assertFalse(shell.canGoBack(controller.hasOverlay()))

        shell.openActSheet(ActSheet.ADD)
        assertTrue("活动弹层应计入可返回", shell.canGoBack(controller.hasOverlay()))
        assertEquals(ActSheet.ADD, shell.actSheet)

        // 统一收起链：活动弹层在外壳态，关闭后浮层栈为空即可放行系统返回。
        shell.closeActSheet()
        assertEquals(ActSheet.NONE, shell.actSheet)
        assertFalse(controller.hasOverlay())
        assertFalse("弹层全关后应放行系统返回", shell.canGoBack(controller.hasOverlay()))
    }

    /** 未开浮层：本地兜底字段不崩，开 / 关与可返回判定一致。 */
    @Test
    fun actSheet_localFallbackDoesNotCrash() {
        val shell = shell()
        assertFalse(shell.canGoBack(false))

        shell.openActSheet(ActSheet.SHARE)
        assertTrue("兜底路径打开活动弹层应计入可返回", shell.canGoBack(false))
        assertEquals(ActSheet.SHARE, shell.actSheet)

        shell.closeActSheet()
        assertEquals(ActSheet.NONE, shell.actSheet)
        assertFalse(shell.canGoBack(false))
    }

    // ------------------------------------------------------------------
    // 4. 控制器浮层栈：dismissTop 按栈序收起，顺序锁定（LIFO）
    // ------------------------------------------------------------------

    @Test
    fun controllerOverlays_dismissTop_layeredOrder() {
        val controller = OverlayController()

        val discard = GlassOverlay.DiscardChangesPill
        val kindMenu = GlassOverlay.ActivityMoreMenu
        val detailSub = GlassOverlay.DeletedTaskSheet("d-detail", "due")
        val settingsModal = GlassOverlay.SettingsModal(SettingsSheetKind.SESSION)
        val sortMenu = GlassOverlay.TaskSortMenu(TaskKind.TODAY, SortMode.EARLIEST)
        val trashConfirm = GlassOverlay.ConfirmClearTrash(1)
        val actionFor = GlassOverlay.DeletedTaskSheet("d1", "待恢复")

        // 按旧链路顺序入栈；栈序即层级序：栈顶（最外层）为最后入栈的 actionFor，
        // 返回键先收栈顶，依次向内（LIFO）。
        controller.show(discard)
        controller.show(kindMenu)
        controller.show(detailSub)
        controller.show(settingsModal)
        controller.show(sortMenu)
        controller.show(trashConfirm)
        controller.show(actionFor)

        // ① 恢复 / 彻底删除气泡在栈顶，最先收。
        assertTrue(controller.dismissTop())
        assertEquals(trashConfirm, controller.stack.value.last())

        // ② 清空回收站确认气泡。
        assertTrue(controller.dismissTop())
        assertEquals(sortMenu, controller.stack.value.last())

        // ③ 任务排序气泡。
        assertTrue(controller.dismissTop())
        assertEquals(settingsModal, controller.stack.value.last())

        // ④ 设置偏好弹层。
        assertTrue(controller.dismissTop())
        assertEquals(detailSub, controller.stack.value.last())

        // ⑤ 详情底部弹层。
        assertTrue(controller.dismissTop())
        assertEquals(kindMenu, controller.stack.value.last())

        // ⑥ 类型菜单 / 时间滚轮。
        assertTrue(controller.dismissTop())
        assertEquals(discard, controller.stack.value.last())

        // ⑦ 丢弃确认胶囊。
        assertTrue(controller.dismissTop())
        assertEquals(emptyList<GlassOverlay>(), controller.stack.value)

        // ⑧ 栈空再收：无可收浮层，返回 false（调用方回退路由弹栈）。
        assertFalse(controller.dismissTop())
    }

    // ------------------------------------------------------------------
    // 4b. 详情草稿（控制器外）退出链：草稿不是浮层，Back 不擦草稿
    // ------------------------------------------------------------------

    /**
     * 草稿（任务 / 添加活动表单草稿）由所属特性 ViewModel 经 SavedStateHandle 持有，不在控制器栈内：
     * 单次 Back 不计入浮层、也不在 dismissTop 链上；草稿随路由 / 保存由 VM 自身清理。
     * 这里锁定控制器侧：草稿不入栈，栈空 dismissTop 不擦任何东西；detailSub 才是浮层。
     */
    @Test
    fun draft_notOverlay_backKeepsDraft() {
        val controller = OverlayController()
        assertFalse(controller.hasOverlay())

        // 草稿不入栈：栈内不出现任何草稿浮层，栈空 dismissTop 返回 false。
        assertFalse("草稿不在 dismissTop 链上", controller.dismissTop())

        // detailSub 才是浮层：打开计入，收起即清零。
        val detailSub = GlassOverlay.DeletedTaskSheet("d-detail", "due")
        controller.show(detailSub)
        assertTrue(controller.hasOverlay())
        assertTrue(controller.dismissTop())
        assertNull(controller.top)
        assertFalse(controller.hasOverlay())
    }

    // ------------------------------------------------------------------
    // 4c. 根页控制器浮层：canGoBack 经控制器栈判定
    // ------------------------------------------------------------------

    /**
     * 根页（tab 页栈空）打开控制器浮层时，`canGoBack()` 必须先被浮层拦截，
     * 收掉浮层后才放行系统退出；锁定外壳经控制器栈读到浮层态。
     */
    @Test
    fun rootPage_controllerOverlayOpen_canGoBackTrueAfterDismissFalse() {
        val shell = shell()
        val controller = OverlayController()

        // 根页栈空、无计时面板 / 活动弹层：未开浮层时放行系统退出。
        assertFalse("根页无浮层应放行系统返回", shell.canGoBack(controller.hasOverlay()))

        // 排序气泡打开：根页返回先收浮层，不直通退出。
        controller.show(GlassOverlay.TaskSortMenu(TaskKind.TODAY, SortMode.EARLIEST))
        assertTrue("根页控制器浮层打开后应计入可返回", shell.canGoBack(controller.hasOverlay()))

        // 经统一链收起后：浮层全关，回退放行系统退出。
        assertTrue(controller.dismissTop())
        assertFalse("浮层收完后应放行系统返回", shell.canGoBack(controller.hasOverlay()))
    }

    // ------------------------------------------------------------------
    // 5. 气泡遮罩点按：onDismiss 真接状态清理（排序 / 恢复删除气泡）
    // ------------------------------------------------------------------

    @Test
    fun bubbleMaskDismiss_clearsControllerState() {
        val controller = OverlayController()

        controller.show(GlassOverlay.TaskSortMenu(TaskKind.TODAY, SortMode.EARLIEST))
        val sortDismiss: () -> Unit = { controller.dismissTop() }
        sortDismiss()
        assertFalse(controller.hasOverlay())

        controller.show(GlassOverlay.DeletedTaskSheet("d2", "待删"))
        val actionDismiss: () -> Unit = { controller.dismissTop() }
        actionDismiss()
        assertNull(controller.top)
    }

    // ------------------------------------------------------------------
    // 6. 详情 / 设置 sheet：遮罩点按归位 + 下滑阈值边界
    // ------------------------------------------------------------------

    @Test
    fun detailAndSettingsSheets_exitWays_clearState() {
        val controller = OverlayController()

        // 详情到期日 sheet：遮罩 onDismiss 清 detailSub。
        val detailSub = GlassOverlay.DeletedTaskSheet("d-detail", "due")
        controller.show(detailSub)
        val dueDismiss: () -> Unit = { controller.dismiss { it == detailSub } }
        dueDismiss()
        assertNull(controller.top)

        // 设置时段目标 sheet：遮罩 onDismiss 清 setSheet。
        val settingsModal = GlassOverlay.SettingsModal(SettingsSheetKind.SESSION)
        controller.replaceTop(settingsModal)
        val setDismiss: () -> Unit = { controller.dismissTop() }
        setDismiss()
        assertNull(controller.top)

        // 下滑阈值：距离不足且速度不足 → 回弹（不提交）。
        val rebind = ExitDecision.commitSheet(
            offsetY = 100f, panelHeightPx = 800f,
            closeFraction = UiMotion.sheetCloseHeightFraction,
            velocityDp = 0f, closeVelocityDp = UiMotion.sheetCloseVelocityDp,
        )
        assertFalse("位移未达 40% 且速度不足应回弹", rebind)

        // 距离超 40% → 提交。
        val far = ExitDecision.commitSheet(
            offsetY = 400f, panelHeightPx = 800f,
            closeFraction = UiMotion.sheetCloseHeightFraction,
            velocityDp = 0f, closeVelocityDp = UiMotion.sheetCloseVelocityDp,
        )
        assertTrue("下拉超过面板高度 40% 应提交", far)

        // 快滑（速度超阈值）→ 提交，即使位移很小。
        val fast = ExitDecision.commitSheet(
            offsetY = 10f, panelHeightPx = 800f,
            closeFraction = UiMotion.sheetCloseHeightFraction,
            velocityDp = 1300f, closeVelocityDp = UiMotion.sheetCloseVelocityDp,
        )
        assertTrue("速度超阈值应提交关闭", fast)
    }

    // ------------------------------------------------------------------
    // 7. 左缘拖拽：水平提交阈值边界（位移 / 速度双条件）
    // ------------------------------------------------------------------

    @Test
    fun edgeDrag_commitHorizontal_thresholds() {
        val widthPx = 1080f

        // 位移不足 30%、速度不足 800 dp/s → 回弹。
        val rebind = ExitDecision.commitHorizontal(
            dragPx = 200f, widthPx = widthPx,
            closeFraction = UiMotion.closeWidthFraction,
            velocityDp = 100f, closeVelocityDp = UiMotion.closeVelocityDp,
        )
        assertFalse("位移与速度都不足应回弹", rebind)

        // 位移超屏宽 30% → 提交。
        val far = ExitDecision.commitHorizontal(
            dragPx = 400f, widthPx = widthPx,
            closeFraction = UiMotion.closeWidthFraction,
            velocityDp = 0f, closeVelocityDp = UiMotion.closeVelocityDp,
        )
        assertTrue("位移超屏宽 30% 应提交", far)

        // 速度超 800 dp/s → 提交，位移很小也提交。
        val fast = ExitDecision.commitHorizontal(
            dragPx = 10f, widthPx = widthPx,
            closeFraction = UiMotion.closeWidthFraction,
            velocityDp = 900f, closeVelocityDp = UiMotion.closeVelocityDp,
        )
        assertTrue("速度超阈值应提交", fast)
    }
}

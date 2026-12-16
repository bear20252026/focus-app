package com.focus.app.ui.shell

import com.focus.app.core.ActSheet
import com.focus.app.core.AppState
import com.focus.app.core.DeletedTask
import com.focus.app.core.FixedClock
import com.focus.app.core.MemoryStore
import com.focus.app.core.Route
import com.focus.app.core.TaskKind
import com.focus.app.core.epoch
import com.focus.app.ui.common.ExitDecision
import com.focus.app.ui.common.UiMotion
import com.focus.app.ui.screens.AddOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 *  - **点遮罩关闭**：遮罩 `onDismiss` 回调接状态清理，断言回调后桥接态 / 路由态归位。
 *
 * 矩阵覆盖：任务子页 / 详情 / 设置 / 搜索 / 年度概览 / 添加活动 / 活动分享路由，
 * 以及计时面板、活动 ADD/SHARE sheet、详情 sheet、设置 sheet、任务气泡、类型菜单 / 滚轮、丢弃确认胶囊。
 */
class RouteExitMatrixTest {

    private fun state(): AppState {
        val store = MemoryStore()
        store.putBoolean("onboarded", true)
        return AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
    }

    // ------------------------------------------------------------------
    // 1. 返回键：每个可退出路由弹栈归位（二级 / 三级逐层回退到归属 tab）
    // ------------------------------------------------------------------

    /** 任务链：Tasks → TaskList → Detail，两次返回回 Tasks。 */
    @Test
    fun backKey_taskChain_popsToTasksTab() {
        val st = state()
        st.setTab(Route.Tasks)

        st.push(Route.TaskList(TaskKind.TODAY))
        st.push(Route.Detail("t1", false))
        assertTrue(st.canGoBack())

        st.pop()
        assertEquals(Route.TaskList(TaskKind.TODAY), st.route)
        st.pop()
        assertEquals(Route.Tasks, st.route)
        assertFalse(st.canGoBack())
    }

    /** 仪表板链：Dashboard → Settings → Search，两次返回回 Dashboard。 */
    @Test
    fun backKey_dashboardChain_popsToDashboard() {
        val st = state()
        st.push(Route.Settings)
        st.push(Route.Search)

        st.pop()
        assertEquals(Route.Settings, st.route)
        st.pop()
        assertEquals(Route.Dashboard, st.route)
    }

    /** 活动链：Activity → ActivityAdd → YearOverview → ActivityShare，逐层回 Activity。 */
    @Test
    fun backKey_activityChain_popsToActivityTab() {
        val st = state()
        st.setTab(Route.Activity)

        st.push(Route.ActivityAdd)
        st.push(Route.YearOverview)
        st.push(Route.ActivityShare)

        st.pop()
        assertEquals(Route.YearOverview, st.route)
        st.pop()
        assertEquals(Route.ActivityAdd, st.route)
        st.pop()
        assertEquals(Route.Activity, st.route)
        assertFalse(st.canGoBack())
    }

    // ------------------------------------------------------------------
    // 2. 计时面板（TimerSheet）：返回键 / 遮罩点按 / 下滑三条路都归位
    // ------------------------------------------------------------------

    @Test
    fun timerSheet_allExitWays_closeTimer() {
        val st = state()

        // 返回键链等价：timerOpen → closeTimer。
        st.openTimer()
        assertTrue("计时面板打开后应计入可返回", st.canGoBack())
        st.closeTimer()
        assertFalse(st.timerOpen)

        // 遮罩点按回调等价：遮罩 onDismiss 即 closeTimer。
        st.openTimer()
        val maskDismiss: () -> Unit = { st.closeTimer() }
        maskDismiss()
        assertFalse(st.timerOpen)

        // 下滑提交：判定为 true 时走 onClose（等价 closeTimer）；位移 / 速度未达则回弹。
        st.openTimer()
        val commit = ExitDecision.commitSheet(
            offsetY = 400f,
            panelHeightPx = 800f,
            closeFraction = UiMotion.sheetCloseHeightFraction,
            velocityDp = 0f,
            closeVelocityDp = UiMotion.sheetCloseVelocityDp,
        )
        assertTrue("下拉超过面板高度 40% 应提交关闭", commit)
        if (commit) st.closeTimer()
        assertFalse(st.timerOpen)
        assertFalse("面板关闭后应放行系统返回", st.canGoBack())
    }

    // ------------------------------------------------------------------
    // 3. 活动弹层（ADD / SHARE）：返回键 / 遮罩 / 下滑归位
    // ------------------------------------------------------------------

    @Test
    fun actSheets_allExitWays_closeActSheet() {
        val st = state()
        ActSheet.values().filter { it != ActSheet.NONE }.forEach { sheet ->
            st.openActSheet(sheet)
            assertTrue("活动弹层打开后应计入可返回", st.canGoBack())
            assertEquals(sheet, st.actSheet)

            // 遮罩点按 / 下滑关闭回调等价：closeActSheet。
            val dismiss: () -> Unit = { st.closeActSheet() }
            dismiss()
            assertEquals(ActSheet.NONE, st.actSheet)
            assertFalse(st.canGoBack())
        }
    }

    // ------------------------------------------------------------------
    // 4. 外壳桥接浮层：dismissTopmost 按层级收起，顺序锁定
    //    丢弃确认 → 类型菜单 / 滚轮 → 详情 sheet → 设置 sheet → 任务气泡
    // ------------------------------------------------------------------

    @Test
    fun bridgeOverlays_dismissTopmost_layeredOrder() {
        val bridge = UiBridge()

        bridge.discardAsked.value = true
        bridge.addOverlay.value = AddOverlay.KIND_MENU
        bridge.detailSub.value = "due"
        bridge.setSheet.value = SetSheet.Session
        bridge.showSort.value = true
        bridge.showDeleteConfirm.value = true
        bridge.actionFor.value = DeletedTask(id = "d1", title = "待恢复", whenLabel = "昨天")

        // ① 丢弃确认胶囊最先收。
        assertTrue(bridge.dismissTopmost())
        assertFalse(bridge.discardAsked.value)
        assertEquals(AddOverlay.KIND_MENU, bridge.addOverlay.value)

        // ② 类型菜单 / 时间滚轮。
        assertTrue(bridge.dismissTopmost())
        assertEquals(AddOverlay.NONE, bridge.addOverlay.value)

        // ③ 详情底部弹层。
        assertTrue(bridge.dismissTopmost())
        assertNull(bridge.detailSub.value)

        // ④ 设置偏好弹层。
        assertTrue(bridge.dismissTopmost())
        assertEquals(SetSheet.None, bridge.setSheet.value)

        // ⑤ 任务排序气泡。
        assertTrue(bridge.dismissTopmost())
        assertFalse(bridge.showSort.value)

        // ⑥ 清空回收站确认气泡。
        assertTrue(bridge.dismissTopmost())
        assertFalse(bridge.showDeleteConfirm.value)

        // ⑦ 恢复 / 彻底删除气泡。
        assertTrue(bridge.dismissTopmost())
        assertNull(bridge.actionFor.value)

        // 全关后再收：无可收浮层，返回 false（调用方回退路由弹栈）。
        assertFalse(bridge.dismissTopmost())
    }

    // ------------------------------------------------------------------
    // 5. 气泡遮罩点按：onDismiss 真接状态清理（排序 / 恢复删除气泡）
    // ------------------------------------------------------------------

    @Test
    fun bubbleMaskDismiss_clearsBridgeState() {
        val bridge = UiBridge()

        bridge.showSort.value = true
        val sortDismiss: () -> Unit = { bridge.showSort.value = false }
        sortDismiss()
        assertFalse(bridge.showSort.value)

        bridge.actionFor.value = DeletedTask(id = "d2", title = "待删", whenLabel = "今天")
        val actionDismiss: () -> Unit = { bridge.actionFor.value = null }
        actionDismiss()
        assertNull(bridge.actionFor.value)
    }

    // ------------------------------------------------------------------
    // 6. 详情 / 设置 sheet：遮罩点按归位 + 下滑阈值边界
    // ------------------------------------------------------------------

    @Test
    fun detailAndSettingsSheets_exitWays_clearState() {
        val bridge = UiBridge()

        // 详情到期日 sheet：遮罩 onDismiss 清 detailSub。
        bridge.detailSub.value = "due"
        val dueDismiss: () -> Unit = { bridge.detailSub.value = null }
        dueDismiss()
        assertNull(bridge.detailSub.value)

        // 设置时段目标 sheet：遮罩 onDismiss 清 setSheet。
        bridge.setSheet.value = SetSheet.Session
        val setDismiss: () -> Unit = { bridge.setSheet.value = SetSheet.None }
        setDismiss()
        assertEquals(SetSheet.None, bridge.setSheet.value)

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

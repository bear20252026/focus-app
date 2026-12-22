package com.focus.app.ui.shell

import com.focus.app.core.ActSheet
import com.focus.app.core.DeletedTask
import com.focus.app.core.Record
import com.focus.app.ui.feature.activity.AddOverlay
import com.focus.app.ui.feature.tasks.TaskDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 外壳桥接弹层态复位契约（纯 JVM，不依赖 Compose 运行时 / Android Context）。
 *
 * 背景：任务子页 / 详情 / 添加活动 / 设置的弹层开关原先记在各屏本地 `remember`，出屏即销毁；
 * 迁入外壳 [UiBridge] 后，路由切换必须由 `AppShell` 的 `LaunchedEffect(route) { bridge.reset() }`
 * 等价复位。本测试锁定：reset() 必须清掉**全部**弹层字段，不允许只收一部分；
 * 任一后续新增弹层态若漏进 reset()，这里会直接红。
 */
class UiBridgeResetTest {

    /** 把桥接所有弹层字段置成「已展开 / 非默认」的脏状态。 */
    private fun seedOpen(bridge: UiBridge) {
        bridge.dashEditing.value = true
        bridge.actSelectedMs.value = 1_700_000_000_000L
        bridge.showSort.value = true
        bridge.showDeleteConfirm.value = true
        bridge.actionFor.value = DeletedTask(id = "t-del", title = "待恢复", whenLabel = "昨天")
        bridge.detailSub.value = "due"
        bridge.draft.value = TaskDraft(title = "草稿", note = "备注", due = "2026-12-15", segments = 3, minutes = 25)
        bridge.addOverlay.value = AddOverlay.KIND_MENU
        bridge.discardAsked.value = true
        bridge.addKind.value = Record.KIND_SHORT
        bridge.addDirty.value = true
        bridge.addStartMs.value = 1_700_000_000_000L
        bridge.addEndMs.value = 1_700_000_900_000L
        bridge.addTaskId.value = "t-1"
        bridge.addWorkRows.clear()
        bridge.addWorkRows.add("第一行草稿")
        bridge.addWorkRows.add("")
        bridge.actSheet.value = ActSheet.ADD
        bridge.setSheet.value = SetSheet.Session
    }

    /** 复位后逐字段断言：任务子页三态、详情两态、添加活动六态、设置一态全部回到关闭 / 默认。 */
    @Test
    fun reset_clearsEveryPopupField() {
        val bridge = UiBridge()
        seedOpen(bridge)

        bridge.reset()

        // 活动页选中日期是跨页保留态（进分享页 / 从年概览返回仍落在原日期），reset 不清空。
        assertEquals(1_700_000_000_000L, bridge.actSelectedMs.value)
        assertFalse("仪表板编辑态必须复位", bridge.dashEditing.value)
        // 任务子页（TaskList）
        assertFalse("排序浮层必须复位", bridge.showSort.value)
        assertFalse("清空回收站确认浮层必须复位", bridge.showDeleteConfirm.value)
        assertNull("恢复 / 彻底删除浮层目标必须复位", bridge.actionFor.value)
        // 任务详情（Detail）
        assertNull("详情底部弹层必须复位", bridge.detailSub.value)
        assertNull("详情草稿必须复位", bridge.draft.value)
        // 添加活动（ActivityAdd）
        assertEquals(AddOverlay.NONE, bridge.addOverlay.value)
        assertFalse("放弃更改胶囊必须复位", bridge.discardAsked.value)
        assertEquals(Record.KIND_FOCUS, bridge.addKind.value)
        assertFalse("脏标记必须复位", bridge.addDirty.value)
        assertEquals(0L, bridge.addStartMs.value)
        assertEquals(0L, bridge.addEndMs.value)
        assertNull("关联任务必须复位", bridge.addTaskId.value)
        assertEquals("工作内容草稿必须复位", listOf(""), bridge.addWorkRows)
        // 活动弹层（Activity / Share）
        assertEquals(ActSheet.NONE, bridge.actSheet.value)
        // 设置（Settings）
        assertEquals(SetSheet.None, bridge.setSheet.value)
    }

    /**
     * 路由场景：任务总览 → 进「今日」子页（期间可展开任意气泡）→ 返回总览。
     * 外壳在路由切换时调用的复位钩子就是 [UiBridge.reset]；这里模拟该链路，
     * 断言返回后桥接不留任何展开态（遮罩宿主再挂回总览时不会读到脏状态）。
     */
    @Test
    fun enterTaskListThenBack_bridgeHasNoOpenPopup() {
        val bridge = UiBridge()

        // 进子页前：先把各弹层触发态全部置脏，模拟子页内操作过气泡 / 滚轮 / 确认框。
        seedOpen(bridge)

        // 路由切换（AppShell LaunchedEffect(route) 触发的等价复位）。
        bridge.reset()

        // 任务子页三态
        assertFalse(bridge.showSort.value)
        assertFalse(bridge.showDeleteConfirm.value)
        assertNull(bridge.actionFor.value)
        // 详情两态
        assertNull(bridge.detailSub.value)
        assertNull(bridge.draft.value)
        // 添加活动六态
        assertEquals(AddOverlay.NONE, bridge.addOverlay.value)
        assertFalse(bridge.discardAsked.value)
        assertEquals(Record.KIND_FOCUS, bridge.addKind.value)
        assertFalse(bridge.addDirty.value)
        assertEquals(0L, bridge.addStartMs.value)
        assertEquals(0L, bridge.addEndMs.value)
        assertNull("关联任务必须复位", bridge.addTaskId.value)
        assertEquals("工作内容草稿必须复位", listOf(""), bridge.addWorkRows)
        // 活动弹层一态
        assertEquals(ActSheet.NONE, bridge.actSheet.value)
        // 设置一态
        assertEquals(SetSheet.None, bridge.setSheet.value)
    }
}

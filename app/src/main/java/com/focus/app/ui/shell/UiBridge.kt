package com.focus.app.ui.shell

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import com.focus.app.core.ActSheet
import com.focus.app.core.DeletedTask
import com.focus.app.core.OverlayBridge
import com.focus.app.core.Record
import com.focus.app.ui.feature.activity.AddOverlay
import com.focus.app.ui.feature.tasks.TaskDraft

/**
 * 设置屏底部弹层（与 SettingsScreen 内部状态对齐，外壳持有）。
 */
internal enum class SetSheet { None, Session, Theme, About }

/**
 * 外壳临时 UI 态桥接（只允许落在 `ui/shell/` 内）。
 *
 * 任务子页 / 详情 / 添加活动 / 设置的弹层开关原先记在各屏本地 `remember` 里；
 * 气泡菜单迁入浮层后，状态由外壳统一持有：触发控件（内容层）与弹层渲染（浮层）
 * 同读这一份，弹层组合挂在 [GlassOverlayLayer] 子树内，后续接玻璃 / backdrop 时
 * 直接在浮层子树施加，不必再回屏幕层搬运。
 *
 * 纯界面态：不进 `core/State.kt`，不落库、不持久化。
 */
internal class UiBridge : OverlayBridge {

    // ---------- 仪表板（Dashboard） ----------

    /** 仪表板编辑态（R18：按钮提升到浮层后由 AppShell 与屏幕共享）。 */
    val dashEditing: MutableState<Boolean> = mutableStateOf(false)

    // ---------- 活动页（Activity） ----------

    /** R27 活动页当前选中日期（ms）；null = 跟随今天。仅会话内 UI 态，不落库。 */
    val actSelectedMs: MutableState<Long?> = mutableStateOf(null)

    // ---------- 任务子页（TaskList） ----------

    /** 排序浮层是否展开。 */
    val showSort: MutableState<Boolean> = mutableStateOf(false)

    /** 清空回收站确认浮层是否展开。 */
    val showDeleteConfirm: MutableState<Boolean> = mutableStateOf(false)

    /** 恢复 / 彻底删除浮层的目标任务；null 表示关闭。 */
    val actionFor: MutableState<DeletedTask?> = mutableStateOf(null)

    // ---------- 任务详情（Detail） ----------

    /** 底部弹层：`due` 到期日 / `alloc` 时段分配 / `dur` 持续时长；null 表示关闭。 */
    val detailSub: MutableState<String?> = mutableStateOf(null)

    /** 详情草稿（弹层回填与内容表单共用同一份）。 */
    val draft: MutableState<TaskDraft?> = mutableStateOf(null)

    // ---------- 添加活动（ActivityAdd） ----------

    /** 浮层形态：无 / 类型菜单 / 开始滚轮 / 结束滚轮。 */
    val addOverlay: MutableState<AddOverlay> = mutableStateOf(AddOverlay.NONE)

    /** 放弃更改确认胶囊是否展开。 */
    val discardAsked: MutableState<Boolean> = mutableStateOf(false)

    /** 所选活动类型（类型菜单与内容卡片共用）。 */
    val addKind: MutableState<String> = mutableStateOf(Record.KIND_FOCUS)

    /** 是否已改动（决定退出时是否先弹「放弃更改」确认）。 */
    val addDirty: MutableState<Boolean> = mutableStateOf(false)

    /** 开始时间戳（起止滚轮共用）。 */
    val addStartMs: MutableState<Long> = mutableStateOf(0L)

    /** 结束时间戳（起止滚轮共用）。 */
    val addEndMs: MutableState<Long> = mutableStateOf(0L)

    /** 关联任务 id（仅 focus 可关联；休息类由 core 兜底写 null）。null = 不关联。 */
    val addTaskId: MutableState<String?> = mutableStateOf(null)

    /** 「工作内容」多行草稿：每行一条；保存时非空行以换行拼接落库到记录 detail。 */
    val addWorkRows = mutableStateListOf<String>("")

    // ---------- 活动页弹层（Activity / Share） ----------

    /** 活动弹层：无 / 添加活动 / 分享活动；core 经 [OverlayBridge] 只读这一份，不再自持状态。 */
    val actSheet: MutableState<ActSheet> = mutableStateOf(ActSheet.NONE)

    /** 活动页编辑卡片模式（与仪表板 [dashEditing] 同构：页内临时态，不落库、不持久化）。 */
    val actEditing: MutableState<Boolean> = mutableStateOf(false)

    /** 顶栏「更多」气泡菜单是否展开（先于编辑态被返回键收掉）。 */
    val actMenuOpen: MutableState<Boolean> = mutableStateOf(false)

    /** R27 活动页「添加卡片」二级 Sheet 是否展开（仅编辑态可开；与 actEditing 联动）。 */
    val actAddSheetOpen: MutableState<Boolean> = mutableStateOf(false)

    // ---------- 设置（Settings） ----------

    /** 偏好弹层：Session 时段目标 / Theme 主题；None 表示关闭。 */
    val setSheet: MutableState<SetSheet> = mutableStateOf(SetSheet.None)

    /**
     * 是否存在任一已展开的浮层：与 [dismissTopmost] 同一套判定，供 core `canGoBack()` 读取。
     * 气泡 / sheet / 滚轮 / 确认胶囊 / 页内编辑态任一非关闭态即返回 true；
     * `draft` 是详情表单草稿（页内输入态，不是浮层），不计作浮层——详情页单次 Back 应弹栈，
     * 不能先把草稿擦空；`addKind / addDirty / addStartMs / addEndMs` 同理是表单草稿态。
     */
    override fun hasOverlay(): Boolean = when {
        actMenuOpen.value -> true
        actAddSheetOpen.value -> true
        actEditing.value -> true
        dashEditing.value -> true
        actSheet.value != ActSheet.NONE -> true
        discardAsked.value -> true
        addOverlay.value != AddOverlay.NONE -> true
        detailSub.value != null -> true
        setSheet.value != SetSheet.None -> true
        showSort.value -> true
        showDeleteConfirm.value -> true
        actionFor.value != null -> true
        else -> false
    }

    /**
     * 按层级收起当前最外层浮层：丢弃确认胶囊 → 类型菜单 / 时间滚轮 → 详情 / 设置 sheet →
     * 任务气泡 → 页内编辑态。`draft` 表单草稿不在此链：Back 直接弹栈，草稿随路由复位清理。
     *
     * 系统返回键 / 边缘拖拽最终都收敛到这条链：先收最上层浮层，浮层全关后才回退路由弹栈。
     * 策略与手势解耦：这里只改桥接态，不碰路由。
     *
     * @return true 表示有浮层被收起；false 表示没有可收的浮层（调用方应回退路由弹栈）。
     */
    override fun dismissTopmost(): Boolean = when {
        actMenuOpen.value -> { actMenuOpen.value = false; true }
        actAddSheetOpen.value -> { actAddSheetOpen.value = false; true }
        actEditing.value -> { actEditing.value = false; true }
        dashEditing.value -> { dashEditing.value = false; true }
        actSheet.value != ActSheet.NONE -> { actSheet.value = ActSheet.NONE; true }
        discardAsked.value -> { discardAsked.value = false; true }
        addOverlay.value != AddOverlay.NONE -> { addOverlay.value = AddOverlay.NONE; true }
        detailSub.value != null -> { detailSub.value = null; true }
        setSheet.value != SetSheet.None -> { setSheet.value = SetSheet.None; true }
        showSort.value -> { showSort.value = false; true }
        showDeleteConfirm.value -> { showDeleteConfirm.value = false; true }
        actionFor.value != null -> { actionFor.value = null; true }
        else -> false
    }

    override fun actSheet(): ActSheet = actSheet.value

    override fun openActSheet(sheet: ActSheet) { actSheet.value = sheet }

    override fun closeActSheet() { actSheet.value = ActSheet.NONE }

    /**
     * 路由切换后清空残留弹层态——本地 `remember` 原本随出屏销毁，
     * 外壳持有后需要在这里等价复位。
     *
     * 注意：[actSelectedMs] 是活动页选中日期（跨页保留态，如进 ActivityShare / 从
     * YearOverview 返回后仍要落在原日期），不属于瞬态 sheet，复位时不清空；
     * 瞬态 sheet / 气泡 / 草稿态在此收口。
     */
    fun reset() {
        dashEditing.value = false
        showSort.value = false
        showDeleteConfirm.value = false
        actionFor.value = null
        detailSub.value = null
        draft.value = null
        addOverlay.value = AddOverlay.NONE
        discardAsked.value = false
        addKind.value = Record.KIND_FOCUS
        addDirty.value = false
        addStartMs.value = 0L
        addEndMs.value = 0L
        addTaskId.value = null
        addWorkRows.clear()
        addWorkRows.add("")
        actSheet.value = ActSheet.NONE
        setSheet.value = SetSheet.None
        actMenuOpen.value = false
        actEditing.value = false
        actAddSheetOpen.value = false
    }
}

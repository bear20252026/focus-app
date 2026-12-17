package com.focus.app.core

/** R27 活动页卡片编辑 Flow：Normal → EditEntry(白色编辑活动胶囊) → Editing+AddCardSheet → Editing → Normal。 */
data class ActCardEditState(
    val entryOpen: Boolean = false,
    val editing: Boolean = false,
    val sheetOpen: Boolean = false,
)

sealed interface ActCardEditOp {
    data object MoreTapped : ActCardEditOp   // 点「…」→ 仅进入「编辑活动」入口态（原位白色胶囊）
    data object EntryTapped : ActCardEditOp  // 点「编辑活动」胶囊 → 进入编辑态并滑出添加卡片 Sheet
    data object EntryDismissed : ActCardEditOp // 点空白/返回 → 恢复四钮
    data object SheetClosed : ActCardEditOp  // × / 下滑关闭 Sheet → 仍留在编辑态
    data object PlusTapped : ActCardEditOp   // 右上 + → 再开 Sheet
    data object Done : ActCardEditOp         // 右上蓝色 ✓ → 退出编辑态
    data object CancelAll : ActCardEditOp    // 返回键/离开 → 全收
}

/** 纯状态机 reducer；单测直接断言 Normal→Editing+Sheet→SheetClosed→Editing→Done→Normal。 */
fun reduceActCardEdit(s: ActCardEditState, op: ActCardEditOp): ActCardEditState = when (op) {
    ActCardEditOp.MoreTapped -> ActCardEditState(entryOpen = true)
    ActCardEditOp.EntryTapped -> if (s.entryOpen) ActCardEditState(editing = true, sheetOpen = true) else s
    ActCardEditOp.EntryDismissed -> s.copy(entryOpen = false)
    ActCardEditOp.SheetClosed -> s.copy(sheetOpen = false)
    ActCardEditOp.PlusTapped -> if (s.editing) s.copy(sheetOpen = true) else s
    ActCardEditOp.Done -> ActCardEditState()
    ActCardEditOp.CancelAll -> ActCardEditState()
}

/** 追加卡片：已存在则保持原顺序（不重复添加）。 */
fun addActCardKey(order: List<String>, key: String): List<String> =
    if (key in ACT_ALL_CARD_KEYS && key !in order) order + key else order

fun removeActCardKey(order: List<String>, key: String): List<String> = order.filter { it != key }

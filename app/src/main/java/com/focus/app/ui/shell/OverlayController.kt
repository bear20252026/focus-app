package com.focus.app.ui.shell

import com.focus.app.core.SortMode
import com.focus.app.core.TaskKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 设置页底部弹层种类（#13 §4.4）。与既有 `SetSheet` 口径对齐：
 * 会话时长 / 主题 / 关于；`NONE` 不在本枚举内——关闭即弹栈，不挂浮层。
 */
enum class SettingsSheetKind { SESSION, THEME, ABOUT }

/**
 * 外壳玻璃浮层类型闭包（#13 §4.4）。
 *
 * 分层约束：
 * - 浮层只承载「一次性弹起的容器」：sheet / 气泡菜单 / 确认胶囊 / 详情弹层；
 * - 表单草稿（任务草稿 [TaskDraft]、添加活动草稿 [AddActivityDraft]）**禁止**进入本栈，
 *   草稿态由拥有它的特性 ViewModel 经 `SavedStateHandle` 持有（配置变更 / 进程死亡存活）；
 * - 若浮层需要改写草稿（滚轮选择、排序选中），经回调路由回所属特性 ViewModel，不在浮层内自持表单。
 */
sealed interface GlassOverlay {

    /** 计时面板（底部大 sheet）。 */
    data object TimerSheet : GlassOverlay

    /** 任务排序气泡菜单；[kind] 所属子页，[current] 当前排序。 */
    data class TaskSortMenu(val kind: TaskKind, val current: SortMode) : GlassOverlay

    /** 清空回收站二次确认胶囊。 */
    data class ConfirmClearTrash(val count: Int) : GlassOverlay

    /** 回收站条目：恢复 / 彻底删除操作弹层。 */
    data class DeletedTaskSheet(val taskId: String, val title: String) : GlassOverlay

    /** 活动页顶栏「更多」气泡菜单。 */
    data object ActivityMoreMenu : GlassOverlay

    /** 活动页「添加卡片」二级 Sheet（仅编辑态可开）。 */
    data object ActivityAddCardSheet : GlassOverlay

    /** 「放弃更改」确认胶囊（添加活动草稿有改动时）。 */
    data object DiscardChangesPill : GlassOverlay

    /** 设置页底部弹层。 */
    data class SettingsModal(val sheet: SettingsSheetKind) : GlassOverlay
}

/**
 * 浮层栈控制器（#13 §4.4）。
 *
 * 单一 [stack] 只读状态流；所有变更经 [MutableStateFlow.update] 串行化，主线程 / 协程均可安全调用。
 * 栈序即层级序：栈顶（最后一个元素）为最外层浮层，返回键先收栈顶，依次向内。
 *
 * 与旧 `OverlayFacade` / `UiBridge` 的区别：本控制器只管理浮层栈，不持有任何表单草稿，
 * 也不反向依赖 core 会话门面；浮层动作回调到拥有它的特性 ViewModel。
 */
class OverlayController {

    private val _stack = MutableStateFlow<List<GlassOverlay>>(emptyList())

    /** 当前浮层栈；只读，供浮层层组合订阅。 */
    val stack: StateFlow<List<GlassOverlay>> = _stack.asStateFlow()

    /** 当前栈顶浮层；栈空为 null。 */
    val top: GlassOverlay? get() = _stack.value.lastOrNull()

    /** 入栈一个浮层（追加到栈顶）。 */
    fun show(overlay: GlassOverlay) {
        _stack.update { it + overlay }
    }

    /**
     * 替换栈顶浮层：栈非空时用 [overlay] 替换最后一个；栈空等价于 [show]。
     * 用于同级浮层之间切换（如排序菜单 → 确认胶囊），不重复堆叠。
     */
    fun replaceTop(overlay: GlassOverlay) {
        _stack.update { current ->
            if (current.isEmpty()) listOf(overlay) else current.dropLast(1) + overlay
        }
    }

    /**
     * 弹出栈顶浮层。
     * @return true 表示有浮层被收起；false 表示栈空、无可收浮层（调用方应继续走 sheet / 路由返回链）。
     */
    fun dismissTop(): Boolean {
        var removed = false
        _stack.update { current ->
            if (current.isEmpty()) {
                current
            } else {
                removed = true
                current.dropLast(1)
            }
        }
        return removed
    }

    /**
     * 收起首个匹配 [predicate] 的浮层（按栈顶向下查找，即最外层匹配项）。
     * @return true 表示有浮层被移除；false 表示栈内无匹配项。
     */
    fun dismiss(predicate: (GlassOverlay) -> Boolean): Boolean {
        var removed = false
        _stack.update { current ->
            val index = current.indexOfLast(predicate)
            if (index < 0) {
                current
            } else {
                removed = true
                current.filterIndexed { i, _ -> i != index }
            }
        }
        return removed
    }

    /** 清空整栈（路由切换 / 退出编辑态时调用）。 */
    fun clear() {
        _stack.update { emptyList() }
    }

    /** 栈内是否存在任一浮层。 */
    fun hasOverlay(): Boolean = _stack.value.isNotEmpty()
}

/**
 * 外壳返回键浮层收起优先级（纯 JVM，可测）：先收控制器栈顶浮层；栈空再回退 [dismissFallback]
 * 提供的桥接浮层收起动作；两者皆空返回 false，由外层继续走 sheet / 路由 / 标签页返回链。
 *
 * 与 AppShell `BackHandler` 链一致：计时面板 / 活动 sheet 属核心路由态，先于本判定处理。
 * 不再直接持有 [UiBridge]：壳侧把桥接收起动作以 lambda 注入，控制器与桥接类型解耦。
 */
internal fun shellBackConsumed(controller: OverlayController, dismissFallback: () -> Boolean): Boolean =
    controller.dismissTop() || dismissFallback()

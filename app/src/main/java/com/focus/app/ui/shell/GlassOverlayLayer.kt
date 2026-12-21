package com.focus.app.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.focus.app.ui.feature.activity.ActivityAction
import com.focus.app.ui.feature.activity.ActivityUiState
import com.focus.app.ui.feature.activity.AddCardSheet
import com.focus.app.ui.feature.activity.ActivityDiscardPillOverlay
import com.focus.app.ui.feature.activity.ActivityMoreMenuOverlay
import com.focus.app.ui.feature.settings.SettingsAction
import com.focus.app.ui.feature.settings.SettingsUiState
import com.focus.app.ui.feature.settings.AboutSheet
import com.focus.app.ui.feature.settings.SessionSheet
import com.focus.app.ui.feature.settings.ThemeSheet
import com.focus.app.ui.feature.tasks.ConfirmClearTrashOverlay
import com.focus.app.ui.feature.tasks.DeletedTaskSheetOverlay
import com.focus.app.ui.feature.tasks.TaskSortMenuOverlay
import com.focus.app.ui.feature.tasks.TasksAction
import com.focus.app.ui.feature.tasks.TasksUiState
import com.focus.app.ui.feature.timer.TimerAction
import com.focus.app.ui.feature.timer.TimerUiState
import com.focus.app.ui.feature.timer.TimerScreen
import com.focus.app.ui.navigation.FocusRoute

/**
 * 浮层动作回调到拥有该浮层的特性 ViewModel（#13 §4.4 / §4.5）。
 *
 * 分层约束：浮层层不直接改业务态；点击 / 选择 / 确认等动作经 [onActivate] 上送 VM，
 * 关闭经 [onDismiss] 路由回控制器。表单草稿不在浮层内自持，由所属 VM 的 SavedStateHandle 持有。
 */
interface GlassOverlayCallbacks {
    /** 浮层内动作（排序选中、确认清空、恢复 / 删除、卡片新增等）上送 VM。 */
    fun onActivate(overlay: GlassOverlay)

    /** 请求关闭指定浮层；控制器据此弹出对应栈项。 */
    fun onDismiss(overlay: GlassOverlay)
}

/**
 * 浮层宿主数据：把各特性 VM 的不可变快照与动作派发器汇总成一份，供浮层槽位组合读取。
 * 未接入特性的字段为 null；对应槽位在宿主就绪后再挂载真实渲染。
 */
internal data class OverlayHost(
    val timerState: TimerUiState? = null,
    val onTimerAction: (TimerAction) -> Unit = {},
    val settingsState: SettingsUiState? = null,
    val onSettingsAction: (SettingsAction) -> Unit = {},
    val activityState: ActivityUiState? = null,
    val onActivityAction: (ActivityAction) -> Unit = {},
    /** 活动草稿放弃：丢弃并退出添加路由（外壳级导航）。 */
    val onActivityDiscard: () -> Unit = {},
    val tasksState: TasksUiState? = null,
    val onTasksAction: (TasksAction) -> Unit = {},
    val onNavigate: (FocusRoute) -> Unit = {},
)

/**
 * 玻璃浮层层（#13 §4.4）：与内容层兄弟节点，订阅 [OverlayController.stack] 按栈序渲染。
 *
 * 层级序即返回键优先级：栈顶浮层先收，依次向内；浮层全关后才回退 sheet / 路由 / 标签页。
 * 本层只负责浮层采样与回调分发；具体玻璃 sheet / 气泡 / 确认胶囊的渲染由各特性屏提供。
 */
@Composable
internal fun GlassOverlayLayer(
    controller: OverlayController,
    host: OverlayHost,
    callbacks: GlassOverlayCallbacks,
    modifier: Modifier = Modifier,
) {
    val stack by controller.stack.collectAsState()

    Box(modifier.fillMaxSize()) {
        stack.forEach { overlay ->
            OverlaySlot(overlay, host, callbacks)
        }
    }
}

/**
 * 单个浮层槽位：按浮层类型把激活 / 关闭事件回调给所属 VM，并组合对应特性屏渲染器。
 * 已接入特性：计时面板、设置弹层（时段 / 主题 / 关于）、活动「添加卡片」二级 Sheet。
 * 待接入：任务排序菜单 / 清空回收站确认 / 回收站条目操作、活动「更多」菜单、放弃更改胶囊。
 */
@Composable
private fun OverlaySlot(
    overlay: GlassOverlay,
    host: OverlayHost,
    callbacks: GlassOverlayCallbacks,
) {
    when (overlay) {
        is GlassOverlay.TimerSheet -> {
            val state = host.timerState
            if (state != null) {
                TimerScreen(state, host.onTimerAction, host.onNavigate)
            } else {
                PlaceholderSlot()
            }
        }

        is GlassOverlay.TaskSortMenu -> {
            TaskSortMenuOverlay(
                kind = overlay.kind,
                current = overlay.current,
                onPick = { mode -> host.onTasksAction(TasksAction.PickSort(overlay.kind, mode)) },
                onDismiss = { host.onTasksAction(TasksAction.CloseSortMenu) },
            )
        }

        is GlassOverlay.ConfirmClearTrash -> {
            ConfirmClearTrashOverlay(
                count = overlay.count,
                onConfirm = { host.onTasksAction(TasksAction.ConfirmClearTrash) },
                onDismiss = { host.onTasksAction(TasksAction.CloseClearTrashConfirm) },
            )
        }

        is GlassOverlay.DeletedTaskSheet -> {
            DeletedTaskSheetOverlay(
                taskId = overlay.taskId,
                title = overlay.title,
                onRestore = { host.onTasksAction(TasksAction.Restore(overlay.taskId)) },
                onPurge = { host.onTasksAction(TasksAction.Purge(overlay.taskId)) },
                onDismiss = { host.onTasksAction(TasksAction.CloseDeletedTask) },
            )
        }

        GlassOverlay.ActivityMoreMenu -> {
            ActivityMoreMenuOverlay(
                onEdit = {
                    host.onActivityAction(ActivityAction.CloseMenu)
                    host.onActivityAction(ActivityAction.EnterEdit)
                    host.onActivityAction(ActivityAction.OpenAddCardSheet)
                },
                onDismiss = { host.onActivityAction(ActivityAction.CloseMenu) },
            )
        }

        GlassOverlay.ActivityAddCardSheet -> {
            val state = host.activityState
            if (state != null) {
                AddCardSheet(state, host.onActivityAction) {
                    host.onActivityAction(ActivityAction.CloseAddCardSheet)
                    callbacks.onDismiss(overlay)
                }
            } else {
                PlaceholderSlot()
            }
        }

        is GlassOverlay.DiscardChangesPill -> {
            ActivityDiscardPillOverlay(
                onSave = { host.onActivityAction(ActivityAction.SaveDraft) },
                onDiscard = host.onActivityDiscard,
            )
        }

        is GlassOverlay.SettingsModal -> {
            val state = host.settingsState
            if (state != null) {
                val close: () -> Unit = { callbacks.onDismiss(overlay) }
                when (overlay.sheet) {
                    SettingsSheetKind.SESSION -> SessionSheet(state, host.onSettingsAction, close)
                    SettingsSheetKind.THEME -> ThemeSheet(state, host.onSettingsAction, close)
                    SettingsSheetKind.ABOUT -> AboutSheet(state, close)
                }
            } else {
                PlaceholderSlot()
            }
        }
    }
}

/** 未接入特性槽位的占位容器：保持层级占位，不拦截触摸。 */
@Composable
private fun PlaceholderSlot() {
    Box(Modifier.fillMaxSize())
}

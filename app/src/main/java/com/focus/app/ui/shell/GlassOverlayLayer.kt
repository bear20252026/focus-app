package com.focus.app.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier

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
 * 玻璃浮层层（#13 §4.4）：与内容层兄弟节点，订阅 [OverlayController.stack] 按栈序渲染。
 *
 * 层级序即返回键优先级：栈顶浮层先收，依次向内；浮层全关后才回退 sheet / 路由 / 标签页。
 * 本层只负责浮层采样与回调分发；具体玻璃 sheet / 气泡 / 确认胶囊的渲染由各特性屏提供。
 */
@Composable
fun GlassOverlayLayer(
    controller: OverlayController,
    callbacks: GlassOverlayCallbacks,
    modifier: Modifier = Modifier,
) {
    val stack by controller.stack.collectAsState()

    Box(modifier.fillMaxSize()) {
        stack.forEach { overlay ->
            OverlaySlot(overlay, callbacks)
        }
    }
}

/**
 * 单个浮层槽位。占位分发：WO-5 骨架阶段按浮层类型把激活 / 关闭事件回调给所属 VM；
 * 后续切片迁入既有 sheet / 气泡渲染器（计时面板、排序菜单、回收站操作、活动菜单、
 * 添加卡片、放弃更改胶囊、设置弹层）时，在本槽位内组合玻璃表面。
 */
@Composable
private fun OverlaySlot(
    overlay: GlassOverlay,
    callbacks: GlassOverlayCallbacks,
) {
    when (overlay) {
        is GlassOverlay.TimerSheet -> Unit
        is GlassOverlay.TaskSortMenu -> Unit
        is GlassOverlay.ConfirmClearTrash -> Unit
        is GlassOverlay.DeletedTaskSheet -> Unit
        GlassOverlay.ActivityMoreMenu -> Unit
        GlassOverlay.ActivityAddCardSheet -> Unit
        GlassOverlay.DiscardChangesPill -> Unit
        is GlassOverlay.SettingsModal -> Unit
    }
    // 槽位占位容器：真实玻璃表面渲染在屏幕迁移切片接入。
    Box(Modifier.fillMaxSize())
}

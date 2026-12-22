package com.focus.app.ui.components


import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * R27 统一非模态浮层/原位替换入口：
 * - 永不绘制灰罩（用户多次要求菜单不压暗页面）；
 * - 全屏透明触点层只负责点外部关闭/退出当前入口态；
 * - 内容由调用方通过 BoxScope 对齐（如右上白卡/白胶囊），本组件不拦截内容区命中；
 * - 与返回键关闭（OverlayController.dismissTop）配合。
 */
@Composable
internal fun NonModalOverlay(
    onDismiss: () -> Unit,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        )
        Box(Modifier.fillMaxSize(), content = content)
    }
}

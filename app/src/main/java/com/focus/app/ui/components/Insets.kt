package com.focus.app.ui.components


import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlin.math.max

/**
 * R27 统一 IME / 导航栏底部 inset：
 * - edge-to-edge（WindowCompat/enableEdgeToEdge + Manifest adjustResize）下，`ime` 随键盘逐帧变化；
 * - 取 max(ime, navigationBars)：键盘收起时让出导航栏，弹出时贴键盘上缘；
 * - 不使用硬编码键盘高度，不依赖 adjustPan；所有含输入框的页面/Sheet 共用。
 */
@Composable
internal fun imeBottomInset(): Dp {
    val density = LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    val nav = WindowInsets.navigationBars.getBottom(density)
    return with(density) { max(ime, nav).toDp() }
}

/** 给根容器/底部栏加 max(ime, nav) 底部内边距（键盘弹出自动上移，收起回落）。 */
@Composable
internal fun Modifier.imeOrNavBottomPadding(): Modifier = padding(bottom = imeBottomInset())

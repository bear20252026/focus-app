package com.focus.app.ui.screens

// Fixture B：Composable 里直接 Text("中文") 是界面渲染入口，属于真违规，
// 规则 15 必须报中文泄漏。

@Composable
fun Greeting() {
    Text("你好，聚焦")
}

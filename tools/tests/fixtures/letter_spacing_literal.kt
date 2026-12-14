package com.focus.app.ui.screens

// Fixture C：ui 层直接给 letterSpacing 赋裸数值，规则 20 必须收口。

@Composable
fun Quote() {
    TextStyle(letterSpacing = 0.1.sp)
}

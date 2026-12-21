package com.focus.app.ui.screens.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.tnumStyle

/**
 * 任务弹层日期格子子件（从 [TaskSheets.kt] 机械拆分，行为等价）。
 * 组件内既有的 remember { MutableInteractionSource() } 仍留在 DayCell 函数体内；
 * 月历 / 时段 / 时长弹层的 remember 状态仍在 [DueSheet] / [AllocSheet] / [DurSheet] 内。
 */

@Composable
internal fun DayCell(day: Int, selected: Boolean, today: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val bg = when {
        selected -> palette.accent
        else -> Color.Transparent
    }
    val fg = when {
        selected -> palette.onAccent
        else -> focusTokens.ink
    }
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(day.toString(), style = tnumStyle, fontSize = 16.sp, fontWeight = if (selected) focusTokens.w600 else focusTokens.w400, color = fg)
    }
}

package com.focus.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 形状令牌树（#13 §1.6）：圆角档位唯一来源。屏幕 / 组件不得自写裸圆角字面量。
 */
object FocusShapes {
    /** 卡片圆角。 */
    val card: Dp = 26.dp

    /** 底部弹层 / Sheet 圆角。 */
    val sheet: Dp = 30.dp

    /** 方形按钮圆角。 */
    val squareBtn: Dp = 16.dp

    /** 任务卡圆角。 */
    val taskCard: Dp = 26.dp

    /** 全圆角胶囊 / 圆形钮。 */
    val capsule: Dp = 999.dp

    fun cardShape() = RoundedCornerShape(card)
    fun sheetShape() = RoundedCornerShape(sheet)
    fun squareBtnShape() = RoundedCornerShape(squareBtn)
    fun capsuleShape() = RoundedCornerShape(capsule)
}

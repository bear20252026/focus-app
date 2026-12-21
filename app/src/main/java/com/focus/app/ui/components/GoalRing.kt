package com.focus.app.ui.components


import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import com.focus.app.ui.theme.focusTokens

/**
 * 目标进度圆环（三屏共用：Dashboard 目标环 / 活动页 GoalCard / 分享进度卡）。
 *
 * 几何与原实现保持一致：轨道整圆 + 起始 12 点方向的进度弧，圆角描边；
 * 可选内圆留白（白底托住中心数字），中心内容由调用方以 slot 传入。
 *
 * @param progress 0f..1f；<=0 只画轨道弧。
 * @param strokeDp 描边宽度（dp）。
 * @param innerPadDp 内圆留白边距（dp）；0f 表示不画内圆，中心内容直接落在环内。
 * @param innerColor 内圆填充色（仅 [innerPadDp] > 0f 时生效）。
 * @param ringDescription 非空时挂到圆环语义节点。
 * @param centerContent 中心槽位（数字 / 图标等）。
 */
@Composable
internal fun GoalRing(
    progress: Float,
    modifier: Modifier = Modifier,
    trackColor: Color,
    arcColor: Color,
    strokeDp: Float,
    innerPadDp: Float = 0f,
    innerColor: Color? = null,
    ringDescription: String? = null,
    centerContent: @Composable () -> Unit = {},
) {
    Box(
        modifier.then(
            if (ringDescription != null) {
                Modifier.semantics { contentDescription = ringDescription }
            } else {
                Modifier
            }
        ),
        contentAlignment = Alignment.Center,
    ) {
        val resolvedInner = innerColor ?: focusTokens.card
        Canvas(Modifier.fillMaxSize()) {
            val stroke = strokeDp.dp.toPx()
            val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
            val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
            val style = Stroke(stroke, cap = StrokeCap.Round)
            drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = style)
            if (progress > 0f) {
                drawArc(arcColor, -90f, progress * 360f, false, topLeft, arcSize, style = style)
            }
        }
        if (innerPadDp > 0f) {
            Box(
                Modifier.matchParentSize().padding(innerPadDp.dp).clip(CircleShape).background(resolvedInner),
                contentAlignment = Alignment.Center,
            ) { centerContent() }
        } else {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { centerContent() }
        }
    }
}

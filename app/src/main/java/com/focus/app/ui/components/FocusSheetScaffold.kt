package com.focus.app.ui.components


import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/**
 * 底部弹层统一脚手架（任务弹层 / 活动添加 · 分享弹层共用）。
 *
 * 几何与动效照原型：遮罩点按关闭；面板左/右 14、底 14、圆角 30、轻柔外部投影；
 * 顶部拖拽把手；可选磨砂玻璃背板（[glass]）与顶部柔光（[glow]）、最小高度（[minHeight]）。
 * 头部行（关闭钮 / 标题 / 确认钮）由调用方经 [header] 槽位传入，正文走 [content]。
 */
@Composable
internal fun FocusSheetScaffold(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = 0.dp,
    glow: Boolean = false,
    glass: Boolean = false,
    scrim: Color = BubbleScrim,
    handleColor: Color = focusTokens.line,
    handleWidth: Dp = 36.dp,
    header: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val accent = LocalPalette.current.accent
    // 绘制作用域无法读 CompositionLocal：组合期捕获。
    val cardColor = focusTokens.card
    val cardTodayTop = focusTokens.cardTodayTop
    BottomSheetHost(onClose = onClose, scrim = scrim, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            if (glass) {
                val shape = RoundedCornerShape(focusTokens.sheetRadius)
                GlassSurface(
                    mod = Modifier.fillMaxWidth().heightIn(min = minHeight),
                    shape = shape,
                    role = GlassRole.Bar,
                    tint = focusTokens.shareSheetTint,
                    base = Color.Transparent,
                ) {
                    if (glow) {
                        Box(
                            Modifier.matchParentSize().background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        focusTokens.cardTodayTop.copy(alpha = 0.16f),
                                        accent.copy(alpha = 0.08f),
                                        Color.Transparent,
                                    ),
                                    center = Offset(500f, 260f),
                                    radius = 900f,
                                ),
                            ),
                        )
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                        SheetHandle(handleColor, handleWidth)
                        header?.invoke(this)
                        content()
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth()
                        .heightIn(min = minHeight)
                        .shadow(
                            elevation = focusTokens.sheetShadowElevation,
                            shape = RoundedCornerShape(focusTokens.sheetRadius),
                            clip = false,
                            ambientColor = SheetShadow.copy(alpha = 0.26f),
                            spotColor = SheetShadow.copy(alpha = 0.08f),
                        )
                        .clip(RoundedCornerShape(focusTokens.sheetRadius))
                        .then(
                            if (glow) Modifier.drawBehind {
                                drawRect(color = cardColor.copy(alpha = 0.97f))
                                drawRect(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            cardTodayTop.copy(alpha = 0.20f),
                                            accent.copy(alpha = 0.08f),
                                            Color.Transparent,
                                        ),
                                        center = Offset(size.width / 2f, size.height * 0.16f),
                                        radius = size.width * 0.62f,
                                    ),
                                )
                            } else Modifier.background(cardColor),
                        ),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                        SheetHandle(handleColor, handleWidth)
                        header?.invoke(this)
                        content()
                    }
                }
            }
        }
    }
}

/** 顶部拖拽把手：居中圆角条。 */
@Composable
private fun SheetHandle(color: Color, width: Dp) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(width).height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(color),
        )
    }
}

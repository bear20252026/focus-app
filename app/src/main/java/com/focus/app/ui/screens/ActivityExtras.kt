package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.Tok
import com.focus.app.core.LocalPalette
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SheetIconBtn
import com.focus.app.ui.common.SheetShadow
import com.focus.app.ui.common.a11y

/**
 * 活动扩展两块（独立文件，不改 ActivityScreen.kt / ActivityParts.kt；按功能拆分，行为等价）：
 *  - parts/ActivityExtrasAddParts.kt：[ActivityAddSheet] 添加活动表单，落库为 kind="reading" 记录；
 *  - parts/ActivityExtrasShareParts.kt：[ActivityShareSheet] 四页分享卡片 pager，「共享」走系统分享；
 *  - parts/ActivityExtrasOverviewParts.kt：[YearOverviewScreen] 年度概览，12 个月行 + 月内统计；
 *  - parts/ActivityExtrasParts.kt：分享卡 / 指标标展示子件。
 * 本文件仅保留弹层共享骨架与标题行。
 *
 * 接线签名（供活动页 owner 挂入口）：
 *  - 添加：`st.openActSheet(ActSheet.ADD)`；保存后 `st.closeActSheet()`。
 *  - 分享：`st.openActSheet(ActSheet.SHARE)`。
 *  - 年度概览：`st.push(Route.YearOverview)`。
 */

/** 弹层骨架：B3 跟手下拉 + fling/位移关闭 + spring 回弹 + 下层微缩；遮罩点按关闭。
 *  R27：分享 Sheet 传入 minHeight（页顶约屏高 35–36%）与 glow（顶部白底柔和蓝/暖光晕）。 */
@Composable
internal fun SheetScaffold(
    onClose: () -> Unit,
    minHeight: Dp = 0.dp,
    glow: Boolean = false,
    glass: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val accent = LocalPalette.current.accent
    // 绘制作用域（drawBehind 非组合态）无法读 CompositionLocal，所需色值在组合期捕获。
    val cardColor = Tok.card
    val cardTodayTop = Tok.cardTodayTop
    BottomSheetHost(onClose = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            if (glass) {
                // R27 分享 Sheet：半透明磨砂玻璃背板（采样活动页内容模糊 + 轻蓝白罩 + 顶部柔光），
                // 采样走外壳 LocalBackdrop 录制层，不每帧重录；圆角裁切；高度≥minHeight 贴近设计稿。
                val shape = RoundedCornerShape(Tok.sheetRadius)
                GlassSurface(
                    mod = Modifier.fillMaxWidth().heightIn(min = minHeight),
                    shape = shape,
                    role = GlassRole.Bar,
                    tint = Tok.shareSheetTint,
                    base = Color.Transparent,
                ) {
                    if (glow) {
                        Box(
                            Modifier.matchParentSize().background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Tok.cardTodayTop.copy(alpha = 0.16f),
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
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.width(36.dp).height(5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Tok.line),
                            )
                        }
                        content()
                    }
                }
            } else Column(
                Modifier.fillMaxWidth()
                    .heightIn(min = minHeight)
                    .shadow(
                        elevation = Tok.sheetShadowElevation,
                        shape = RoundedCornerShape(Tok.sheetRadius),
                        clip = false,
                        ambientColor = SheetShadow.copy(alpha = 0.26f),
                        spotColor = SheetShadow.copy(alpha = 0.08f),
                    )
                    .clip(RoundedCornerShape(Tok.sheetRadius))
                    .then(
                        if (glow) Modifier.drawBehind {
                            drawRect(color = cardColor.copy(alpha = 0.97f))
                            drawRect(
                                brush = Brush.radialGradient(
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
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        // 顶部把手：浅色圆角条。
                        Box(
                            Modifier.width(36.dp).height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Tok.line),
                        )
                    }
                    content()
                }
            }
        }
    }
}

@Composable
internal fun SheetHeadRow(title: String, onClose: () -> Unit) {
    // R27：左侧关闭钮改白色圆形 ×（细描边 + 轻投影，CircleBtn 同款）；标题略大居中。
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        CircleBtn(
            onClick = onClose,
            mod = Modifier.a11y(R.string.common_close),
            size = 44.dp,
        ) { Ico.X(size = 22.dp, tint = Tok.ink) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(title, fontSize = 20.sp, fontWeight = Tok.w700, color = Tok.ink)
        }
        Box(Modifier.size(44.dp))
    }
}

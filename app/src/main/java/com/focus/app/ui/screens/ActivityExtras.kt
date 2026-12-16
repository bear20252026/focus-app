package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.focus.app.core.Tok
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SheetIconBtn
import com.focus.app.ui.common.SheetShadow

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

/** 弹层骨架：B3 跟手下拉 + fling/位移关闭 + spring 回弹 + 下层微缩；遮罩点按关闭。 */
@Composable
internal fun SheetScaffold(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BottomSheetHost(onClose = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            // 面板本体：不透明纯白 Tok.card + 轻柔外部投影，圆角裁在面板形状内。
            Column(
                Modifier.fillMaxWidth()
                    .shadow(
                        elevation = Tok.sheetShadowElevation,
                        shape = RoundedCornerShape(Tok.sheetRadius),
                        clip = false,
                        ambientColor = SheetShadow.copy(alpha = 0.26f),
                        spotColor = SheetShadow.copy(alpha = 0.08f),
                    )
                    .clip(RoundedCornerShape(Tok.sheetRadius))
                    .background(Tok.card),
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
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SheetIconBtn(onClick = onClose) { Ico.X(tint = Tok.ink) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(title, fontSize = Tok.h2, fontWeight = Tok.w700, color = Tok.ink)
        }
        Box(Modifier.size(44.dp))
    }
}

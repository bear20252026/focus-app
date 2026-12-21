package com.focus.app.ui.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.SheetShadow
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/**
 * 「放弃更改」顶栏胶囊（#18 特性化）：草稿有改动时由控制器 DiscardChangesPill 槽位挂载。
 * 保存经 [onSave]（保存草稿），放弃经 [onDiscard]（丢弃草稿并退出添加态）；不持有外壳状态。
 * 视觉 / 文案 / 无障碍口径沿用旧添加活动气泡内的脏标记顶栏。
 */
@Composable
internal fun ActivityDiscardPillOverlay(
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    val palette = LocalPalette.current
    val barShape = RoundedCornerShape(focusTokens.cardRadius)
    Row(
        Modifier.fillMaxWidth()
            .statusBarsPadding()
            .padding(top = focusTokens.screenPadTop, start = focusTokens.screenPadH, end = focusTokens.screenPadH)
            .shadow(
                1.dp, barShape, clip = false,
                ambientColor = SheetShadow.copy(alpha = 0.10f),
                spotColor = SheetShadow.copy(alpha = 0.06f),
            )
            .clip(barShape)
            .background(focusTokens.card)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(999.dp))
                .background(focusTokens.chipBg)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null, onClick = onDiscard),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.act_add_discard),
                fontSize = 17.sp, fontWeight = focusTokens.w700, color = focusTokens.danger,
            )
        }
        Box(
            Modifier.padding(start = 12.dp).size(48.dp).clip(CircleShape).background(palette.accent)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null, onClick = onSave),
            contentAlignment = Alignment.Center,
        ) {
            Ico.Check(size = 24.dp, tint = palette.onAccent)
        }
    }
}

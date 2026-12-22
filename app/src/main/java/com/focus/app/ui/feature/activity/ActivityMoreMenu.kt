package com.focus.app.ui.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.NonModalOverlay
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/**
 * 活动页顶栏「更多」入口胶囊（#18 特性化）：由控制器 ActivityMoreMenu 槽位挂载。
 * 点外部经 [onDismiss] 收起入口态；点胶囊经 [onEdit] 进入编辑态并打开添加卡片 Sheet。
 * 视觉 / 文案 / 无障碍口径沿用旧 HeaderBand 内的编辑入口胶囊。
 */
@Composable
internal fun ActivityMoreMenuOverlay(
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    NonModalOverlay(onDismiss = onDismiss) {
        val palette = LocalPalette.current
        val desc = stringResource(R.string.act_edit_menu)
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 6.dp, end = focusTokens.screenPadH)
                .width(190.dp).height(46.dp)
                .shadow(2.dp, RoundedCornerShape(999.dp), clip = false)
                .clip(RoundedCornerShape(999.dp))
                .background(focusTokens.card)
                .border(1.dp, focusTokens.hair, RoundedCornerShape(999.dp))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onEdit)
                .semantics { contentDescription = desc },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico.EditPanel(size = 20.dp, tint = palette.accent)
            Text(
                stringResource(R.string.act_edit_menu),
                fontSize = 15.sp, fontWeight = focusTokens.w600, color = focusTokens.ink,
                modifier = Modifier.padding(start = 6.dp), maxLines = 1,
            )
        }
    }
}

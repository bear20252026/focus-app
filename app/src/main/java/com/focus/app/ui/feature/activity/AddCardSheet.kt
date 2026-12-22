package com.focus.app.ui.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.ACT_ALL_CARD_KEYS
import com.focus.app.ui.components.BottomSheetHost
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/**
 * R27 活动页「添加卡片」二级 Sheet：编辑态右上 + 打开。
 * - 可添加卡片预览：本周 / 时段，点卡片即新增进活动页（已添加禁用并显示「已添加」，不重复）；
 * - 卡片内「显示比较指标」开关真实生效并持久化；
 * - 下方「页面卡片」列表覆盖全部卡（含现有卡）的添加 / 移除 / 上下移，顺序与显隐均落库；
 * - 下滑 / × / 返回只关 Sheet，留在编辑态；点活动页蓝色 ✓ 才退出编辑态恢复四钮胶囊。
 */
@Composable
internal fun AddCardSheet(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onClose: () -> Unit,
) {
    val ctx = ActCardContext(state, onAction)
    BottomSheetHost(onClose = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
                .background(focusTokens.addSheetBg)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 26.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(38.dp).height(5.dp).clip(RoundedCornerShape(999.dp)).background(focusTokens.line))
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleBtn(onClick = onClose, mod = Modifier.a11y(R.string.common_close), size = 56.dp) {
                    Ico.X(size = 24.dp, tint = focusTokens.ink)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.act_add_cards_title),
                        fontSize = 20.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                    )
                }
                Box(Modifier.size(56.dp))
            }
            Box(
                Modifier.padding(start = 18.dp, top = 2.dp).padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(999.dp)).background(focusTokens.previewTagBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.act_preview), fontSize = 13.sp, fontWeight = focusTokens.w600, color = focusTokens.goalNum)
            }

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AddablePreviewCard(ctx, key = "week", title = stringResource(R.string.act_week_title)) {
                    ActivityWeekCard(ctx, Modifier, embedded = true)
                }
                AddablePreviewCard(ctx, key = "slots", title = stringResource(R.string.act_slots_title)) {
                    ActivitySlotsCard(ctx, Modifier, embedded = true)
                }
                AddablePreviewCard(ctx, key = "focusTime", title = stringResource(R.string.act_stat_focus_time)) {
                    ActivityFocusTimeCard(ctx, Modifier, embedded = true)
                }

                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(focusTokens.card)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        stringResource(R.string.act_add_cards_manage),
                        fontSize = 15.sp, fontWeight = focusTokens.w700, color = focusTokens.ink,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    ACT_ALL_CARD_KEYS.forEach { key ->
                        val added = key in state.actOrder
                        val index = state.actOrder.indexOf(key)
                        val label = actCardLabelText(key)
                        Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), fontSize = focusTokens.body, color = focusTokens.ink)
                            if (added) {
                                ManageStep(stringResource(R.string.dash_edit_up), index > 0, {
                                    onAction(ActivityAction.MoveCard(key, -1))
                                }) { Ico.Prev(tint = focusTokens.ink) }
                                ManageStep(stringResource(R.string.dash_edit_down), index < state.actOrder.lastIndex, {
                                    onAction(ActivityAction.MoveCard(key, 1))
                                }) { Ico.Next(tint = focusTokens.ink) }
                                ManageStep(stringResource(R.string.act_remove_card_desc, label), true, {
                                    onAction(ActivityAction.RemoveCard(key))
                                }) { Ico.XCircle(tint = focusTokens.danger) }
                            } else {
                                ManageStep(stringResource(R.string.act_add_card_desc, label), true, {
                                    onAction(ActivityAction.AddCard(key))
                                }) { Ico.Plus(tint = LocalPalette.current.accent) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 可点击新增的预览卡：点卡片即把对应卡片新增进活动页；已添加时禁用并显示「已添加」标签。 */
@Composable
private fun AddablePreviewCard(ctx: ActCardContext, key: String, title: String, content: @Composable () -> Unit) {
    val added = key in ctx.state.actOrder
    val desc = if (added) title + " " + stringResource(R.string.act_added)
    else stringResource(R.string.act_add_card_desc, title)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .clickable(enabled = !added, indication = null,
                interactionSource = remember { MutableInteractionSource() }) { ctx.onAction(ActivityAction.AddCard(key)) }
            .semantics { contentDescription = desc },
    ) {
        content()
        if (added) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(999.dp))
                    .background(focusTokens.chipBg).padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.act_added), fontSize = 12.sp, fontWeight = focusTokens.w600, color = focusTokens.sub)
            }
        }
    }
}

@Composable
private fun ManageStep(desc: String, enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(999.dp))
            .semantics { contentDescription = desc }
            .clickable(enabled = enabled, indication = null,
                interactionSource = remember { MutableInteractionSource() }, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

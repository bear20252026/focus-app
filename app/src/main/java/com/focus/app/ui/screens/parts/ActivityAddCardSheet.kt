package com.focus.app.ui.screens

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.ACT_ALL_CARD_KEYS
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.Tok
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.a11y
import com.focus.app.ui.shell.UiBridge

/**
 * R27 活动页「添加卡片」二级 Sheet：编辑态右上 + 打开。
 * - 可添加卡片预览：本周 / 时段，点卡片即新增进活动页（已添加禁用并显示「已添加」，不重复）；
 * - 卡片内「显示比较指标」开关真实生效并持久化（st.actCompareWeek / st.actCompareSlots）；
 * - 下方「页面卡片」列表覆盖全部卡（含现有卡）的添加 / 移除 / 上下移，顺序与显隐均落库；
 * - 下滑 / × / 返回只关 Sheet，留在编辑态；点活动页蓝色 ✓ 才退出编辑态恢复四钮胶囊。
 */

private val AddSheetBg = Color(0xFFF3F4F6)
private val PreviewTagBg = Color(0xFFFFE7D1)
private val PreviewTagFg = Color(0xFFE07A2E)

@Composable
internal fun ActivityAddCardSheet(st: AppState, bridge: UiBridge, onClose: () -> Unit) {
    BottomSheetHost(onClose = onClose, panelShape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
                .background(AddSheetBg)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 26.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(38.dp).height(5.dp).clip(RoundedCornerShape(999.dp)).background(Tok.line))
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleBtn(onClick = onClose, mod = Modifier.a11y(R.string.common_close), size = 56.dp) {
                    Ico.X(size = 24.dp, tint = Tok.ink)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.act_add_cards_title),
                        fontSize = 20.sp, fontWeight = Tok.w700, color = Tok.ink,
                    )
                }
                Box(Modifier.size(56.dp))
            }
            Box(
                Modifier.padding(start = 18.dp, top = 2.dp).padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(999.dp)).background(PreviewTagBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.act_preview), fontSize = 13.sp, fontWeight = Tok.w600, color = PreviewTagFg)
            }

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AddablePreviewCard(st, key = "week", title = stringResource(R.string.act_week_title)) {
                    ActivityWeekCard(st, Modifier, embedded = true)
                }
                AddablePreviewCard(st, key = "slots", title = stringResource(R.string.act_slots_title)) {
                    ActivitySlotsCard(st, Modifier, embedded = true)
                }
                AddablePreviewCard(st, key = "focusTime", title = stringResource(R.string.act_stat_focus_time)) {
                    ActivityFocusTimeCard(st, Modifier, embedded = true)
                }

                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tok.card)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        stringResource(R.string.act_add_cards_manage),
                        fontSize = 15.sp, fontWeight = Tok.w700, color = Tok.ink,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    ACT_ALL_CARD_KEYS.forEach { key ->
                        val added = key in st.actOrder
                        val index = st.actOrder.indexOf(key)
                        val label = actCardLabelText(key)
                        Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), fontSize = Tok.body, color = Tok.ink)
                            if (added) {
                                ManageStep(stringResource(R.string.dash_edit_up), index > 0, {
                                    st.moveActCard(key, -1)
                                }) { Ico.Prev(tint = Tok.ink) }
                                ManageStep(stringResource(R.string.dash_edit_down), index < st.actOrder.lastIndex, {
                                    st.moveActCard(key, 1)
                                }) { Ico.Next(tint = Tok.ink) }
                                ManageStep(stringResource(R.string.act_remove_card_desc, label), true, {
                                    st.removeActCard(key)
                                }) { Ico.XCircle(tint = Tok.danger) }
                            } else {
                                ManageStep(stringResource(R.string.act_add_card_desc, label), true, {
                                    st.addActCard(key)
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
private fun AddablePreviewCard(st: AppState, key: String, title: String, content: @Composable () -> Unit) {
    val added = key in st.actOrder
    val desc = if (added) title + " " + stringResource(R.string.act_added)
    else stringResource(R.string.act_add_card_desc, title)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .clickable(enabled = !added, indication = null,
                interactionSource = remember { MutableInteractionSource() }) { st.addActCard(key) }
            .semantics { contentDescription = desc },
    ) {
        content()
        if (added) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(999.dp))
                    .background(Tok.chipBg).padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.act_added), fontSize = 12.sp, fontWeight = Tok.w600, color = Tok.sub)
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

@Composable
private fun actCardLabelText(key: String): String = stringResource(
    when (key) {
        "goal" -> R.string.act_edit_card_goal
        "summary" -> R.string.act_edit_card_summary
        "recent" -> R.string.act_edit_card_recent
        "task" -> R.string.act_edit_card_task
        "week" -> R.string.act_week_title
        "slots" -> R.string.act_slots_title
        "focusTime" -> R.string.act_stat_focus_time
        else -> R.string.act_edit_card_timeline
    },
)

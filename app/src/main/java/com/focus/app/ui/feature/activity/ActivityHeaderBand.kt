package com.focus.app.ui.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.ActivityDateTitle
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Type
import com.focus.app.ui.theme.focusTokens

/**
 * 活动页固定前景 Header 浮层（#18 特性化迁移）：顶栏行 / 大标题 / 日期条；
 * 滚动时位置完全不动，卡片从日期条下沿的渐变羽化处穿过。测量出的整带高度经 [onHeight]
 * 回传内容列做顶部占位。纯数据快照来自 [ActivityUiState]，动作经 [onAction] 上送。
 */
@Composable
internal fun ActivityHeaderBand(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    onHeight: (Dp) -> Unit,
) {
    val density = LocalDensity.current
    Box(Modifier.fillMaxWidth().statusBarsPadding()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(focusTokens.bg)
                .onGloballyPositioned { onHeight(with(density) { it.size.height.toDp() }) },
        ) {
            Column(Modifier.padding(start = focusTokens.screenPadH, end = focusTokens.screenPadH)
                .padding(top = 12.dp)) {
                ActivityTopBar(state, onAction, onNavigate)
                // R27 标题规则：今天 / 昨天 / 前天 / 更早显示完整年月日（随选中日期变化）。
                val selMs = state.selectedMs ?: state.nowMs
                val selIso = LocaleHelper.isoDate(selMs, state.zone)
                val titleText = ActivityDateTitle.label(
                    lang = state.lang,
                    offsetDays = ActivityDateTitle.offsetDays(state.nowIso, selIso),
                    selectedMs = selMs,
                    todayLabel = stringResource(R.string.act_title),
                    yesterdayLabel = stringResource(R.string.act_title_yesterday),
                    dayBeforeLabel = stringResource(R.string.act_title_day_before),
                )
                Text(titleText, fontSize = focusTokens.h1, fontWeight = focusTokens.w800,
                    color = focusTokens.ink, letterSpacing = Type.letterSpacing(state.lang),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
                WeekStrip(
                    selectedMs = state.selectedMs,
                    nowMs = state.nowMs,
                    nowIso = state.nowIso,
                    zone = state.zone,
                    onSelect = { onAction(ActivityAction.SelectDate(it)) },
                )
            }
            // 底部渐变羽化：focusTokens.bg → 透明，上滑卡片从此线下方穿过，避免硬边。
            Box(Modifier.fillMaxWidth().height(12.dp)
                .background(Brush.verticalGradient(listOf(focusTokens.bg, Color.Transparent))))
        }
    }
}

/** 顶栏：左设置圆钮；右玻璃胶囊内 日历 / 分享 / 添加 / 更多 四枚工具钮。 */
@Composable
private fun ActivityTopBar(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(onClick = { onNavigate(FocusRoute.Settings) },
                mod = Modifier.a11y(R.string.act_desc_settings)) {
                Ico.User(size = 24.dp, tint = focusTokens.ink)
            }
            val editing = state.editing
            if (state.menuOpen && !editing) {
                // R27：点「…」仅进入「编辑活动」入口态——右上四钮胶囊原位换白色胶囊（蓝编辑图标 + 编辑活动），
                // 不压暗、不弹 Sheet、不抖动；点空白/返回恢复四钮，点胶囊才进编辑态并滑出添加卡片 Sheet。
                val palette = LocalPalette.current
                val actEditEntryDesc = stringResource(R.string.act_edit_menu)
                Row(
                    Modifier
                        .width(190.dp).height(46.dp)
                        .shadow(2.dp, RoundedCornerShape(999.dp), clip = false)
                        .clip(RoundedCornerShape(999.dp))
                        .background(focusTokens.card)
                        .border(1.dp, focusTokens.hair, RoundedCornerShape(999.dp))
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                            onAction(ActivityAction.CloseMenu)
                            onAction(ActivityAction.EnterEdit)
                            onAction(ActivityAction.OpenAddCardSheet)
                        }
                        .semantics { contentDescription = actEditEntryDesc },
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
            } else if (editing) {
                // R27 编辑态：右上白色圆钮「+」打开添加卡片 Sheet + 蓝色实心圆「✓」退出编辑态。
                val addCardDesc = stringResource(R.string.act_edit_add_card)
                val doneDesc = stringResource(R.string.act_edit_done_desc)
                val palette = LocalPalette.current
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(focusTokens.card)
                            .border(1.dp, focusTokens.hair, CircleShape)
                            .semantics { contentDescription = addCardDesc }
                            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                                onAction(ActivityAction.OpenAddCardSheet)
                            },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Plus(tint = focusTokens.ink) }
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(palette.accent)
                            .semantics { contentDescription = doneDesc }
                            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                                onAction(ActivityAction.CloseAddCardSheet)
                                onAction(ActivityAction.ExitEdit)
                            },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Check(tint = palette.onAccent) }
                }
            } else {
                // 顶栏工具胶囊：中档玻璃外壳（顶栏档），四枚工具钮共用同一玻璃背板。
                GlassSurface(
                    mod = Modifier.padding(4.dp),
                    shape = RoundedCornerShape(999.dp),
                    role = GlassRole.Bar,
                    base = Color.Transparent,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ToolBtn(stringResource(R.string.act_desc_calendar), onClick = { onAction(ActivityAction.OpenYearOverview) }) { Ico.Calendar(tint = focusTokens.ink) }
                        ToolBtn(stringResource(R.string.act_desc_share), onClick = { onAction(ActivityAction.OpenShare) }) { Ico.Share(tint = focusTokens.ink) }
                        ToolBtn(stringResource(R.string.act_desc_add), onClick = { onAction(ActivityAction.OpenAdd) }) { Ico.Plus(tint = focusTokens.ink) }
                        ToolBtn(
                            desc = stringResource(R.string.act_desc_more),
                            onClick = { onAction(ActivityAction.OpenMenu) },
                        ) { Ico.Dots(tint = focusTokens.ink) }
                    }
                }
            }
        }
    }
}

/** 工具条透明按钮 44×38，按压底 chipBg。 */
@Composable
private fun ToolBtn(desc: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(999.dp))
        .background(if (pressed) focusTokens.chipBg else Color.Transparent)
        .semantics {
            role = Role.Button
            contentDescription = desc
        }.clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center) { content() }
}

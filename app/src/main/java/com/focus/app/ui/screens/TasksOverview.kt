package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.ui.theme.LsRole
import com.focus.app.core.Route
import com.focus.app.core.TaskKind
import com.focus.app.ui.theme.FocusSpacing
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.theme.Type
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y

/** 统计卡按压：scale .972 + brightness .96（§4 statcard）。 */
private const val StatCardPress = 0.972f

/**
 * R27 任务总览比例锁定（对照设计稿 1170×2532 @3x）：
 * 2×2 卡高 88dp / 卡间距 14dp（更小更透气）、数字 26sp / 标签 15sp / 图标 24dp；
 * 已删除条高 42dp、左右贴设计稿 16dp（不再被 80dp 右侧让位截短）；
 * FAB 直径 62dp（修复 GlassSurface wrap-content 只画出 28dp 小圆的问题）并与搜索圆钮同轴。
 */
object TaskOverviewMetrics {
    const val CARD_HEIGHT_DP = 88f
    const val CARD_GAP_DP = 14f
    const val CARD_RADIUS_DP = FocusSpacing.CARD_RADIUS_DP
    const val CARD_PAD_H_DP = FocusSpacing.CARD_PAD_H_DP
    const val CARD_PAD_V_DP = FocusSpacing.CARD_PAD_V_DP
    const val CARD_ICON_DP = 24f
    const val CARD_NUM_SP = 26f
    const val CARD_LABEL_SP = 15f
    const val DELETED_HEIGHT_DP = 42f
    const val DELETED_SIDE_MARGIN_DP = 16f
    const val DELETED_TOP_GAP_DP = 40f
    const val DELETED_ICON_DP = 22f
    const val FAB_SIZE_DP = FocusSpacing.FAB_DP
    const val FAB_ICON_DP = FocusSpacing.FAB_ICON_DP
    const val FAB_END_DP = FocusSpacing.FAB_END_DP
}

/** 任务总览：顶栏人像钮、2×2 统计卡、已删除入口；FAB 由外壳浮层统一挂载。 */
@Composable
internal fun TasksOverviewScreen(
    st: AppState,
    mod: Modifier = Modifier,
) {
    // R21-C：顶栏设置钮已提升到外壳 GlassOverlayLayer（TopActionsOverlay，采样外壳录制层）；
    // 屏内录制子树无玻璃消费者，不再自建屏内录制层（预算 0，见 SafeBackdrop.innerBackdropBudget）。
    // R25：按用户要求取消整页上下滚动——本页只有 2×2 统计卡 + 已删除入口，整页一屏可完整容纳，
    // 可滚余量≈0 的拖动只会带来无意义回弹/overscroll。内容固定、不响应垂直滑动；
    // 子页 TaskList 列表仍各自可滚。外壳传入的 scroll 不再下发到本屏（compact 恒为未滚动）。
    Column(
        mod.fillMaxSize()
            .fillMaxWidth()
            .padding(
                // 让出悬浮顶栏（12dp 上留白 + 46dp 钮高），标题位置与改版前一致。
                top = 12.dp + focusTokens.btnSize,
                start = 20.dp,
                end = 20.dp,
                bottom = focusTokens.screenPadBottom,
            ),
    ) {
                Text(
                stringResource(R.string.tasks_title),
                fontSize = focusTokens.h1,
                lineHeight = 43.2.sp,
                fontWeight = focusTokens.w900,
                letterSpacing = Type.spacing(LsRole.H1),
                color = focusTokens.ink,
                // 标题与卡片纵向间距取整：上 8dp、下 20dp（旧稿 7.6 / 19.9 已归一为整数）。
                modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
            )
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TaskOverviewMetrics.CARD_GAP_DP.dp)) {
                StatCard(
                    count = st.count(TaskKind.TODAY),
                    bg = cardBrush(focusTokens.cardTodayTop, focusTokens.cardTodayBottom),
                    icon = { Ico.Star(size = TaskOverviewMetrics.CARD_ICON_DP.dp, tint = Color.White) },
                    label = stringResource(R.string.tasks_card_today),
                    onClick = { st.push(Route.TaskList(TaskKind.TODAY)) },
                    mod = Modifier.weight(1f),
                )
                StatCard(
                    count = st.count(TaskKind.DUE),
                    bg = cardBrush(focusTokens.cardDueTop, focusTokens.cardDueBottom),
                    icon = { Ico.CalDots(size = TaskOverviewMetrics.CARD_ICON_DP.dp, tint = Color.White) },
                    label = stringResource(R.string.tasks_card_due),
                    onClick = { st.push(Route.TaskList(TaskKind.DUE)) },
                    mod = Modifier.weight(1f),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = TaskOverviewMetrics.CARD_GAP_DP.dp),
                Arrangement.spacedBy(TaskOverviewMetrics.CARD_GAP_DP.dp),
            ) {
                StatCard(
                    count = st.count(TaskKind.ALL),
                    bg = cardBrush(focusTokens.cardAllTop, focusTokens.cardAllBottom),
                    // 四卡图标统一 27dp（26–28 区间），锚点左上；与底部标签垂直间距 ≥ 4dp，不压字。
                    icon = { Ico.Tray(size = TaskOverviewMetrics.CARD_ICON_DP.dp, tint = Color.White) },
                    label = stringResource(R.string.tasks_card_all),
                    onClick = { st.push(Route.TaskList(TaskKind.ALL)) },
                    mod = Modifier.weight(1f),
                )
                StatCard(
                    count = st.count(TaskKind.DONE),
                    bg = cardBrush(focusTokens.cardDoneTop, focusTokens.cardDoneBottom),
                    icon = { Ico.CheckCircle(size = TaskOverviewMetrics.CARD_ICON_DP.dp) },
                    label = stringResource(R.string.tasks_card_done),
                    onClick = { st.push(Route.TaskList(TaskKind.DONE)) },
                    mod = Modifier.weight(1f),
                )
            }
            DeletedRow(
                onClick = { st.push(Route.TaskList(TaskKind.DELETED)) },
                modifier = Modifier.padding(top = TaskOverviewMetrics.DELETED_TOP_GAP_DP.dp),
            )
    }
}

/** 已删除入口（R27）：整行白色胶囊条，高 42dp、左右贴屏幕 16dp（父列 20dp 内边距 + 外扩 4dp），
 *  更矮更长；垃圾桶图标 22dp，右侧箭头紧贴条内 18dp（不再为 FAB 让位 80dp——FAB 在条下方远端）。 */
@Composable
private fun DeletedRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val rowH = TaskOverviewMetrics.DELETED_HEIGHT_DP.dp
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp)
            .height(rowH)
            .clip(RoundedCornerShape(21.dp))
            .background(focusTokens.card)
            .a11y(R.string.tasks_trash_desc)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
            .padding(start = 16.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Ico.TrashFill(size = TaskOverviewMetrics.DELETED_ICON_DP.dp)
        Text(
            stringResource(R.string.tasks_deleted),
            Modifier.weight(1f),
            fontSize = 15.sp,
            fontWeight = focusTokens.w600,
            color = focusTokens.ink,
        )
        Chevron(size = 15.dp)
    }
}

/**
 * 彩色统计卡：171×98、圆角 26、无边框；三段锚点布局——
 * 图标左上（左 19 / 上 18.6）、数字右上（右 14 / 上 19.7，26sp w700 纯白）、
 * 标签左下（左 19 / 底 15，17sp w500 纯白 95%）。
 */
/** 135° 极轻渐变：左上→右下，色停 0f/1f，无中间色（§3c）。 */
private fun cardBrush(top: Color, bottom: Color): Brush = Brush.linearGradient(
    colors = listOf(top, bottom),
    start = Offset(0f, 0f),
    end = Offset.Infinite,
)

@Composable
private fun StatCard(
    count: Int,
    bg: Brush,
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    mod: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        mod.height(TaskOverviewMetrics.CARD_HEIGHT_DP.dp)
            .graphicsLayer {
                val s = if (pressed) StatCardPress else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(TaskOverviewMetrics.CARD_RADIUS_DP.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(
                horizontal = TaskOverviewMetrics.CARD_PAD_H_DP.dp,
                vertical = TaskOverviewMetrics.CARD_PAD_V_DP.dp,
            ),
    ) {
        Box(Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 3.dp)) {
            icon()
        }
        Text(
            count.toString(),
            Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 4.dp),
            fontSize = TaskOverviewMetrics.CARD_NUM_SP.sp,
            fontWeight = FontWeight(700),
            letterSpacing = Type.spacing(LsRole.StatNum),
            color = Color.White,
        )
        Text(
            label,
            Modifier.align(Alignment.BottomStart).padding(start = 2.dp, bottom = 10.dp),
            fontSize = TaskOverviewMetrics.CARD_LABEL_SP.sp,
            fontWeight = focusTokens.w500,
            color = Color.White.copy(alpha = 0.95f),
        )
    }
}

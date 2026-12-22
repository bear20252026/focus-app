package com.focus.app.ui.feature.activity

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.focus.app.R
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/** 累计（跨周期）卡片键；其余 goal / summary / timeline / week / slots / focusTime 均为按天卡片。 */
internal val PeriodCardKeys = setOf("recent", "task")

/**
 * 活动页内容区：独立滚动卡片列（无状态屏）。固定前景 Header（顶栏 + 大标题 + 日期条 + 羽化）
 * 仍由外壳浮层挂载（迁移待后续切片）；本屏只渲染卡片列与底部胶囊。
 */
@Composable
internal fun ActivityScreen(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    scroll: ScrollState = rememberScrollState(),
    headerHeight: Dp = 0.dp,
) {
    val ctx = ActCardContext(state, onAction)
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .verticalScroll(scroll)
                .padding(
                    PaddingValues(
                        top = headerHeight, start = focusTokens.screenPadH,
                        end = focusTokens.screenPadH, bottom = focusTokens.screenPadBottom,
                    ),
                ),
        ) {
            val dayKeys = state.actOrder.filter { it !in PeriodCardKeys }
            val periodKeys = state.actOrder.filter { it in PeriodCardKeys }
            if (dayKeys.isNotEmpty()) {
                GroupHeading(stringResource(R.string.act_group_day))
                dayKeys.forEachIndexed { index, key -> ActCardBlock(key, index, state, ctx) }
            }
            if (periodKeys.isNotEmpty()) {
                GroupHeading(stringResource(R.string.act_group_period))
                periodKeys.forEachIndexed { index, key -> ActCardBlock(key, index, state, ctx) }
            }
            if (!state.editing && (state.records.isNotEmpty() || state.tasks.isNotEmpty())) {
                ActivityFooterActions(ctx)
            }
        }
    }
}

@Composable
private fun GroupHeading(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = focusTokens.w600,
        color = focusTokens.sub,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
    )
}

/** 单卡块：编辑态包抖动容器，普通态直接渲染内容卡。 */
@Composable
private fun ActCardBlock(key: String, index: Int, state: ActivityUiState, ctx: ActCardContext) {
    key(key) {
        if (state.editing) {
            EditableActCard(
                key = key,
                index = index,
                order = state.actOrder,
                descLabel = actCardLabelText(key),
                onRemove = { ctx.removeCard(key) },
                onMove = { dir -> ctx.moveCard(key, dir) },
            ) {
                ActCardByKey(key, ctx)
            }
        } else {
            ActCardByKey(key, ctx)
        }
    }
}

/** 活动页底部大胶囊：蓝实心「共享」+ 浅蓝底蓝字「编辑活动」。 */
@Composable
private fun ActivityFooterActions(ctx: ActCardContext) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 150.dp)) {
        Box(Modifier.fillMaxWidth().padding(bottom = 16.dp).height(1.dp).background(focusTokens.line))
        Box(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.accent)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    ctx.onAction(ActivityAction.OpenShare)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.act_share_share),
                fontSize = 17.sp,
                fontWeight = focusTokens.w700,
                color = palette.onAccent,
            )
        }
        Box(
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.accent.copy(alpha = 0.14f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    ctx.onAction(ActivityAction.OpenAdd)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.act_edit_menu),
                fontSize = 17.sp,
                fontWeight = focusTokens.w700,
                color = palette.accent,
            )
        }
    }
}

/** 活动卡片键 → 描述文案（单点复用）。 */
@Composable
internal fun actCardLabelText(key: String): String = stringResource(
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

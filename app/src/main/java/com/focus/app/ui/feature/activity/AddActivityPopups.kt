package com.focus.app.ui.feature.activity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.Record
import com.focus.app.ui.components.BubbleOverlay
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.SheetShadow
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.theme.focusTokens

/**
 * 添加活动气泡菜单（浮层挂载）：类型下拉菜单 / 起止时间滚轮 / 关联任务选择 / 放弃更改顶栏。
 * 状态读 [ActivityUiState]，变更经 [ActivityAction] 上送；保存经 `onSave`、丢弃经 `onClose`。
 */
@Composable
internal fun AddActivityPopups(
    state: ActivityUiState,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onAction: (ActivityAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    val palette = LocalPalette.current
    val overlay = state.overlay
    val draft = state.draft
    val startMs = draft.startMs
    val endMs = draft.endMs

    // ---- 浮层：类型下拉菜单（从右上锚点弹性展开） ----
    BubbleOverlay(
        visible = overlay == AddOverlay.KIND_MENU,
        onDismiss = { onAction(ActivityAction.SetOverlay(AddOverlay.NONE)) },
        anchor = Alignment.TopEnd,
    ) {
        GlassSurface(
            Modifier
                .padding(top = focusTokens.screenPadTop + focusTokens.btnSize + 8.dp, end = 14.dp)
                .width(200.dp),
            shape = RoundedCornerShape(focusTokens.cardRadius),
            role = GlassRole.Capsule,
            base = Color.Transparent,
        ) {
            Column(
                Modifier.padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MenuOption(stringResource(R.string.act_add_opt_focus)) { onAction(ActivityAction.PickKind(Record.KIND_FOCUS)) }
                MenuOption(stringResource(R.string.act_add_opt_short)) { onAction(ActivityAction.PickKind(Record.KIND_SHORT)) }
                MenuOption(stringResource(R.string.act_add_opt_long)) { onAction(ActivityAction.PickKind(Record.KIND_LONG)) }
            }
        }
    }

    // ---- 浮层：开始 / 结束时间双列滚轮 ----
    BubbleOverlay(
        visible = overlay == AddOverlay.WHEEL_START || overlay == AddOverlay.WHEEL_END,
        onDismiss = { onAction(ActivityAction.SetOverlay(AddOverlay.NONE)) },
        anchor = Alignment.TopCenter,
    ) {
        TimeWheel(
            current = if (overlay == AddOverlay.WHEEL_START) startMs else endMs,
            zone = state.zone,
            onPick = { picked ->
                if (overlay == AddOverlay.WHEEL_START) onAction(ActivityAction.SetStart(picked))
                else onAction(ActivityAction.SetEnd(picked))
                onAction(ActivityAction.SetOverlay(AddOverlay.NONE))
            },
            modifier = Modifier.padding(top = focusTokens.screenPadTop + focusTokens.btnSize + 8.dp),
        )
    }

    // ---- 浮层：关联任务选择（仅 Focus） ----
    BubbleOverlay(
        visible = overlay == AddOverlay.TASK_MENU,
        onDismiss = { onAction(ActivityAction.SetOverlay(AddOverlay.NONE)) },
        anchor = Alignment.TopCenter,
    ) {
        GlassSurface(
            Modifier.padding(top = focusTokens.screenPadTop + focusTokens.btnSize + 8.dp).width(240.dp),
            shape = RoundedCornerShape(focusTokens.cardRadius),
            role = GlassRole.Capsule,
            base = Color.Transparent,
        ) {
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MenuOption(stringResource(R.string.act_add_task_clear)) {
                    onAction(ActivityAction.SetTaskId(null))
                    onAction(ActivityAction.SetOverlay(AddOverlay.NONE))
                }
                state.tasks.forEach { t ->
                    MenuOption(t.title) {
                        onAction(ActivityAction.SetTaskId(t.id))
                        onAction(ActivityAction.SetOverlay(AddOverlay.NONE))
                    }
                }
                if (state.tasks.isEmpty()) {
                    Box(Modifier.padding(horizontal = 18.dp, vertical = 13.dp)) {
                        Text(stringResource(R.string.act_add_task_empty), fontSize = focusTokens.body, color = focusTokens.sub)
                    }
                }
            }
        }
    }

    // ---- 浮层：放弃更改顶栏 ----
    val dirtyBar = state.dirty || state.discardAsked
    AnimatedVisibility(
        visible = dirtyBar,
        enter = slideInVertically(tween(Motion.overlayInMs, easing = Motion.morph)) { -it } + fadeIn(tween(Motion.tabInMs)),
        exit = slideOutVertically(tween(Motion.tabInMs)) { -it } + fadeOut(tween(Motion.overlayOutMs)),
    ) {
        val barShape = RoundedCornerShape(focusTokens.cardRadius)
        Row(
            Modifier.fillMaxWidth()
                .statusBarsPadding()
                .padding(top = focusTokens.screenPadTop, start = focusTokens.screenPadH, end = focusTokens.screenPadH)
                .shadow(1.dp, barShape, clip = false, ambientColor = SheetShadow.copy(alpha = 0.10f),
                    spotColor = SheetShadow.copy(alpha = 0.06f))
                .clip(barShape)
                .background(focusTokens.card)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(999.dp))
                    .background(focusTokens.chipBg)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.act_add_discard),
                    fontSize = 17.sp, fontWeight = focusTokens.w700, color = focusTokens.danger)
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
}

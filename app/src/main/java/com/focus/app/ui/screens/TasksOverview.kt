package com.focus.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.Motion
import com.focus.app.core.Route
import com.focus.app.core.TaskKind
import com.focus.app.core.Tok
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow

/** 任务总览：顶栏用户钮、2×2 统计卡、已删除入口与 FAB。 */
@Composable
internal fun TasksOverviewScreen(st: AppState, mod: Modifier = Modifier) {
    Column(
        mod.fillMaxWidth().padding(
            top = Tok.screenPadTop,
            start = Tok.screenPadH,
            end = Tok.screenPadH,
            bottom = Tok.screenPadBottom,
        ),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.End) {
            CircleBtn(
                onClick = { st.push(Route.Settings) },
                mod = Modifier.semantics { contentDescription = stringResource(R.string.tasks_settings_desc) },
            ) { Ico.User() }
        }
        Text(
            stringResource(R.string.tasks_title),
            fontSize = Tok.h1,
            fontWeight = Tok.w800,
            color = Tok.ink,
            modifier = Modifier.padding(top = 10.dp, bottom = 18.dp),
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Tok.taskGap)) {
            StatCard(
                count = st.count(TaskKind.TODAY),
                bg = Tok.cardToday,
                icon = { Ico.Star(tint = Tok.ink) },
                label = stringResource(R.string.tasks_card_today),
                onClick = { st.push(Route.TaskList(TaskKind.TODAY)) },
                mod = Modifier.weight(1f),
            )
            StatCard(
                count = st.count(TaskKind.DUE),
                bg = Tok.cardDue,
                icon = { Ico.CalDots(tint = Tok.ink) },
                label = stringResource(R.string.tasks_card_due),
                onClick = { st.push(Route.TaskList(TaskKind.DUE)) },
                mod = Modifier.weight(1f),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = Tok.taskGap),
            Arrangement.spacedBy(Tok.taskGap),
        ) {
            StatCard(
                count = st.count(TaskKind.ALL),
                bg = Tok.cardAll,
                icon = { Ico.Tray(tint = Tok.ink) },
                label = stringResource(R.string.tasks_card_all),
                onClick = { st.push(Route.TaskList(TaskKind.ALL)) },
                mod = Modifier.weight(1f),
            )
            StatCard(
                count = st.count(TaskKind.DONE),
                bg = Tok.cardDone,
                icon = { Ico.CheckCircle(tint = Tok.ink) },
                label = stringResource(R.string.tasks_card_done),
                onClick = { st.push(Route.TaskList(TaskKind.DONE)) },
                mod = Modifier.weight(1f),
            )
        }
        PressableRow(
            onClick = { st.push(Route.TaskList(TaskKind.DELETED)) },
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
        ) {
            Ico.TrashFill(tint = Tok.trashFill)
            Text(
                stringResource(R.string.tasks_deleted),
                Modifier.weight(1f),
                color = Tok.ink,
            )
            Chevron()
        }
    }
    FabButton(
        onClick = {},
        mod = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 190.dp),
    )
}

/** 彩色统计卡：固定底色，按压复用 Motion.pressScale，不另造通用圆钮。 */
@Composable
private fun StatCard(
    count: Int,
    bg: Color,
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    mod: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(
        mod.height(Tok.taskCardHeight)
            .scale(if (pressed) Motion.pressScale else 1f)
            .clip(RoundedCornerShape(Tok.taskCardRadius))
            .background(bg)
            .clickable(interaction, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            icon()
            Text(
                count.toString(),
                fontSize = Tok.cardTitle,
                fontWeight = Tok.w700,
                color = Tok.ink,
            )
        }
        Text(
            label,
            Modifier.fillMaxWidth(),
            fontSize = Tok.body,
            fontWeight = Tok.w500,
            color = Tok.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 右下角 FAB：accent 底、onAccent 图标、accentShadow 投影；本轮不绑跳转。 */
@Composable
internal fun FabButton(onClick: () -> Unit, mod: Modifier = Modifier) {
    val palette = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        mod.size(62.dp)
            .scale(if (pressed) Motion.pressScale else 1f)
            .shadow(10.dp, CircleShape, ambientColor = palette.accentShadow, spotColor = palette.accentShadow)
            .clip(CircleShape)
            .background(palette.accent)
            .semantics { contentDescription = stringResource(R.string.tasks_fab_desc) }
            .clickable(interaction, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Ico.Plus(tint = palette.onAccent)
    }
}

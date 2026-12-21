package com.focus.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.theme.AccentColors
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Palette
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.AccentSwatch
import com.focus.app.ui.components.BottomSheetHost
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.SheetHead
import com.focus.app.ui.components.SheetShadow
import com.focus.app.ui.components.WeekdayFamily
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.components.weekdayResList

/**
 * 设置偏好弹层（时段目标 / 主题）及其行内子件（从旧 `ui/screens/parts/SettingsParts.kt` 迁入，
 * 行为等价）。读侧来自不可变 [SettingsUiState]，写侧经 [SettingsAction] 上交 VM。
 */

@Composable
internal fun SettingsSheet(
    onClose: () -> Unit,
    title: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalPalette.current
    BottomSheetHost(onClose = onClose, scrim = Color.Black.copy(alpha = 0.32f)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .shadow(elevation = focusTokens.sheetShadowElevation, shape = RoundedCornerShape(focusTokens.sheetRadius),
                        clip = false,
                        ambientColor = SheetShadow.copy(alpha = 0.26f),
                        spotColor = SheetShadow.copy(alpha = 0.08f))
                    .clip(RoundedCornerShape(focusTokens.sheetRadius))
                    .background(focusTokens.card),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    SheetHead(
                        title = stringResource(title), onClose = onClose, onOk = onClose,
                        okContent = { Ico.Check(tint = palette.accent) },
                        mod = Modifier.padding(horizontal = 0.dp, vertical = 12.dp),
                    )
                    content()
                }
            }
        }
    }
}

@Composable
internal fun SessionSheet(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onClose: () -> Unit,
) {
    SettingsSheet(onClose, R.string.set_session) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StepperRow(
                label = R.string.set_goal, value = state.goal,
                format = { stringResource(R.string.set_goal_value, it) },
                onDec = { onAction(SettingsAction.UpdateGoal((state.goal - 1).coerceAtLeast(1))) },
                onInc = { onAction(SettingsAction.UpdateGoal(state.goal + 1)) },
            )
            WeekStartRow(state, onAction)
            StepperRow(
                label = R.string.timer_phase_short, value = state.shortBreakMin,
                format = { stringResource(R.string.common_minutes, it) },
                onDec = { onAction(SettingsAction.UpdateShortBreakMin((state.shortBreakMin - 1).coerceAtLeast(1))) },
                onInc = { onAction(SettingsAction.UpdateShortBreakMin(state.shortBreakMin + 1)) },
            )
            StepperRow(
                label = R.string.timer_phase_long, value = state.longBreakMin,
                format = { stringResource(R.string.common_minutes, it) },
                onDec = { onAction(SettingsAction.UpdateLongBreakMin((state.longBreakMin - 1).coerceAtLeast(1))) },
                onInc = { onAction(SettingsAction.UpdateLongBreakMin(state.longBreakMin + 1)) },
            )
        }
    }
}

/** 周起始日：标签独占一行，下方 7 个星期 chip 等宽铺满。 */
@Composable
private fun WeekStartRow(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    val palette = LocalPalette.current
    val dayHaptics = rememberHaptics()
    val days = weekdayResList(WeekdayFamily.Dash)
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(stringResource(R.string.set_week_start), fontSize = 17.sp, color = focusTokens.ink)
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            days.forEachIndexed { i, res ->
                val selected = state.weekStart == i
                val interaction = remember { MutableInteractionSource() }
                Box(
                    Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(50))
                        .background(if (selected) palette.accent else focusTokens.chipBg)
                        .clickable(interactionSource = interaction, indication = null) {
                            dayHaptics.tick()
                            onAction(SettingsAction.UpdateWeekStart(i))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(res), fontSize = 11.sp, maxLines = 1, softWrap = false,
                        color = if (selected) palette.onAccent else focusTokens.sub)
                }
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: Int,
    value: Int,
    format: @Composable (Int) -> String,
    onDec: () -> Unit,
    onInc: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), fontSize = 17.sp, color = focusTokens.ink)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton(R.string.set_minus, palette, onDec)
            Text(format(value), fontSize = 16.sp, color = focusTokens.sub)
            StepButton(R.string.set_plus, palette, onInc)
        }
    }
}

@Composable
private fun StepButton(label: Int, palette: Palette, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val desc = stringResource(label)
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .semantics { role = Role.Button; contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        Alignment.Center,
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(focusTokens.chipBg),
            Alignment.Center,
        ) {
            Text(stringResource(label), fontSize = 16.sp, fontWeight = focusTokens.w700, color = palette.accent)
        }
    }
}

/** 主题弹层：强调色三列网格；点选立即更新全局换色并持久化。 */
@Composable
internal fun ThemeSheet(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onClose: () -> Unit,
) {
    SettingsSheet(onClose, R.string.set_appearance) {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            AccentColors.ONBOARDING_SWATCHES.chunked(3).forEachIndexed { row, rowColors ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    rowColors.forEachIndexed { col, color ->
                        val i = row * 3 + col
                        ThemeSwatch(
                            AccentColors.ofHex(color.hex) == AccentColors.ofHex(state.accentHex),
                            color.accentColor,
                        ) { onAction(SettingsAction.UpdateAccentHex(color.hex)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ThemeSwatch(selected: Boolean, color: Color, onClick: () -> Unit) {
    AccentSwatch(
        modifier = Modifier.weight(1f).size(64.dp),
        fill = color,
        selected = selected,
        onClick = onClick,
    )
}

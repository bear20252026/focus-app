package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.AccentColors
import com.focus.app.core.Palette
import com.focus.app.core.Tok
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SheetHead
import com.focus.app.ui.common.SheetShadow
import com.focus.app.ui.common.WeekdayFamily
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.weekdayResList

/**
 * 设置偏好弹层（时段目标 / 主题）及其行内子件（从 [SettingsScreen.kt] 机械拆分，行为等价）。
 * 组件内既有的 remember / rememberScrollState / rememberHaptics 仍留在各自原函数体内；
 * 页面级偏好项（行、开关、语言段、推广卡）仍在 [SettingsScreen] 内。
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
            // 设置弹层底板：不透明纯白 Tok.card + 轻柔外部投影。
            Column(
                Modifier.fillMaxWidth()
                    .shadow(elevation = Tok.sheetShadowElevation, shape = RoundedCornerShape(Tok.sheetRadius),
                        clip = false,
                        ambientColor = SheetShadow.copy(alpha = 0.26f),
                        spotColor = SheetShadow.copy(alpha = 0.08f))
                    .clip(RoundedCornerShape(Tok.sheetRadius))
                    .background(Tok.card),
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
internal fun SessionSheet(st: AppState, onClose: () -> Unit) {
    SettingsSheet(onClose, R.string.set_session) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StepperRow(
                label = R.string.set_goal, value = st.goal,
                format = { stringResource(R.string.set_goal_value, it) },
                onDec = { st.setGoal((st.goal - 1).coerceAtLeast(1)) },
                onInc = { st.setGoal(st.goal + 1) },
            )
            WeekStartRow(st)
            StepperRow(
                label = R.string.timer_phase_short, value = st.shortBreakMin,
                format = { stringResource(R.string.common_minutes, it) },
                onDec = { st.setShortBreakMin((st.shortBreakMin - 1).coerceAtLeast(1)) },
                onInc = { st.setShortBreakMin(st.shortBreakMin + 1) },
            )
            StepperRow(
                label = R.string.timer_phase_long, value = st.longBreakMin,
                format = { stringResource(R.string.common_minutes, it) },
                onDec = { st.setLongBreakMin((st.longBreakMin - 1).coerceAtLeast(1)) },
                onInc = { st.setLongBreakMin(st.longBreakMin + 1) },
            )
        }
    }
}

/**
 * 周起始日（R26 重排）：标签独占一行（固定左对齐、不再被右侧 chips 挤成竖排），
 * 下方 7 个星期 chip 等宽 weight(1f) 铺满卡片内容宽度（11sp 单行、高 32dp、间距 4dp），
 * 全部落在卡片内、不横向溢出、不互相压叠（窄屏/英文均成立）。
 */
@Composable
private fun WeekStartRow(st: AppState) {
    val palette = LocalPalette.current
    val dayHaptics = rememberHaptics()
    val days = weekdayResList(WeekdayFamily.Dash)
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(stringResource(R.string.set_week_start), fontSize = 17.sp, color = Tok.ink)
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            days.forEachIndexed { i, res ->
                val selected = st.weekStart == i
                val interaction = remember { MutableInteractionSource() }
                Box(
                    Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(50))
                        .background(if (selected) palette.accent else Tok.chipBg)
                        .clickable(interactionSource = interaction, indication = null) {
                            dayHaptics.tick()
                            st.setWeekStart(i)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(res), fontSize = 11.sp, maxLines = 1, softWrap = false,
                        color = if (selected) palette.onAccent else Tok.sub)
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
        Text(stringResource(label), Modifier.weight(1f), fontSize = 17.sp, color = Tok.ink)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton(R.string.set_minus, palette, onDec)
            Text(format(value), fontSize = 16.sp, color = Tok.sub)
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
            Modifier.size(32.dp).clip(CircleShape).background(Tok.chipBg),
            Alignment.Center,
        ) {
            Text(stringResource(label), fontSize = 16.sp, fontWeight = Tok.w700, color = palette.accent)
        }
    }
}

@Composable
internal fun ThemeSheet(st: AppState, onClose: () -> Unit) {
    SettingsSheet(onClose, R.string.set_appearance) {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            AccentColors.ONBOARDING_SWATCHES.chunked(3).forEachIndexed { row, rowColors ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    rowColors.forEachIndexed { col, color ->
                        val i = row * 3 + col
                        ThemeSwatch(
                            AccentColors.ofHex(color.hex) == st.themeIndex,
                            color.palette.accent,
                        ) { st.setTheme(color) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ThemeSwatch(selected: Boolean, color: Color, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val swatchHaptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.weight(1f).size(64.dp).clip(shape).background(color)
            .then(if (selected) Modifier.border(6.dp, palette.accentDark, shape)
                .border(3.dp, Tok.card, shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, onClick = {
                swatchHaptics.tick()
                onClick()
            }),
    )
}

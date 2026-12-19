package com.focus.app.ui.screens

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AccentColors
import com.focus.app.core.AccentGroup
import com.focus.app.core.AppState
import com.focus.app.core.LauncherIcon
import com.focus.app.core.LocalPalette
import com.focus.app.core.ThemeMode
import com.focus.app.core.ThemeTokens
import com.focus.app.core.Tok
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.a11y
import com.focus.app.ui.common.rememberHaptics
import androidx.core.graphics.drawable.toBitmap

/** 外观与显示：ThemeMode（浅/深/自动）与 AccentColor 两维独立；显示区绑定真实 FLAG_KEEP_SCREEN_ON。 */
@Composable
internal fun AppearanceScreen(st: AppState) {
    val palette = LocalPalette.current
    val ctx = LocalContext.current
    var iconOpen by remember { mutableStateOf(false) }
    // 关闭「跟随系统」时恢复上一次手动选择的明暗，而不是强制回到浅色。
    var lastManualMode by remember {
        mutableStateOf(if (st.themeMode == ThemeMode.AUTO) ThemeMode.LIGHT else st.themeMode)
    }
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxSize().background(Tok.bg).verticalScroll(scroll)
            .padding(top = 14.dp, start = Tok.screenPadH, end = Tok.screenPadH, bottom = Tok.screenPadBottomNoNav),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(onClick = { st.pop() }, mod = Modifier.a11y(R.string.set_back_desc)) {
                Ico.Prev(tint = Tok.ink)
            }
            Ico.Sun(size = 26.dp, tint = palette.accent)
            Text(
                stringResource(R.string.set_appearance_page),
                fontSize = 28.sp, fontWeight = Tok.w800, color = Tok.ink,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        // 大卡：暗色主题双预览 + 自动开关 + 说明
        Card(mod = Modifier.fillMaxWidth().padding(top = 18.dp), radius = 26.dp, pad = PaddingValues(16.dp)) {
            Column {
                Text(stringResource(R.string.set_theme_preview), fontSize = 15.sp, fontWeight = Tok.w700, color = Tok.ink)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ThemePreviewCard(
                        Modifier.weight(1f), tokens = ThemeTokens.light(), label = stringResource(R.string.set_mode_light),
                        selected = st.themeMode == ThemeMode.LIGHT, onClick = {
                            lastManualMode = ThemeMode.LIGHT
                            st.setThemeMode(ThemeMode.LIGHT)
                        },
                    )
                    ThemePreviewCard(
                        Modifier.weight(1f), tokens = ThemeTokens.dark(), label = stringResource(R.string.set_mode_dark),
                        selected = st.themeMode == ThemeMode.DARK, onClick = {
                            lastManualMode = ThemeMode.DARK
                            st.setThemeMode(ThemeMode.DARK)
                        },
                    )
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(Tok.panel))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.set_auto_dark), fontSize = 16.sp, fontWeight = Tok.w600,
                        color = Tok.ink, modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = st.themeMode == ThemeMode.AUTO,
                        onCheckedChange = { on ->
                            st.setThemeMode(if (on) ThemeMode.AUTO else lastManualMode)
                        },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = palette.accent,
                            checkedThumbColor = palette.onAccent,
                            uncheckedTrackColor = Tok.panelDeep,
                        ),
                    )
                }
                Text(
                    stringResource(R.string.set_auto_dark_desc), fontSize = 13.sp, color = Tok.sub,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        SectionHeader(stringResource(R.string.set_appearance_group))
        Card(mod = Modifier.fillMaxWidth().padding(bottom = 14.dp), radius = 24.dp, pad = PaddingValues(0.dp)) {
            Column {
                AppearanceRow(
                    label = stringResource(R.string.set_accent),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(palette.accent).border(1.dp, Tok.hair, CircleShape))
                            Chevron()
                        }
                    },
                    onClick = { st.push(com.focus.app.core.Route.Accent) },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.panel))
                AppearanceRow(
                    label = stringResource(R.string.set_app_icon),
                    trailing = { Chevron() },
                    onClick = { iconOpen = !iconOpen },
                )
                if (iconOpen) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        repeat(LauncherIcon.COUNT) { idx ->
                            val sel = st.appIcon == idx
                            val pm = ctx.packageManager
                            val preview = remember(idx) {
                                runCatching {
                                    pm.getActivityIcon(LauncherIcon.aliasComponent(ctx, idx))
                                        .toBitmap().asImageBitmap()
                                }.getOrNull()
                            }
                            Box(
                                Modifier.size(46.dp).clip(CircleShape)
                                    .background(if (sel) palette.accent else Tok.panel)
                                    .border(2.dp, if (sel) palette.accentDark else Tok.hair, CircleShape)
                                    .clickable { st.setAppIcon(idx); LauncherIcon.apply(ctx, idx) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (preview != null) {
                                    Image(
                                        bitmap = preview, contentDescription = null,
                                        modifier = Modifier.size(30.dp).clip(CircleShape),
                                    )
                                } else {
                                    Text((idx + 1).toString(), fontSize = 16.sp, fontWeight = Tok.w700,
                                        color = if (sel) palette.onAccent else Tok.ink)
                                }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.panel))
                }
            }
        }
        SectionHeader(stringResource(R.string.set_display_group))
        Card(mod = Modifier.fillMaxWidth().padding(bottom = 14.dp), radius = 24.dp, pad = PaddingValues(0.dp)) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.set_prevent_sleep), fontSize = 16.sp, fontWeight = Tok.w600, color = Tok.ink)
                        Text(stringResource(R.string.set_prevent_sleep_desc), fontSize = 12.sp, color = Tok.sub,
                            modifier = Modifier.padding(top = 3.dp))
                    }
                    Switch(
                        checked = st.preventSleep,
                        onCheckedChange = { st.setPreventSleep(it) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = palette.accent,
                            checkedThumbColor = palette.onAccent,
                            uncheckedTrackColor = Tok.panelDeep,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    mod: Modifier, tokens: ThemeTokens, label: String, selected: Boolean, onClick: () -> Unit,
) {
    val accent = LocalPalette.current.accent
    val shape = RoundedCornerShape(20.dp)
    Column(mod.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(118.dp).clip(shape).background(tokens.bg)
                .border(2.dp, if (selected) accent else tokens.line, shape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(66.dp).clip(CircleShape).background(tokens.card)
                    .border(5.dp, accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.set_preview_time), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tokens.ink) }
        }
        Text(
            label, fontSize = 13.sp, fontWeight = if (selected) Tok.w700 else Tok.w500,
            color = if (selected) accent else Tok.sub, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text, fontSize = Tok.fsSub, fontWeight = Tok.w600, color = Tok.sub,
        modifier = Modifier.padding(start = 2.dp, top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun AppearanceRow(label: String, trailing: @Composable () -> Unit, onClick: () -> Unit) {
    PressableRow(onClick = onClick, mod = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 16.sp, fontWeight = Tok.w600, color = Tok.ink, modifier = Modifier.weight(1f).padding(start = 16.dp))
        Box(Modifier.padding(end = 12.dp)) { trailing() }
    }
}

/** 强调色：季节 3 / 默认 9（含黑白）/ 柔和 7 三列网格；点选立即全局换色并持久化。 */
@Composable
internal fun AccentScreen(st: AppState) {
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxSize().background(Tok.bg).verticalScroll(scroll)
            .padding(top = 14.dp, start = Tok.screenPadH, end = Tok.screenPadH, bottom = Tok.screenPadBottomNoNav),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(onClick = { st.pop() }, mod = Modifier.a11y(R.string.set_back_desc)) {
                Ico.Prev(tint = Tok.ink)
            }
            Text(
                stringResource(R.string.set_accent_title),
                fontSize = 28.sp, fontWeight = Tok.w800, color = Tok.ink,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        AccentGroup.entries.forEach { group ->
            val title = when (group) {
                AccentGroup.SEASONAL -> R.string.set_accent_seasonal
                AccentGroup.DEFAULT -> R.string.set_accent_default
                AccentGroup.SOFT -> R.string.set_accent_soft
            }
            SectionHeader(stringResource(title))
            val list = AccentColors.ALL.withIndex().filter { it.value.group == group }
            list.chunked(3).forEach { rowItems ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    rowItems.forEach { item ->
                        AccentSwatch(
                            Modifier.weight(1f), hex = item.value.hex, selected = st.themeIndex == item.index,
                            onClick = { st.setTheme(item.index) },
                        )
                    }
                    repeat(3 - rowItems.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.AccentSwatch(mod: Modifier, hex: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(22.dp)
    val fill = com.focus.app.core.Palette.of(hex).accent
    val hexBody = hex.removePrefix("#")
    val isMonochrome = hexBody.equals("FFFFFF", true) || hexBody.equals("000000", true)
    Box(
        mod.aspectRatio1().clip(shape).background(fill)
            .border(1.5.dp, if (isMonochrome) Tok.line else Tok.hair, shape)
            .then(
                if (selected) Modifier.border(3.dp, palette.accent, shape)
                    .padding(4.dp).border(2.dp, Tok.card, shape) else Modifier,
            )
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                haptics.tick(); onClick()
            }
            .semantics { contentDescription = hex },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Ico.Check(size = 26.dp, tint = if (hex.removePrefix("#").equals("FFFFFF", true)) Tok.ink else palette.onAccent)
    }
}

private fun Modifier.aspectRatio1(): Modifier = this.then(Modifier.height(96.dp))

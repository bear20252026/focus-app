package com.focus.app.ui.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.domain.model.Lang
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.theme.BrandRed
import com.focus.app.ui.theme.SettingsSheetScrim
import com.focus.app.ui.components.Card
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.FocusSegmentedControl
import com.focus.app.ui.components.SegmentedVariant
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.components.a11y

private data class LangOption(val lang: Lang, val label: Int)
private val langOptions = listOf(
    LangOption(Lang.SYSTEM, R.string.set_lang_system),
    LangOption(Lang.ZH, R.string.set_lang_zh),
    LangOption(Lang.EN, R.string.set_lang_en),
)

/**
 * 设置屏：原型 vSettings；偏好项读 [SettingsUiState]，写侧经 [SettingsAction] 上交 VM，
 * 跳转经 [onNavigate] 兑现。
 */
@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    mod: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { 56.dp.toPx() }
    val compact by remember(scroll, density) { derivedStateOf { scroll.value > thresholdPx } }
    Box(mod.fillMaxSize().background(SettingsSheetScrim)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
                .background(focusTokens.bg),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(999.dp)).background(focusTokens.line))
            }
            Row(
                Modifier.fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleBtn(
                    onClick = { onAction(SettingsAction.NavigateBack) },
                    mod = Modifier.a11y(R.string.common_close),
                    size = 52.dp,
                ) { Ico.X(tint = focusTokens.ink) }
                if (compact) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.set_title), fontSize = focusTokens.h2, fontWeight = focusTokens.w700, color = focusTokens.ink)
                    }
                    Box(Modifier.size(52.dp))
                } else {
                    Box(Modifier.weight(1f))
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(if (compact) focusTokens.line else Color.Transparent))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scroll)
                    .padding(
                        PaddingValues(top = if (compact) 14.dp else 4.dp, start = focusTokens.screenPadH,
                            end = focusTokens.screenPadH, bottom = focusTokens.screenPadBottomNoNav),
                    ),
            ) {
                if (!compact) {
                    Text(
                        stringResource(R.string.set_title), fontSize = focusTokens.setTtl, fontWeight = focusTokens.w800,
                        color = focusTokens.ink,
                        modifier = Modifier.padding(top = 6.dp, bottom = 22.dp),
                    )
                }

                GroupHeader(stringResource(R.string.set_general_group))
                SetGroup {
                    SetRow({ Ico.Hourglass(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_session,
                        trailing = { GoalValue(state) }, onClick = { onAction(SettingsAction.OpenSessionSheet) })
                    SetRow({ Ico.Bell(tint = Color.White) }, BrandRed, R.string.set_notifications,
                        trailing = { NotificationSwitch(state, onAction) },
                        onClick = { onAction(SettingsAction.UpdateNotifications(!state.notifications)) })
                    val ctx = LocalContext.current
                    val notifSettings = remember(ctx) {
                        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)
                    }
                    SetRow({ Ico.Speaker(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_sound,
                        onClick = { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_SOUND_SETTINGS)) } })
                    SetRow({ Ico.Realtime(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_live_activity,
                        onClick = { runCatching { ctx.startActivity(notifSettings) } })
                    SetRow({ Ico.Bars(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_activity,
                        onClick = { onNavigate(FocusRoute.Activity) })
                    SetRow({ Ico.Sun(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_appearance,
                        trailing = { AppearanceSwatch() }, onClick = { onNavigate(FocusRoute.Appearance) })
                    LangRow(state, onAction)
                }

                GroupHeader(stringResource(R.string.set_more_group))
                SetGroup {
                    val ctx = LocalContext.current
                    SetRow({ Ico.Lock(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_privacy,
                        onClick = { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_PRIVACY_SETTINGS)) } })
                    SetRow({ Ico.Access(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_accessibility,
                        onClick = { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)) } })
                    SetRow({ Ico.Heart(tint = Color.White) }, BrandRed, R.string.set_about_detail,
                        onClick = { onAction(SettingsAction.OpenAboutSheet) })
                    SetRow({ Ico.Star(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_rate,
                        onClick = {
                            val pkg = ctx.packageName
                            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
                            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                            runCatching { ctx.startActivity(market) }.onFailure { runCatching { ctx.startActivity(web) } }
                        }, divider = false)
                }

                VersionFooter()
            }
        }
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(text, fontSize = focusTokens.fsSub, fontWeight = focusTokens.w600, color = focusTokens.sub,
        modifier = Modifier.padding(start = 0.dp, top = 4.dp, bottom = 10.dp))
}

@Composable
private fun SetGroup(content: @Composable ColumnScope.() -> Unit) {
    Card(mod = Modifier.fillMaxWidth().padding(bottom = 16.dp), radius = focusTokens.cardRadius,
        pad = PaddingValues(0.dp), content = content)
}

@Composable
private fun SetRow(
    icon: @Composable () -> Unit,
    bg: Color,
    label: Int,
    sub: Int? = null,
    check: Boolean = false,
    divider: Boolean = true,
    trailing: @Composable () -> Unit = { Chevron() },
    onClick: () -> Unit = {},
) {
    Column {
        PressableRow(onClick = onClick, mod = Modifier.fillMaxWidth()) {
            Box(Modifier.padding(start = 12.dp).size(36.dp).clip(CircleShape).background(bg),
                Alignment.Center) { icon() }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(stringResource(label), fontSize = 17.sp, color = focusTokens.ink,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                sub?.let { Text(stringResource(it), fontSize = 12.sp, color = focusTokens.sub,
                    modifier = Modifier.padding(top = 3.dp)) }
            }
            if (check) Row(verticalAlignment = Alignment.CenterVertically) {
                Ico.Check(18.dp, LocalPalette.current.accent)
                Box(Modifier.padding(start = 4.dp)) { Chevron() }
            } else trailing()
        }
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(focusTokens.panel))
    }
}

@Composable
private fun GoalValue(state: SettingsUiState) {
    Text(stringResource(R.string.set_goal_value, state.goal), fontSize = 16.sp, color = focusTokens.sub)
}

@Composable
private fun NotificationSwitch(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    val palette = LocalPalette.current
    Switch(
        checked = state.notifications,
        onCheckedChange = { onAction(SettingsAction.UpdateNotifications(it)) },
        colors = SwitchDefaults.colors(
            checkedTrackColor = palette.accent,
            checkedThumbColor = palette.onAccent,
            uncheckedTrackColor = focusTokens.panelDeep,
        ),
    )
}

@Composable
private fun AppearanceSwatch() {
    Box(Modifier.size(22.dp).clip(CircleShape).background(LocalPalette.current.accent))
}

@Composable
private fun LangRow(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.set_language),
            Modifier.padding(start = 48.dp).weight(1f),
            fontSize = 17.sp,
            color = focusTokens.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        LangSegment(state, onAction)
    }
}

@Composable
private fun LangSegment(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    FocusSegmentedControl(
        options = langOptions.map { stringResource(it.label) },
        selected = langOptions.indexOfFirst { it.lang == state.lang },
        onSelect = { onAction(SettingsAction.UpdateLang(langOptions[it].lang)) },
        variant = SegmentedVariant.AccentFill,
    )
}

@Composable
internal fun AboutSheet(state: SettingsUiState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pkg = remember(ctx) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
    }
    val version = pkg?.versionName.orEmpty()
    val code = pkg?.let { if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode.toInt() else @Suppress("DEPRECATION") it.versionCode } ?: 0
    SettingsSheet(onClose, R.string.set_about_detail) {
        Text(
            stringResource(R.string.set_about_body, version, code),
            fontSize = 16.sp, color = focusTokens.ink,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun VersionFooter() {
    val ctx = LocalContext.current
    val version = remember(ctx) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Text(
        stringResource(R.string.set_version, version), fontSize = 12.sp, color = focusTokens.sub,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    )
}

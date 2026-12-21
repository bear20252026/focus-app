package com.focus.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import com.focus.app.core.AppState
import com.focus.app.domain.model.Lang
import com.focus.app.core.Route
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Palette
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.BottomSheetHost
import com.focus.app.ui.components.Card
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.FocusSegmentedControl
import com.focus.app.ui.components.SegmentedVariant
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.components.SheetHead
import com.focus.app.ui.components.SheetShadow
import com.focus.app.ui.components.a11y
import com.focus.app.ui.shell.SetSheet
import com.focus.app.ui.shell.UiBridge
import com.focus.app.ui.screens.parts.SessionSheet
import com.focus.app.ui.screens.parts.SettingsSheet
import com.focus.app.ui.screens.parts.ThemeSheet

// 原型 L759/L760 通知底色（一次性品牌色，不进 Tok）
private val BrandRed = Color(0xFFE8474C)

private data class LangOption(val lang: Lang, val label: Int)
private val langOptions = listOf(
    LangOption(Lang.SYSTEM, R.string.set_lang_system),
    LangOption(Lang.ZH, R.string.set_lang_zh),
    LangOption(Lang.EN, R.string.set_lang_en),
)

/** 设置屏：原型 vSettings（L732–L777）；偏好项实时读写 AppState，冷启动由 core 读回。 */
@Composable
internal fun SettingsScreen(
    st: AppState,
    bridge: UiBridge,
    mod: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState(),
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { 56.dp.toPx() }
    // R27 最新稿：设置改为底部弹起的全屏二级 Sheet（顶部 40dp 大圆角 + handle + 白圆 ×）。
    // 滚动到顶部时显示左对齐大标题「设置」；向下滚动后标题收进顶栏居中，并出现细分隔线。
    // 阈值用 dp 按密度换算，避免 raw px 在不同密度下提前/滞后触发导致标题抖动。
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
            // 表头高度恒定：紧凑 / 非紧凑态共用同一按钮高度与上下间距，避免翻过 56dp 阈值时
            // 表头尺寸跳变把可滚动内容顶动，导致 compact 在阈值附近来回震荡。
            Row(
                Modifier.fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            CircleBtn(
                onClick = { st.pop() },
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
            // 分隔线槽位恒定 1dp：非紧凑态透明保留，表头整体高度不随 compact 翻转变化。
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
                    trailing = { GoalValue(st) }, onClick = { bridge.setSheet.value = SetSheet.Session })
                SetRow({ Ico.Bell(tint = Color.White) }, BrandRed, R.string.set_notifications,
                    trailing = { NotificationSwitch(st) },
                    onClick = { st.setNotifications(!st.notifications) })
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
                    onClick = { st.setTab(Route.Activity) })
                SetRow({ Ico.Sun(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_appearance,
                    trailing = { AppearanceSwatch(st) }, onClick = { st.push(Route.Appearance) })
                LangRow(st)
            }

            GroupHeader(stringResource(R.string.set_more_group))
            SetGroup {
                val ctx = LocalContext.current
                SetRow({ Ico.Lock(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_privacy,
                    onClick = { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_PRIVACY_SETTINGS)) } })
                SetRow({ Ico.Access(tint = LocalPalette.current.onAccent) }, LocalPalette.current.accent, R.string.set_accessibility,
                    onClick = { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)) } })
                SetRow({ Ico.Heart(tint = Color.White) }, BrandRed, R.string.set_about_detail,
                    onClick = { bridge.setSheet.value = SetSheet.About })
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


private val SettingsSheetScrim = Color(0x33121418)

/**
 * 设置偏好底部弹层（浮层挂载）：时段目标 / 主题。
 * 由外壳 [GlassOverlayLayer] 在浮层子树内调用，状态读 [bridge]。
 */
@Composable
internal fun SettingsPopups(st: AppState, bridge: UiBridge) {
    when (bridge.setSheet.value) {
        SetSheet.Session -> SessionSheet(st) { bridge.setSheet.value = SetSheet.None }
        SetSheet.Theme -> ThemeSheet(st) { bridge.setSheet.value = SetSheet.None }
        SetSheet.About -> AboutSheet(st) { bridge.setSheet.value = SetSheet.None }
        SetSheet.None -> Unit
    }
}

@Composable
private fun GroupHeader(text: String) {
    // R25：分组标题与白卡左缘对齐（20dp 页面网格，不再额外 start=4dp 造成视觉错位）。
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
private fun GoalValue(st: AppState) {
    Text(stringResource(R.string.set_goal_value, st.goal), fontSize = 16.sp, color = focusTokens.sub)
}

@Composable
private fun NotificationSwitch(st: AppState) {
    val palette = LocalPalette.current
    Switch(
        checked = st.notifications,
        onCheckedChange = { st.setNotifications(it) },
        colors = SwitchDefaults.colors(
            checkedTrackColor = palette.accent,
            checkedThumbColor = palette.onAccent,
            uncheckedTrackColor = focusTokens.panelDeep,
        ),
    )
}

@Composable
private fun AppearanceSwatch(st: AppState) {
    Box(Modifier.size(22.dp).clip(CircleShape).background(LocalPalette.current.accent))
}

@Composable
private fun LangRow(st: AppState) {
    // R25：语言行纳入「通用」白卡内并沿用统一行几何——左右 16dp 内边距、与上方带图标行
    // 左对齐（16 + 36 图标 + 14 间距 = 64dp 起字），右侧分段控件收在 16dp 内边距内，
    // 不再顶出卡片圆角 / 压在卡片下缘外。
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
        LangSegment(st)
    }
}

@Composable
private fun LangSegment(st: AppState) {
    FocusSegmentedControl(
        options = langOptions.map { stringResource(it.label) },
        selected = langOptions.indexOfFirst { it.lang == st.lang },
        onSelect = { st.setLang(langOptions[it].lang) },
        variant = SegmentedVariant.AccentFill,
    )
}

@Composable
private fun AboutSheet(st: AppState, onClose: () -> Unit) {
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

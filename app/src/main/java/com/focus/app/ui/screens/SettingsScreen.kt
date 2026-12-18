package com.focus.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Lang
import com.focus.app.core.Route
import com.focus.app.core.LocalPalette
import com.focus.app.core.Palette
import com.focus.app.core.Tok
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.SheetHead
import com.focus.app.ui.common.SheetShadow
import com.focus.app.ui.common.a11y
import com.focus.app.ui.shell.SetSheet
import com.focus.app.ui.shell.UiBridge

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
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.ScrollState(0),
) {
    val compact by remember(scroll) { derivedStateOf { scroll.value > 56 } }
    // R27 最新稿：设置改为底部弹起的全屏二级 Sheet（顶部 40dp 大圆角 + handle + 白圆 ×）。
    // 滚动到顶部时显示左对齐大标题「设置」；向下滚动后标题收进顶栏居中，并出现细分隔线。
    Box(mod.fillMaxSize().background(SettingsSheetScrim)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 24.dp)
                .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
                .background(Tok.bg),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(999.dp)).background(Tok.line))
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = if (compact) 10.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(Tok.card)
                        .then(Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    CircleBtn(
                        onClick = { st.pop() },
                        mod = Modifier.a11y(R.string.common_close),
                        size = 52.dp,
                    ) { Ico.X(tint = Tok.ink) }
                }
                if (compact) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.set_title), fontSize = Tok.h2, fontWeight = Tok.w700, color = Tok.ink)
                    }
                    Box(Modifier.size(52.dp))
                } else {
                    Box(Modifier.weight(1f))
                }
            }
            if (compact) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.line))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scroll)
                    .padding(
                        PaddingValues(top = if (compact) 14.dp else 4.dp, start = Tok.screenPadH,
                            end = Tok.screenPadH, bottom = Tok.screenPadBottomNoNav),
                    ),
            ) {
            if (!compact) {
                Text(
                    stringResource(R.string.set_title), fontSize = Tok.setTtl, fontWeight = Tok.w800,
                    color = Tok.ink,
                    modifier = Modifier.padding(top = 6.dp, bottom = 22.dp),
                )
            }

            GroupHeader(stringResource(R.string.set_general_group))
            SetGroup {
                SetRow({ Ico.Hourglass(tint = Color.White) }, LocalPalette.current.accent, R.string.set_session,
                    trailing = { GoalValue(st) }, onClick = { bridge.setSheet.value = SetSheet.Session })
                SetRow({ Ico.Bell(tint = Color.White) }, BrandRed, R.string.set_notifications,
                    trailing = { ReminderSwitch(st) },
                    onClick = { st.setReminders(!st.reminders) })
                val ctx = LocalContext.current
                val notifSettings = remember(ctx) {
                    Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)
                }
                SetRow({ Ico.Speaker(tint = Color.White) }, LocalPalette.current.accent, R.string.set_sound,
                    onClick = { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_SOUND_SETTINGS)) } })
                SetRow({ Ico.Realtime(tint = Color.White) }, LocalPalette.current.accent, R.string.set_live_activity,
                    onClick = { runCatching { ctx.startActivity(notifSettings) } })
                SetRow({ Ico.Bulb(tint = Color.White) }, LocalPalette.current.accent, R.string.set_smart_reminder,
                    trailing = { ReminderSwitch(st) },
                    onClick = { st.setReminders(!st.reminders) })
                SetRow({ Ico.Bars(tint = Color.White) }, LocalPalette.current.accent, R.string.set_activity,
                    onClick = { st.setTab(Route.Activity) })
                SetRow({ Ico.Sun(tint = Color.White) }, LocalPalette.current.accent, R.string.set_appearance,
                    trailing = { AppearanceSwatch(st) }, onClick = { st.push(Route.Appearance) })
                LangRow(st)
            }

            GroupHeader(stringResource(R.string.set_more_group))
            SetGroup {
                val ctx = LocalContext.current
                SetRow({ Ico.Lock(tint = Color.White) }, LocalPalette.current.accent, R.string.set_privacy,
                    onClick = { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_PRIVACY_SETTINGS)) } })
                SetRow({ Ico.Access(tint = Color.White) }, LocalPalette.current.accent, R.string.set_accessibility,
                    onClick = { runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)) } })
                SetRow({ Ico.Heart(tint = Color.White) }, BrandRed, R.string.set_about_detail,
                    onClick = { bridge.setSheet.value = SetSheet.About })
                SetRow({ Ico.Star(tint = Color.White) }, LocalPalette.current.accent, R.string.set_rate,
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
    Text(text, fontSize = Tok.fsSub, fontWeight = Tok.w600, color = Tok.sub,
        modifier = Modifier.padding(start = 0.dp, top = 4.dp, bottom = 10.dp))
}

@Composable
private fun SetGroup(content: @Composable ColumnScope.() -> Unit) {
    Card(mod = Modifier.fillMaxWidth().padding(bottom = 16.dp), radius = 24.dp,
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
                Text(stringResource(label), fontSize = 17.sp, color = Tok.ink,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                sub?.let { Text(stringResource(it), fontSize = 12.sp, color = Tok.sub,
                    modifier = Modifier.padding(top = 3.dp)) }
            }
            if (check) Row(verticalAlignment = Alignment.CenterVertically) {
                Ico.Check(18.dp, LocalPalette.current.accent)
                Box(Modifier.padding(start = 4.dp)) { Chevron() }
            } else trailing()
        }
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.panel))
    }
}

@Composable
private fun GoalValue(st: AppState) {
    Text(stringResource(R.string.set_goal_value, st.goal), fontSize = 16.sp, color = Tok.sub)
}

@Composable
private fun ReminderSwitch(st: AppState) {
    val palette = LocalPalette.current
    Switch(
        checked = st.reminders,
        onCheckedChange = { st.setReminders(it) },
        colors = SwitchDefaults.colors(
            checkedTrackColor = palette.accent,
            checkedThumbColor = palette.onAccent,
            uncheckedTrackColor = Tok.panelDeep,
        ),
    )
}

@Composable
private fun AppearanceSwatch(st: AppState) {
    Box(Modifier.size(22.dp).clip(CircleShape).background(st.palette.accent))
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
            color = Tok.ink,
            maxLines = 1,
        )
        LangSegment(st)
    }
}

@Composable
private fun LangSegment(st: AppState) {
    val palette = LocalPalette.current
    val segHaptics = rememberHaptics()
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Tok.chipBg).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        langOptions.forEach { option ->
            val selected = st.lang == option.lang
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (selected) palette.accent else Color.Transparent)
                    .clickable(interactionSource = interaction, indication = null) {
                        segHaptics.tick()
                        st.setLang(option.lang)
                        // 语言随 st.lang 在 Compose 树内即时重包（AppShell localCtx）；
                        // 不再走失效的 as? Activity recreate 分支（B-12）。
                    }
                    .padding(horizontal = 9.dp, vertical = 9.dp),
            ) {
                Text(stringResource(option.label), fontSize = 12.sp,
                    fontWeight = if (selected) Tok.w700 else Tok.w400,
                    color = if (selected) palette.onAccent else Tok.sub)
            }
        }
    }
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
            fontSize = 16.sp, color = Tok.ink,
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
        stringResource(R.string.set_version, version), fontSize = 12.sp, color = Tok.sub,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    )
}

package com.focus.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow
import com.focus.app.ui.common.SheetHead
import com.focus.app.ui.common.SheetShadow
import com.focus.app.ui.common.a11y
import com.focus.app.ui.shell.SetSheet
import com.focus.app.ui.shell.UiBridge

// 原型 L747/L764 订阅·智能提醒底色；L754 学习底色；L759/L760/L774 通知·声音·评价底色（一次性品牌色，不进 Tok）
private val BrandPurple = Color(0xFFB44BE0)
private val BrandOrange = Color(0xFFF08A2C)
private val BrandRed = Color(0xFFE8474C)
// 推广卡渐变（§3c 实测订阅卡 #F7DC8F → #F4B53E）；按钮文字色
private val PromoGoldFrom = Color(0xFFF7DC8F)
private val PromoGoldTo = Color(0xFFF4B53E)
private val PromoBtnText = Color(0xFF7A4E00)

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
    Box(mod) {
        Column(
            modifier = Modifier
                .verticalScroll(scroll)
                .padding(
                    PaddingValues(top = 12.dp, start = Tok.screenPadH,
                        end = Tok.screenPadH, bottom = Tok.screenPadBottomNoNav),
                ),
        ) {
            CircleBtn(onClick = { st.pop() }, mod = Modifier.a11y(R.string.common_close)
                .padding(bottom = 12.dp)) { Ico.X(tint = Tok.ink) }
            Text(
                stringResource(R.string.set_title), fontSize = Tok.setTtl, fontWeight = Tok.w800,
                color = Tok.ink,
                modifier = Modifier.padding(top = 6.dp, bottom = 22.dp),
            )

            GroupHeader(stringResource(R.string.set_new_app_group))
            PromoCard(st)

            SetGroup {
                SetRow({ Ico.User(22.dp, Color.White) }, LocalPalette.current.accent, R.string.set_account,
                    onClick = { st.showHint("account") })
                SetRow({ Ico.Star(tint = Color.White) }, BrandPurple, R.string.set_subscription, divider = false,
                    onClick = { st.showHint("subscription") })
            }

            GroupHeader(stringResource(R.string.set_sync_group))
            SetGroup {
                SetRow({ Ico.Cloud(tint = Color.White) }, LocalPalette.current.accent, R.string.set_icloud,
                    check = true, divider = false, onClick = { st.showHint("icloud") })
            }
            SetGroup {
                SetRow({ Ico.Bulb(tint = Color.White) }, BrandOrange, R.string.set_learn,
                    R.string.set_learn_sub, divider = false, onClick = { st.showHint("learn") })
            }

            GroupHeader(stringResource(R.string.set_general_group))
            SetGroup {
                SetRow({ Ico.Hourglass(tint = Color.White) }, LocalPalette.current.accent, R.string.set_session,
                    trailing = { GoalValue(st) }, onClick = { bridge.setSheet.value = SetSheet.Session })
                SetRow({ Ico.Bell(tint = Color.White) }, BrandRed, R.string.set_notifications,
                    trailing = { ReminderSwitch(st) },
                    onClick = { st.setReminders(!st.reminders) })
                SetRow({ Ico.Speaker(tint = Color.White) }, BrandRed, R.string.set_sound,
                    onClick = { st.showHint("sound") })
                SetRow({ Ico.Bars(tint = Color.White) }, LocalPalette.current.accent, R.string.set_activity,
                    onClick = { st.setTab(Route.Activity) })
                SetRow({ Ico.Sun(tint = Color.White) }, LocalPalette.current.accent, R.string.set_appearance,
                    trailing = { AppearanceSwatch(st) }, onClick = { bridge.setSheet.value = SetSheet.Theme })
                SetRow({ Ico.Realtime(tint = Color.White) }, LocalPalette.current.accent, R.string.set_live_activity,
                    onClick = { st.showHint("live_activity") })
                SetRow({ Ico.Alarm(tint = Color.White) }, BrandPurple, R.string.set_smart_reminder, divider = false,
                    onClick = { st.showHint("smart_reminder") })
                LangRow(st)
            }

            SetGroup {
                SetRow({ Ico.Lock(tint = Color.White) }, LocalPalette.current.accent, R.string.set_privacy,
                    onClick = { st.showHint("privacy") })
                SetRow({ Ico.Access(tint = Color.White) }, LocalPalette.current.accent, R.string.set_accessibility,
                    divider = false, onClick = { st.showHint("accessibility") })
            }
            SetGroup { AboutRow(st) }
            SetGroup { RateRow(st) }

            VersionFooter()
        }
    }
}

/**
 * 设置偏好底部弹层（浮层挂载）：时段目标 / 主题。
 * 由外壳 [GlassOverlayLayer] 在浮层子树内调用，状态读 [bridge]。
 */
@Composable
internal fun SettingsPopups(st: AppState, bridge: UiBridge) {
    when (bridge.setSheet.value) {
        SetSheet.Session -> SessionSheet(st) { bridge.setSheet.value = SetSheet.None }
        SetSheet.Theme -> ThemeSheet(st) { bridge.setSheet.value = SetSheet.None }
        SetSheet.None -> Unit
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(text, fontSize = Tok.fsSub, fontWeight = Tok.w600, color = Tok.sub,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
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
            Box(Modifier.padding(start = 12.dp).size(34.dp).clip(CircleShape).background(bg),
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.set_language), Modifier.weight(1f), fontSize = 17.sp, color = Tok.ink)
        LangSegment(st)
    }
}

@Composable
private fun LangSegment(st: AppState) {
    val palette = LocalPalette.current
    val ctx = LocalContext.current
    val segHaptics = rememberHaptics()
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Tok.chipBg).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                        (ctx as? Activity)?.recreate()
                    }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Text(stringResource(option.label), fontSize = 12.sp,
                    fontWeight = if (selected) Tok.w700 else Tok.w400,
                    color = if (selected) palette.onAccent else Tok.sub)
            }
        }
    }
}

@Composable
private fun AboutRow(st: AppState) {
    val palette = LocalPalette.current
    PressableRow(onClick = { st.showHint("about") }, mod = Modifier.fillMaxWidth()) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(Tok.sqBtnRadius))
            .background(Brush.linearGradient(listOf(palette.accent, palette.accentDark))),
            Alignment.Center) {
            Text(stringResource(R.string.set_focus_label), fontSize = 9.sp, fontWeight = Tok.w800,
                color = Color.White)
        }
        Text(stringResource(R.string.set_about), Modifier.weight(1f).padding(start = 14.dp),
            fontSize = 17.sp, color = Tok.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Chevron()
    }
}

@Composable
private fun RateRow(st: AppState) {
    PressableRow(onClick = { st.showHint("rate") }, mod = Modifier.fillMaxWidth()) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(BrandRed), Alignment.Center) {
            Ico.Heart(tint = Color.White)
        }
        Text(stringResource(R.string.set_rate), Modifier.weight(1f).padding(start = 14.dp),
            fontSize = 17.sp, color = Tok.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

// ---------- 偏好弹层（原型 .sheet / picker 视觉口径） ----------

@Composable
private fun SettingsSheet(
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
            // 设置弹层底板：Capsule 档玻璃 + 浅底，阴影保留在玻璃外层。
            GlassSurface(
                Modifier.fillMaxWidth()
                    .shadow(elevation = 26.dp, shape = RoundedCornerShape(Tok.sheetRadius),
                        ambientColor = SheetShadow.copy(alpha = 0.26f),
                        spotColor = SheetShadow.copy(alpha = 0.08f)),
                shape = RoundedCornerShape(Tok.sheetRadius),
                role = GlassRole.Capsule,
                base = Tok.bg.copy(alpha = 0.55f),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    SheetHead(title = stringResource(title), onClose = onClose, onOk = onClose) {
                        Ico.Check(tint = palette.accent)
                    }
                    content()
                }
            }
        }
    }
}

@Composable
private fun SessionSheet(st: AppState, onClose: () -> Unit) {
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

@Composable
private fun WeekStartRow(st: AppState) {
    val palette = LocalPalette.current
    val dayHaptics = rememberHaptics()
    val days = listOf(
        R.string.dash_week_sun, R.string.dash_week_mon, R.string.dash_week_tue, R.string.dash_week_wed,
        R.string.dash_week_thu, R.string.dash_week_fri, R.string.dash_week_sat,
    )
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.set_week_start), Modifier.weight(1f), fontSize = 17.sp, color = Tok.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())) {
            days.forEachIndexed { i, res ->
                val selected = st.weekStart == i
                val interaction = remember { MutableInteractionSource() }
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (selected) palette.accent else Tok.chipBg)
                        .clickable(interactionSource = interaction, indication = null) {
                            dayHaptics.tick()
                            st.setWeekStart(i)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(res), fontSize = 12.sp,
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
    Box(
        Modifier.size(32.dp).clip(CircleShape).background(Tok.chipBg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        Alignment.Center,
    ) {
        Text(stringResource(label), fontSize = 16.sp, fontWeight = Tok.w700, color = palette.accent)
    }
}

@Composable
private fun ThemeSheet(st: AppState, onClose: () -> Unit) {
    SettingsSheet(onClose, R.string.set_appearance) {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Palette.HEXES.chunked(3).forEachIndexed { row, rowColors ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    rowColors.forEachIndexed { col, _ ->
                        val i = row * 3 + col
                        ThemeSwatch(st.themeIndex == i, Palette.THEMES[i].accent) { st.setTheme(i) }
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

// 推广卡（原型 .promo L325–L329）
@Composable
private fun PromoCard(st: AppState) {
    Box(
        Modifier.fillMaxWidth().padding(bottom = 22.dp).clip(RoundedCornerShape(Tok.cardRadius))
            .background(Brush.linearGradient(listOf(PromoGoldFrom, PromoGoldTo))).padding(18.dp),
    ) {
        Box(Modifier.align(Alignment.TopEnd)) { Ico.XCircle(tint = Color.White) }
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.size(78.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center,
            ) { Ico.Sun(size = 34.dp, tint = Color.White) }
            Text(stringResource(R.string.set_promo_title), fontSize = Tok.promoTitle, fontWeight = Tok.w800,
                color = Color.White, modifier = Modifier.padding(top = 12.dp))
            Text(stringResource(R.string.set_promo_desc), fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.95f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp))
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp).clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .clickable(interactionSource = interaction, indication = null, onClick = { st.showHint("promo") }),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.set_promo_action), fontSize = 15.sp,
                    fontWeight = Tok.w700, color = PromoBtnText)
            }
        }
    }
}

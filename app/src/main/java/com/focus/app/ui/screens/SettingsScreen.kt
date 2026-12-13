package com.focus.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.core.Type
import com.focus.app.ui.common.a11y
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Lang
import com.focus.app.core.LocalPalette
import com.focus.app.core.Tok
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PressableRow

// 原型 L747/L764 订阅·智能提醒底色；L754 学习底色；L759/L760/L774 通知·声音·评价底色（一次性品牌色，不进 Tok）
private val BrandPurple = Color(0xFFB44BE0)
private val BrandOrange = Color(0xFFF08A2C)
private val BrandRed = Color(0xFFE8474C)
// 原型 L325 推广卡渐变；L740 logo 图标色；L328 按钮文字色
private val PromoGoldFrom = Color(0xFFF7C14B)
private val PromoGoldTo = Color(0xFFEFA82C)
private val PromoLogoIcon = Color(0xFFEFA82C)
private val PromoBtnText = Color(0xFF7A4E00)

/** 静态设置行：图标 lambda + 底色 + 资源文案；check=true 时尾部为对勾+尖角。 */
private data class RowSpec(
    val icon: @Composable () -> Unit,
    val bg: Color,
    val label: Int,
    val sub: Int? = null,
    val check: Boolean = false,
)

private data class LangOption(val lang: Lang, val label: Int)

private val langOptions = listOf(
    LangOption(Lang.SYSTEM, R.string.set_lang_system),
    LangOption(Lang.ZH, R.string.set_lang_zh),
    LangOption(Lang.EN, R.string.set_lang_en),
)

@Composable
internal fun SettingsScreen(st: AppState, mod: Modifier = Modifier) {
    val palette = LocalPalette.current
    Column(
        modifier = mod.padding(PaddingValues(top = 70.dp, start = Tok.screenPadH,
            end = Tok.screenPadH, bottom = Tok.screenPadBottomNoNav)),
    ) {
        CircleBtn(onClick = { st.pop() },
            mod = Modifier.a11y(R.string.common_close)) {
            Ico.X(tint = Tok.ink)
        }
        Text(stringResource(R.string.set_title), fontSize = Tok.h1, fontWeight = Tok.w800,
            letterSpacing = Type.letterSpacing(st.lang), color = Tok.ink,
            modifier = Modifier.padding(top = 6.dp, bottom = 22.dp))

        GroupHeader(stringResource(R.string.set_new_app_group))
        PromoCard()

        SetGroup {
            listOf(
                RowSpec({ Ico.User(22.dp, Color.White) }, palette.accent, R.string.set_account),
                RowSpec({ Ico.Star(tint = Color.White) }, BrandPurple, R.string.set_subscription),
            ).let { rows -> rows.forEachIndexed { i, spec -> SettingRow(spec, divider = i != rows.lastIndex) } }
        }

        GroupHeader(stringResource(R.string.set_sync_group))
        SetGroup {
            SettingRow(RowSpec(
                { Ico.Cloud(tint = Color.White) }, palette.accent, R.string.set_icloud, check = true,
            ), divider = false)
        }

        SetGroup {
            SettingRow(RowSpec(
                { Ico.Bulb(tint = Color.White) }, BrandOrange, R.string.set_learn, R.string.set_learn_sub,
            ), divider = false)
        }

        GroupHeader(stringResource(R.string.set_general_group))
        SetGroup {
            listOf(
                RowSpec({ Ico.Hourglass(tint = Color.White) }, palette.accent, R.string.set_session),
                RowSpec({ Ico.Bell(tint = Color.White) }, BrandRed, R.string.set_notifications),
                RowSpec({ Ico.Speaker(tint = Color.White) }, BrandRed, R.string.set_sound),
                RowSpec({ Ico.Bars(tint = Color.White) }, palette.accent, R.string.set_activity),
                RowSpec({ Ico.Sun(tint = Color.White) }, palette.accent, R.string.set_appearance),
                RowSpec({ Ico.Realtime(tint = Color.White) }, palette.accent, R.string.set_live_activity),
                RowSpec({ Ico.Alarm(tint = Color.White) }, BrandPurple, R.string.set_smart_reminder),
            ).let { rows -> rows.forEachIndexed { i, spec -> SettingRow(spec, divider = i != rows.lastIndex) } }
            LangRow(st)
        }

        SetGroup {
            listOf(
                RowSpec({ Ico.Lock(tint = Color.White) }, palette.accent, R.string.set_privacy),
                RowSpec({ Ico.Access(tint = Color.White) }, palette.accent, R.string.set_accessibility),
            ).let { rows -> rows.forEachIndexed { i, spec -> SettingRow(spec, divider = i != rows.lastIndex) } }
        }

        SetGroup {
            PressableRow(onClick = {}, mod = Modifier.fillMaxWidth()) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(Tok.sqBtnRadius))
                    .background(Brush.linearGradient(listOf(palette.accent, palette.accentDark))),
                    Alignment.Center) {
                    Text(stringResource(R.string.set_focus_label), fontSize = 9.sp, fontWeight = Tok.w800, color = palette.onAccent)
                }
                Text(stringResource(R.string.set_about), Modifier.weight(1f).padding(start = 14.dp),
                    fontSize = 17.sp, color = Tok.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Chevron()
            }
        }

        SetGroup {
            PressableRow(onClick = {}, mod = Modifier.fillMaxWidth()) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(BrandRed), Alignment.Center) {
                    Ico.Heart(tint = Color.White)
                }
                Text(stringResource(R.string.set_rate), Modifier.weight(1f).padding(start = 14.dp),
                    fontSize = 17.sp, color = Tok.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(
        text, fontSize = Tok.fsSub, fontWeight = Tok.w600, color = Tok.sub,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 10.dp),
    )
}

@Composable
private fun SetGroup(content: @Composable ColumnScope.() -> Unit) {
    Card(mod = Modifier.fillMaxWidth().padding(bottom = 16.dp), pad = PaddingValues(0.dp), content = content)
}

@Composable
private fun SettingRow(spec: RowSpec, divider: Boolean = true) {
    val palette = LocalPalette.current
    Column {
        PressableRow(onClick = {}, mod = Modifier.fillMaxWidth()) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(spec.bg), Alignment.Center) { spec.icon() }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(stringResource(spec.label), fontSize = 17.sp, color = Tok.ink,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                spec.sub?.let { Text(stringResource(it), fontSize = 12.sp, color = Tok.sub,
                    modifier = Modifier.padding(top = 3.dp)) }
            }
            if (spec.check) Row(verticalAlignment = Alignment.CenterVertically) {
                Ico.Check(18.dp, palette.accent)
                Box(Modifier.padding(start = 4.dp)) { Chevron() }
            } else Chevron()
        }
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(Tok.panel))
    }
}

@Composable
private fun LangRow(st: AppState) {
    PressableRow(onClick = {}, mod = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.set_language), Modifier.weight(1f), fontSize = 17.sp, color = Tok.ink)
        LangSegment(st)
    }
}

@Composable
private fun LangSegment(st: AppState) {
    val palette = LocalPalette.current
    val ctx = LocalContext.current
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
                        st.setLang(option.lang)
                        (ctx as? Activity)?.recreate()
                    }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Text(stringResource(option.label), fontSize = 12.sp,
                    fontWeight = if (selected) Tok.w700 else Tok.w400,
                    color = if (selected) palette.onAccent else Tok.sub)
            }        }
    }
}

@Composable
private fun PromoCard() {
    Box(
        Modifier.fillMaxWidth().padding(bottom = 22.dp).clip(RoundedCornerShape(Tok.cardRadius))
            .background(Brush.linearGradient(listOf(PromoGoldFrom, PromoGoldTo))).padding(18.dp),
    ) {
        Box(Modifier.align(Alignment.TopEnd)) {
            Ico.XCircle(tint = Color.White)
        }
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.size(78.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center,
            ) { Ico.Sun(size = 34.dp, tint = PromoLogoIcon) }
            Text(stringResource(R.string.set_promo_title), fontSize = 24.sp, fontWeight = Tok.w800,
                color = Color.White, modifier = Modifier.padding(top = 12.dp))
            Text(stringResource(R.string.set_promo_desc), fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.95f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp))
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp).clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .clickable(interactionSource = interaction, indication = null, onClick = {}),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.set_promo_action), fontSize = 15.sp,
                    fontWeight = Tok.w700, color = PromoBtnText)
            }
        }
    }
}

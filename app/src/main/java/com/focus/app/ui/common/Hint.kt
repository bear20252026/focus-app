package com.focus.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Tok

/**
 * 未接入入口的提示键 → 文案资源映射。键与 [AppState.showHint] 对应，文案走 string 资源（中英成对）。
 * 未知键回退到通用提示，避免把内部 id 直接显示给用户。
 */
@Composable
fun hintText(key: String): String = when (key) {
    "account" -> stringResource(R.string.hint_account)
    "subscription" -> stringResource(R.string.hint_subscription)
    "icloud" -> stringResource(R.string.hint_icloud)
    "learn" -> stringResource(R.string.hint_learn)
    "sound" -> stringResource(R.string.hint_sound)
    "live_activity" -> stringResource(R.string.hint_live_activity)
    "smart_reminder" -> stringResource(R.string.hint_smart_reminder)
    "privacy" -> stringResource(R.string.hint_privacy)
    "accessibility" -> stringResource(R.string.hint_accessibility)
    "about" -> stringResource(R.string.hint_about)
    "rate" -> stringResource(R.string.hint_rate)
    "promo" -> stringResource(R.string.hint_promo)
    "task_share" -> stringResource(R.string.hint_task_share)
    "detail_add" -> stringResource(R.string.hint_detail_add)
    "detail_more" -> stringResource(R.string.hint_detail_more)
    "activity_more" -> stringResource(R.string.hint_activity_more)
    "voice_search" -> stringResource(R.string.hint_voice_search)
    "range_10d" -> stringResource(R.string.hint_range_10d)
    "range_month" -> stringResource(R.string.hint_range_month)
    "edit_activity" -> stringResource(R.string.hint_edit_activity)
    "task_missing" -> stringResource(R.string.hint_task_missing)
    else -> stringResource(R.string.hint_about)
}

/**
 * 全局提示行：挂在外壳最上层，[AppState.hint] 非空时可见，约 2.2s 后自动消失。
 * 无设备环境下也能在 Compose 出图里看到这条可见反馈；单测可直接断言 [AppState.hint] 被触发。
 */
@Composable
fun HintBar(st: AppState, modifier: Modifier = Modifier) {
    val key = st.hint ?: return
    var visible by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key) {
        kotlinx.coroutines.delay(2200)
        visible = false
        st.clearHint()
    }
    if (!visible) return
    Box(
        modifier.fillMaxSize().statusBarsPadding().padding(top = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        // 提示胶囊：轻档玻璃 + 墨黑底（胶囊档），白字保留。
        GlassSurface(
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            shape = RoundedCornerShape(999.dp),
            role = GlassRole.Capsule,
            base = Tok.ink,
        ) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    hintText(key),
                    fontSize = 14.sp,
                    fontWeight = Tok.w500,
                    color = Tok.card,
                )
            }
        }
    }
}

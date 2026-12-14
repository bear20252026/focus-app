package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.a11y

/**
 * 搜索屏：筛选分段（全部 / 未完成 / 已完成）+ 标题匹配结果列表 + 空态。
 * 关键词为屏幕内临时输入态，不写入 core；结果全部由 [AppState.tasks] 现算。
 */
@Composable
internal fun SearchScreen(
    st: AppState,
    mod: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.ScrollState(0),
) {
    val palette = LocalPalette.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }

    val q = query.trim()
    val filtered = st.tasks.filter { t ->
        val matchesQuery = q.isEmpty() || t.title.contains(q, ignoreCase = true)
        val matchesFilter = when (filter) {
            1 -> !t.done
            2 -> t.done
            else -> true
        }
        matchesQuery && matchesFilter
    }

    Box(mod.fillMaxSize()) {
        Column(
            Modifier
                .verticalScroll(scroll)
                .fillMaxWidth()
                .padding(top = Tok.screenPadTop, start = Tok.screenPadH, end = Tok.screenPadH, bottom = 120.dp),
        ) {
            Segmented(
                options = listOf(
                    stringResource(R.string.search_filter_all),
                    stringResource(R.string.search_filter_open),
                    stringResource(R.string.search_filter_done),
                ),
                selected = filter,
                onSelect = { filter = it },
                modifier = Modifier.padding(bottom = 18.dp),
            )
            Text(
                stringResource(R.string.search_recent),
                fontSize = 14.sp,
                color = Tok.sub,
                modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
            )
            if (filtered.isEmpty()) {
                Text(
                    stringResource(R.string.search_empty),
                    fontSize = 14.sp,
                    color = Tok.sub,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 20.dp),
                )
            } else {
                filtered.forEach { t ->
                    SearchRow(
                        title = t.title.ifEmpty { stringResource(R.string.tasks_untitled) },
                        done = t.done,
                        accent = palette.accent,
                        onOpen = { st.push(Route.Detail(t.id, false)) },
                    )
                }
            }
        }

        // 底部搜索栏（.searchbar）：左 18、右 74、底 20、高 56、圆 999。
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, end = 74.dp, bottom = 20.dp)
                .height(56.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(Tok.card)
                .border(1.dp, Color(0xFFE9EBEF), RoundedCornerShape(50))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Ico.Search(size = 20.dp, tint = Tok.faint)
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = { query = it },
                textStyle = TextStyle(fontSize = 16.sp, color = Tok.ink),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text(stringResource(R.string.search_placeholder), fontSize = 16.sp, color = Tok.faint)
                        }
                        inner()
                    }
                },
            )
        }

        // 语音钮（.micbtn）：左 62、底 64、38 圆 accent。
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 62.dp, bottom = 64.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(palette.accent)
                .a11y(R.string.search_mic_desc)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.showHint("voice_search") },
            contentAlignment = Alignment.Center,
        ) {
            Ico.Mic(size = 18.dp, tint = palette.onAccent)
        }

        // 关闭钮（.searchclose）：右 16、底 22、52 圆白底描边。
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 22.dp)
                .size(52.dp)
                .clip(CircleShape)
                .background(Tok.card)
                .border(1.dp, Color(0xFFE9EBEF), CircleShape)
                .a11y(R.string.search_close_desc)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.pop() },
            contentAlignment = Alignment.Center,
        ) {
            Ico.X(tint = Tok.ink)
        }
    }
}

/** 搜索结果行：白色圆角卡，左侧完成圆点，标题加粗，右尖角。 */
@Composable
private fun SearchRow(
    title: String,
    done: Boolean,
    accent: Color,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Tok.card)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .then(
                    if (done) Modifier.background(accent)
                    else Modifier.border(2.dp, accent, CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Ico.Check(size = 14.dp, tint = Color.White)
        }
        Text(
            title,
            Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = Tok.w600,
            color = Tok.ink,
        )
        Chevron()
    }
}

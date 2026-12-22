package com.focus.app.ui.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.LocaleHelper
import com.focus.app.core.shiftDay
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.Task
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.components.FocusSegmentedControl
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y
import com.focus.app.ui.components.imeOrNavBottomPadding
import java.time.ZoneId
import java.util.Locale

private val SearchEnMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/**
 * 共用搜索页：顶部「最近编辑」小标题 + 任务白色圆角卡；输入过滤时显示全部/未完成/已完成分段；
 * 无匹配显示空态；底部搜索框 + 关闭钮。读侧来自 [SearchUiState]，写侧经 [SearchAction] 上交 VM。
 */
@Composable
internal fun SearchScreen(
    state: SearchUiState,
    onAction: (SearchAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
    mod: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val query = state.query
    val filter = state.filter
    val q = query.trim()
    val filterEnabled = q.isNotEmpty()
    val filterActive = filter != SEARCH_FILTER_ALL

    Box(mod.fillMaxSize().imeOrNavBottomPadding()) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                top = 12.dp, start = focusTokens.screenPadH, end = focusTokens.screenPadH, bottom = 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (q.isNotEmpty()) {
                item {
                    FocusSegmentedControl(
                        options = listOf(
                            stringResource(R.string.search_filter_all),
                            stringResource(R.string.search_filter_open),
                            stringResource(R.string.search_filter_done),
                        ),
                        selected = filter,
                        onSelect = { onAction(SearchAction.FilterChange(it)) },
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }
            item {
                Text(
                    stringResource(R.string.search_recent),
                    fontSize = 14.sp,
                    color = focusTokens.sub,
                    modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
                )
            }
            if (state.tasks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.search_empty),
                        fontSize = 14.sp,
                        color = focusTokens.sub,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 20.dp),
                    )
                }
            } else {
                items(state.tasks, key = { it.id }) { t ->
                    SearchRow(
                        task = t,
                        today = state.today,
                        zone = state.zone,
                        lang = state.lang,
                        onToggle = { onAction(SearchAction.ToggleDone(t.id)) },
                        onOpen = { onAction(SearchAction.OpenTask(t.id)) },
                    )
                }
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(if (filterEnabled) focusTokens.card else focusTokens.panelDeep)
                    .border(1.dp, if (filterActive) palette.accent else focusTokens.line, CircleShape)
                    .a11y(R.string.search_view_desc)
                    .then(
                        if (filterEnabled) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onAction(SearchAction.FilterChange((filter + 1) % 3)) }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) { Ico.Tasks(size = 22.dp, tint = if (filterActive) palette.accent else focusTokens.ink) }
            SearchInputBar(query = query, onQueryChange = { onAction(SearchAction.QueryChange(it)) }, onClear = { onAction(SearchAction.QueryChange("")) }, mod = Modifier.weight(1f))
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(focusTokens.card)
                    .border(1.dp, focusTokens.line, CircleShape)
                    .a11y(R.string.search_close_desc)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onAction(SearchAction.NavigateBack) },
                contentAlignment = Alignment.Center,
            ) { Ico.X(tint = focusTokens.ink) }
        }
    }
}

/** 搜索结果行：白色大圆角卡，左侧可点完成圆、标题、到期日胶囊（有到期日才显示）、右 chevron。 */
@Composable
private fun SearchRow(
    task: Task,
    today: String,
    zone: ZoneId,
    lang: Lang,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    val accent = LocalPalette.current.accent
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(focusTokens.card)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
                .then(
                    if (task.done) Modifier.background(accent)
                    else Modifier.border(2.dp, accent, CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (task.done) Ico.Check(size = 14.dp, tint = Color.White)
        }
        Column(Modifier.weight(1f)) {
            Text(
                task.title.ifEmpty { stringResource(R.string.tasks_untitled) },
                fontSize = 16.sp,
                fontWeight = focusTokens.w600,
                color = focusTokens.ink,
            )
            task.due?.let { iso ->
                Row(
                    Modifier
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(accent.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Ico.Calendar(size = 13.dp, tint = accent)
                    Text(searchDueLabel(today, zone, lang, iso), fontSize = 12.sp, fontWeight = focusTokens.w600, color = accent)
                }
            }
        }
        Chevron()
    }
}

@Composable
private fun searchDueLabel(today: String, zone: ZoneId, lang: Lang, iso: String): String {
    return when (iso) {
        today -> stringResource(R.string.act_title)
        shiftDay(today, 1, zone) -> stringResource(R.string.detail_tomorrow)
        else -> {
            val p = iso.split("-")
            val m = p.getOrNull(1)?.toIntOrNull() ?: 1
            val d = p.getOrNull(2)?.toIntOrNull() ?: 1
            val month = m.coerceIn(1, 12)
            val zh = LocaleHelper.isZh(lang, Locale.getDefault().language)
            if (zh) stringResource(R.string.detail_due_day, month, d) else "${SearchEnMonths[month - 1]} $d"
        }
    }
}

/** 底部搜索输入框：白底描边胶囊、放大镜 + 占位，内部直接可输入；有内容时显示清除 ×。 */
@Composable
private fun SearchInputBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    mod: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val palette = LocalPalette.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        mod
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(focusTokens.card)
            .border(1.dp, focusTokens.line, RoundedCornerShape(50))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Ico.Search(size = 20.dp, tint = focusTokens.faint)
        androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            cursorBrush = SolidColor(palette.accent),
            textStyle = TextStyle(fontSize = 16.sp, color = focusTokens.ink),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) {
                        Text(stringResource(R.string.search_placeholder), fontSize = 16.sp, color = focusTokens.faint)
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                Modifier.size(24.dp).clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClear),
                contentAlignment = Alignment.Center,
            ) { Ico.X(size = 16.dp, tint = focusTokens.sub) }
        }
    }
}

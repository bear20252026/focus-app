package com.focus.app.ui.screens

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.core.Route
import com.focus.app.core.SearchFilter
import com.focus.app.core.Task
import com.focus.app.ui.theme.focusTokens
import com.focus.app.core.shiftDay
import com.focus.app.ui.components.Chevron
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y
import com.focus.app.ui.components.imeOrNavBottomPadding
import java.util.Locale


/**
 * 搜索页暂存态：从 TaskDetail 返回后保留 query / 筛选，避免每次进搜索都重置。
 * 进程内持有；不写入持久化存储。
 */
internal object SearchScreenState {
    val query = androidx.compose.runtime.mutableStateOf("")
    val filter = androidx.compose.runtime.mutableStateOf(SearchFilter.FILTER_ALL)
}

/**
 * 共用搜索页（底部放大镜独立路由，全主 Tab 同一入口；单一数据源 [AppState] 派生）：
 * - 顶部「最近编辑」小标题 + 任务白色圆角卡（左侧可点完成圆、标题、紫色到期日胶囊、右 chevron）；
 * - 输入过滤时显示 全部/未完成/已完成 分段；无匹配显示「没有匹配的任务」；
 * - 底部行：左白色圆钮 + 中间搜索框 + 右白圆 ×（退出回原页），IME 弹出时整行上移贴键盘。
 *
 * R29 P1-04：对全量任务过滤 / 计数（不再截断前 20 条），结果列表 LazyColumn 懒加载渲染。
 * B-22：空查询禁用过滤钮；SYSTEM 语言先解析系统实际语言再判中/英。
 */
@Composable
internal fun SearchScreen(
    st: AppState,
    mod: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    var query by SearchScreenState.query
    var filter by SearchScreenState.filter

    val q = query.trim()
    // 全量任务过滤；纯逻辑下沉 [SearchFilter]，UI 只渲染结果。
    val filtered = SearchFilter.filter(st.tasks, q, filter)
    val filterEnabled = SearchFilter.filterEnabled(q)
    val filterActive = filter != SearchFilter.FILTER_ALL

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
                    Segmented(
                        options = listOf(
                            stringResource(R.string.search_filter_all),
                            stringResource(R.string.search_filter_open),
                            stringResource(R.string.search_filter_done),
                        ),
                        selected = filter,
                        onSelect = { filter = it },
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
            if (filtered.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.search_empty),
                        fontSize = 14.sp,
                        color = focusTokens.sub,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 20.dp),
                    )
                }
            } else {
                items(filtered, key = { it.id }) { t ->
                    SearchRow(
                        task = t,
                        st = st,
                        onToggle = { st.toggleTaskDone(t.id) },
                        onOpen = { st.push(Route.Detail(t.id, false)) },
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
                            ) { filter = (filter + 1) % 3 }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) { Ico.Tasks(size = 22.dp, tint = if (filterActive) palette.accent else focusTokens.ink) }
            SearchInputBar(query = query, onQueryChange = { query = it }, onClear = { query = "" }, mod = Modifier.weight(1f))
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(focusTokens.card)
                    .border(1.dp, focusTokens.line, CircleShape)
                    .a11y(R.string.search_close_desc)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.pop() },
                contentAlignment = Alignment.Center,
            ) { Ico.X(tint = focusTokens.ink) }
        }
    }
}

/** 搜索结果行：白色大圆角卡，左侧可点完成圆、标题、紫色到期日胶囊（有到期日才显示）、右 chevron。 */
@Composable
private fun SearchRow(
    task: Task,
    st: AppState,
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
                    Text(searchDueLabel(st, iso), fontSize = 12.sp, fontWeight = focusTokens.w600, color = accent)
                }
            }
        }
        Chevron()
    }
}

private val SearchEnMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

@Composable
private fun searchDueLabel(st: AppState, iso: String): String {
    val today = st.today
    return when (iso) {
        today -> stringResource(R.string.act_title)
        shiftDay(today, 1, st.clock.zone()) -> stringResource(R.string.detail_tomorrow)
        else -> {
            val p = iso.split("-")
            val m = p.getOrNull(1)?.toIntOrNull() ?: 1
            val d = p.getOrNull(2)?.toIntOrNull() ?: 1
            val month = m.coerceIn(1, 12)
            val zh = LocaleHelper.isZh(st.lang, Locale.getDefault().language)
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
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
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

package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Lang
import com.focus.app.core.LocalPalette
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.core.isoToMs
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.a11y
import com.focus.app.ui.shell.UiBridge

/**
 * 任务详情 / 新建草稿（detail-new）。
 *
 * - 详情态：路由携带 taskId，从 core 读取既有任务填入草稿；保存走 [AppState.updateTask]。
 * - 草稿态：taskId 为 null，空白起稿；保存走 [AppState.addTask]，列表与统计即时更新。
 * 标题 / 备注 / 到期日 / 时段 / 预估时长全部来自草稿，示例数据只由测试 fixtures 注入。
 */
@Composable
internal fun TaskDetail(
    st: AppState,
    route: Route.Detail,
    bridge: UiBridge,
    mod: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.ScrollState(0),
) {
    val palette = LocalPalette.current
    val existing = route.taskId?.let { st.taskById(it) }

    // 草稿由外壳桥接持有：内容表单与底部弹层回填同读一份，弹层挂在浮层子树。
    LaunchedEffect(route.taskId) {
        if (bridge.draft.value == null) {
            bridge.draft.value = existing?.let {
                TaskDraft(it.title, it.note, it.due, it.segments, it.minutes)
            } ?: TaskDraft("", "", null, 0, 25)
        }
    }
    val draft = bridge.draft.value ?: TaskDraft("", "", null, 0, 25)
    val canSave = draft.title.trim().isNotEmpty()

    fun updateDraft(transform: (TaskDraft) -> TaskDraft) {
        bridge.draft.value = transform(draft)
    }

    fun save() {
        val d = draft.copy(title = draft.title.trim())
        if (existing != null) {
            st.updateTask(
                existing.id,
                existing.copy(
                    title = d.title,
                    note = d.note,
                    due = d.due,
                    segments = d.segments,
                    minutes = d.minutes,
                ),
            )
        } else {
            val dueMs = d.due?.let { isoToMs(it, st.clock.zone()) }
            val created = st.create(title = d.title, note = d.note, dueMs = dueMs, estMin = d.minutes)
            st.updateTask(created.id, created.copy(segments = d.segments))
        }
        st.pop()
    }

    Column(
        mod
            .verticalScroll(scroll)
            .fillMaxWidth()
            .padding(
                top = 12.dp,
                start = Tok.screenPadH,
                end = Tok.screenPadH,
                bottom = Tok.screenPadBottomNoNav,
            ),
    ) {
        // 顶栏：返回 / 详情 / 工具条 / 保存钮（.dhead）
        Row(
            Modifier.fillMaxWidth().padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircleBtn(
                onClick = { st.pop() },
                mod = Modifier.a11y(R.string.tasks_back_desc),
            ) { Ico.Prev(tint = Tok.ink) }
            Text(
                stringResource(R.string.detail_title),
                fontSize = 20.sp,
                fontWeight = Tok.w700,
                color = Tok.ink,
                letterSpacing = Type.letterSpacing(st.lang),
            )
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Tok.card)
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolIconBtn(onClick = { st.showHint("task_share") }) { Ico.Share(tint = Tok.ink) }
                ToolIconBtn(onClick = { st.showHint("detail_add") }) { Ico.Plus(tint = Tok.ink) }
                ToolIconBtn(onClick = { st.showHint("detail_more") }) { Ico.Dots(tint = Tok.ink) }
            }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (canSave) palette.accent else Tok.hair)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = canSave,
                    ) { save() },
                contentAlignment = Alignment.Center,
            ) {
                Ico.Check(
                    size = 20.dp,
                    tint = if (canSave) palette.onAccent else Tok.faintStrong,
                )
            }
        }

        DraftField(
            label = stringResource(R.string.detail_label_title),
            value = draft.title,
            placeholder = stringResource(R.string.detail_placeholder_title),
            multiline = false,
            onChange = { updateDraft { d -> d.copy(title = it) } },
        )
        DraftField(
            label = stringResource(R.string.detail_label_note),
            value = draft.note,
            placeholder = stringResource(R.string.detail_placeholder_note),
            multiline = true,
            onChange = { updateDraft { d -> d.copy(note = it) } },
        )

        // 参数芯片：到期日 / 分配时段 / 持续时间
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val dueLabel = draft.due?.let { iso -> dueDayLabel(iso, st.lang) } ?: stringResource(R.string.detail_chip_due)
            DraftChip(
                label = dueLabel,
                active = draft.due != null,
                icon = { Ico.Calendar(size = 18.dp, tint = palette.accent) },
                onClick = { bridge.detailSub.value = "due" },
            )
            DraftChip(
                label = if (draft.segments > 0) {
                    stringResource(R.string.detail_stat_seg_val, draft.segments)
                } else {
                    stringResource(R.string.detail_chip_alloc)
                },
                active = draft.segments > 0,
                icon = { Ico.Pie(size = 18.dp, tint = palette.accent) },
                onClick = { bridge.detailSub.value = "alloc" },
            )
            DraftChip(
                label = stringResource(R.string.detail_chip_dur),
                active = true,
                icon = { Ico.Clock(size = 18.dp, tint = palette.accent) },
                onClick = { bridge.detailSub.value = "dur" },
            )
        }

        Text(
            stringResource(R.string.detail_activity),
            fontSize = 15.sp,
            color = Tok.sub,
            modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp),
        )
        DraftActivityCard(st, existing?.id)
    }
}

/**
 * 详情底部弹层（浮层挂载）：到期日 / 时段分配 / 持续时长。
 * 由外壳 [GlassOverlayLayer] 在浮层子树内调用，草稿读 [bridge]，回填写回同一份。
 */
@Composable
internal fun DetailPopups(st: AppState, bridge: UiBridge) {
    val draft = bridge.draft.value ?: TaskDraft("", "", null, 0, 25)
    when (bridge.detailSub.value) {
        "due" -> DueSheet(
            st = st,
            currentDue = draft.due,
            onPick = { bridge.draft.value = draft.copy(due = it) },
            onDismiss = { bridge.detailSub.value = null },
        )
        "alloc" -> AllocSheet(
            currentSegs = draft.segments,
            onPick = { bridge.draft.value = draft.copy(segments = it) },
            onDismiss = { bridge.detailSub.value = null },
        )
        "dur" -> DurSheet(
            focus = draft.minutes,
            short = 5,
            long = 20,
            onConfirm = { focus, _, _ -> bridge.draft.value = draft.copy(minutes = focus) },
            onDismiss = { bridge.detailSub.value = null },
        )
        else -> Unit
    }
}

/** 英文月份缩写；日期符号，不进文案资源。 */
private val DetailEnMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** 到期日短标签：zh `M月d日` / en `MMM d`；按 core 语言判定，不读系统时间实例。 */
@Composable
private fun dueDayLabel(iso: String, lang: Lang): String {
    val p = iso.split("-")
    val m = p[1].toIntOrNull() ?: 1
    val d = p[2].toIntOrNull() ?: 1
    val zh = lang == Lang.ZH || lang == Lang.SYSTEM
    return if (zh) stringResource(R.string.detail_due_day, m, d) else "${DetailEnMonths[m - 1]} $d"
}

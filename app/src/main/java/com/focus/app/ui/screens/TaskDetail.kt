package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.domain.model.Lang
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.Palette
import com.focus.app.core.Repo
import com.focus.app.core.Route
import com.focus.app.core.Task
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.theme.Type
import com.focus.app.core.LocaleHelper
import com.focus.app.core.isoToMs
import com.focus.app.core.shiftDay
import com.focus.app.ui.components.BubbleOverlay
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.components.SheetIconBtn
import com.focus.app.ui.shell.UiBridge
import java.util.Locale
import com.focus.app.ui.screens.parts.AllocSheet
import com.focus.app.ui.screens.parts.DueSheet
import com.focus.app.ui.screens.parts.DurSheet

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
    scroll: ScrollState = rememberScrollState(),
) {
    val palette = LocalPalette.current
    val existing = route.taskId?.let { st.taskById(it) }

    // 草稿由外壳桥接持有：内容表单与底部弹层回填同读一份，弹层挂在浮层子树。
    LaunchedEffect(route.taskId) {
        if (bridge.draft.value == null) {
            val seedDue = if (route.taskId == null) {
                com.focus.app.core.TasksFab.seedDue(st.today, route.dueSeed, st.clock.zone())
            } else null
            bridge.draft.value = existing?.let {
                TaskDraft(it.title, it.note, it.due, it.segments, it.minutes, it.plannedMinutes)
            } ?: TaskDraft("", "", seedDue, 0, 25, 0)
        }
    }
    val draft = bridge.draft.value ?: TaskDraft("", "", null, 0, 25, 0)
    val canSave = draft.title.trim().isNotEmpty()
    // 新建草稿有未保存更改时，关闭先弹「放弃更改」确认。
    var confirmDiscard by remember(route.taskId) { mutableStateOf(false) }
    val draftDirty = draft.title.isNotBlank() || draft.note.isNotBlank() ||
        draft.due != null || draft.segments != 0 || draft.minutes != 25 || draft.plannedMinutes != 0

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
                    plannedMinutes = Repo.clampPlannedMinutes(d.plannedMinutes),
                ),
            )
        } else {
            // 新建只落库一次：直接组装完整 Task 入栈，不再 create 后二次 updateTask。
            st.addTask(
                Task(
                    id = java.util.UUID.randomUUID().toString(),
                    title = d.title,
                    note = d.note,
                    due = d.due,
                    segments = d.segments,
                    minutes = d.minutes,
                    plannedMinutes = Repo.clampPlannedMinutes(d.plannedMinutes),
                ),
            )
        }
        st.pop()
    }

    fun deleteCurrent() {
        existing?.let { st.softDeleteTask(it.id) }
        st.pop()
    }

    val isNew = route.taskId == null

    @Composable
    fun FormBody() {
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
        DetailChips(draft = draft, palette = palette, lang = st.lang, bridge = bridge, todayIso = st.today, tomorrowIso = shiftDay(st.today, 1, st.clock.zone()))
        Text(
            stringResource(R.string.detail_activity),
            fontSize = 15.sp,
            color = focusTokens.sub,
            modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp),
        )
        DraftActivityCard(st, existing?.id)
        if (existing != null) {
            Row(
                Modifier.fillMaxWidth().padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!existing.done) {
                    DetailActionPill(
                        label = stringResource(R.string.tasks_mark_done),
                        accent = true,
                        onClick = { st.toggleTaskDone(existing.id) },
                    )
                }
                DetailActionPill(
                    label = stringResource(R.string.tasks_start_focus),
                    accent = false,
                    onClick = {
                        st.setTimerTaskId(existing.id)
                        st.openTimer()
                        st.toggleTimer()
                    },
                )
            }
        }
        if (!isNew) {
            PressableRow(
                onClick = { deleteCurrent() },
                mod = Modifier.fillMaxWidth().padding(top = 18.dp),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.tasks_delete_task),
                        color = focusTokens.danger, fontSize = 16.sp, fontWeight = focusTokens.w600,
                    )
                }
            }
        }
    }

    if (isNew) {
        // 设计稿 D：新任务为全高底部弹层（顶部大圆角），左上白圆 ×、右上蓝实心 ✓，大标题「新任务」左对齐。
        Box(mod.fillMaxSize().background(NewTaskScrim)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = 26.dp)
                    .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
                    .background(focusTokens.bg)
                    .imePadding()
                    .verticalScroll(scroll)
                    .padding(
                        top = 12.dp,
                        start = focusTokens.screenPadH,
                        end = focusTokens.screenPadH,
                        bottom = focusTokens.screenPadBottomNoNav,
                    ),
            ) {
                Box(Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(999.dp)).background(focusTokens.line))
                }
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val closeDesc = stringResource(R.string.common_close)
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(focusTokens.card)
                            .border(1.dp, focusTokens.hair, CircleShape)
                            .semantics { contentDescription = closeDesc }
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (draftDirty) confirmDiscard = true else st.pop()
                            },
                        contentAlignment = Alignment.Center,
                    ) { Ico.X(size = 20.dp, tint = focusTokens.ink) }
                    Text(
                        stringResource(R.string.detail_new_title),
                        Modifier.weight(1f),
                        fontSize = focusTokens.h2,
                        fontWeight = focusTokens.w700,
                        color = focusTokens.ink,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    val okDesc = stringResource(R.string.sheet_ok_desc)
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (canSave) palette.accent else focusTokens.hair)
                            .semantics { contentDescription = okDesc }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = canSave,
                            ) { save() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Ico.Check(size = 20.dp, tint = if (canSave) palette.onAccent else focusTokens.faintStrong)
                    }
                }
                FormBody()
            }
            // 放弃更改确认浮层：保留编辑 / 放弃更改。
            BubbleOverlay(visible = confirmDiscard, onDismiss = { confirmDiscard = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.tasks_discard_title),
                        fontSize = focusTokens.h2, fontWeight = focusTokens.w700, color = focusTokens.ink,
                    )
                    Text(
                        stringResource(R.string.tasks_discard_body),
                        fontSize = focusTokens.body, color = focusTokens.sub,
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    ) {
                        DetailActionPill(
                            label = stringResource(R.string.tasks_keep_editing),
                            accent = false,
                            onClick = { confirmDiscard = false },
                        )
                        DetailActionPill(
                            label = stringResource(R.string.tasks_discard_action),
                            accent = true,
                            danger = true,
                            onClick = { confirmDiscard = false; st.pop() },
                        )
                    }
                }
            }
        }
    } else {
        Column(
            mod
                .verticalScroll(scroll)
                .fillMaxWidth()
                .imePadding()
                .padding(
                    top = 12.dp,
                    start = focusTokens.screenPadH,
                    end = focusTokens.screenPadH,
                    bottom = focusTokens.screenPadBottomNoNav,
                ),
        ) {
            // 顶栏：返回 / 详情 / 工具条 / 保存钮（.dhead）
            DetailHeader(canSave = canSave, palette = palette, lang = st.lang, onSave = { save() })
            FormBody()
        }
    }
}

private val NewTaskScrim = Color(0x66121418)

/** 详情顶栏：占位返回钮 + 标题 + 保存钮（.dhead）。 */
/** 详情快捷操作胶囊：accent 填充主操作，否则描边；danger 用于放弃/删除类。 */
@Composable
private fun DetailActionPill(
    label: String,
    accent: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val filled = accent && !danger
    val bg = if (filled) palette.accent else focusTokens.card
    val fg = when {
        danger -> focusTokens.danger
        filled -> palette.onAccent
        else -> focusTokens.ink
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .then(if (!filled) Modifier.border(1.dp, focusTokens.hair, RoundedCornerShape(999.dp)) else Modifier)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(label, fontSize = 15.sp, fontWeight = focusTokens.w600, color = fg)
    }
}

@Composable
private fun DetailHeader(
    canSave: Boolean,
    palette: Palette,
    lang: Lang,
    onSave: () -> Unit,
) {
    val saveDesc = stringResource(R.string.sheet_ok_desc)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // R18：返回圆钮已提升到 AppShell 浮层，这里留等宽占位保持标题对齐。
        Spacer(Modifier.size(focusTokens.btnSize))
        Text(
            stringResource(R.string.detail_title),
            fontSize = 20.sp,
            fontWeight = focusTokens.w700,
            color = focusTokens.ink,
            letterSpacing = Type.letterSpacing(lang),
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (canSave) palette.accent else focusTokens.hair)
                .semantics { contentDescription = saveDesc }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = canSave,
                ) { onSave() },
            contentAlignment = Alignment.Center,
        ) {
            Ico.Check(
                size = 20.dp,
                tint = if (canSave) palette.onAccent else focusTokens.faintStrong,
            )
        }
    }
}

/** 详情参数芯片行：到期日 / 分配时段 / 持续时间。 */
@Composable
private fun DetailChips(
    draft: TaskDraft,
    palette: Palette,
    lang: Lang,
    bridge: UiBridge,
    todayIso: String,
    tomorrowIso: String,
) {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text(
            stringResource(R.string.detail_chip_due),
            fontSize = 15.sp,
            color = focusTokens.sub,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        val dueLabel = draft.due?.let { iso ->
            when (iso) {
                todayIso -> stringResource(R.string.act_title)
                tomorrowIso -> stringResource(R.string.detail_tomorrow)
                else -> dueDayLabel(iso, lang)
            }
        } ?: stringResource(R.string.detail_chip_due)
        DraftChip(
            label = dueLabel,
            active = draft.due != null,
            icon = { Ico.Calendar(size = 18.dp, tint = palette.accent) },
            onClick = { bridge.detailSub.value = "due" },
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DraftChip(
                label = when {
                    draft.plannedMinutes > 0 -> stringResource(R.string.common_minutes, draft.plannedMinutes)
                    draft.segments > 0 -> stringResource(R.string.detail_stat_seg_val, draft.segments)
                    else -> stringResource(R.string.detail_chip_alloc)
                },
                active = draft.plannedMinutes > 0 || draft.segments > 0,
                icon = { Ico.Pie(size = 18.dp, tint = palette.accent) },
                onClick = { bridge.detailSub.value = "alloc" },
            )
            Spacer(Modifier.size(8.dp))
            DraftChip(
                label = stringResource(R.string.detail_stat_min_val, draft.minutes),
                active = true,
                icon = { Ico.Clock(size = 18.dp, tint = palette.accent) },
                onClick = { bridge.detailSub.value = "dur" },
            )
        }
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
            currentPlannedMin = draft.plannedMinutes,
            onPickSegs = { bridge.draft.value = draft.copy(segments = it) },
            onPickPlanned = { bridge.draft.value = draft.copy(plannedMinutes = it) },
            onDismiss = { bridge.detailSub.value = null },
        )
        "dur" -> DurSheet(
            focus = draft.minutes,
            short = st.shortBreakMin,
            long = st.longBreakMin,
            onConfirm = { focus, s, l ->
                bridge.draft.value = draft.copy(minutes = focus)
                st.setShortBreakMin(s)
                st.setLongBreakMin(l)
            },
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
    val m = p.getOrNull(1)?.toIntOrNull() ?: 1
    val d = p.getOrNull(2)?.toIntOrNull() ?: 1
    val month = m.coerceIn(1, 12)
    val zh = LocaleHelper.isZh(lang, Locale.getDefault().language)
    return if (zh) stringResource(R.string.detail_due_day, month, d) else "${DetailEnMonths[month - 1]} $d"
}

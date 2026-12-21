package com.focus.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.domain.model.Lang
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.theme.AppSans
import com.focus.app.core.Record
import com.focus.app.core.TaskKind
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.shell.UiBridge
import com.focus.app.ui.components.BubbleOverlay
import com.focus.app.ui.components.Card
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassState
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.SheetShadow
import com.focus.app.ui.components.a11y
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.screens.parts.DateRow
import com.focus.app.ui.screens.parts.KindRing
import com.focus.app.ui.screens.parts.MenuOption
import com.focus.app.ui.screens.parts.SectionLabel
import com.focus.app.ui.screens.parts.TimeWheel
import com.focus.app.ui.screens.parts.TimelineDraft
import com.focus.app.ui.screens.parts.actualDurationMinutes
import com.focus.app.ui.screens.parts.defaultMinutes
import com.focus.app.ui.screens.parts.kindName

/** 添加活动页浮层状态：无 / 类型菜单 / 开始滚轮 / 结束滚轮 / 关联任务选择。 */
internal enum class AddOverlay { NONE, KIND_MENU, WHEEL_START, WHEEL_END, TASK_MENU }

/**
 * 「添加活动」全屏页（Route.ActivityAdd）。
 *
 * 数值全部由时钟与所选 kind 推导：开始 = 当前时钟，结束 = 开始 + 类型默认时长；
 * 切换类型 / 拖拽时间线 / 滚轮改时间，时长与结束时间联动重算；保存经外壳单一入口
 * [onSave] 走 core [AppState.addManualRecord] 真实落库并持久化；[onClose] 仅用于丢弃退出。
 *
 * @param onSave 外壳注入的唯一保存入口：闸门放行落库并退出；被拒留页并提示原因。
 * @param initialOverlay 出图专用：预置展开的浮层；生产恒为 [AddOverlay.NONE]。
 * @param initialKind 出图专用：预置类型；生产默认 focus。
 * @param initialDiscard 出图专用：预置「放弃更改」胶囊；生产恒为 false。
 */
@Composable
internal fun ActivityAddScreen(
    st: AppState,
    onClose: () -> Unit,
    onSave: () -> Unit,
    bridge: UiBridge,
    initialOverlay: AddOverlay = AddOverlay.NONE,
    initialKind: String? = null,
    initialDiscard: Boolean = false,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState(),
) {
    val palette = LocalPalette.current

    // 类型 / 起止时间 / 脏标记 / 浮层形态由外壳桥接持有：内容表单与浮层同读一份。
    LaunchedEffect(Unit) {
        if (bridge.addStartMs.value == 0L) {
            val k = initialKind ?: Record.KIND_FOCUS
            bridge.addKind.value = k
            bridge.addStartMs.value = st.now
            bridge.addEndMs.value = bridge.addStartMs.value + defaultMinutes(k, st) * 60_000L
            bridge.addOverlay.value = initialOverlay
            bridge.discardAsked.value = initialDiscard
        }
    }
    val workRows = bridge.addWorkRows

    fun markDirty() { bridge.addDirty.value = true }

    fun pickKind(next: String) {
        bridge.addKind.value = next
        bridge.addEndMs.value = bridge.addStartMs.value + defaultMinutes(next, st) * 60_000L
        // 休息类不允许关联任务：切换出 Focus 时清掉已选任务，避免脏 taskId 残留。
        if (next != Record.KIND_FOCUS) bridge.addTaskId.value = null
        bridge.addOverlay.value = AddOverlay.NONE
        markDirty()
    }

    fun setStart(ms: Long) {
        bridge.addStartMs.value = ms
        if (bridge.addEndMs.value <= bridge.addStartMs.value) {
            bridge.addEndMs.value = bridge.addStartMs.value + 60_000L
        }
        markDirty()
    }

    fun setEnd(ms: Long) {
        bridge.addEndMs.value = ms
        if (bridge.addEndMs.value <= bridge.addStartMs.value) {
            bridge.addEndMs.value = bridge.addStartMs.value + 60_000L
        }
        markDirty()
    }

    val kind = bridge.addKind.value
    val startMs = bridge.addStartMs.value
    val endMs = bridge.addEndMs.value
    val overlay = bridge.addOverlay.value

    // R21-C：顶栏（关闭钮 / 标题 / 保存钮）已提升到外壳 GlassOverlayLayer（TopActionsOverlay，
    // 采样外壳录制层）；表单子树无玻璃消费者，不再自建屏内录制层（预算 0，见 SafeBackdrop.innerBackdropBudget）。
    Column(
        Modifier
            .fillMaxSize()
            .fillMaxWidth()
            .verticalScroll(scroll)
            .imePadding()
            .padding(
                // 让出悬浮顶栏（screenPadTop 上留白 + 46dp 钮高），表单位置与改版前一致。
                top = focusTokens.screenPadTop + focusTokens.btnSize,
                start = focusTokens.screenPadH,
                end = focusTokens.screenPadH,
                bottom = focusTokens.screenPadBottomNoNav,
            ),
    ) {
                // ---- 该时段 ----
        SectionLabel(stringResource(R.string.act_add_section_period))
        Card(Modifier.padding(bottom = 14.dp)) {
            Row(
                Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { bridge.addOverlay.value = AddOverlay.KIND_MENU }
                    .a11y(R.string.act_add_kind_row_desc),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                KindRing(kind)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(kindName(kind), fontSize = focusTokens.cardTitle, fontWeight = focusTokens.w700,
                            color = palette.accent)
                        Box(Modifier.size(30.dp).clip(CircleShape).background(focusTokens.chipBg),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.rotate(90f)) { Ico.Next(size = 14.dp, tint = focusTokens.chev) }
                        }
                    }
                    Text(stringResource(R.string.common_minutes, actualDurationMinutes(startMs, endMs)),
                        style = tnumStyle,
                        fontSize = focusTokens.fsSub, color = focusTokens.sub,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }

            Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DateRow(stringResource(R.string.act_add_start_date), st.lang, startMs, st.clock.zone(),
                    active = overlay == AddOverlay.WHEEL_START,
                    chipDescRes = R.string.act_add_start_chip_desc) { bridge.addOverlay.value = AddOverlay.WHEEL_START }
                DateRow(stringResource(R.string.act_add_end_date), st.lang, endMs, st.clock.zone(),
                    active = overlay == AddOverlay.WHEEL_END,
                    chipDescRes = R.string.act_add_end_chip_desc) { bridge.addOverlay.value = AddOverlay.WHEEL_END }
            }
        }

        // ---- 时间线 ----
        SectionLabel(stringResource(R.string.act_timeline))
        Card(Modifier.padding(bottom = 14.dp)) {
            TimelineDraft(startMs, endMs, kind, st.clock.zone()) { minutes ->
                bridge.addStartMs.value += minutes * 60_000L
                bridge.addEndMs.value += minutes * 60_000L
                markDirty()
            }
        }

        // ---- 关联任务（仅 Focus 可关联；休息类由 core 兜底不写 taskId） ----
        if (kind == Record.KIND_FOCUS) {
            SectionLabel(stringResource(R.string.act_add_section_task))
            Card(Modifier.padding(bottom = 14.dp)) {
                val selectedTask = bridge.addTaskId.value?.let { st.taskById(it) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() },
                            indication = null) { bridge.addOverlay.value = AddOverlay.TASK_MENU }
                        .a11y(R.string.act_add_task_row_desc)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Ico.Tasks(size = 22.dp, tint = palette.accent)
                    Text(
                        selectedTask?.title ?: stringResource(R.string.act_add_task_hint),
                        fontSize = focusTokens.body,
                        color = if (selectedTask == null) focusTokens.faint else focusTokens.ink,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // ---- 工作内容 ----
        SectionLabel(stringResource(R.string.act_add_section_work))
        Card(Modifier.padding(bottom = 14.dp)) {
            workRows.forEachIndexed { index, row ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = row,
                        onValueChange = {
                            workRows[index] = it
                            markDirty()
                        },
                        cursorBrush = SolidColor(palette.accent),
                        textStyle = TextStyle(
                            fontFamily = AppSans,
                            fontSize = focusTokens.body,
                            color = focusTokens.ink,
                        ),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (row.isEmpty()) {
                                    Text(stringResource(R.string.act_add_work_hint),
                                        fontSize = focusTokens.body, color = focusTokens.faint)
                                }
                                inner()
                            }
                        },
                    )
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .a11y(R.string.act_add_work_remove)
                            .clickable(interactionSource = remember { MutableInteractionSource() },
                                indication = null, onClick = {
                                    if (workRows.size > 1) {
                                        workRows.removeAt(index)
                                        markDirty()
                                    }
                                }),
                        contentAlignment = Alignment.Center,
                    ) { Ico.X(size = 16.dp, tint = focusTokens.sub) }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(palette.accentLight)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null) {
                        workRows.add("")
                        markDirty()
                    },
                    contentAlignment = Alignment.Center) {
                    Ico.Plus(size = 22.dp, tint = palette.accent)
                }
            }
        }
    }
}

/**
 * 添加活动气泡菜单（浮层挂载）：类型下拉菜单 / 起止时间滚轮 / 放弃更改胶囊。
 * 由外壳 [GlassOverlayLayer] 在浮层子树内调用，状态读 [bridge]，
 * 弹出时底层内容仍可见（本轮纯色 / 白底，未接玻璃）。
 */
@Composable
internal fun AddActivityPopups(st: AppState, onClose: () -> Unit, onSave: () -> Unit, bridge: UiBridge) {
    val palette = LocalPalette.current
    val overlay = bridge.addOverlay.value
    val startMs = bridge.addStartMs.value
    val endMs = bridge.addEndMs.value

    fun pickKind(next: String) {
        bridge.addKind.value = next
        bridge.addEndMs.value = bridge.addStartMs.value + defaultMinutes(next, st) * 60_000L
        // 休息类不允许关联任务：切换出 Focus 时清掉已选任务。
        if (next != Record.KIND_FOCUS) bridge.addTaskId.value = null
        bridge.addOverlay.value = AddOverlay.NONE
        bridge.addDirty.value = true
    }

    fun setStart(ms: Long) {
        bridge.addStartMs.value = ms
        if (bridge.addEndMs.value <= bridge.addStartMs.value) {
            bridge.addEndMs.value = bridge.addStartMs.value + 60_000L
        }
        bridge.addDirty.value = true
    }

    fun setEnd(ms: Long) {
        bridge.addEndMs.value = ms
        if (bridge.addEndMs.value <= bridge.addStartMs.value) {
            bridge.addEndMs.value = bridge.addStartMs.value + 60_000L
        }
        bridge.addDirty.value = true
    }

    // ---- 浮层：类型下拉菜单（从右上锚点弹性展开）；点遮罩收回 ----
    BubbleOverlay(
        visible = overlay == AddOverlay.KIND_MENU,
        onDismiss = { bridge.addOverlay.value = AddOverlay.NONE },
        anchor = Alignment.TopEnd,
    ) {
        // 类型菜单底板：中档玻璃 + 卡片白底（气泡底板档）。
        GlassSurface(
            Modifier
                .padding(top = focusTokens.screenPadTop + focusTokens.btnSize + 8.dp, end = 14.dp)
                .width(200.dp),
            shape = RoundedCornerShape(focusTokens.cardRadius),
            role = GlassRole.Capsule,
            base = Color.Transparent,
        ) {
            Column(
                Modifier.padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MenuOption(stringResource(R.string.act_add_opt_focus)) { pickKind(Record.KIND_FOCUS) }
                MenuOption(stringResource(R.string.act_add_opt_short)) { pickKind(Record.KIND_SHORT) }
                MenuOption(stringResource(R.string.act_add_opt_long)) { pickKind(Record.KIND_LONG) }
            }
        }
    }

    // ---- 浮层：开始 / 结束时间双列滚轮（顶部锚点弹性展开）；点遮罩收回 ----
    BubbleOverlay(
        visible = overlay == AddOverlay.WHEEL_START || overlay == AddOverlay.WHEEL_END,
        onDismiss = { bridge.addOverlay.value = AddOverlay.NONE },
        anchor = Alignment.TopCenter,
    ) {
        TimeWheel(
            current = if (overlay == AddOverlay.WHEEL_START) startMs else endMs,
            zone = st.clock.zone(),
            onPick = { picked ->
                if (overlay == AddOverlay.WHEEL_START) setStart(picked) else setEnd(picked)
                bridge.addOverlay.value = AddOverlay.NONE
            },
            modifier = Modifier.padding(top = focusTokens.screenPadTop + focusTokens.btnSize + 8.dp),
        )
    }

    // ---- 浮层：关联任务选择（仅 Focus；顶部锚点弹性展开）；点遮罩收回 ----
    BubbleOverlay(
        visible = overlay == AddOverlay.TASK_MENU,
        onDismiss = { bridge.addOverlay.value = AddOverlay.NONE },
        anchor = Alignment.TopCenter,
    ) {
        GlassSurface(
            Modifier.padding(top = focusTokens.screenPadTop + focusTokens.btnSize + 8.dp).width(240.dp),
            shape = RoundedCornerShape(focusTokens.cardRadius),
            role = GlassRole.Capsule,
            base = Color.Transparent,
        ) {
            val tasks = st.filter(TaskKind.ALL)
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MenuOption(stringResource(R.string.act_add_task_clear)) {
                    bridge.addTaskId.value = null
                    bridge.addDirty.value = true
                    bridge.addOverlay.value = AddOverlay.NONE
                }
                tasks.forEach { t ->
                    MenuOption(t.title) {
                        bridge.addTaskId.value = t.id
                        bridge.addDirty.value = true
                        bridge.addOverlay.value = AddOverlay.NONE
                    }
                }
                if (tasks.isEmpty()) {
                    Box(Modifier.padding(horizontal = 18.dp, vertical = 13.dp)) {
                        Text(stringResource(R.string.act_add_task_empty), fontSize = focusTokens.body, color = focusTokens.sub)
                    }
                }
            }
        }
    }

    // ---- 浮层：放弃更改顶栏（R25 按设计稿）----
    // 「有未保存更改」态下取代默认顶栏（互斥，见 TopBars）：整条白色圆角横条里放
    // 浅灰底红字「放弃更改」药丸（左，丢弃退出）+ 蓝底白 ✓ 圆钮（右，经单一入口落库退出）。
    val dirtyBar = bridge.addDirty.value || bridge.discardAsked.value
    AnimatedVisibility(
        visible = dirtyBar,
        enter = slideInVertically(tween(Motion.overlayInMs, easing = Motion.morph)) { -it } + fadeIn(tween(Motion.tabInMs)),
        exit = slideOutVertically(tween(Motion.tabInMs)) { -it } + fadeOut(tween(Motion.overlayOutMs)),
    ) {
        val barShape = RoundedCornerShape(focusTokens.cardRadius)
        Row(
            Modifier.fillMaxWidth()
                .statusBarsPadding()
                .padding(top = focusTokens.screenPadTop, start = focusTokens.screenPadH, end = focusTokens.screenPadH)
                .shadow(1.dp, barShape, clip = false, ambientColor = SheetShadow.copy(alpha = 0.10f),
                    spotColor = SheetShadow.copy(alpha = 0.06f))
                .clip(barShape)
                .background(focusTokens.card)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(999.dp))
                    .background(focusTokens.chipBg)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.act_add_discard),
                    fontSize = 17.sp, fontWeight = focusTokens.w700, color = focusTokens.danger)
            }
            Box(
                Modifier.padding(start = 12.dp).size(48.dp).clip(CircleShape).background(palette.accent)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null, onClick = onSave),
                contentAlignment = Alignment.Center,
            ) {
                Ico.Check(size = 24.dp, tint = palette.onAccent)
            }
        }
    }
}


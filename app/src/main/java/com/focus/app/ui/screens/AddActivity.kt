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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Lang
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Motion
import com.focus.app.core.Record
import com.focus.app.core.Tok
import com.focus.app.ui.shell.UiBridge
import com.focus.app.ui.common.BubbleOverlay
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassState
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.tnumStyle

/** 添加活动页浮层状态：无 / 类型菜单 / 开始滚轮 / 结束滚轮。 */
internal enum class AddOverlay { NONE, KIND_MENU, WHEEL_START, WHEEL_END }

/**
 * 「添加活动」全屏页（Route.ActivityAdd）。
 *
 * 数值全部由时钟与所选 kind 推导：开始 = 当前时钟，结束 = 开始 + 类型默认时长；
 * 切换类型 / 拖拽时间线 / 滚轮改时间，时长与结束时间联动重算；保存走 core
 * [AppState.addManualRecord] 真实落库并持久化。
 *
 * @param initialOverlay 出图专用：预置展开的浮层；生产恒为 [AddOverlay.NONE]。
 * @param initialKind 出图专用：预置类型；生产默认 focus。
 * @param initialDiscard 出图专用：预置「放弃更改」胶囊；生产恒为 false。
 */
@Composable
internal fun ActivityAddScreen(
    st: AppState,
    onClose: () -> Unit,
    bridge: UiBridge,
    initialOverlay: AddOverlay = AddOverlay.NONE,
    initialKind: String? = null,
    initialDiscard: Boolean = false,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.ScrollState(0),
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
    val workRows = remember { mutableStateListOf("") }

    fun markDirty() { bridge.addDirty.value = true }

    fun pickKind(next: String) {
        bridge.addKind.value = next
        bridge.addEndMs.value = bridge.addStartMs.value + defaultMinutes(next, st) * 60_000L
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
    val dirty = bridge.addDirty.value

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(
                top = Tok.screenPadTop, start = Tok.screenPadH,
                end = Tok.screenPadH, bottom = Tok.screenPadBottomNoNav,
            ),
    ) {
        // ---- 顶栏：左 X / 中标题 / 右保存对勾 ----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(onClick = { if (dirty) bridge.discardAsked.value = true else onClose() },
                desc = stringResource(R.string.common_close)) {
                Ico.X(tint = Tok.ink)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.act_add_page_title), fontSize = Tok.h2,
                    fontWeight = Tok.w700, color = Tok.ink)
            }
            SaveCheckBtn(onClick = {
                st.addManualRecord(kind, startMs, endMs)
                onClose()
            })
        }

        // ---- 该时段 ----
        SectionLabel(stringResource(R.string.act_add_section_period))
        Card(Modifier.padding(bottom = 14.dp)) {
            Row(
                Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { bridge.addOverlay.value = AddOverlay.KIND_MENU },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                KindRing(kind)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(kindName(kind), fontSize = Tok.cardTitle, fontWeight = Tok.w700,
                            color = palette.accent)
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Tok.chipBg),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.rotate(90f)) { Ico.Next(size = 14.dp, tint = Tok.chev) }
                        }
                    }
                    Text(stringResource(R.string.common_minutes, defaultMinutes(kind, st)),
                        style = tnumStyle,
                        fontSize = Tok.fsSub, color = Tok.sub,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }

            Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DateRow(stringResource(R.string.act_add_start_date), st.lang, startMs,
                    active = overlay == AddOverlay.WHEEL_START) { bridge.addOverlay.value = AddOverlay.WHEEL_START }
                DateRow(stringResource(R.string.act_add_end_date), st.lang, endMs,
                    active = overlay == AddOverlay.WHEEL_END) { bridge.addOverlay.value = AddOverlay.WHEEL_END }
            }
        }

        // ---- 时间线 ----
        SectionLabel(stringResource(R.string.act_timeline))
        Card(Modifier.padding(bottom = 14.dp)) {
            TimelineDraft(startMs, endMs, kind) { deltaX ->
                val mins = (deltaX / 44f).toInt()
                if (mins != 0) {
                    bridge.addStartMs.value += mins * 60_000L
                    bridge.addEndMs.value += mins * 60_000L
                    markDirty()
                }
            }
        }

        // ---- 工作内容 ----
        SectionLabel(stringResource(R.string.act_add_section_work))
        Card(Modifier.padding(bottom = 14.dp)) {
            workRows.forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(row.ifBlank { stringResource(R.string.act_add_work_hint) },
                        fontSize = Tok.body, color = if (row.isBlank()) Tok.faint else Tok.ink)
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(palette.accentLight)
                    .clickable(interactionSource = remember { MutableInteractionSource() },
                        indication = null) { workRows.add("") },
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
internal fun AddActivityPopups(st: AppState, onClose: () -> Unit, bridge: UiBridge) {
    val palette = LocalPalette.current
    val overlay = bridge.addOverlay.value
    val startMs = bridge.addStartMs.value
    val endMs = bridge.addEndMs.value

    fun pickKind(next: String) {
        bridge.addKind.value = next
        bridge.addEndMs.value = bridge.addStartMs.value + defaultMinutes(next, st) * 60_000L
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
                .padding(top = 186.dp, end = 14.dp)
                .width(200.dp),
            shape = RoundedCornerShape(Tok.cardRadius),
            role = GlassRole.Capsule,
            base = Color.White.copy(alpha = 0.55f),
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
            onPick = { picked ->
                if (overlay == AddOverlay.WHEEL_START) setStart(picked) else setEnd(picked)
                bridge.addOverlay.value = AddOverlay.NONE
            },
            modifier = Modifier.padding(top = 296.dp),
        )
    }

    // ---- 浮层：放弃更改胶囊（从顶部滑下，确认后才丢弃退出） ----
    AnimatedVisibility(
        visible = bridge.discardAsked.value,
        enter = slideInVertically(tween(Motion.overlayInMs, easing = Motion.morph)) { -it } + fadeIn(tween(Motion.tabInMs)),
        exit = slideOutVertically(tween(Motion.tabInMs)) { -it } + fadeOut(tween(Motion.overlayOutMs)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = Tok.screenPadTop, start = Tok.screenPadH, end = Tok.screenPadH),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 放弃更改胶囊底板：轻档玻璃 + 浅灰底（胶囊档）。
            GlassSurface(
                Modifier.width(240.dp).height(64.dp).padding(horizontal = 22.dp),
                shape = RoundedCornerShape(Tok.cardRadius),
                role = GlassRole.Capsule,
                base = Tok.chipBg,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.act_add_discard), Modifier.weight(1f),
                            fontSize = Tok.cardTitle, fontWeight = Tok.w700, color = Tok.danger)
                        Box(Modifier.size(40.dp).clip(CircleShape).background(palette.accent)
                            .clickable(interactionSource = remember { MutableInteractionSource() },
                                indication = null, onClick = onClose),
                            contentAlignment = Alignment.Center) {
                            Ico.Check(size = 20.dp, tint = palette.onAccent)
                        }
                    }
                }
            }
        }
    }
}

// ---------------- 子件 ----------------

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = Tok.fsSub, fontWeight = Tok.w500, color = Tok.sub,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 10.dp))
}

/** 类型圆环：蓝色描边 58dp，内白 48dp，居中类型图标。 */
@Composable
private fun KindRing(kind: String) {
    Box(Modifier.size(Tok.capRing).clip(CircleShape)
        .border(4.dp, LocalPalette.current.accent, CircleShape),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(Tok.capInner).clip(CircleShape).background(Tok.card),
            contentAlignment = Alignment.Center) {
            if (kind == Record.KIND_FOCUS) Ico.Lamp(size = 26.dp, tint = Tok.ink)
            else Ico.Coffee(size = 24.dp, tint = Tok.ink)
        }
    }
}

/** 日期行：标签灰字居左，日期单行右对齐占满弹性宽度，时间在浅灰胶囊内；激活态胶囊文字变蓝。 */
@Composable
private fun DateRow(label: String, lang: Lang, ms: Long, active: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = Tok.body, color = Tok.sub, maxLines = 1, softWrap = false)
        Text(LocaleHelper.yearMonthDay(lang, ms), fontSize = Tok.body,
            color = Tok.sub, modifier = Modifier.weight(1f), textAlign = TextAlign.End,
            maxLines = 1, softWrap = false)
        Box(
            Modifier.padding(start = 14.dp).clip(RoundedCornerShape(50)).background(Tok.chipBg)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            Text(clockText(ms), style = tnumStyle, fontSize = Tok.body, fontWeight = Tok.w500,
                color = if (active) LocalPalette.current.accent else Tok.ink,
                maxLines = 1, softWrap = false)
        }
    }
}

/** 时间线草稿：左刻度 + 蓝色时长条 + 左下红点 + 红色细线到底；条可横向拖拽。 */
@Composable
private fun TimelineDraft(startMs: Long, endMs: Long, kind: String, onDrag: (Float) -> Unit) {
    val palette = LocalPalette.current
    val durMin = ((endMs - startMs) / 60_000f).coerceAtLeast(1f)
    // 条长随时长温和变化：5 分钟 0.64，20 分钟 0.91，25 分钟满幅；避免短条文字溢出。
    val widthFraction = 0.55f + 0.45f * (durMin / 25f).coerceIn(0f, 1f)

    Column(Modifier.fillMaxWidth().height(300.dp)) {
        Text(LocaleHelper.hourLabel(11), style = tnumStyle, fontSize = 12.sp, color = Tok.muted,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp))
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(LocaleHelper.hourLabel(12), style = tnumStyle, fontSize = 12.sp, color = Tok.muted,
                modifier = Modifier.width(44.dp))
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier.fillMaxWidth(widthFraction).height(30.dp)
                        .clip(RoundedCornerShape(14.dp)).background(palette.accent)
                        .pointerInput(Unit) { detectHorizontalDragGestures { _, dx -> onDrag(dx) } },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 12.dp)) {
                        if (kind == Record.KIND_FOCUS) Ico.Lamp(size = 16.dp, tint = Color.White)
                        else Ico.Coffee(size = 15.dp, tint = Color.White)
                        Text(barLabel(startMs, endMs, durMin.toInt()),
                            style = tnumStyle,
                            fontSize = 13.sp, fontWeight = Tok.w500, color = Color.White)
                    }
                }
                // 红点 + 红线（位于长条下方，留缝）
                Box(Modifier.padding(top = 12.dp).fillMaxWidth()) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Tok.danger))
                    Box(Modifier.padding(start = 7.dp).height(1.dp).fillMaxWidth()
                        .background(Tok.danger.copy(alpha = 0.7f)))
                }
            }
        }
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(LocaleHelper.hourLabel(13), style = tnumStyle, fontSize = 12.sp, color = Tok.muted,
                modifier = Modifier.width(44.dp))
            Box(Modifier.height(1.dp).weight(1f).background(Tok.hair))
        }
    }
}

/** 双列滚轮（小时 / 分钟）：选中行铺满浅灰胶囊，上下行渐隐变小；选完回填。 */
@Composable
private fun TimeWheel(current: Long, onPick: (Long) -> Unit, modifier: Modifier = Modifier) {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = current }
    val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
    val minute = cal.get(java.util.Calendar.MINUTE)

    // 滚轮底板：中档玻璃 + 卡片白底（气泡底板档）。
    GlassSurface(
        modifier.width(230.dp).height(132.dp).padding(vertical = 14.dp),
        shape = RoundedCornerShape(Tok.cardRadius),
        role = GlassRole.Capsule,
        base = Color.White.copy(alpha = 0.55f),
    ) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(36.dp)
            .clip(RoundedCornerShape(12.dp)).background(Tok.panelDeep))
        Row(Modifier.fillMaxWidth()) {
            WheelColumn(Modifier.weight(1f), (0..23).map { "%02d".format(it) }, hour) { h ->
                cal.set(java.util.Calendar.HOUR_OF_DAY, h); onPick(cal.timeInMillis)
            }
            WheelColumn(Modifier.weight(1f), (0..59).map { "%02d".format(it) }, minute) { m ->
                cal.set(java.util.Calendar.MINUTE, m); onPick(cal.timeInMillis)
            }
        }
    }
}

@Composable
private fun WheelColumn(modifier: Modifier = Modifier, values: List<String>, current: Int, onPick: (Int) -> Unit) {
    val state = rememberLazyListState(current)
    val wheelHaptics = rememberHaptics()
    LaunchedEffect(current) { if (state.firstVisibleItemIndex != current) state.scrollToItem(current) }
    LaunchedEffect(!state.isScrollInProgress) {
        if (!state.isScrollInProgress) {
            val idx = state.firstVisibleItemIndex.coerceIn(0, values.lastIndex)
            if (idx != current) {
                wheelHaptics.tick()
                onPick(idx)
            }
        }
    }
    LazyColumn(modifier, state = state,
        flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 48.dp)) {
        itemsIndexed(values) { i, v ->
            val dist = kotlin.math.abs(i - current)
            val alpha = when { dist == 0 -> 1f; dist == 1 -> 0.45f; else -> 0.25f }
            Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) {
                Text(v, style = tnumStyle, fontSize = 18.sp,
                    color = if (dist == 0) Tok.ink else Tok.faint,
                    fontWeight = if (dist == 0) Tok.w600 else Tok.w400,
                    modifier = Modifier.alpha(alpha))
            }
        }
    }
}

@Composable
private fun MenuOption(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .clickable(interactionSource = remember { MutableInteractionSource() },
            indication = null, onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 13.dp)) {
        Text(label, fontSize = Tok.body, color = Tok.ink)
    }
}

/** 保存钮：46 圆、accent 实心 + 玻璃轻档高光，白色对勾。 */
@Composable
private fun SaveCheckBtn(onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(Modifier.size(Tok.btnSize).clip(CircleShape)
        .clickable(interactionSource = remember { MutableInteractionSource() },
            indication = null, onClick = onClick),
        contentAlignment = Alignment.Center) {
        GlassSurface(shape = CircleShape, role = GlassRole.SmallButton,
            base = palette.accent, state = GlassState.Selected) {
            Ico.Check(size = 24.dp, tint = palette.onAccent)
        }
    }
}

// ---------------- 纯派生 ----------------

/** 类型默认时长（分钟）：Focus 25；短休 / 长休取设置项。 */
private fun defaultMinutes(kind: String, st: AppState): Int = when (kind) {
    Record.KIND_SHORT -> st.shortBreakMin
    Record.KIND_LONG -> st.longBreakMin
    else -> 25
}

@Composable
private fun kindName(kind: String): String = when (kind) {
    Record.KIND_SHORT -> stringResource(R.string.act_add_kind_short)
    Record.KIND_LONG -> stringResource(R.string.act_add_kind_long)
    else -> stringResource(R.string.act_add_kind_focus)
}

private fun clockText(ms: Long): String {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = ms
    return "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
}

private fun barLabel(startMs: Long, endMs: Long, durMin: Int): String {
    val end = if (durMin <= 6) clockText(endMs) else "…"
    return "${clockText(startMs)}–$end (%02d:00)".format(durMin)
}

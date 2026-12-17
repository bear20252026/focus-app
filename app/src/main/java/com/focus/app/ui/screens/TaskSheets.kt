package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.core.LocalPalette
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SheetIconBtn
import com.focus.app.ui.common.SheetShadow
import com.focus.app.ui.common.hair
import com.focus.app.ui.common.WheelCycle
import com.focus.app.ui.common.rememberHaptics
import kotlinx.coroutines.launch
import com.focus.app.ui.common.tnumStyle

/**
 * 任务相关底部弹层骨架与共享控件（按功能拆分；行为等价）：
 *  - 本文件：[TaskSheet] 弹层骨架、[Segmented] 两段选择器、[WheelPicker] 滚轮；
 *  - parts/TaskSheetsParts.kt：月历日期格子 [DayCell]；
 *  - parts/TaskSheetsDueParts.kt：到期日月历弹层 [DueSheet]；
 *  - parts/TaskSheetsAllocParts.kt：时段分配 [AllocSheet] / 自定义时长 [DurSheet]。
 *
 * 几何与动效照原型：
 * - 遮罩 rgba(18,20,24,.16) + 3px 模糊（RenderEffect 仅 API≥31，低版本退化为纯色）；
 * - sheet 左/右 14、底 14、圆角 30、底 #F6F7F9、阴影 `0 26px 70px rgba(10,14,22,.26)`；
 * - 入场 cubic-bezier(.16,1.02,.28,1) 420ms（[Motion.sheetIn]），关闭 cubic-bezier(.4,0,.6,1) 260ms；
 * - 顶部 40×5 拖拽把手；左 X 取消、右对勾确认（accent 实心）。
 */

private val SheetHandleColor = Color(0xFFDDE1E7)
private val SheetScrim = Color(0xFF121418)
private val WheelItemH = 36.dp
private val WheelPad = 48.dp

/** 弹层骨架：B3 跟手下拉 + fling/位移关闭 + spring 回弹 + 下层微缩；遮罩点按关闭。 */
@Composable
internal fun TaskSheet(
    title: String,
    onClose: () -> Unit,
    onConfirm: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalPalette.current
    BottomSheetHost(onClose = onClose, scrim = SheetScrim.copy(alpha = 0.16f)) {
        Column(
            Modifier
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .fillMaxWidth(),
        ) {
            // Sheet 底板：不透明纯白 Tok.card + 轻柔外部投影。
            Column(
                Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = Tok.sheetShadowElevation,
                        shape = RoundedCornerShape(Tok.sheetRadius),
                        clip = false,
                        ambientColor = SheetShadow.copy(alpha = 0.26f),
                        spotColor = SheetShadow.copy(alpha = 0.08f),
                    )
                    .clip(RoundedCornerShape(Tok.sheetRadius))
                    .background(Tok.card),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    Box(
                        Modifier
                            .padding(bottom = 10.dp)
                            .align(Alignment.CenterHorizontally)
                            .size(width = 40.dp, height = 5.dp)
                            .clip(CircleShape)
                            .background(SheetHandleColor),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val closeDesc = stringResource(R.string.sheet_close_desc)
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Tok.card)
                                .border(1.dp, Tok.hair, CircleShape)
                                .semantics { contentDescription = closeDesc }
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
                            contentAlignment = Alignment.Center,
                        ) { Ico.X(size = 20.dp, tint = Tok.ink) }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(title, fontSize = Tok.h2, fontWeight = Tok.w700, color = Tok.ink)
                        }
                        if (onConfirm != null || onDelete != null) {
                            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (onDelete != null) {
                                    val delDesc = stringResource(R.string.tasks_trash_desc)
                                    Box(
                                        Modifier.size(44.dp).clip(CircleShape).background(Tok.card)
                                            .border(1.dp, Tok.hair, CircleShape)
                                            .semantics { contentDescription = delDesc }
                                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDelete),
                                        contentAlignment = Alignment.Center,
                                    ) { Ico.Trash(size = 18.dp, tint = Tok.danger) }
                                }
                                if (onConfirm != null) {
                                    val okDesc = stringResource(R.string.sheet_ok_desc)
                                    Box(
                                        Modifier.size(44.dp).clip(CircleShape).background(palette.accent)
                                            .semantics { contentDescription = okDesc }
                                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onConfirm),
                                        contentAlignment = Alignment.Center,
                                    ) { Ico.Check(size = 20.dp, tint = palette.onAccent) }
                                } else {
                                    Box(Modifier.size(44.dp))
                                }
                            }
                        } else {
                            Box(Modifier.size(44.dp))
                        }
                    }
                    content()
                }
            }
        }
    }
}

/** 两段式分段选择器（.seg2）：底 #F0F1F4、圆 999、padding 3；选中白底 + 浅阴影 + w600。 */
@Composable
internal fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val segHaptics = rememberHaptics()
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Tok.panelDeep)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .then(
                        if (on) Modifier.shadow(
                            elevation = 1.dp,
                            shape = RoundedCornerShape(999.dp),
                            ambientColor = hair(0.1f),
                            spotColor = hair(0.1f),
                        ) else Modifier,
                    )
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Tok.card else Color.Transparent)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        segHaptics.tick()
                        onSelect(i)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 15.sp,
                    fontWeight = if (on) Tok.w600 else Tok.w400,
                    color = Tok.ink,
                )
            }
        }
    }
}

/**
 * 滚轮选择器（.picker）：高 132，条目 36，上下各 48 留白；选中带 12 圆角灰底带。
 * 数值由时钟/任务派生，条目文案仅做展示，不写死任何具体值。
 */
@Composable
internal fun WheelPicker(
    values: List<String>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cyclic: Boolean = false,
) {
    // R25：cyclic=true 时间数值列走无限循环映射（小时 23→00、分钟 59→00 首尾相接）；
    // 计数/时长等有界列表保持 cyclic=false 原语义。
    val count = values.size
    val total = if (cyclic) WheelCycle.total(count) else count
    fun indexOf(v: Int): Int = if (cyclic) WheelCycle.anchor(count, v) else v.coerceIn(0, count - 1)
    fun valueOf(i: Int): Int = if (cyclic) WheelCycle.valueAt(i, count) else i.coerceIn(0, count - 1)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = indexOf(current))
    val wheelHaptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    LaunchedEffect(current) {
        if (valueOf(state.firstVisibleItemIndex) != current) state.scrollToItem(indexOf(current))
    }
    LaunchedEffect(state.isScrollInProgress) {
        if (!state.isScrollInProgress) {
            val idx = valueOf(state.firstVisibleItemIndex.coerceIn(0, total - 1))
            if (idx != current) {
                wheelHaptics.tick()
                onSelect(idx)
                if (!cyclic) state.animateScrollToItem(idx)
            }
        }
    }
    Box(modifier.height(132.dp)) {
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(WheelItemH)
                .clip(RoundedCornerShape(12.dp))
                .background(Tok.panelDeep),
        )
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = WheelPad),
        ) {
            items(total) { i ->
                val v = values[valueOf(i)]
                Box(
                    Modifier.fillMaxWidth().height(WheelItemH)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            scope.launch { state.animateScrollToItem(i) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        v,
                        style = tnumStyle,
                        fontSize = 18.sp,
                        color = Tok.ink,
                    )
                }
            }
        }
    }
}

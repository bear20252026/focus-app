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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.FocusSegmentedControl
import com.focus.app.ui.components.FocusSheetScaffold
import com.focus.app.ui.components.FocusWheelPicker
import com.focus.app.ui.components.Ico
import com.focus.app.ui.screens.parts.AllocSheet
import com.focus.app.ui.screens.parts.DayCell
import com.focus.app.ui.screens.parts.DueSheet
import com.focus.app.ui.screens.parts.DurSheet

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

private val SheetScrim = Color(0xFF121418)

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
    FocusSheetScaffold(
        onClose = onClose,
        scrim = SheetScrim.copy(alpha = 0.16f),
        handleColor = focusTokens.sheetHandle,
        handleWidth = 40.dp,
        header = {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val closeDesc = stringResource(R.string.sheet_close_desc)
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(focusTokens.card)
                        .border(1.dp, focusTokens.hair, CircleShape)
                        .semantics { contentDescription = closeDesc }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Ico.X(size = 20.dp, tint = focusTokens.ink) }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(title, fontSize = focusTokens.h2, fontWeight = focusTokens.w700, color = focusTokens.ink)
                }
                if (onConfirm != null || onDelete != null) {
                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (onDelete != null) {
                            val delDesc = stringResource(R.string.tasks_trash_desc)
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(focusTokens.card)
                                    .border(1.dp, focusTokens.hair, CircleShape)
                                    .semantics { contentDescription = delDesc }
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDelete),
                                contentAlignment = Alignment.Center,
                            ) { Ico.Trash(size = 18.dp, tint = focusTokens.danger) }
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
        },
        content = content,
    )
}

/** 两段式分段选择器（.seg2）：底 #F0F1F4、圆 999、padding 3；选中白底 + 浅阴影 + w600；实现见 [FocusSegmentedControl]。 */
@Composable
internal fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) = FocusSegmentedControl(
    options = options,
    selected = selected,
    onSelect = onSelect,
    modifier = modifier,
)

/**
 * 滚轮选择器（.picker）：高 132，条目 36，上下各 48 留白；选中带 12 圆角灰底带。
 * 数值由时钟/任务派生，条目文案仅做展示，不写死任何具体值；实现见 [FocusWheelPicker]。
 */
@Composable
internal fun WheelPicker(
    values: List<String>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cyclic: Boolean = false,
) = FocusWheelPicker(
    values = values,
    current = current,
    onSelect = onSelect,
    modifier = modifier,
    cyclic = cyclic,
)

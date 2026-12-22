package com.focus.app.ui.feature.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.SortMode
import com.focus.app.domain.model.TaskKind
import com.focus.app.ui.components.BubbleOverlay
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.NonModalOverlay
import com.focus.app.ui.components.PressableRow
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.theme.focusTokens

/**
 * 任务浮层纯展示组合（#18）：排序气泡菜单 / 清空回收站确认胶囊 / 回收站条目操作弹层。
 * 状态与动作全部经显式参数 / 回调上送，不持有外壳状态容器 / 桥接层，草稿由所属 ViewModel 持有。
 * 视觉、文案、无障碍口径沿用旧 `ui/screens/TaskListScreens.kt` 气泡菜单。
 */

/** R27 排序下拉菜单比例（对照设计稿 1170×2532：宽约 230–249dp、3 行×48dp、圆角 28dp）。 */
internal object TaskSortMetrics {
    const val WIDTH_DP = 232f
    const val RADIUS_DP = 28f
    const val ROW_HEIGHT_DP = 48f
    const val PANEL_PAD_V_DP = 6f
    const val ROW_PAD_H_DP = 18f
    const val CHECK_DP = 18f
    const val ANCHOR_TOP_DP = 6f
}

/** 各子页可排序项；与旧任务子页配置逐字对齐。 */
private fun sortModes(kind: TaskKind): List<SortMode> = when (kind) {
    TaskKind.ALL -> listOf(SortMode.MANUAL, SortMode.EARLIEST, SortMode.LATEST, SortMode.NAME)
    TaskKind.TODAY -> listOf(SortMode.EARLIEST, SortMode.LATEST, SortMode.NAME)
    TaskKind.DUE -> listOf(SortMode.EARLIEST, SortMode.LATEST, SortMode.NAME)
    TaskKind.DONE -> emptyList()
    TaskKind.DELETED -> emptyList()
}

private fun sortLabelRes(mode: SortMode): Int = when (mode) {
    SortMode.MANUAL -> R.string.tasks_sort_manual
    SortMode.EARLIEST -> R.string.tasks_sort_earliest
    SortMode.LATEST -> R.string.tasks_sort_latest
    SortMode.NAME -> R.string.tasks_sort_name
}

/**
 * 排序气泡菜单：透明触点层（不压暗页面），右上白色圆角卡；选中项左侧 ✓。
 * [kind] 所属子页，[current] 当前排序；选中经 [onPick] 上送，点外部经 [onDismiss] 收起。
 */
@Composable
internal fun TaskSortMenuOverlay(
    kind: TaskKind,
    current: SortMode,
    onPick: (SortMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val sortMenuDescLabel = stringResource(R.string.tasks_sort_menu_desc)
    NonModalOverlay(onDismiss = onDismiss) {
        val shape = RoundedCornerShape(TaskSortMetrics.RADIUS_DP.dp)
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = TaskSortMetrics.ANCHOR_TOP_DP.dp, end = focusTokens.screenPadH)
                .width(TaskSortMetrics.WIDTH_DP.dp)
                .shadow(elevation = 12.dp, shape = shape, clip = false)
                .clip(shape)
                .background(focusTokens.card)
                .border(1.dp, focusTokens.hair, shape)
                .padding(vertical = TaskSortMetrics.PANEL_PAD_V_DP.dp)
                .semantics { contentDescription = sortMenuDescLabel },
        ) {
            sortModes(kind).forEach { mode ->
                SortItem(stringResource(sortLabelRes(mode)), mode == current) { onPick(mode) }
            }
        }
    }
}

/** 清空回收站二次确认胶囊：[count] 为回收站条目数；确认经 [onConfirm]，点外部经 [onDismiss]。 */
@Composable
internal fun ConfirmClearTrashOverlay(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    BubbleOverlay(visible = true, onDismiss = onDismiss, anchor = Alignment.TopEnd) {
        GlassSurface(
            Modifier.padding(top = 92.dp, end = 14.dp).width(250.dp).padding(9.dp),
            shape = RoundedCornerShape(24.dp),
            role = GlassRole.Capsule,
            base = Color.Transparent,
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                Text(
                    stringResource(R.string.tasks_delete_confirm),
                    fontSize = focusTokens.body,
                    color = focusTokens.ink,
                )
                PressableRow(
                    onClick = onConfirm,
                    mod = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.tasks_delete_action),
                            color = focusTokens.danger,
                            fontWeight = focusTokens.w600,
                        )
                    }
                }
                PressableRow(
                    onClick = onDismiss,
                    mod = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.sheet_close_desc),
                            color = focusTokens.ink,
                            fontWeight = focusTokens.w600,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 回收站条目操作弹层：恢复 / 彻底删除。[taskId] 目标，[title] 展示标题；
 * 恢复经 [onRestore]、彻底删除经 [onPurge]，点外部经 [onDismiss]。
 */
@Composable
internal fun DeletedTaskSheetOverlay(
    taskId: String,
    title: String,
    onRestore: () -> Unit,
    onPurge: () -> Unit,
    onDismiss: () -> Unit,
) {
    BubbleOverlay(visible = true, onDismiss = onDismiss, anchor = Alignment.TopEnd) {
        GlassSurface(
            Modifier.padding(top = 92.dp, end = 14.dp).width(250.dp).padding(9.dp),
            shape = RoundedCornerShape(24.dp),
            role = GlassRole.Capsule,
            base = Color.Transparent,
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                Text(
                    title.ifEmpty { stringResource(R.string.tasks_untitled) },
                    fontSize = focusTokens.body,
                    fontWeight = focusTokens.w600,
                    color = focusTokens.ink,
                )
                PressableRow(
                    onClick = onRestore,
                    mod = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.tasks_restore),
                            color = focusTokens.ink,
                            fontWeight = focusTokens.w600,
                        )
                    }
                }
                PressableRow(
                    onClick = onPurge,
                    mod = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.tasks_purge),
                            color = focusTokens.danger,
                            fontWeight = focusTokens.w600,
                        )
                    }
                }
                Text(
                    stringResource(R.string.tasks_purge_confirm),
                    fontSize = 12.sp,
                    color = focusTokens.sub,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}

/** 排序项：勾选态 + 按压反馈；与旧排序行口径一致。 */
@Composable
private fun SortItem(label: String, checked: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .height(TaskSortMetrics.ROW_HEIGHT_DP.dp)
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) focusTokens.chipBg else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = (TaskSortMetrics.ROW_PAD_H_DP - 6f).dp)
            .semantics { selected = checked },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (checked) Ico.Check(size = TaskSortMetrics.CHECK_DP.dp, tint = focusTokens.ink)
        }
        Text(
            label,
            Modifier.padding(start = 8.dp).weight(1f),
            fontSize = 16.5.sp,
            fontWeight = FontWeight.Medium,
            color = focusTokens.ink,
            maxLines = 1,
        )
    }
}

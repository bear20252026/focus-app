package com.focus.app.ui.feature.tasks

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.LocaleHelper
import com.focus.app.domain.model.Lang
import com.focus.app.ui.components.BubbleScrim
import com.focus.app.ui.components.FocusSegmentedControl
import com.focus.app.ui.components.FocusSheetScaffold
import com.focus.app.ui.components.FocusWheelPicker
import com.focus.app.ui.components.Ico
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens
import java.time.LocalDate
import java.util.Locale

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
        scrim = BubbleScrim,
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

/** 两段式分段选择器（.seg2）。 */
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

/** 滚轮选择器（.picker）。 */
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

/** 当月天数；2 月按闰年规则，由 [LocalDate.lengthOfMonth] 给出，不写死 30/31。 */
internal fun monthDayCount(year: Int, month: Int): Int {
    val m = month.coerceIn(1, 12)
    return LocalDate.of(year, m, 1).lengthOfMonth().toInt()
}

/** 当月 1 号落在日历首列的下标（0..6）；按 [weekStart] 旋转列序。 */
internal fun monthFirstColumn(year: Int, month: Int, weekStart: Int): Int {
    val m = month.coerceIn(1, 12)
    val dow = LocalDate.of(year, m, 1).dayOfWeek.value % 7
    val start = weekStart.coerceIn(0, 6)
    return ((dow - start) % 7 + 7) % 7
}

/** 滚轮索引 ↔ 取值映射（纯函数，可单测）。 */
internal fun wheelIndex(value: Int, range: IntRange): Int =
    (value - range.first).coerceIn(0, (range.last - range.first).coerceAtLeast(0))

internal fun wheelValue(index: Int, range: IntRange): Int = range.first + index

/** Time 模式 hrs/mins → 计划总分钟（钳到合法区间）；直接落库 plannedMinutes，不折算 segments。 */
internal fun plannedMinutesTotal(hrs: Int, mins: Int): Int =
    com.focus.app.core.Repo.clampPlannedMinutes(hrs.coerceAtLeast(0) * 60 + mins.coerceAtLeast(0))

/** 英文月份缩写；日期符号，不进文案资源。 */
private val DetailEnMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** 到期日短标签：zh `M月d日` / en `MMM d`；按语言判定，不读系统时间实例。 */
@Composable
internal fun dueDayLabel(iso: String, lang: Lang): String {
    val p = iso.split("-")
    val m = p.getOrNull(1)?.toIntOrNull() ?: 1
    val d = p.getOrNull(2)?.toIntOrNull() ?: 1
    val month = m.coerceIn(1, 12)
    val zh = LocaleHelper.isZh(lang, Locale.getDefault().language)
    return if (zh) stringResource(R.string.detail_due_day, month, d) else "${DetailEnMonths[month - 1]} $d"
}

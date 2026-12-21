package com.focus.app.ui.screens.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.domain.model.Lang
import com.focus.app.core.LocaleHelper
import java.time.LocalDate
import java.util.Locale
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.WeekdayFamily
import com.focus.app.ui.components.weekdayRes
import com.focus.app.ui.screens.TaskSheet

/**
 * 到期日月历弹层（从 [TaskSheets.kt] 机械拆分，行为等价）。
 * 日历推算纯函数与月份标题随本文件；月历格子子件在 [TaskSheetsParts.kt] 的 [DayCell]。
 */

/** 当月天数；2 月按闰年规则，由 [LocalDate.lengthOfMonth] 给出，不写死 30/31。 */
internal fun monthDayCount(year: Int, month: Int): Int {
    val m = month.coerceIn(1, 12)
    return LocalDate.of(year, m, 1).lengthOfMonth().toInt()
}

/**
 * 当月 1 号落在日历首列的下标（0..6）。
 * 星期下标口径：周日=0 … 周六=6（与 [isoWeekdayIndex] 一致）；按 [weekStart] 旋转列序。
 * 纯 java.time 推算，不读系统日历实例、不按月份差回推。
 */
internal fun monthFirstColumn(year: Int, month: Int, weekStart: Int): Int {
    val m = month.coerceIn(1, 12)
    val dow = LocalDate.of(year, m, 1).dayOfWeek.value % 7
    val start = weekStart.coerceIn(0, 6)
    return ((dow - start) % 7 + 7) % 7
}

/** 月份前后切换；跨年回绕。 */
private fun shiftMonthState(state: Pair<Int, Int>, delta: Int): Pair<Int, Int> {
    var (y, m) = state
    m += delta
    if (m < 1) { m = 12; y-- }
    if (m > 12) { m = 1; y++ }
    return y to m
}

/** 英文月份缩写；日期符号，不进文案资源。 */
private val EnMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** 月份标题（zh `yyyy年M月` / en `MMM yyyy`）；按 core 语言判定，不取系统时间实例。 */
@Composable
private fun monthLabel(y: Int, m: Int, lang: Lang): String {
    val zh = LocaleHelper.isZh(lang, Locale.getDefault().language)
    return if (zh) stringResource(R.string.sheet_month_year, y, m) else "${EnMonths[m - 1]} $y"
}

/** 到期日弹层：月历选择；点选日期即写回草稿并关闭。 */
@Composable
internal fun DueSheet(
    st: AppState,
    currentDue: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val base = st.nowDate
    var viewYear by remember { mutableStateOf(base.year) }
    var viewMonth by remember { mutableStateOf(base.month) }
    var picked by remember(currentDue) { mutableStateOf(currentDue) }
    val weekStart = st.weekStart
    val days = monthDayCount(viewYear, viewMonth)
    val firstDow = monthFirstColumn(viewYear, viewMonth, weekStart)

    fun shiftMonth(delta: Int) {
        val (y, m) = shiftMonthState(viewYear to viewMonth, delta)
        viewYear = y; viewMonth = m
    }

    TaskSheet(
        title = stringResource(R.string.sheet_due_title),
        onClose = onDismiss,
        onConfirm = { picked?.let { onPick(it) }; onDismiss() },
        onDelete = { onPick(null); onDismiss() },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(focusTokens.card)
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(monthLabel(viewYear, viewMonth, st.lang), fontSize = 17.sp, fontWeight = focusTokens.w700, color = focusTokens.ink)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(32.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { shiftMonth(-1) },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Prev(size = 18.dp, tint = focusTokens.ink) }
                    Box(
                        Modifier.size(32.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { shiftMonth(1) },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Next(size = 18.dp, tint = focusTokens.ink) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                repeat(7) { i ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(weekdayRes(WeekdayFamily.Task, (i + weekStart) % 7)),
                            fontSize = 12.sp,
                            color = focusTokens.faint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val cells = firstDow + days
            Column(Modifier.fillMaxWidth()) {
                repeat((cells + 6) / 7) { row ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { col ->
                            val idx = row * 7 + col
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                if (idx >= firstDow && idx < firstDow + days) {
                                    val day = idx - firstDow + 1
                                    val iso = "%04d-%02d-%02d".format(viewYear, viewMonth, day)
                                    val selected = iso == picked
                                    val today = iso == st.today
                                    DayCell(
                                        day = day,
                                        selected = selected,
                                        today = today,
                                        onClick = { picked = iso },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

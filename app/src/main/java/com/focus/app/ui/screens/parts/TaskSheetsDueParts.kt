package com.focus.app.ui.screens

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
import com.focus.app.core.DayInfo
import com.focus.app.core.Lang
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico

/**
 * 到期日月历弹层（从 [TaskSheets.kt] 机械拆分，行为等价）。
 * 日历推算纯函数与月份标题随本文件；月历格子子件在 [TaskSheetsParts.kt] 的 [DayCell]。
 */

/** 星期资源下标：0 = 周日 … 6 = 周六，与 DayInfo.weekdayIndex 对齐（短标签）。 */
private val WeekdayRes = listOf(
    R.string.task_week_sun, R.string.task_week_mon, R.string.task_week_tue,
    R.string.task_week_wed, R.string.task_week_thu, R.string.task_week_fri,
    R.string.task_week_sat,
)

/** 每月天数；2 月按闰年规则。 */
private fun daysInMonth(y: Int, m: Int): Int {
    val feb = if (y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)) 29 else 28
    return intArrayOf(31, feb, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)[m - 1]
}

/** 当月 1 号星期下标（0=周日）；由当前时钟的星期与日号回推，不取系统日历实例。 */
private fun firstWeekday(base: DayInfo, viewMonth: Int): Int {
    val diff = base.month - viewMonth
    val baseWeekday = base.weekdayIndex
    val baseDow = base.dayOfMonth
    return ((baseWeekday - (baseDow - 1) - diff) % 7 + 7) % 7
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
    val zh = lang == Lang.ZH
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
    val days = daysInMonth(viewYear, viewMonth)
    val firstDow = firstWeekday(base, viewMonth)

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
                .background(Tok.card)
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(monthLabel(viewYear, viewMonth, st.lang), fontSize = 17.sp, fontWeight = Tok.w700, color = Tok.ink)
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
                    ) { Ico.Prev(size = 18.dp, tint = Tok.ink) }
                    Box(
                        Modifier.size(32.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { shiftMonth(1) },
                        contentAlignment = Alignment.Center,
                    ) { Ico.Next(size = 18.dp, tint = Tok.ink) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                repeat(7) { i ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(WeekdayRes[i]),
                            fontSize = 12.sp,
                            color = Tok.faint,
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

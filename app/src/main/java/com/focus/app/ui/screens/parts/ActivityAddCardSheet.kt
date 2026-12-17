package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.DateRange
import com.focus.app.core.DayInfo
import com.focus.app.core.DesignDimens
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Tok
import com.focus.app.core.actMove
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.a11y
import com.focus.app.ui.common.tnumStyle
import com.focus.app.ui.shell.UiBridge
import java.time.LocalDate

/**
 * R27 活动页卡片编辑二级 Sheet「添加卡片」：点「…」→「编辑活动」后从底部滑出（不再把编辑卡内联在活动页）。
 * - 顶部 40dp 圆角 + 居中 handle + 左侧 56dp 白圆 × + 居中标题；
 * - 「预览」橙胶囊 + 两张真实数据预览卡（本周 / 时段，各带「显示比较指标」开关）；
 * - 底部「页面卡片」复用上移 / 下移 / 隐藏 / 显示的既有排序与显隐能力；
 * - 下滑 / × / 返回关闭 → actEditing=false → 顶栏恢复四钮胶囊。
 */
private val SheetBg = Color(0xFFF3F4F6)
private val PreviewTagBg = Color(0xFFFFE7D1)
private val PreviewTagFg = Color(0xFFE07A2E)
private val CompareTrack = Color(0xFFDDE3EA)
private val CompareBg = Color(0xFFEAF2FE)
private val CompareBorder = Color(0xFFB9D4FB)

@Composable
internal fun ActivityAddCardSheet(st: AppState, bridge: UiBridge, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val zone = st.clock.zone()
    val today = st.nowDate
    val goal = st.goal.coerceAtLeast(1)
    val focusByIso = remember(st.records, today.iso) {
        st.records.filter { it.kind == Record.KIND_FOCUS && Repo.plausible(it) }
            .groupBy { Repo.recordDate(it, zone) }
            .mapValues { (_, list) -> list.size to (list.sumOf { it.sec } / 60) }
    }
    val weekStart = remember(today.iso) {
        val d = LocalDate.parse(today.iso)
        d.minusDays((d.dayOfWeek.value % 7).toLong())
    }
    val weekDays = remember(today.iso) {
        (0..6).map { i ->
            val d = weekStart.plusDays(i.toLong())
            val iso = d.toString()
            val (cnt, min) = focusByIso[iso] ?: (0 to 0)
            val prev = focusByIso[weekStart.plusDays(i.toLong() - 1).toString()]?.second ?: 0
            WeekRowData(
                labelRes = weekLabelRes(i), iso = iso, day = d.dayOfMonth,
                future = iso > today.iso, sessions = cnt, minutes = min,
                percent = (cnt * 100 / goal), completed = cnt >= goal, trendUp = i > 0 && min > prev,
            )
        }
    }
    val todaySessions = st.rangeStats(DateRange.TODAY).sessions
    val weekSessions = st.rangeStats(DateRange.WEEK).sessions
    val monthSessions = st.rangeStats(DateRange.MONTH).sessions
    var weekCompare by remember { mutableStateOf(true) }
    var slotCompare by remember { mutableStateOf(true) }

    BottomSheetHost(onClose = onClose, panelShape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp))
                .background(SheetBg)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 26.dp),
        ) {
            // 拖拽 handle
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(38.dp).height(5.dp).clip(RoundedCornerShape(999.dp)).background(Tok.line))
            }
            // 标题行：左 56dp 白圆 ×，居中标题
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleBtn(
                    onClick = onClose,
                    mod = Modifier.a11y(R.string.common_close),
                    size = 56.dp,
                ) { Ico.X(size = 24.dp, tint = Tok.ink) }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.act_add_cards_title),
                        fontSize = 20.sp, fontWeight = Tok.w700, color = Tok.ink,
                    )
                }
                Box(Modifier.size(56.dp))
            }
            // 橙色「预览」胶囊
            Box(
                Modifier.padding(start = 18.dp, top = 2.dp).padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PreviewTagBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.act_preview), fontSize = 13.sp, fontWeight = Tok.w600, color = PreviewTagFg)
            }

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // 本周卡预览
                PreviewCard(
                    icon = { Ico.Calendar(size = 22.dp, tint = LocalPalette.current.accent) },
                    title = stringResource(R.string.act_week_title),
                ) {
                    weekDays.forEach { d ->
                        WeekPreviewRow(d, goal, ctx)
                    }
                    CompareRow(
                        enabled = weekCompare, onToggle = { weekCompare = it },
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                // 时段卡预览
                PreviewCard(
                    icon = { Ico.Hourglass(size = 20.dp, tint = LocalPalette.current.accent) },
                    title = stringResource(R.string.act_slots_title),
                ) {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Top) {
                        SlotColumn(stringResource(R.string.act_today_label), todaySessions, Modifier.weight(1f))
                        SlotColumn(stringResource(R.string.act_range_week), weekSessions, Modifier.weight(1f))
                        SlotColumn(stringResource(R.string.act_range_month), monthSessions, Modifier.weight(1f))
                    }
                    CompareRow(
                        enabled = slotCompare, onToggle = { slotCompare = it },
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
                // 页面卡片：既有重排 / 显隐能力（唯一入口，内联编辑已移除）
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tok.card)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        stringResource(R.string.act_add_cards_manage),
                        fontSize = 15.sp, fontWeight = Tok.w700, color = Tok.ink,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    bridge.actOrder.forEachIndexed { index, key ->
                        val hidden = key in bridge.actHidden
                        Row(
                            Modifier.fillMaxWidth().height(46.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(actCardLabelText(key), Modifier.weight(1f), fontSize = Tok.body, color = Tok.ink)
                            if (hidden) {
                                ManageStep(stringResource(R.string.dash_edit_show), true, { bridge.actHidden.remove(key) }) {
                                    Ico.CheckCircle(tint = Tok.ink)
                                }
                            } else {
                                ManageStep(stringResource(R.string.dash_edit_up), index > 0, {
                                    val next = actMove(bridge.actOrder.toList(), index, -1)
                                    bridge.actOrder.clear(); bridge.actOrder.addAll(next)
                                }) { Ico.Prev(tint = Tok.ink) }
                                ManageStep(stringResource(R.string.dash_edit_down), index < bridge.actOrder.lastIndex, {
                                    val next = actMove(bridge.actOrder.toList(), index, 1)
                                    bridge.actOrder.clear(); bridge.actOrder.addAll(next)
                                }) { Ico.Next(tint = Tok.ink) }
                                ManageStep(stringResource(R.string.dash_edit_hide), true, { bridge.actHidden.add(key) }) {
                                    Ico.XCircle(tint = Tok.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class WeekRowData(
    val labelRes: Int, val iso: String, val day: Int, val future: Boolean,
    val sessions: Int, val minutes: Int, val percent: Int, val completed: Boolean, val trendUp: Boolean,
)

private fun weekLabelRes(i: Int): Int = when (i) {
    0 -> R.string.act_week_sun; 1 -> R.string.act_week_mon; 2 -> R.string.act_week_tue; 3 -> R.string.act_week_wed
    4 -> R.string.act_week_thu; 5 -> R.string.act_week_fri; else -> R.string.act_week_sat
}

@Composable
private fun PreviewCard(icon: @Composable () -> Unit, title: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Tok.card)
            .border(1.dp, Tok.hair, shape).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon()
            Text(title, fontSize = 16.sp, fontWeight = Tok.w700, color = Tok.ink,
                modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Tok.line))
        content()
    }
}

@Composable
private fun WeekPreviewRow(d: WeekRowData, goal: Int, ctx: android.content.Context) {
    Row(
        Modifier.fillMaxWidth().height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            when {
                d.future || d.sessions == 0 -> Text(
                    d.day.toString(), style = tnumStyle, fontSize = 13.sp,
                    fontWeight = Tok.w600, color = Tok.muted,
                )
                d.completed -> Ico.CheckCircle(size = 24.dp, tint = Tok.up)
                else -> {
                    Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, Tok.goalArc, CircleShape), contentAlignment = Alignment.Center) {
                        Text(
                            d.percent.coerceAtMost(100).toString(), style = tnumStyle,
                            fontSize = 9.sp, fontWeight = Tok.w700, color = Tok.goalArc,
                        )
                    }
                }
            }
        }
        Text(stringResource(d.labelRes), fontSize = 14.sp, color = Tok.ink, modifier = Modifier.padding(start = 8.dp))
        Spacer(Modifier.weight(1f))
        if (!d.future) {
            Ico.Lamp(size = 16.dp, tint = LocalPalette.current.accent)
            Text(
                d.sessions.toString(), style = tnumStyle, fontSize = 14.sp, fontWeight = Tok.w600,
                color = Tok.ink, modifier = Modifier.padding(start = 4.dp),
            )
            if (d.trendUp) {
                Box(Modifier.padding(start = 4.dp)) { DoubleUpChevron(Modifier.size(13.dp, 10.dp)) }
            }
            Ico.Hourglass(size = 15.dp, tint = LocalPalette.current.accent)
            Text(
                if (d.minutes > 0) LocaleHelper.durationMin(ctx, d.minutes) else "0",
                style = tnumStyle, fontSize = 13.sp, color = Tok.ink,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun SlotColumn(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = Tok.sub)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value.toString(), style = tnumStyle, fontSize = 22.sp, fontWeight = Tok.w700, color = Tok.ink)
            Box(Modifier.padding(start = 5.dp).size(18.dp).clip(CircleShape).background(Tok.up), contentAlignment = Alignment.Center) {
                Ico.ChevronsUp(size = 12.dp, tint = Color.White)
            }
        }
    }
}

/** 比较指标开关行：浅蓝底虚线圆角框；开关可点，语义带文字与开关角色。 */
@Composable
private fun CompareRow(enabled: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.act_compare_metrics)
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
            .background(CompareBg)
            .border(1.dp, CompareBorder, RoundedCornerShape(14.dp))
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle)
            .semantics { contentDescription = label }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = Tok.sub, modifier = Modifier.weight(1f))
        Box(
            Modifier.width(42.dp).height(24.dp).clip(RoundedCornerShape(999.dp))
                .background(if (enabled) LocalPalette.current.accent else CompareTrack)
                .padding(2.dp),
            contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
private fun ManageStep(desc: String, enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .semantics { contentDescription = desc }
            .clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun actCardLabelText(key: String): String = stringResource(
    when (key) {
        "goal" -> R.string.act_edit_card_goal
        "summary" -> R.string.act_edit_card_summary
        "recent" -> R.string.act_edit_card_recent
        "task" -> R.string.act_edit_card_task
        else -> R.string.act_edit_card_timeline
    },
)

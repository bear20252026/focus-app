package com.focus.app.ui.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Record
import com.focus.app.core.localDateIso
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassState
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.components.FocusWheelPicker
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y
import com.focus.app.ui.components.tnumStyle
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens
import java.time.ZoneId

@Composable
internal fun SectionLabel(text: String) {
    Text(text, fontSize = focusTokens.fsSub, fontWeight = focusTokens.w500, color = focusTokens.sub,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 10.dp))
}

/** 类型圆环：蓝色描边 58dp，内白 48dp，居中类型图标。 */
@Composable
internal fun KindRing(kind: String) {
    Box(Modifier.size(focusTokens.capRing).clip(CircleShape)
        .border(4.dp, LocalPalette.current.accent, CircleShape),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(focusTokens.capInner).clip(CircleShape).background(focusTokens.card),
            contentAlignment = Alignment.Center) {
            if (kind == Record.KIND_FOCUS) Ico.Lamp(size = 26.dp, tint = focusTokens.ink)
            else Ico.Coffee(size = 24.dp, tint = focusTokens.ink)
        }
    }
}

/** 日期行：标签灰字居左，日期单行右对齐占满弹性宽度，时间在浅灰胶囊内；激活态胶囊文字变蓝。 */
@Composable
internal fun DateRow(label: String, lang: com.focus.app.domain.model.Lang, ms: Long, zone: ZoneId, active: Boolean, chipDescRes: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().semantics { testTag = "add_activity_date" }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = focusTokens.body, color = focusTokens.sub, maxLines = 1, softWrap = false)
        Text(LocaleHelper.yearMonthDay(lang, ms, zone), fontSize = focusTokens.body,
            color = focusTokens.sub, modifier = Modifier.weight(1f), textAlign = TextAlign.End,
            maxLines = 1, softWrap = false)
        Box(
            Modifier.padding(start = 14.dp).clip(RoundedCornerShape(50)).background(focusTokens.chipBg)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null, onClick = onClick)
                .a11y(chipDescRes)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            Text(clockText(ms, zone), style = tnumStyle, fontSize = focusTokens.body, fontWeight = focusTokens.w500,
                color = if (active) LocalPalette.current.accent else focusTokens.ink,
                maxLines = 1, softWrap = false)
        }
    }
}

/** 时间线草稿：左刻度 + 蓝色时长条 + 左下红点 + 红色细线到底；条可横向拖拽。 */
@Composable
internal fun TimelineDraft(startMs: Long, endMs: Long, kind: String, zone: ZoneId, onDrag: (Int) -> Unit) {
    val palette = LocalPalette.current
    val durMin = actualDurationMinutes(startMs, endMs).toFloat()
    val widthFraction = 0.55f + 0.45f * (durMin / 25f).coerceIn(0f, 1f)
    var dragRemainder by remember { mutableStateOf(0f) }

    val startHour = zonedAt(startMs, zone).hour
    val endHour = zonedAt(endMs, zone).hour
    val midHour = (startHour + endHour) / 2

    Column(Modifier.fillMaxWidth().height(300.dp)) {
        Text(LocaleHelper.hourLabel(startHour), style = tnumStyle, fontSize = 12.sp, color = focusTokens.muted,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp))
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(LocaleHelper.hourLabel(midHour), style = tnumStyle, fontSize = 12.sp, color = focusTokens.muted,
                modifier = Modifier.width(44.dp))
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier.fillMaxWidth(widthFraction).height(30.dp)
                        .clip(RoundedCornerShape(14.dp)).background(palette.accent)
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { _, dx ->
                                val move = accumulateMinutes(dragRemainder, dx)
                                dragRemainder = move.remainder
                                if (move.minutes != 0) onDrag(move.minutes)
                            }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 12.dp)) {
                        if (kind == Record.KIND_FOCUS) Ico.Lamp(size = 16.dp, tint = Color.White)
                        else Ico.Coffee(size = 15.dp, tint = Color.White)
                        Text(barLabel(startMs, endMs, durMin.toInt(), zone),
                            style = tnumStyle,
                            fontSize = 13.sp, fontWeight = focusTokens.w500, color = Color.White)
                    }
                }
                Box(Modifier.padding(top = 12.dp).fillMaxWidth()) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(focusTokens.danger))
                    Box(Modifier.padding(start = 7.dp).height(1.dp).fillMaxWidth()
                        .background(focusTokens.danger.copy(alpha = 0.7f)))
                }
            }
        }
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(LocaleHelper.hourLabel(endHour), style = tnumStyle, fontSize = 12.sp, color = focusTokens.muted,
                modifier = Modifier.width(44.dp))
            Box(Modifier.height(1.dp).weight(1f).background(focusTokens.hair))
        }
    }
}

private val WheelCardH = 150.dp
private val WheelRowH = 40.dp
private val WheelFadeH = 46.dp

/** 双列循环滚轮（小时 0–23 / 分钟 0–59，首尾相接闭环）。 */
@Composable
internal fun TimeWheel(current: Long, zone: ZoneId, onPick: (Long) -> Unit, modifier: Modifier = Modifier) {
    val initial = zonedAt(current, zone)
    var hour by remember { mutableStateOf(initial.hour) }
    var minute by remember { mutableStateOf(initial.minute) }

    GlassSurface(
        mod = modifier.fillMaxWidth().padding(horizontal = focusTokens.screenPadH).height(WheelCardH)
            .a11y(R.string.act_add_wheel_desc)
            .semantics { testTag = "add_time_wheel" },
        shape = RoundedCornerShape(26.dp),
        role = GlassRole.Capsule,
        base = Color.Transparent,
    ) {
        Box(
            Modifier.align(Alignment.Center).padding(horizontal = 12.dp).fillMaxWidth()
                .height(WheelRowH)
                .clip(RoundedCornerShape(14.dp)).background(focusTokens.panelDeep),
        )
        Row(Modifier.fillMaxWidth().height(WheelRowH)) {
            WheelColumn(Modifier.weight(1f), 24, hour) { h -> hour = h }
            WheelColumn(Modifier.weight(1f), 60, minute) { m -> minute = m }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                .clip(RoundedCornerShape(999.dp)).background(LocalPalette.current.accent)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    val picked = initial.withHour(hour).withMinute(minute).withSecond(0)
                        .toInstant().toEpochMilli()
                    onPick(picked)
                }
                .padding(horizontal = 22.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.sheet_ok_desc), fontSize = 15.sp, fontWeight = focusTokens.w700,
                color = LocalPalette.current.onAccent)
        }
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(WheelFadeH)
                .background(Brush.verticalGradient(listOf(focusTokens.card, focusTokens.card.copy(alpha = 0f)))),
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(WheelFadeH)
                .background(Brush.verticalGradient(listOf(focusTokens.card.copy(alpha = 0f), focusTokens.card))),
        )
    }
}

@Composable
private fun WheelColumn(modifier: Modifier = Modifier, count: Int, current: Int, onPick: (Int) -> Unit) =
    FocusWheelPicker(
        values = (0 until count).map { "%02d".format(it) },
        current = current,
        onSelect = onPick,
        modifier = modifier,
        cyclic = true,
        wheelHeightDp = WheelCardH.value,
        itemHeightDp = WheelRowH.value,
        itemPadDp = (WheelCardH - WheelRowH).value / 2f,
        centerBand = false,
        dimFarItems = true,
        fontSizeSp = 20f,
    )

@Composable
internal fun MenuOption(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .clickable(interactionSource = remember { MutableInteractionSource() },
            indication = null, onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 13.dp)) {
        Text(label, fontSize = focusTokens.body, color = focusTokens.ink)
    }
}

/** 保存钮：46 圆、accent 实心 + 玻璃轻档高光，白色对勾。 */
@Composable
internal fun SaveCheckBtn(onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(Modifier.size(focusTokens.btnSize).clip(CircleShape)
        .clickable(interactionSource = remember { MutableInteractionSource() },
            indication = null, onClick = onClick),
        contentAlignment = Alignment.Center) {
        GlassSurface(shape = RoundedCornerShape(999.dp), role = GlassRole.SmallButton,
            base = palette.accent, state = GlassState.Selected) {
            Ico.Check(size = 24.dp, tint = palette.onAccent)
        }
    }
}

// ---------------- 纯派生 ----------------

/** 类型默认时长（分钟）：Focus 25；短休 / 长休取设置项。 */
internal fun defaultMinutes(kind: String, shortBreak: Int, longBreak: Int): Int = when (kind) {
    Record.KIND_SHORT -> shortBreak
    Record.KIND_LONG -> longBreak
    else -> 25
}

@Composable
internal fun kindName(kind: String): String = when (kind) {
    Record.KIND_SHORT -> stringResource(R.string.act_add_kind_short)
    Record.KIND_LONG -> stringResource(R.string.act_add_kind_long)
    else -> stringResource(R.string.act_add_kind_focus)
}

/** 实际时长（分钟）：按真实起止墙钟差计算，不足一分钟按一分钟计；不读默认配置。 */
internal fun actualDurationMinutes(startMs: Long, endMs: Long): Int =
    ((endMs - startMs) / 60_000L).coerceAtLeast(1).toInt()

/** 结束是否晚于开始（墙钟毫秒比较；相等视为无时长，不合法）。 */
internal fun scheduleEndsAfterStart(startMs: Long, endMs: Long): Boolean = endMs > startMs

/** 校正结束时间：结束倒挂 / 相等时推到开始 + [minGapMs]；否则原样返回。 */
internal fun normalizedEndMs(startMs: Long, endMs: Long, minGapMs: Long = 60_000L): Long =
    if (endMs <= startMs) startMs + minGapMs else endMs

/** 跨天判定：起止在 [zone] 下归属的本地日期不同。 */
internal fun scheduleCrossDay(startMs: Long, endMs: Long, zone: ZoneId): Boolean =
    localDateIso(startMs, zone) != localDateIso(endMs, zone)

/** 把给定 ISO 日期与小时/分钟合成毫秒；越界时分秒按合法区间钳制。 */
internal fun combineDateAndTime(iso: String, hour: Int, minute: Int, zone: ZoneId): Long {
    val day = java.time.LocalDate.parse(iso)
    val h = hour.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    return day.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
}

/** 保留 [ms] 的当天时分，把日期替换为 [iso]。 */
internal fun replaceDateKeepTime(ms: Long, iso: String, zone: ZoneId): Long {
    val z = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), zone)
    val day = java.time.LocalDate.parse(iso)
    return z.with(day.atTime(z.hour, z.minute)).toInstant().toEpochMilli()
}

/** 拖拽累积结果：[remainder] 为并入下一次的浮点残差，[minutes] 为本次落袋的整分钟。 */
internal data class DragMove(val remainder: Float, val minutes: Int)

/** 横向拖拽分钟换算：残差累积，避免 44px 以下小位移被取整吞掉。 */
internal fun accumulateMinutes(acc: Float, deltaX: Float, pxPerMinute: Float = 44f): DragMove {
    val total = acc + deltaX
    val minutes = kotlin.math.floor(total / pxPerMinute).toInt()
    val remainder = total - minutes * pxPerMinute
    return DragMove(remainder, minutes)
}

private fun zonedAt(ms: Long, zone: ZoneId): java.time.ZonedDateTime =
    java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), zone)

private fun clockText(ms: Long, zone: ZoneId): String {
    val z = zonedAt(ms, zone)
    return "%02d:%02d".format(z.hour, z.minute)
}

private fun barLabel(startMs: Long, endMs: Long, durMin: Int, zone: ZoneId): String {
    val end = if (durMin <= 6) clockText(endMs, zone) else "…"
    return "${clockText(startMs, zone)}–$end (%02d:00)".format(durMin)
}

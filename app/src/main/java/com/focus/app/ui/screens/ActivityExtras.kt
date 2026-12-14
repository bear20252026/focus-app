package com.focus.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.NotoSc
import com.focus.app.core.Summary
import com.focus.app.core.Tok
import com.focus.app.ui.common.Card
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PillBtn
import com.focus.app.ui.common.SectionHead

/**
 * 活动扩展三块（独立文件，不改 ActivityScreen.kt / ActivityParts.kt）：
 *  - [ActivityAddSheet]：添加活动表单，落库为 kind="reading" 记录；
 *  - [ActivityShareSheet]：分享面板，复制文本 / 系统分享均真实可用；
 *  - [YearOverviewScreen]：年度概览，12 个月柱图 + 年总计，数据全部来自 core 聚合。
 *
 * 接线签名（供活动页 owner 挂入口）：
 *  - 添加：`st.openActSheet(ActSheet.ADD)`；保存后 `st.closeActSheet()`。
 *  - 分享：`st.openActSheet(ActSheet.SHARE)`。
 *  - 年度概览：`st.push(Route.YearOverview)`。
 */

// ============================== 添加活动 ==============================

/** 添加活动弹层：活动名 + 时长，保存即写 kind="reading" 记录并持久化。 */
@Composable
internal fun ActivityAddSheet(st: AppState, onClose: () -> Unit) {
    SheetScaffold(onClose) {
        SheetHeadRow(stringResource(R.string.act_add_title), onClose)
        FormLabel(stringResource(R.string.act_add_name))
        var name by remember { mutableStateOf("") }
        var minutes by remember { mutableStateOf("25") }
        FormField(
            value = name,
            onValueChange = { name = it },
            placeholder = stringResource(R.string.act_add_name_hint),
        )
        FormLabel(stringResource(R.string.act_add_duration))
        FormField(
            value = minutes,
            onValueChange = { input -> minutes = input.filter { it.isDigit() } },
            placeholder = "25",
            keyboardType = KeyboardType.Number,
        )
        val mins = minutes.toIntOrNull() ?: 0
        val canSave = name.isNotBlank() && mins >= 1
        PillBtn(
            text = stringResource(R.string.act_add_save),
            onClick = {
                st.addReadingActivity(name, mins)
                onClose()
            },
            mod = Modifier.padding(top = 22.dp),
            enabled = canSave,
        )
    }
}

// ============================== 分享活动 ==============================

/** 分享弹层：汇总文案可复制到剪贴板，或走系统分享；两个动作都真实执行。 */
@Composable
internal fun ActivityShareSheet(st: AppState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    val summary = remember(st.nowDate, st.records.size) { shareText(st, ctx) }

    SheetScaffold(onClose) {
        SheetHeadRow(stringResource(R.string.act_share_title), onClose)

        Box(
            Modifier.fillMaxWidth().padding(top = 6.dp)
                .clip(RoundedCornerShape(Tok.cardRadius))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Tok.shareCardTop, Tok.shareCardBottom),
                        start = Offset(0f, 0f),
                        end = Offset.Infinite,
                    ),
                )
                .padding(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.onb_app_icon_label),
                    fontSize = 22.sp, fontWeight = Tok.w800, color = Color.White,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    stringResource(R.string.act_share_tagline),
                    fontSize = 14.sp, color = Color.White.copy(alpha = 0.95f), textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        Text(
            summary,
            fontSize = 15.sp, color = Tok.ink, lineHeight = 22.sp,
            modifier = Modifier.padding(top = 18.dp),
        )

        PillBtn(
            text = stringResource(R.string.act_share_copy),
            onClick = {
                runCatching { clipboard.setText(AnnotatedString(summary)) }
                copied = true
            },
            mod = Modifier.padding(top = 18.dp),
        )
        PillBtn(
            text = stringResource(R.string.act_share_share),
            onClick = {
                runCatching {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, summary)
                    }
                    ctx.startActivity(Intent.createChooser(intent, ctx.getString(R.string.act_share_title)))
                }
            },
            ghost = true,
            mod = Modifier.padding(top = 14.dp),
        )
        if (copied) {
            Text(
                stringResource(R.string.act_share_copied),
                fontSize = 13.sp, color = Tok.up, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

/** 分享文案：当日 focus 时段 / 专注分钟 + 读书活动次数 / 读书分钟，全部来自 core 汇总。 */
private fun shareText(st: AppState, ctx: Context): String {
    val d: Summary = st.summaryOf(st.nowDate)
    return ctx.getString(
        R.string.act_share_summary,
        d.focus.count,
        LocaleHelper.durationMin(ctx, d.focusMinutes),
        d.reading.count,
        LocaleHelper.durationMin(ctx, d.readingMinutes),
    )
}

// ============================== 年度概览 ==============================

/** 年度概览整页：年份取当前时钟；12 个月柱图与年总计全部来自 core `yearMonths` 聚合。 */
@Composable
internal fun YearOverviewScreen(
    st: AppState,
    mod: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.ScrollState(0),
) {
    val year = st.nowDate.year
    val months = st.yearMonths(year)
    val total = months.sum()
    val maxW = maxOf(1, months.maxOrNull() ?: 0)

    Column(
        mod
            .verticalScroll(scroll)
            .padding(
                top = Tok.screenPadTop, start = 20.dp, end = 20.dp,
                bottom = Tok.screenPadBottom,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(onClick = { st.pop() }, size = 44.dp) {
                Ico.Prev(tint = Tok.ink)
            }
            Text(
                stringResource(R.string.act_year_title, year),
                fontSize = Tok.h1, fontWeight = Tok.w900, color = Tok.ink,
                letterSpacing = Tok.lsH1,
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        Card(Modifier.padding(top = 18.dp)) {
            SectionHead(
                icon = { Ico.Bars(tint = LocalPalette.current.accent) },
                title = stringResource(R.string.act_year_months),
            )
            Row(
                Modifier.fillMaxWidth().height(130.dp).padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                months.forEachIndexed { i, v ->
                    YearBar(Modifier.weight(1f), v, maxW)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                months.indices.forEach { i ->
                    Text(
                        (i + 1).toString(),
                        fontSize = 11.sp, color = Tok.sub, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Card(Modifier.padding(top = 14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.act_year_total),
                    fontSize = Tok.cardTitle, fontWeight = Tok.w700, color = Tok.ink,
                )
                Text(
                    LocaleHelper.durationMin(LocalContext.current, total),
                    fontSize = Tok.statVal, fontWeight = Tok.w700, color = Tok.ink,
                )
            }
        }
    }
}

/** 单根年度柱：高度按月峰值归一；0 值柱压到 4dp 底柱、alpha 0.2。 */
@Composable
private fun YearBar(mod: Modifier, value: Int, max: Int) {
    val palette = LocalPalette.current
    val barH = maxOf(4.dp, (value.toFloat() / max * 110f).dp)
    Box(mod.padding(bottom = 2.dp), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier.width(22.dp).height(barH)
                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                .background(palette.accent.copy(alpha = if (value == 0) 0.2f else 1f)),
        )
    }
}

// ============================== 弹层公共件 ==============================

/** 弹层骨架：scrim 点按关闭 + 底部圆角白/浅底面板。 */
@Composable
private fun SheetScaffold(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.matchParentSize()
                .background(Color(0x29121418))
                .pointerInput(Unit) { detectTapGestures { onClose() } },
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(Tok.sheetRadius)).background(Tok.bg)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            content = content,
        )
    }
}

@Composable
private fun SheetHeadRow(title: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f))
        Text(
            title, fontSize = Tok.h2, fontWeight = Tok.w700, color = Tok.ink,
            textAlign = TextAlign.Center, modifier = Modifier.weight(2f),
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            CircleBtn(onClick = onClose, size = 44.dp) { Ico.X(tint = Tok.ink) }
        }
    }
}

@Composable
private fun FormLabel(text: String) {
    Text(
        text, fontSize = 15.sp, color = Tok.sub,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = TextStyle(
            fontSize = 16.sp, color = Tok.ink, fontFamily = NotoSc,
        ),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tok.card)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 16.sp, color = Tok.faint)
                }
                inner()
            }
        },
    )
}

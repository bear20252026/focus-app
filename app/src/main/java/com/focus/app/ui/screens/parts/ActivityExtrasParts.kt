package com.focus.app.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.QuoteFamily
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.tnumStyle

/**
 * 活动分享卡 / 年度概览指标标的展示子件（从 [ActivityExtras.kt] 机械拆分，行为等价）。
 * 本文件内所有组件均无自有 remember 状态；状态仍留在调用它们的弹层 / 整页组件内。
 */

/** 第 1 页：衬线斜体引语 + 当日两列统计。 */
@Composable
internal fun QuoteShareCard(sessions: Int, minutes: Int, ctx: Context) {
    ShareBlueCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Ico.Star(size = 14.dp, tint = Color.White.copy(alpha = 0.85f))
            Text(
                stringResource(R.string.act_title),
                fontSize = 15.sp, fontWeight = Tok.w600,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        Text(
            stringResource(R.string.act_share_quote),
            fontFamily = QuoteFamily,
            fontStyle = FontStyle.Italic,
            fontSize = Tok.quote,
            color = Color.White,
            textAlign = TextAlign.Center,
            lineHeight = 26.sp,
            modifier = Modifier.padding(top = 22.dp),
        )
        Spacer(Modifier.weight(1f))
        ShareTwoColumns(sessions, minutes, ctx)
    }
}

/** 第 2 页：同心环 + 台灯图标 + 当日两列统计。 */
@Composable
internal fun LampRingShareCard(sessions: Int, minutes: Int, ctx: Context) {
    val pal = LocalPalette.current
    ShareBlueCard {
        Text(
            stringResource(R.string.act_title),
            fontSize = 18.sp, fontWeight = Tok.w700, color = Color.White,
        )
        Box(Modifier.size(150.dp).padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(150.dp).clip(CircleShape).background(pal.accentRing))
            Box(Modifier.size(112.dp).clip(CircleShape).background(Color.White))
            Box(Modifier.size(76.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Ico.Lamp(size = 38.dp, tint = pal.accent)
            }
        }
        ShareTwoColumns(sessions, minutes, ctx)
    }
}

/** 第 3 页：白色大圆环 + 中心当日时段数 + 空态提示语。 */
@Composable
internal fun ProgressShareCard(sessions: Int) {
    val pal = LocalPalette.current
    ShareWhiteCard {
        Text(
            stringResource(R.string.act_title),
            fontSize = 18.sp, fontWeight = Tok.w700, color = Tok.ink,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    val arc = Size(size.minDimension - stroke, size.minDimension - stroke)
                    val topLeft = Offset(stroke / 2f, stroke / 2f)
                    drawArc(
                        pal.accentRing, 0f, 360f, false, topLeft, arc,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                Box(Modifier.size(112.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Text(sessions.toString(), style = tnumStyle, fontSize = 44.sp, fontWeight = Tok.w700, color = pal.accent)
                }
            }
        }
        Text(
            stringResource(R.string.act_share_hint),
            fontSize = 15.sp, color = Tok.ink,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 第 4 页：当月月报——专注时间 / Focus 时段，绿色圆形上折标识。 */
@Composable
internal fun MonthReportCard(year: Int, month: Int, sessions: Int, minutes: Int) {
    val ctx = LocalContext.current
    ShareWhiteCard {
        Text(
            stringResource(R.string.act_month_report_title, year, month),
            fontSize = Tok.cardTitle, fontWeight = Tok.w700, color = Tok.ink,
        )
        ReportStatRow(
            label = stringResource(R.string.act_stat_focus_time),
            value = LocaleHelper.durationMin(ctx, minutes),
            modifier = Modifier.padding(top = 16.dp),
        )
        ReportStatRow(
            label = stringResource(R.string.act_stat_focus_session),
            value = sessions.toString(),
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun ReportStatRow(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Tok.card)
            .padding(16.dp),
    ) {
        Text(label, fontSize = 14.sp, color = Tok.sub)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            GreenUpCircle(Modifier.size(44.dp))
            Text(
                value,
                style = tnumStyle,
                fontSize = Tok.statVal, fontWeight = Tok.w700, color = Tok.ink,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

/** 蓝底分享卡：浅蓝 135° 渐变，圆角 26。 */
@Composable
private fun ShareBlueCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(252.dp)
            .clip(RoundedCornerShape(Tok.cardRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(Tok.shareCardTop, Tok.shareCardBottom),
                    start = Offset(0f, 0f), end = Offset.Infinite,
                ),
            )
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** 白底分享卡：页面浅底 + 白色内卡。 */
@Composable
private fun ShareWhiteCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(252.dp)
            .clip(RoundedCornerShape(Tok.cardRadius))
            .background(Tok.bg)
            .padding(22.dp),
        horizontalAlignment = Alignment.Start,
        content = content,
    )
}

/** 蓝底卡底部两列：Focus 时段 / 专注时间，列间细白分割线。 */
@Composable
private fun ShareTwoColumns(sessions: Int, minutes: Int, ctx: Context) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.act_stat_focus_session),
                fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f),
            )
            Text(
                sessions.toString(),
                style = tnumStyle,
                fontSize = Tok.statVal, fontWeight = Tok.w700, color = Color.White,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Box(
            Modifier.width(1.dp).height(64.dp)
                .background(Color.White.copy(alpha = 0.4f)),
        )
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.act_stat_focus_time),
                fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f),
            )
            Text(
                LocaleHelper.durationMin(ctx, minutes),
                style = tnumStyle,
                fontSize = Tok.statVal, fontWeight = Tok.w700, color = Color.White,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** 绿色圆形 + 白色上折箭头（月报卡指标标）。 */
@Composable
private fun GreenUpCircle(modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(Tok.up), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val p = Path().apply {
                moveTo(0f, size.height * 0.68f)
                lineTo(size.width / 2f, size.height * 0.22f)
                lineTo(size.width, size.height * 0.68f)
            }
            drawPath(p, Color.White, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/** 绿色双层向上折线（两个叠放上折角），年度概览指标标。 */
@Composable
internal fun DoubleUpChevron(modifier: Modifier = Modifier, color: Color = Tok.up) {
    Canvas(modifier.size(16.dp, 11.dp)) {
        val stroke = 2.dp.toPx()
        listOf(0f, size.height / 2f).forEach { off ->
            val p = Path().apply {
                moveTo(0f, off + size.height / 2f - stroke)
                lineTo(size.width / 2f, off + stroke)
                lineTo(size.width, off + size.height / 2f - stroke)
            }
            drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

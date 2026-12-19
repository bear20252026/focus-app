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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.DesignDimens
import com.focus.app.core.LocalFocusColors
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Repo
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.tnumStyle

/**
 * 活动分享卡 / 年度概览指标标的展示子件（R27 按设计稿重排）。
 * 分享卡统一 296×274dp、圆角 32dp；四页内容完整不裁切。
 */

/** R27 分享 Sheet 比例（对照设计稿 1170×2532）：卡宽 296、卡高 274、圆角 32、分页间距 16。 */
internal object ShareMetrics {
    const val CARD_WIDTH_DP = DesignDimens.SHARE_CARD_W_DP
    const val CARD_HEIGHT_DP = DesignDimens.SHARE_CARD_H_DP
    const val CARD_RADIUS_DP = DesignDimens.SHARE_CARD_RADIUS_DP
    const val PAGE_SPACING_DP = DesignDimens.SHARE_PAGE_SPACING_DP
    const val SHEET_MIN_HEIGHT_DP = DesignDimens.SHARE_SHEET_MIN_H_DP
    const val DOT_DP = DesignDimens.SHARE_DOT_DP
    const val BUTTON_HEIGHT_DP = DesignDimens.SHARE_BUTTON_H_DP
    const val RING_HALO_DP = 136f
    const val RING_MID_DP = 104f
    const val RING_INNER_DP = 76f
    const val LAMP_DP = 36f
    const val PROGRESS_RING_DP = 150f
    const val SUB_CARD_HEIGHT_DP = DesignDimens.SHARE_SUB_CARD_H_DP
}

/** 分享卡类型：4 页各自版式。 */
internal enum class ShareCardKind { QUOTE, LAMP_RING, PROGRESS, MONTH }

/** 分享卡唯一数据规格：上屏与导出共用（日期/时段/分钟/目标/月度真实聚合）。 */
internal data class ShareCardSpec(
    val kind: ShareCardKind,
    val dateText: String,
    val sessions: Int,
    val minutes: Int,
    val goal: Int = 4,
    val year: Int = 0,
    val month: Int = 0,
    val monthSessions: Int = 0,
    val monthMinutes: Int = 0,
    /** 月度趋势：对比上月；默认无基线，徽标隐藏。 */
    val sessionDelta: Repo.PeriodDelta = Repo.PeriodDelta(0, 0),
    val secDelta: Repo.PeriodDelta = Repo.PeriodDelta(0, 0),
) {
    val page: Int get() = kind.ordinal
}

internal fun shareCardSpecFor(
    page: Int, dateText: String, sessions: Int, minutes: Int, goal: Int,
    year: Int, month: Int, monthSessions: Int, monthMinutes: Int,
    sessionDelta: Repo.PeriodDelta = Repo.PeriodDelta(0, 0),
    secDelta: Repo.PeriodDelta = Repo.PeriodDelta(0, 0),
) = ShareCardSpec(
    kind = ShareCardKind.entries.getOrElse(page) { ShareCardKind.QUOTE },
    dateText = dateText, sessions = sessions, minutes = minutes, goal = goal,
    year = year, month = month, monthSessions = monthSessions, monthMinutes = monthMinutes,
    sessionDelta = sessionDelta, secDelta = secDelta,
)

/** 分享卡唯一渲染入口：屏幕 pager 与离屏导出都调用本 Composable。 */
@Composable
internal fun ShareCardPage(spec: ShareCardSpec, modifier: Modifier = Modifier) {
    when (spec.kind) {
        ShareCardKind.QUOTE -> QuoteShareCard(spec, modifier)
        ShareCardKind.LAMP_RING -> LampRingShareCard(spec, modifier)
        ShareCardKind.PROGRESS -> ProgressShareCard(spec, modifier)
        ShareCardKind.MONTH -> MonthReportCard(spec, modifier)
    }
}

/** 第 1 页：浅蓝渐变引语卡——完整日期 + 两行粗白引语 + 底部两列统计。 */
@Composable
internal fun QuoteShareCard(spec: ShareCardSpec, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    ShareBlueCard(modifier) {
        Text(
            stringResource(R.string.act_share_date_fmt, spec.dateText),
            fontSize = 15.sp, fontWeight = Tok.w600,
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
        )
        Text(
            stringResource(R.string.act_share_quote),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            lineHeight = 30.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp, start = 6.dp, end = 6.dp),
        )
        Spacer(Modifier.weight(1f))
        ShareTwoColumns(spec.sessions, spec.minutes, ctx)
    }
}

/** 第 2 页：蓝渐变圆环图标卡——完整日期 + 正圆白色台灯徽章 + 底部两列统计。 */
@Composable
internal fun LampRingShareCard(spec: ShareCardSpec, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    ShareBlueCard(modifier) {
        Text(
            spec.dateText,
            fontSize = 19.sp, fontWeight = Tok.w700, color = Color.White,
            maxLines = 1,
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // 三层同心圆均为显式等宽高等圆（不用 padding 压缩约束，杜绝椭圆）。
            Box(Modifier.size(ShareMetrics.RING_HALO_DP.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(pal.accentRing))
                Box(Modifier.size(ShareMetrics.RING_MID_DP.dp).clip(CircleShape).background(Color.White))
                Box(
                    Modifier.size(ShareMetrics.RING_INNER_DP.dp).clip(CircleShape).background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Ico.Lamp(size = ShareMetrics.LAMP_DP.dp, tint = pal.accent)
                }
            }
        }
        ShareTwoColumns(spec.sessions, spec.minutes, ctx)
    }
}

/** 第 3 页：白卡 + 黑日期 + 橙色目标进度环 + 完成/剩余文案。 */
@Composable
internal fun ProgressShareCard(spec: ShareCardSpec, modifier: Modifier = Modifier) {
    val colors = LocalFocusColors.current
    val safeGoal = spec.goal.coerceAtLeast(1)
    val pct = minOf(1f, spec.sessions.toFloat() / safeGoal)
    val remaining = (safeGoal - spec.sessions).coerceAtLeast(0)
    ShareWhiteCard(modifier) {
        Text(
            spec.dateText,
            fontSize = 20.sp, fontWeight = Tok.w700, color = colors.ink,
            maxLines = 1,
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(ShareMetrics.PROGRESS_RING_DP.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
                    val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
                    val style = Stroke(stroke, cap = StrokeCap.Round)
                    drawArc(colors.goalTrack, 0f, 360f, false, topLeft, arcSize, style = style)
                    if (pct > 0f) drawArc(colors.goalArc, -90f, pct * 360f, false, topLeft, arcSize, style = style)
                }
                Text(
                    spec.sessions.toString(), style = tnumStyle, fontSize = 44.sp,
                    fontWeight = Tok.w700, color = colors.goalNum,
                )
            }
        }
        Text(
            stringResource(R.string.act_share_progress, spec.sessions, remaining),
            fontSize = 15.sp, fontWeight = Tok.w600, color = colors.ink,
            textAlign = TextAlign.Start,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
        )
    }
}

/** 第 4 页：白/浅灰大卡 + 两枚白色圆角子卡（专注时间 / Focus 时段），完整不裁切。 */
@Composable
internal fun MonthReportCard(spec: ShareCardSpec, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val colors = LocalFocusColors.current
    ShareLightCard(modifier) {
        Text(
            stringResource(R.string.act_month_report_title, spec.year, spec.month),
            fontSize = 22.sp, fontWeight = Tok.w700, color = colors.ink,
            maxLines = 1,
        )
        ReportStatRow(
            label = stringResource(R.string.act_stat_focus_time),
            value = LocaleHelper.durationMin(ctx, spec.monthMinutes),
            delta = spec.secDelta,
            modifier = Modifier.padding(top = 12.dp),
        )
        ReportStatRow(
            label = stringResource(R.string.act_stat_focus_session),
            value = spec.monthSessions.toString(),
            delta = spec.sessionDelta,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun ReportStatRow(label: String, value: String, delta: Repo.PeriodDelta? = null, modifier: Modifier = Modifier) {
    val colors = LocalFocusColors.current
    Column(
        modifier
            .fillMaxWidth()
            .height(ShareMetrics.SUB_CARD_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.card)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, fontSize = 13.sp, color = colors.sub, maxLines = 1)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (delta != null && delta.hasBaseline) TrendBadge(delta.trend)
            Text(
                value,
                style = tnumStyle,
                fontSize = 25.sp, fontWeight = Tok.w700, color = colors.ink,
                maxLines = 1,
                modifier = Modifier.padding(start = if (delta != null && delta.hasBaseline) 10.dp else 0.dp),
            )
        }
    }
}

/** 蓝底分享卡：浅蓝渐变，固定 296×274dp、圆角 32。 */
@Composable
private fun ShareBlueCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(ShareMetrics.CARD_RADIUS_DP.dp)
    Column(
        modifier
            .fillMaxSize()
            .shadow(10.dp, shape, clip = false, ambientColor = Tok.glassShadow.copy(alpha = 0.12f), spotColor = Tok.glassShadow.copy(alpha = 0.06f))
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Tok.shareCardTop, Tok.shareCardBottom),
                    start = Offset(0f, 0f), end = Offset.Infinite,
                ),
            )
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** 白底分享卡（页 3）：纯白大卡 + 轻投影。 */
@Composable
private fun ShareWhiteCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalFocusColors.current
    val shape = RoundedCornerShape(ShareMetrics.CARD_RADIUS_DP.dp)
    Column(
        modifier
            .fillMaxSize()
            .shadow(10.dp, shape, clip = false, ambientColor = Tok.glassShadow.copy(alpha = 0.12f), spotColor = Tok.glassShadow.copy(alpha = 0.06f))
            .clip(shape)
            .background(colors.card)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.Start,
        content = content,
    )
}

/** 白/浅灰大卡（页 4）：淡灰底托住两枚白子卡。 */
@Composable
private fun ShareLightCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalFocusColors.current
    val shape = RoundedCornerShape(ShareMetrics.CARD_RADIUS_DP.dp)
    Column(
        modifier
            .fillMaxSize()
            .shadow(10.dp, shape, clip = false, ambientColor = Tok.glassShadow.copy(alpha = 0.10f), spotColor = Tok.glassShadow.copy(alpha = 0.05f))
            .clip(shape)
            .background(colors.bg)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.Start,
        content = content,
    )
}

/** 蓝底卡底部两列：Focus 时段 / 专注时间，列间细白分割线；长时长自动降字号保证完整显示。 */
@Composable
private fun ShareTwoColumns(sessions: Int, minutes: Int, ctx: Context) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.act_stat_focus_session),
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.82f), maxLines = 1,
            )
            Text(
                sessions.toString(),
                style = tnumStyle,
                fontSize = 24.sp, fontWeight = Tok.w700, color = Color.White,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Box(
            Modifier.padding(top = 2.dp).width(1.dp).height(52.dp)
                .background(Color.White.copy(alpha = 0.42f)),
        )
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.act_stat_focus_time),
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.82f), maxLines = 1,
            )
            Text(
                LocaleHelper.durationMin(ctx, minutes),
                style = tnumStyle,
                fontSize = if (minutes >= 60) 16.sp else 24.sp,
                fontWeight = Tok.w700, color = Color.White,
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp),
            )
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

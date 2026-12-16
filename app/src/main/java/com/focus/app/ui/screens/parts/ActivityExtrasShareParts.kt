package com.focus.app.ui.screens

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.DateRange
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Motion
import com.focus.app.core.Summary
import com.focus.app.core.Tok

/**
 * 分享弹层与出图 / 落库 / 分享意图逻辑（从 [ActivityExtras.kt] 机械拆分，行为等价）。
 * 四张分享卡片子件在 [ActivityExtrasParts.kt]；弹层骨架见 [ActivityExtras.kt]。
 */

/** 分享弹层：四张可横滑卡片（引语 / 圆环 / 进度 / 月报），底部圆点随页移动；「共享」走系统分享。 */
@Composable
internal fun ActivityShareSheet(st: AppState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    // 分享文案随 records 现算：记录增删 / 秒数变化即刷新，不按 size 缓存后失效。
    val summary = shareText(st, ctx)
    val today = st.summaryOf(st.nowDate)
    val month = st.rangeSummary(DateRange.MONTH)
    val pagerState = rememberPagerState(pageCount = { 4 })

    SheetScaffold(onClose) {
        SheetHeadRow(stringResource(R.string.act_share_title), onClose)

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 8.dp),
            pageSpacing = 16.dp,
            modifier = Modifier.padding(top = 6.dp),
        ) { page ->
            when (page) {
                0 -> QuoteShareCard(today.focus.count, today.focusMinutes, ctx)
                1 -> LampRingShareCard(today.focus.count, today.focusMinutes, ctx)
                2 -> ProgressShareCard(today.focus.count)
                3 -> MonthReportCard(st.nowDate.year, st.nowDate.month, month.focus.count, month.focusMinutes)
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) { i ->
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (i == pagerState.currentPage) Tok.ink else Tok.faint),
                )
            }
        }

        val shareInteraction = remember { MutableInteractionSource() }
        val sharePressed by shareInteraction.collectIsPressedAsState()
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .padding(top = 18.dp)
                .height(54.dp)
                .scale(if (sharePressed) Motion.pressScale else 1f)
                .clip(RoundedCornerShape(50))
                .background(Tok.fabBlue)
                .clickable(interactionSource = shareInteraction, indication = null, onClick = {
                    val ok = runCatching {
                        val uri = persistShareImage(ctx, renderShareImage(ctx, st), st.now)
                        launchShare(ctx, buildShareSpec(summary, uri))
                    }.getOrDefault(false)
                    if (!ok) {
                        Log.w("ActivityShare", "share failed")
                        st.showHint("share_failed")
                    }
                }),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.act_share_share),
                fontSize = 18.sp, fontWeight = Tok.w600, color = Color.White,
            )
        }
    }
}

/** 分享文案：当日 focus 时段 / 专注分钟 + 读书活动次数 / 分钟，全部来自 core 汇总。 */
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

/**
 * 分享意图纯规格：action / MIME / 图片流 / 文案。
 * 抽成纯数据便于单测断言；真正的 [Intent] 在 [launchShare] 里组装。
 */
internal data class ShareSpec(
    val action: String,
    val mimeType: String,
    val stream: String?,
    val text: String,
)

internal fun buildShareSpec(text: String, imageUri: String?): ShareSpec =
    ShareSpec(Intent.ACTION_SEND, "image/png", imageUri, text)

/** 组装并拉起系统分享；图片 URI 走 EXTRA_STREAM，文案走 EXTRA_TEXT。返回是否有接收方并成功拉起。 */
private fun launchShare(ctx: Context, spec: ShareSpec): Boolean {
    val intent = Intent(spec.action).apply {
        type = spec.mimeType
        // 跨应用授予接收方对分享 URI 的读权限（chooser 不转授 flags，必须挂在原始 Intent）。
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        spec.stream?.let { putExtra(Intent.EXTRA_STREAM, Uri.parse(it)) }
        putExtra(Intent.EXTRA_TEXT, spec.text)
    }
    val resolved = runCatching { intent.resolveActivity(ctx.packageManager) }.getOrNull()
    if (resolved != null) {
        ctx.startActivity(Intent.createChooser(intent, ctx.getString(R.string.act_share_title)))
        return true
    }
    Log.w("ActivityShare", "no activity resolved for share intent")
    return false
}

/**
 * 渲染分享卡片为 Bitmap：蓝底渐变 + 当日两列统计，数字全部来自 core 汇总。
 * （当前构建栈的 Compose layer 快照 API 不可用，先用 Canvas 手绘卡片；待线 2 的出图流水线就绪后可换图层截图。）
 */
private fun renderShareImage(ctx: Context, st: AppState): Bitmap {
    val today = st.summaryOf(st.nowDate)
    val w = 1080
    val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            Tok.shareCardTop.toArgb(), Tok.shareCardBottom.toArgb(),
            android.graphics.Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 78f, 78f, base)

    val white = Color.White.toArgb()
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = white; textSize = 54f; isFakeBoldText = true; textAlign = Paint.Align.CENTER
    }
    canvas.drawText(ctx.getString(R.string.act_title), w / 2f, 220f, titlePaint)

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = white; textSize = 34f; textAlign = Paint.Align.CENTER; alpha = 190
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = white; textSize = 60f; isFakeBoldText = true; textAlign = Paint.Align.CENTER
    }
    val leftX = w * 0.25f
    val rightX = w * 0.75f
    canvas.drawText(ctx.getString(R.string.act_stat_focus_session), leftX, 880f, labelPaint)
    canvas.drawText(today.focus.count.toString(), leftX, 980f, valuePaint)
    canvas.drawText(ctx.getString(R.string.act_stat_focus_time), rightX, 880f, labelPaint)
    canvas.drawText(LocaleHelper.durationMin(ctx, today.focusMinutes), rightX, 980f, valuePaint)
    return bmp
}

/** 把 PNG 写入 MediaStore 并返回 content URI；失败返回 null。写入前先清理同目录旧分享图，避免长期累积。 */
private fun persistShareImage(ctx: Context, bmp: Bitmap?, nowMs: Long): String? {
    bmp ?: return null
    cleanupOldShareImages(ctx)
    val resolver = ctx.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "focus-share-$nowMs.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FocusApp")
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    runCatching {
        resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.onFailure { return null }
    return uri.toString()
}

/** 清理 Pictures/FocusApp 下历史 `focus-share-*.png`：每次新分享前删除旧图，目录内最多保留最新一张。 */
private fun cleanupOldShareImages(ctx: Context) {
    runCatching {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
        ctx.contentResolver.query(collection, proj, null, null, null)?.use { cur ->
            while (cur.moveToNext()) {
                val id = cur.getLong(0)
                val name = cur.getString(1).orEmpty()
                if (!name.startsWith("focus-share-")) continue
                val old = ContentUris.withAppendedId(collection, id)
                runCatching { ctx.contentResolver.delete(old, null, null) }
            }
        }
    }
}

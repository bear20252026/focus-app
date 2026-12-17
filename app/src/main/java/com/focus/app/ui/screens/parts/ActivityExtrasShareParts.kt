package com.focus.app.ui.screens

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Motion
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Tok
import com.focus.app.core.LocalPalette
import kotlin.math.absoluteValue

/**
 * 分享弹层与出图 / 落库 / 分享意图逻辑（R27 按设计稿重排）。
 * 四张分享卡：引语 / 圆环图标 / 目标进度环 / 月度统计；每页均导出各自版式的真实数据位图。
 */

/** 分享弹层：四张可横滑卡片（296×274dp、圆角32、相邻页窄条可见）；底部圆点 + 共享按钮。 */
@Composable
internal fun ActivityShareSheet(st: AppState, selectedMs: Long? = null, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val hostView = LocalView.current
    val palette = LocalPalette.current
    val themeMode = st.themeMode
    val sysDark = isSystemInDarkTheme()
    val zone = st.clock.zone()
    // R27：分享卡跟着活动页当前选中日期；日期统一完整年月日（不走今天/昨天映射）。
    val selMs = selectedMs ?: st.nowDate.ms
    val selIso = LocaleHelper.isoDate(selMs)
    val day = if (selIso == st.nowDate.iso) st.nowDate else dayInfoAt(selMs, zone)
    val summary = st.summaryOf(day)
    val dateText = LocaleHelper.yearMonthDay(ctx, day.ms)
    val prefix = "%04d-%02d".format(day.year, day.month)
    val (monthSessions, monthMinutes) = remember(st.records, day.year, day.month) {
        var cnt = 0
        var sec = 0
        st.records.forEach { r ->
            if (r.kind == Record.KIND_FOCUS && Repo.plausible(r) && Repo.recordDate(r, zone).startsWith(prefix)) {
                cnt += 1
                sec += r.sec
            }
        }
        cnt to (sec / 60)
    }
    val textSummary = shareText(st, ctx, day)
    val pagerState = rememberPagerState(pageCount = { 4 })
    var exporting by remember { mutableStateOf(false) }
    // 唯一 ShareCardSpec：屏幕 pager 与离屏导出共用同一份数据 + 同一个 ShareCardPage Composable。
    fun specFor(page: Int) = shareCardSpecFor(
        page = page, dateText = dateText, sessions = summary.focus.count, minutes = summary.focusMinutes,
        goal = st.goal, year = day.year, month = day.month,
        monthSessions = monthSessions, monthMinutes = monthMinutes,
    )

    SheetScaffold(
        onClose = onClose,
        minHeight = ShareMetrics.SHEET_MIN_HEIGHT_DP.dp,
        glow = true,
        glass = true,
    ) {
        SheetHeadRow(stringResource(R.string.act_share_title), onClose)

        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            val sidePad = ((maxWidth - ShareMetrics.CARD_WIDTH_DP.dp) / 2).coerceAtLeast(0.dp)
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = sidePad),
                pageSpacing = ShareMetrics.PAGE_SPACING_DP.dp,
                pageSize = PageSize.Fixed(ShareMetrics.CARD_WIDTH_DP.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                // 切换动画：当前页 1.0，相邻页 0.94 + 轻微透明（只读 graphicsLayer，不重组）。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(ShareMetrics.CARD_HEIGHT_DP.dp)
                        .graphicsLayer {
                            val off = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                .absoluteValue.coerceIn(0f, 1f)
                            val s = 1f - 0.06f * off
                            scaleX = s
                            scaleY = s
                            alpha = 1f - 0.12f * off
                        },
                ) {
                    ShareCardPage(specFor(page), Modifier)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) { i ->
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(ShareMetrics.DOT_DP.dp)
                        .clip(CircleShape)
                        .background(if (i == pagerState.currentPage) Tok.ink else Tok.muted),
                )
            }
        }

        val shareExportDesc = stringResource(R.string.act_share_export_desc)
        val shareInteraction = remember { MutableInteractionSource() }
        val sharePressed by shareInteraction.collectIsPressedAsState()
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .width(ShareMetrics.CARD_WIDTH_DP.dp)
                    .height(ShareMetrics.BUTTON_HEIGHT_DP.dp)
                    .scale(if (sharePressed) Motion.pressScale else 1f)
                    .clip(RoundedCornerShape(50))
                    .background(LocalPalette.current.accent)
                    .semantics { contentDescription = shareExportDesc }
                    .clickable(interactionSource = shareInteraction, indication = null, onClick = {
                        if (exporting) return@clickable
                        val activity = ctx.findActivity()
                            ?: hostView.context.findActivity()
                            ?: com.focus.app.AppHolder.currentActivity()
                        Log.e("ActivityShare", "click ctx=${ctx.javaClass.name} viewCtx=${hostView.context.javaClass.name} act=${activity?.javaClass?.name}")
                        if (activity == null) {
                            Log.e("ActivityShare", "no activity for export")
                            st.showHint("share_failed"); return@clickable
                        }
                        val page = pagerState.currentPage
                        val spec = specFor(page)
                        exporting = true
                        // 离屏渲染与屏幕同一个 ShareCardPage(spec)，按当前页真实数据/版式出 PNG。
                        Log.e("ActivityShare", "export start page=${spec.page + 1}")
                        exportShareCardBitmap(activity, spec, palette, themeMode, sysDark) { bmp ->
                            val uri = runCatching { persistShareImage(activity, bmp, st.now, spec.page) }
                                .onFailure { Log.e("ActivityShare", "persist failed", it) }.getOrNull()
                            Log.e("ActivityShare", "persist page=${spec.page + 1} uri=$uri bmp=${bmp != null}")
                            val ok = uri != null && runCatching { launchShare(activity, buildShareSpec(textSummary, uri)) }
                                .onFailure { Log.e("ActivityShare", "launch failed", it) }.getOrDefault(false)
                            Log.e("ActivityShare", "launch page=${spec.page + 1} ok=$ok")
                            if (!ok) {
                                Log.w("ActivityShare", "share failed")
                                st.showHint("share_failed")
                            }
                            exporting = false
                        }
                    }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.act_share_share),
                    fontSize = 17.sp, fontWeight = Tok.w600, color = Color.White,
                )
            }
        }
    }
}

/** 分享文案：所选日 focus 时段 / 专注分钟 + 读书活动次数 / 分钟，全部来自 core 汇总。 */
private fun shareText(st: AppState, ctx: Context, day: com.focus.app.core.DayInfo): String {
    val d = st.summaryOf(day)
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

/** 把 PNG 写入 MediaStore 并返回 content URI；文件名带页号便于 CI 取证；失败返回 null。 */
private fun persistShareImage(ctx: Context, bmp: android.graphics.Bitmap?, nowMs: Long, page: Int): String? {
    bmp ?: return null
    cleanupOldShareImages(ctx)
    val resolver = ctx.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "focus-share-p${page + 1}-$nowMs.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FocusApp")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = runCatching { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }
        .onFailure { Log.e("ActivityShare", "media insert failed", it) }.getOrNull()
    if (uri == null) { Log.e("ActivityShare", "media insert returned null"); return null }
    val wrote = runCatching {
        resolver.openOutputStream(uri)?.use { out ->
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        } ?: false
    }.getOrDefault(false)
    if (!wrote) {
        runCatching { resolver.delete(uri, null, null) }
        return null
    }
    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
    runCatching { resolver.update(uri, done, null, null) }
    return uri.toString()
}

/**
 * 清理 Pictures/FocusApp 下历史 `focus-share-*.png`：按添加时间倒序保留最新 [MAX_SHARE_IMAGES] 张，
 * 删除更早的文件。不能每次导出都清空目录，否则用户连续分享 4 页时前面已导出的页会消失。
 */
private const val MAX_SHARE_IMAGES = 12

private fun cleanupOldShareImages(ctx: Context) {
    runCatching {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
        val order = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        var kept = 0
        ctx.contentResolver.query(collection, proj, null, null, order)?.use { cur ->
            while (cur.moveToNext()) {
                val id = cur.getLong(0)
                val name = cur.getString(1).orEmpty()
                if (!name.startsWith("focus-share-")) continue
                if (kept < MAX_SHARE_IMAGES) { kept++; continue }
                val old = ContentUris.withAppendedId(collection, id)
                runCatching { ctx.contentResolver.delete(old, null, null) }
            }
        }
    }
}

package com.focus.app.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.content.ContentUris
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.DateRange
import com.focus.app.core.LocalPalette
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Motion
import com.focus.app.core.NotoSc
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Summary
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.ui.common.BottomSheetHost
import com.focus.app.ui.common.Card
import com.focus.app.core.QuoteFamily
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.PillBtn
import com.focus.app.ui.common.SheetIconBtn
import com.focus.app.ui.common.tnumStyle

/**
 * 活动扩展两块（独立文件，不改 ActivityScreen.kt / ActivityParts.kt）：
 *  - [ActivityAddSheet]：添加活动表单，落库为 kind="reading" 记录；
 *  - [ActivityShareSheet]：四页分享卡片 pager，「共享」走系统分享（ACTION_SEND + 图片 URI）；
 *  - [YearOverviewScreen]：年度概览，12 个月行 + 月内 Focus 时段 / 专注时间，分钟数来自 core 聚合。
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
            placeholder = stringResource(R.string.act_add_duration_hint),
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

// ============================== 分享活动（四页 pager） ==============================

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

// ============================== 年度概览 ==============================

/** 月度补充统计：时段数与活跃天数（core 未按月聚合这两项，由 records 现算；分钟数仍取 [AppState.yearMonths]）。 */
internal data class MonthExtra(val sessions: Int, val activeDays: Int)

internal fun monthExtras(st: AppState, year: Int): List<MonthExtra> {
    val zone = st.clock.zone()
    val sessions = IntArray(12)
    val days = Array(12) { mutableSetOf<String>() }
    st.records.forEach { r ->
        if (r.kind != Record.KIND_FOCUS) return@forEach
        val d = Repo.recordDate(r, zone)
        if (d.substring(0, 4).toIntOrNull() != year) return@forEach
        val m = d.substring(5, 7).toIntOrNull() ?: return@forEach
        if (m !in 1..12) return@forEach
        sessions[m - 1] += 1
        days[m - 1].add(d)
    }
    return (0..11).map { MonthExtra(sessions[it], days[it].size) }
}

/** 年度概览整页：12 个月行，点击展开当月 Focus 时段 / 专注时间；数据全部来自 core 聚合与 records。 */
@Composable
internal fun YearOverviewScreen(
    st: AppState,
    mod: Modifier = Modifier,
    scroll: ScrollState = ScrollState(0),
) {
    val ctx = LocalContext.current
    val year = st.nowDate.year
    val minutes = st.yearMonths(year)
    val extras = monthExtras(st, year)
    val names = ctx.resources.getStringArray(R.array.act_months)
    var expanded by remember { mutableStateOf(st.nowDate.month - 1) }

    Column(
        mod
            .verticalScroll(scroll)
            .padding(
                top = 12.dp, start = 16.dp, end = 16.dp,
                bottom = Tok.screenPadBottomNoNav,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // R18：关闭圆钮已提升到 AppShell 浮层，这里留等宽占位保持标题对齐。
            Spacer(Modifier.size(44.dp))
            Text(
                stringResource(R.string.act_year_title, year),
                fontSize = Tok.h1, fontWeight = Tok.w900, color = Tok.ink,
                letterSpacing = Type.letterSpacing(st.lang),
                modifier = Modifier.padding(start = 12.dp),
            )
        }

        val total = minutes.sum()
        if (total == 0) {
            Card(Modifier.padding(top = 18.dp)) {
                Text(stringResource(R.string.act_year_empty), fontSize = Tok.body, color = Tok.sub)
            }
        } else {
        repeat(12) { i ->
            val m = minutes[i]
            val e = extras[i]
            val has = m > 0 || e.sessions > 0
            Card(Modifier.padding(top = if (i == 0) 18.dp else 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        expanded = if (expanded == i) -1 else i
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            names[i],
                            fontSize = 20.sp, fontWeight = Tok.w700,
                            color = if (has) LocalPalette.current.accent else Tok.sub,
                        )
                        Text(
                            stringResource(R.string.act_active_days, e.activeDays),
                            style = tnumStyle,
                            fontSize = 14.sp, color = Tok.sub,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Chevron(color = Tok.chev, size = 18.dp)
                }
                if (expanded == i) {
                    Box(
                        Modifier.fillMaxWidth().padding(top = 14.dp)
                            .height(1.dp).background(Tok.line),
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.act_stat_focus_session),
                                fontSize = 14.sp, color = Tok.sub,
                            )
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    e.sessions.toString(),
                                    style = tnumStyle,
                                    fontSize = Tok.statVal, fontWeight = Tok.w700, color = Tok.ink,
                                )
                                DoubleUpChevron(Modifier.padding(start = 6.dp))
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.act_stat_focus_time),
                                fontSize = 14.sp, color = Tok.sub,
                            )
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    LocaleHelper.durationMin(ctx, m),
                                    style = tnumStyle,
                                    fontSize = Tok.statVal, fontWeight = Tok.w700, color = Tok.ink,
                                )
                                DoubleUpChevron(Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

// ============================== 弹层公共件 ==============================

/** 弹层骨架：B3 跟手下拉 + fling/位移关闭 + spring 回弹 + 下层微缩；遮罩点按关闭。 */
@Composable
private fun SheetScaffold(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BottomSheetHost(onClose = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            // 面板本体：中档玻璃 + 浅底，圆角裁在面板形状内。
            GlassSurface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Tok.sheetRadius),
                role = GlassRole.Capsule,
                base = Tok.bg.copy(alpha = 0.25f),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        // 顶部把手：SmallButton 档玻璃小圆角条。
                        GlassSurface(
                            Modifier.width(36.dp).height(5.dp),
                            shape = RoundedCornerShape(999.dp),
                            role = GlassRole.SmallButton,
                            base = Tok.muted,
                        ) {}
                    }
                    content()
                }
            }
        }
    }
}

@Composable
private fun SheetHeadRow(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SheetIconBtn(onClick = onClose) { Ico.X(tint = Tok.ink) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(title, fontSize = Tok.h2, fontWeight = Tok.w700, color = Tok.ink)
        }
        Box(Modifier.size(44.dp))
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

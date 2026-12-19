package com.focus.app.ui.screens.parts

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue
import java.io.File
import com.focus.app.ui.screens.SheetScaffold
import com.focus.app.ui.screens.SheetHeadRow
import com.focus.app.ui.screens.dayInfoAt
import com.focus.app.ui.screens.ShareCaptureHandle
import com.focus.app.ui.screens.exportShareCardBitmap
import com.focus.app.ui.screens.findActivity

/**
 * 分享弹层与出图 / 落库 / 分享意图逻辑（R27 按设计稿重排）。
 * 四张分享卡：引语 / 圆环图标 / 目标进度环 / 月度统计；每页均导出各自版式的真实数据位图。
 */

/** 分享弹层：四张可横滑卡片（296×274dp、圆角32、相邻页窄条可见）；底部圆点 + 共享按钮。 */
@Composable
internal fun ActivityShareSheet(st: AppState, selectedMs: Long? = null, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val hostView = LocalView.current
    val shareScope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val themeMode = st.themeMode
    val sysDark = isSystemInDarkTheme()
    val zone = st.clock.zone()
    // R27：分享卡跟着活动页当前选中日期；日期统一完整年月日（不走今天/昨天映射）。
    val selMs = selectedMs ?: st.nowDate.ms
    val selIso = LocaleHelper.isoDate(selMs, zone)
    val day = if (selIso == st.nowDate.iso) st.nowDate else dayInfoAt(selMs, zone)
    val summary = st.summaryOf(day)
    val dateText = LocaleHelper.yearMonthDay(ctx, day.ms)
    val prefix = "%04d-%02d".format(day.year, day.month)
    val (monthSessions, monthMinutes) = remember(st.recordsVersion, day.year, day.month) {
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
    val sessionDelta = remember(st.recordsVersion, day.year, day.month) {
        Repo.monthSessionDelta(st.records, day.year, day.month, zone)
    }
    val secDelta = remember(st.recordsVersion, day.year, day.month) {
        Repo.monthSecDelta(st.records, day.year, day.month, zone)
    }
    val textSummary = shareText(st, ctx, day, dateText)
    val pagerState = rememberPagerState(pageCount = { 4 })
    var exporting by remember { mutableStateOf(false) }
    // 离屏抓帧句柄：sheet 关闭时取消未完成的抓帧，避免位图 / composition 泄漏。
    var captureHandle by remember { mutableStateOf<ShareCaptureHandle?>(null) }
    // 旧版本运行期权限申请挂起的宿主 Activity 与待导出规格；权限回调后继续导出。
    val pendingActivity = remember { mutableStateOf<Activity?>(null) }
    val pendingSpec = remember { mutableStateOf<ShareCardSpec?>(null) }
    // 唯一 ShareCardSpec：屏幕 pager 与离屏导出共用同一份数据 + 同一个 ShareCardPage Composable。
    fun specFor(page: Int) = shareCardSpecFor(
        page = page, dateText = dateText, sessions = summary.focus.count, minutes = summary.focusMinutes,
        goal = st.goal, year = day.year, month = day.month,
        monthSessions = monthSessions, monthMinutes = monthMinutes,
        sessionDelta = sessionDelta, secDelta = secDelta,
    )

    /** 离屏出图 → 按版本/授权选落库目标 → 兜底 FileProvider 缓存 → 拉起系统分享。 */
    fun captureAndExport(activity: Activity, spec: ShareCardSpec, legacyPermitted: Boolean) {
        exporting = true
        Log.d("ActivityShare", "export start page=${spec.page + 1}")
        captureHandle = exportShareCardBitmap(activity, spec, palette, themeMode, sysDark) { bmp ->
            if (bmp == null) {
                Log.w("ActivityShare", "capture null page=${spec.page + 1}")
                st.showHint("share_failed")
                exporting = false
                return@exportShareCardBitmap
            }
            shareScope.launch {
                try {
                    val target = decideShareImageTarget(Build.VERSION.SDK_INT, legacyPermitted)
                    // 主线程抓到 Bitmap 后立刻切 IO：按目标落库；主目标失败再兜底缓存，避免阻塞主线程。
                    val uri = withContext(Dispatchers.IO) {
                        val primary = when (target) {
                            ShareImageTarget.MEDIA_STORE ->
                                runCatching { persistShareImage(activity, bmp, st.now, spec.page) }
                                    .onFailure { Log.e("ActivityShare", "persist failed", it) }.getOrNull()
                            ShareImageTarget.FILE_PROVIDER_CACHE ->
                                runCatching { persistShareImageToCache(activity, bmp, st.now, spec.page) }
                                    .onFailure { Log.e("ActivityShare", "cache persist failed", it) }.getOrNull()
                        }
                        primary ?: runCatching { persistShareImageToCache(activity, bmp, st.now, spec.page) }
                            .onFailure { Log.e("ActivityShare", "cache fallback failed", it) }.getOrNull()
                    }
                    Log.d("ActivityShare", "persist page=${spec.page + 1} uri=$uri bmp=${bmp.width}x${bmp.height}")
                    // 切回 Main 拉起系统分享，并在用完后回收 Bitmap。
                    val ok = withContext(Dispatchers.Main) {
                        val launched = if (activity.isFinishing || activity.isDestroyed) {
                            Log.d("ActivityShare", "skip launch: activity finishing/destroyed")
                            false
                        } else {
                            // uri 为空时仍带文案走系统分享（纯文案降级），不静默失败只剩 hint。
                            runCatching { launchShare(activity, buildShareSpec(textSummary, uri)) }
                                .onFailure { Log.e("ActivityShare", "launch failed", it) }.getOrDefault(false)
                        }
                        Log.d("ActivityShare", "launch page=${spec.page + 1} ok=$launched")
                        runCatching { bmp.recycle() }
                        launched
                    }
                    if (!ok) {
                        Log.w("ActivityShare", "share failed")
                        st.showHint("share_failed")
                    }
                } finally {
                    // 取消/异常路径兜底回收，避免大位图泄漏。
                    if (!bmp.isRecycled) runCatching { bmp.recycle() }
                    exporting = false
                }
            }
        }
    }

    val storagePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val act = pendingActivity.value
        val spec = pendingSpec.value
        pendingActivity.value = null
        pendingSpec.value = null
        if (act != null && spec != null) captureAndExport(act, spec, legacyPermitted = granted)
    }

    val closeSheet = {
        captureHandle?.cancel()
        captureHandle = null
        onClose()
    }

    SheetScaffold(
        onClose = closeSheet,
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
                    .alpha(if (exporting) 0.6f else 1f)
                    .clip(RoundedCornerShape(50))
                    .background(LocalPalette.current.accent)
                    .semantics { contentDescription = shareExportDesc }
                    .clickable(interactionSource = shareInteraction, indication = null, onClick = {
                        if (exporting) return@clickable
                        val activity = ctx.findActivity()
                            ?: hostView.context.findActivity()
                            ?: com.focus.app.AppHolder.currentActivity()
                        Log.d("ActivityShare", "click ctx=${ctx.javaClass.name} viewCtx=${hostView.context.javaClass.name} act=${activity?.javaClass?.name}")
                        if (activity == null) {
                            Log.w("ActivityShare", "no activity for export")
                            st.showHint("share_failed"); return@clickable
                        }
                        val page = pagerState.currentPage
                        val spec = specFor(page)
                        // API 24–28 写共享 MediaStore 需要旧版存储运行期权限；未授予则先申请，
                        // 回调里按授权结果继续；拒绝时由落库决策降级到 FileProvider 缓存。
                        val needsPerm = needsLegacyStoragePermission(Build.VERSION.SDK_INT)
                        val legacyGranted = !needsPerm ||
                            ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                                PackageManager.PERMISSION_GRANTED
                        if (needsPerm && !legacyGranted) {
                            pendingActivity.value = activity
                            pendingSpec.value = spec
                            storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            return@clickable
                        }
                        captureAndExport(activity, spec, legacyPermitted = legacyGranted)
                    }),
                contentAlignment = Alignment.Center,
            ) {
                if (exporting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp),
                    )
                } else {
                    Text(
                        stringResource(R.string.act_share_share),
                        fontSize = 17.sp, fontWeight = Tok.w600, color = Color.White,
                    )
                }
            }
        }
    }
}

/** 分享文案：所选日 focus 时段 / 专注分钟 + 读书活动次数 / 分钟，全部来自 core 汇总；日期取自所选日。 */
private fun shareText(st: AppState, ctx: Context, day: com.focus.app.core.DayInfo, dateText: String): String {
    val d = st.summaryOf(day)
    val sessionNoun = ctx.resources.getQuantityString(R.plurals.act_share_session, d.focus.count)
    val activityNoun = ctx.resources.getQuantityString(R.plurals.act_share_activity, d.reading.count)
    return ctx.getString(
        R.string.act_share_summary,
        dateText,
        d.focus.count,
        sessionNoun,
        LocaleHelper.durationMin(ctx, d.focusMinutes),
        d.reading.count,
        activityNoun,
        LocaleHelper.durationMin(ctx, d.readingMinutes),
    )
}

/**
 * 分享意图纯规格：action / MIME / 图片流 / 文案。
 * 抽成纯数据便于单测断言；真正的 [Intent] 在 [launchShare] 里组装。
 * 无图降级为 text/plain（纯文案分享），不再无条件声明 image/png。
 */
internal data class ShareSpec(
    val action: String,
    val mimeType: String,
    val stream: String?,
    val text: String,
)

internal fun buildShareSpec(text: String, imageUri: String?): ShareSpec =
    ShareSpec(
        Intent.ACTION_SEND,
        if (imageUri == null) "text/plain" else "image/png",
        imageUri,
        text,
    )

/** 组装并拉起系统分享；图片 URI 走 EXTRA_STREAM，文案走 EXTRA_TEXT。返回是否成功拉起。 */
private fun launchShare(ctx: Context, spec: ShareSpec): Boolean {
    val streamUri = spec.stream?.let { Uri.parse(it) }
    val intent = Intent(spec.action).apply {
        type = spec.mimeType
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (streamUri != null) {
            putExtra(Intent.EXTRA_STREAM, streamUri)
            // R28：Android 10+ 剪贴板/预览读取 Uri 依赖 clipData；不设置部分接收方拿不到缩略图/会崩。
            clipData = ClipData.newRawUri("", streamUri)
        }
        putExtra(Intent.EXTRA_TEXT, spec.text)
    }
    // targetSdk 30+ 包可见性下 resolveActivity 可能返回 null；不再做门禁，直接 createChooser，
    // 无接收方时系统弹窗自会提示；ActivityNotFoundException 兜底捕获，避免崩溃。
    return runCatching {
        ctx.startActivity(Intent.createChooser(intent, ctx.getString(R.string.act_share_title)))
        true
    }.onFailure {
        Log.w("ActivityShare", "launch share failed: ${it.javaClass.simpleName}: ${it.message}")
    }.getOrDefault(false)
}

/** 纯逻辑常量/函数（R28）：便于单测覆盖命名、LIKE selection、保留策略与 API 29 门控。 */
internal const val MAX_SHARE_IMAGES = 12
internal const val SHARE_IMAGE_PREFIX = "focus-share-"
// MediaStore.MediaColumns.DISPLAY_NAME 的列名常量（避免单测触碰 android.jar 静态字段）。
internal const val SHARE_DISPLAY_NAME_COLUMN = "_display_name"
internal const val SHARE_SELECTION = "$SHARE_DISPLAY_NAME_COLUMN LIKE ?"
internal const val SHARE_SELECTION_ARG = "$SHARE_IMAGE_PREFIX%"
// Environment.DIRECTORY_PICTURES + "/FocusApp"
internal const val SHARE_RELATIVE_PATH = "Pictures/FocusApp"
// MediaStore.Images.Media.RELATIVE_PATH 列名（API 29+）；清理查询按目录过滤。
internal const val SHARE_RELATIVE_PATH_COLUMN = "relative_path"

/** 分享图文件名：带页号便于 CI 取证，带时间戳避免同一毫秒内覆盖。 */
internal fun shareImageDisplayName(page: Int, nowMs: Long): String =
    "${SHARE_IMAGE_PREFIX}p${page + 1}-$nowMs.png"

internal fun isShareImageName(name: String?): Boolean =
    name != null && name.startsWith(SHARE_IMAGE_PREFIX)

/**
 * 按 DATE_ADDED DESC 的候选顺序，保留最新 [max] 张 `focus-share-*`，返回应删除的下标。
 * 非分享图（其他应用图片）不计数也不删除。
 */
internal fun shareImageDeleteIndices(orderedNames: List<String?>, max: Int = MAX_SHARE_IMAGES): List<Int> {
    val out = ArrayList<Int>()
    var kept = 0
    orderedNames.forEachIndexed { index, name ->
        if (!isShareImageName(name)) return@forEachIndexed
        if (kept < max) kept++ else out += index
    }
    return out
}

/** API 29 (Q) 起才有 RELATIVE_PATH / IS_PENDING 列；低版本写这两列会抛 IllegalArgumentException。 */
internal fun usesScopedMediaStore(sdkInt: Int): Boolean = sdkInt >= 29

/** API 24–28 写共享 MediaStore 需要 WRITE_EXTERNAL_STORAGE 运行期权限；29+ 分区存储不再需要。 */
internal fun needsLegacyStoragePermission(sdkInt: Int): Boolean = sdkInt < 29

/** 分享图落库目标：MediaStore 共享图库 / FileProvider 暴露的 app 缓存（降级）。 */
internal enum class ShareImageTarget { MEDIA_STORE, FILE_PROVIDER_CACHE }

/**
 * 落库目标纯决策：分区存储（API 29+）直接进 MediaStore；旧版本持有旧权限进 MediaStore，
 * 否则降级到 FileProvider 缓存。抽成纯函数便于 JVM 单测固定授权 / 版本分支。
 */
internal fun decideShareImageTarget(sdkInt: Int, hasLegacyStoragePermission: Boolean): ShareImageTarget =
    if (!needsLegacyStoragePermission(sdkInt) || hasLegacyStoragePermission) ShareImageTarget.MEDIA_STORE
    else ShareImageTarget.FILE_PROVIDER_CACHE

/** FileProvider 授权 authority（与 Manifest `${applicationId}.fileprovider` 对应）。 */
internal fun shareFileProviderAuthority(ctx: Context): String = "${ctx.packageName}.fileprovider"

/** 把 PNG 写入 MediaStore 并返回 content URI；文件名带页号便于 CI 取证；失败返回 null。 */
internal fun persistShareImage(ctx: Context, bmp: Bitmap?, nowMs: Long, page: Int): String? {
    bmp ?: return null
    cleanupOldShareImages(ctx)
    val resolver = ctx.contentResolver
    val scoped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, shareImageDisplayName(page, nowMs))
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        // R28：RELATIVE_PATH / IS_PENDING 仅 API 29+ 存在，minSdk 24 低版本不能写入。
        if (scoped) {
            put(MediaStore.Images.Media.RELATIVE_PATH, SHARE_RELATIVE_PATH)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val uri = runCatching { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }
        .onFailure { Log.e("ActivityShare", "media insert failed", it) }.getOrNull()
    if (uri == null) { Log.e("ActivityShare", "media insert returned null"); return null }
    val wrote = runCatching {
        resolver.openOutputStream(uri)?.use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: false
    }.getOrDefault(false)
    if (!wrote) {
        runCatching { resolver.delete(uri, null, null) }
        return null
    }
    if (scoped) {
        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        // IS_PENDING 回写失败：删除孤儿行，避免留下一条不可见的占位记录。
        val markedReady = runCatching { resolver.update(uri, done, null, null) }.isSuccess
        if (!markedReady) runCatching { resolver.delete(uri, null, null) }
    }
    return uri.toString()
}

/**
 * 降级落库：把 PNG 写进 app 缓存目录（无需共享存储权限），经 FileProvider 生成可分享的
 * content:// URI；目录不可用 / 写入失败 / 授权失败时返回 null。
 * 同目录只保留最新 [MAX_SHARE_IMAGES] 张分享图，旧缓存先清理再写入。
 */
internal fun persistShareImageToCache(ctx: Context, bmp: Bitmap?, nowMs: Long, page: Int): String? {
    bmp ?: return null
    val dir = ctx.externalCacheDir ?: ctx.cacheDir ?: return null
    pruneOldCacheImages(dir)
    val file = File(dir, shareImageDisplayName(page, nowMs))
    return runCatching {
        file.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
        FileProvider.getUriForFile(ctx, shareFileProviderAuthority(ctx), file).toString()
    }.onFailure { Log.e("ActivityShare", "cache persist failed", it) }.getOrNull()
}

/** 清理缓存目录下超出配额的旧 `focus-share-*.png`（按修改时间保留最新）。 */
private fun pruneOldCacheImages(dir: File) {
    runCatching {
        val files = dir.listFiles { f ->
            f.name.startsWith(SHARE_IMAGE_PREFIX) && f.name.endsWith(".png")
        } ?: return
        files.sortedBy { it.lastModified() }.dropLast(MAX_SHARE_IMAGES)
            .forEach { runCatching { it.delete() } }
    }
}

/**
 * 清理 Pictures/FocusApp 下历史 `focus-share-*.png`：按添加时间倒序保留最新 [MAX_SHARE_IMAGES] 张，
 * 删除更早的文件。不能每次导出都清空目录，否则用户连续分享 4 页时前面已导出的页会消失。
 * R28：查询加 DISPLAY_NAME LIKE 'focus-share-%' selection，避免全表扫描；
 * API 29+ 额外按 RELATIVE_PATH 限定目录，避免删掉其他目录同名前缀图片。
 */
private fun cleanupOldShareImages(ctx: Context) {
    runCatching {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
        val order = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        val scoped = usesScopedMediaStore(Build.VERSION.SDK_INT)
        val selection = if (scoped) {
            "$SHARE_RELATIVE_PATH_COLUMN = ? AND $SHARE_SELECTION"
        } else {
            SHARE_SELECTION
        }
        val selectionArgs = if (scoped) {
            arrayOf(SHARE_RELATIVE_PATH, SHARE_SELECTION_ARG)
        } else {
            arrayOf(SHARE_SELECTION_ARG)
        }
        val ids = ArrayList<Long>()
        val names = ArrayList<String?>()
        val cursor = ctx.contentResolver.query(
            collection, proj, selection, selectionArgs, order,
        ) ?: return@runCatching
        cursor.use { cur ->
            while (cur.moveToNext()) {
                ids += cur.getLong(0)
                names += cur.getString(1)
            }
        }
        shareImageDeleteIndices(names).forEach { index ->
            val old = ContentUris.withAppendedId(collection, ids[index])
            runCatching { ctx.contentResolver.delete(old, null, null) }
        }
    }
}

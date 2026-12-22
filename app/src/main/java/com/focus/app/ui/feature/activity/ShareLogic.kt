package com.focus.app.ui.feature.activity

import android.content.ClipData
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.focus.app.R
import java.io.File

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
internal fun launchShare(ctx: Context, spec: ShareSpec): Boolean {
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

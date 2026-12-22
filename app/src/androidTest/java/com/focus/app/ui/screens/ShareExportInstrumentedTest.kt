package com.focus.app.ui.screens

import android.content.Context
import android.content.ContentUris
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import com.focus.app.ui.feature.activity.buildShareSpec
import com.focus.app.ui.feature.activity.usesScopedMediaStore
import com.focus.app.ui.feature.activity.needsLegacyStoragePermission
import com.focus.app.ui.feature.activity.ShareImageTarget
import com.focus.app.ui.feature.activity.decideShareImageTarget
import com.focus.app.ui.feature.activity.persistShareImage
import com.focus.app.ui.feature.activity.persistShareImageToCache

/**
 * 仪器化回归：分享导出真实落库路径。
 *
 * 覆盖 issue #11 要求：
 *  - API 29+ 真实 MediaStore 写入，IS_PENDING 占位写完回写 0（完成可见）；
 *  - FileProvider 缓存兜底产出 content:// URI；
 *  - 无图降级 text/plain MIME；有图 image/png；
 *  - 旧版存储权限 / 分区存储分支决策按 SDK 档位正确。
 */
@RunWith(AndroidJUnit4::class)
class ShareExportInstrumentedTest {

    private val ctx: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun blankBitmap(): Bitmap =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)

    @Test
    fun mediaStoreInsert_setsPendingThenCompletes() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val bmp = blankBitmap()
        val uri = persistShareImage(ctx, bmp, System.currentTimeMillis(), 0)
        assertNotNull("MediaStore 写入应返回 content URI", uri)
        val parsed = Uri.parse(uri)
        assertTrue(parsed.scheme == "content")

        val resolver = ctx.contentResolver
        val proj = arrayOf(
            MediaStore.Images.Media.IS_PENDING,
            MediaStore.Images.Media.DISPLAY_NAME,
        )
        val cursor = resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            proj,
            "${MediaStore.Images.Media._ID} = ?",
            arrayOf(ContentUris.parseId(parsed).toString()),
            null,
        )
        assertNotNull(cursor)
        cursor!!.use { c ->
            assertTrue("插入的分享图应可查询到", c.moveToFirst())
            val pending = c.getInt(0)
            assertEquals("写完后 IS_PENDING 应回写 0", 0, pending)
        }
        // 清理测试残留。
        resolver.delete(parsed, null, null)
    }

    @Test
    fun fileProviderFallback_emitsContentUri() {
        val bmp = blankBitmap()
        val uri = persistShareImageToCache(ctx, bmp, System.currentTimeMillis(), 1)
        assertNotNull("FileProvider 缓存兜底应返回 URI", uri)
        assertTrue(uri!!.startsWith("content://"))
        assertTrue(uri.contains("${ctx.packageName}.fileprovider"))
    }

    @Test
    fun shareSpecUsesTextPlainWhenNoImage() {
        val textOnly = buildShareSpec("hello focus", null)
        assertEquals(Intent.ACTION_SEND, textOnly.action)
        assertEquals("text/plain", textOnly.mimeType)
        assertNull(textOnly.stream)

        val withImage = buildShareSpec("hello focus", "content://x/y.png")
        assertEquals("image/png", withImage.mimeType)
        assertTrue(withImage.stream != null)
    }

    @Test
    fun storagePermissionBranchesBySdk() {
        // API 29+ 分区存储不再需要旧版存储权限；24–28 需要。
        assertFalse(needsLegacyStoragePermission(34))
        assertTrue(needsLegacyStoragePermission(24))
        assertTrue(usesScopedMediaStore(34))
        assertFalse(usesScopedMediaStore(28))

        assertEquals(ShareImageTarget.MEDIA_STORE, decideShareImageTarget(34, false))
        assertEquals(ShareImageTarget.FILE_PROVIDER_CACHE, decideShareImageTarget(24, false))
        assertEquals(ShareImageTarget.MEDIA_STORE, decideShareImageTarget(24, true))
    }
}

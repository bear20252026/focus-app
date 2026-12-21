package com.focus.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.focus.app.ui.feature.activity.needsLegacyStoragePermission
import com.focus.app.ui.feature.activity.ShareImageTarget
import com.focus.app.ui.feature.activity.decideShareImageTarget

/** R29 P1-01：旧版存储权限门控与落库降级决策纯函数单测。 */
class R29ShareCompatLogicTest {

    @Test fun legacyStoragePermissionOnlyNeededBelowApi29() {
        // API 24–28 需要 WRITE_EXTERNAL_STORAGE 运行期权限。
        assertTrue(needsLegacyStoragePermission(24))
        assertTrue(needsLegacyStoragePermission(25))
        assertTrue(needsLegacyStoragePermission(28))
        // API 29+ 分区存储，不再需要旧版存储权限。
        assertFalse(needsLegacyStoragePermission(29))
        assertFalse(needsLegacyStoragePermission(30))
        assertFalse(needsLegacyStoragePermission(34))
    }

    @Test fun api29PlusAlwaysWritesMediaStoreRegardlessOfPermission() {
        assertEquals(ShareImageTarget.MEDIA_STORE, decideShareImageTarget(29, false))
        assertEquals(ShareImageTarget.MEDIA_STORE, decideShareImageTarget(29, true))
        assertEquals(ShareImageTarget.MEDIA_STORE, decideShareImageTarget(34, false))
    }

    @Test fun legacyApiWritesMediaStoreWhenPermissionGranted() {
        assertEquals(ShareImageTarget.MEDIA_STORE, decideShareImageTarget(24, true))
        assertEquals(ShareImageTarget.MEDIA_STORE, decideShareImageTarget(28, true))
    }

    @Test fun legacyApiFallsBackToFileProviderCacheWhenPermissionDenied() {
        assertEquals(ShareImageTarget.FILE_PROVIDER_CACHE, decideShareImageTarget(24, false))
        assertEquals(ShareImageTarget.FILE_PROVIDER_CACHE, decideShareImageTarget(25, false))
        assertEquals(ShareImageTarget.FILE_PROVIDER_CACHE, decideShareImageTarget(28, false))
    }
}

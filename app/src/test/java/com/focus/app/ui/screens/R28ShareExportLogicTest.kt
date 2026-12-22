package com.focus.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.focus.app.ui.feature.activity.shareCardSpecFor
import com.focus.app.ui.feature.activity.shareImageDisplayName
import com.focus.app.ui.feature.activity.isShareImageName
import com.focus.app.ui.feature.activity.shareImageDeleteIndices
import com.focus.app.ui.feature.activity.usesScopedMediaStore
import com.focus.app.ui.feature.activity.SHARE_SELECTION
import com.focus.app.ui.feature.activity.SHARE_SELECTION_ARG
import com.focus.app.ui.feature.activity.SHARE_RELATIVE_PATH

/** R28 分享导出纯逻辑单测：命名 / LIKE selection / 保留最新 12 张 / API 29 门控 / 四页规格。 */
class R28ShareExportLogicTest {
    @Test fun displayNameCarriesPageNumberAndPngSuffix() {
        assertEquals("focus-share-p1-1000.png", shareImageDisplayName(0, 1000L))
        assertEquals("focus-share-p2-1000.png", shareImageDisplayName(1, 1000L))
        assertEquals("focus-share-p3-1000.png", shareImageDisplayName(2, 1000L))
        assertEquals("focus-share-p4-1000.png", shareImageDisplayName(3, 1000L))
    }

    @Test fun selectionFiltersByDisplayNameLikePrefix() {
        assertEquals("_display_name LIKE ?", SHARE_SELECTION)
        assertEquals("focus-share-%", SHARE_SELECTION_ARG)
    }

    @Test fun shareNamePrefixCheck() {
        assertTrue(isShareImageName("focus-share-p1-123.png"))
        assertFalse(isShareImageName("IMG_0001.jpg"))
        assertFalse(isShareImageName(null))
    }

    @Test fun keepsNewestTwelveAndDeletesOlderShareImages() {
        // DATE_ADDED DESC 顺序：前 12 张保留，后面的分享图删除；非分享图既不计数也不删除。
        val names = (0 until 15).map { "focus-share-p1-${100 - it}.png" }
        assertEquals(listOf(12, 13, 14), shareImageDeleteIndices(names))
    }

    @Test fun nonShareImagesDoNotConsumeQuota() {
        val names = listOf(
            "focus-share-a.png", "IMG_1.jpg", "focus-share-b.png", "screenshot.png",
            "focus-share-c.png", "focus-share-d.png",
        )
        assertEquals(listOf(5), shareImageDeleteIndices(names, max = 3))
    }

    @Test fun fewerThanMaxDeletesNothing() {
        val names = (0 until 12).map { "focus-share-p1-$it.png" }
        assertTrue(shareImageDeleteIndices(names).isEmpty())
        assertTrue(shareImageDeleteIndices(emptyList()).isEmpty())
    }

    @Test fun linkedListStyleDuplicatesAreCountedPerRow() {
        // 同前缀不同页同样计入配额，仅保留最新 max 条记录。
        val names = List(4) { "focus-share-p${it + 1}-1.png" } + List(2) { "focus-share-p1-${it}.png" }
        assertEquals(listOf(4, 5), shareImageDeleteIndices(names, max = 4))
    }

    @Test fun scopedMediaStoreColumnsGateOnApi29() {
        assertFalse(usesScopedMediaStore(24))
        assertFalse(usesScopedMediaStore(28))
        assertTrue(usesScopedMediaStore(29))
        assertTrue(usesScopedMediaStore(36))
        assertEquals("Pictures/FocusApp", SHARE_RELATIVE_PATH)
    }

    @Test fun fourPagesKeepDistinctSpecAndPageIndexes() {
        val specs = (0 until 4).map {
            shareCardSpecFor(it, "2026年12月17日", 2, 50, 4, 2026, 12, 10, 120)
        }
        assertEquals(listOf(0, 1, 2, 3), specs.map { it.page })
        assertEquals(4, specs.map { it.kind }.toSet().size)
        assertEquals(4, specs.toSet().size)
        assertNotEquals(specs[0], specs[3])
    }
}
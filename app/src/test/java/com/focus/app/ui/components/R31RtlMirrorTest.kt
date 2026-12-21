package com.focus.app.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R31 #9：RTL 方向性图标镜像回归。
 *
 * 锁定需要随布局方向镜像的图标集合（对应 res/drawable 下 `autoMirrored="true"` 的矢量图）：
 * 上一页 / 下一页 / 上一曲 / 下一曲；非方向性图标（如对勾、加号）不纳入镜像集合。
 */
class R31RtlMirrorTest {

    @Test
    fun directionalChevronsAreMarkedMirrored() {
        assertTrue(GlyphRes.isRtlMirroredGlyph("Prev"))
        assertTrue(GlyphRes.isRtlMirroredGlyph("Next"))
        assertTrue(GlyphRes.isRtlMirroredGlyph("SkipPrev"))
        assertTrue(GlyphRes.isRtlMirroredGlyph("SkipNext"))
    }

    @Test
    fun neutralIconsAreNotMirrored() {
        assertFalse(GlyphRes.isRtlMirroredGlyph("Check"))
        assertFalse(GlyphRes.isRtlMirroredGlyph("Plus"))
        assertFalse(GlyphRes.isRtlMirroredGlyph("Star"))
    }

    @Test
    fun mirroredSetMatchesRegisteredGlyphNames() {
        GlyphRes.rtlMirroredGlyphs.forEach { name ->
            assertTrue("镜像集合中的 $name 必须已注册到 GlyphRes.map", GlyphRes.map.containsKey(name))
        }
    }
}

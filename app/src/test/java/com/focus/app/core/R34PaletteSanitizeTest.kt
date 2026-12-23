package com.focus.app.core

import com.focus.app.ui.theme.AccentColors
import com.focus.app.ui.theme.Palette
import com.focus.app.ui.theme.parseHexRgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** R34：损坏 / 历史 accentHex 不得让 Palette.of 的 substring 崩溃，一律回退默认蓝。 */
class R34PaletteSanitizeTest {
    @Test
    fun malformedOrShortHex_neverThrows_andFallsBackToDefaultPalette() {
        val default = Palette.of("#55A5F8")
        val bad = listOf("", "#", "abc", "#GGGGGG", "12345", "#1234567", "#12", "zzzzzz", "  ", "#FFFFFFFF")
        bad.forEach { raw ->
            val p = Palette.of(raw)
            assertEquals("malformed=$raw 应回退默认蓝", default.accent, p.accent)
            assertEquals(default.onAccent, p.onAccent)
        }
    }

    @Test
    fun validHex_variants_areAccepted() {
        assertEquals(Triple(0x55, 0xA5, 0xF8), parseHexRgb("#55A5F8"))
        assertEquals(Triple(0x55, 0xA5, 0xF8), parseHexRgb("55a5f8"))
        assertEquals(Triple(0xAA, 0xBB, 0xCC), parseHexRgb("#abc"))
        assertEquals(Triple(0xAA, 0xBB, 0xCC), parseHexRgb("ABC"))
        assertNotNull(parseHexRgb(" #7e17ed "))
        assertNull(parseHexRgb("#12345G"))
        assertNull(parseHexRgb(null))
    }

    @Test
    fun legacyNormalization_rejectsGarbageAndKeepsKnownFixups() {
        assertNull(AccentColors.normalizeLegacyHex("not-a-hex"))
        assertNull(AccentColors.normalizeLegacyHex("#12345"))
        assertEquals("#55A5F8", AccentColors.normalizeLegacyHex("#55a5f8"))
        assertEquals("#55A5F8", AccentColors.normalizeLegacyHex("55A5F8"))
        assertEquals("#1F2430", AccentColors.normalizeLegacyHex("#000000"))
        assertEquals("#DDE1E7", AccentColors.normalizeLegacyHex("#FFFFFF"))
        assertTrue(AccentColors.ONBOARDING_SWATCHES.size == 12)
    }
}

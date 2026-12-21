package com.focus.app.core

import com.focus.app.domain.model.ThemeMode
import com.focus.app.ui.theme.*

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R28 深色模式清理：6 处 UI 层浅色硬编码迁入 ThemeTokens 成对令牌。
 * - light 值保持原硬编码 hex（视觉不变）；
 * - dark 与 light 成对存在、不发白（非纯白、非浅亮）；
 * - resolve 仍按 LIGHT / DARK / AUTO 正确取色。
 */
class R28ThemeTest {

    private data class TokenPair(
        val name: String,
        val light: ThemeTokens.() -> Color,
        val dark: ThemeTokens.() -> Color,
        val lightHex: Color,
        val alphaOnly: Boolean = false,
    )

    private val tokens = listOf(
        TokenPair("addSheetBg", { addSheetBg }, { addSheetBg }, Color(0xFFF3F4F6)),
        TokenPair("previewTagBg", { previewTagBg }, { previewTagBg }, Color(0xFFFFE7D1)),
        TokenPair("weekPillPast", { weekPillPast }, { weekPillPast }, Color(0xD9FFFFFF), alphaOnly = true),
        TokenPair("shareSheetTint", { shareSheetTint }, { shareSheetTint }, Color(0xFFF4F8FF)),
        TokenPair("sheetHandle", { sheetHandle }, { sheetHandle }, Color(0xFFDDE1E7)),
        TokenPair("actCompareTrack", { actCompareTrack }, { actCompareTrack }, Color(0xFFDDE3EA)),
    )

    @Test fun lightTokensKeepOriginalHardcodedHex() {
        val light = ThemeTokens.light()
        tokens.forEach { t ->
            assertEquals("light ${t.name}", t.lightHex, t.light(light))
        }
    }

    @Test fun darkTokensArePairedAndNotWhite() {
        val light = ThemeTokens.light()
        val dark = ThemeTokens.dark()
        tokens.forEach { t ->
            val lv = t.light(light)
            val dv = t.dark(dark)
            // 成对存在：深/浅两套都取得到值，且暗色不是浅色原值的简单复制
            assertNotEquals("${t.name} dark != light", lv, dv)
            // 深色模式下不发白：既不是纯白；实心令牌也不能是高亮度浅灰（半透明叠加色跳过亮度判定）
            assertNotEquals("${t.name} dark not pure white", Color.White, dv)
            if (!t.alphaOnly) {
                assertTrue("${t.name} dark not light-gray (lum=${dv.luminance()})", dv.luminance() < 0.6f)
            }
        }
    }

    @Test fun resolvePicksLightOrDarkTokens() {
        val light = ThemeTokens.light().resolve(ThemeMode.LIGHT, true)
        val dark = ThemeTokens.light().resolve(ThemeMode.DARK, false)
        val autoDark = ThemeTokens.light().resolve(ThemeMode.AUTO, true)
        val autoLight = ThemeTokens.light().resolve(ThemeMode.AUTO, false)

        tokens.forEach { t ->
            assertEquals("light ${t.name}", t.light(ThemeTokens.light()), t.light(light))
            assertEquals("dark ${t.name}", t.dark(ThemeTokens.dark()), t.dark(dark))
            assertEquals("auto dark ${t.name}", t.dark(ThemeTokens.dark()), t.dark(autoDark))
            assertEquals("auto light ${t.name}", t.light(ThemeTokens.light()), t.light(autoLight))
        }
        assertTrue(dark.dark)
        assertTrue(autoDark.dark)
        assertTrue(!autoLight.dark)
    }

    @Test fun darkSolidSurfacesAreDark() {
        val dark = ThemeTokens.dark()
        // 底板 / 玻璃罩 / 轨道类实心暗色令牌不应偏亮
        assertTrue(dark.addSheetBg.luminance() < 0.2f)
        assertTrue(dark.shareSheetTint.luminance() < 0.2f)
        assertTrue(dark.actCompareTrack.luminance() < 0.25f)
        assertTrue(dark.sheetHandle.luminance() < 0.25f)
    }
}

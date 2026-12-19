package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30 C 线回归：调色板单一来源。
 * - Onboarding / 设置页精选 12 色全部来自 [AccentColors.ALL]，按 hex 对位，不按旧索引；
 * - 默认色索引与设置仓库默认值对齐；
 * - 旧裸黑 / 裸白显式迁移到可见石墨 / 银灰；#EC6865 恢复。
 */
class R30PaletteTest {

    @Test
    fun onboardingSwatches_allResolvedFromAllAndStableIndex() {
        val swatches = AccentColors.ONBOARDING_SWATCHES
        assertEquals(12, swatches.size)
        swatches.forEach { color ->
            val index = AccentColors.ofHex(color.hex)
            assertTrue("hex ${color.hex} 必须在全量表内", index >= 0)
            assertEquals("hex 与索引双向对位", color.hex, AccentColors.ALL[index].hex)
        }
    }

    @Test
    fun defaultTheme_matchesSettingsRepositoryDefault() {
        assertEquals("#55A5F8", AccentColors.DEFAULT.hex)
        assertEquals(3, AccentColors.ofHex(AccentColors.DEFAULT.hex))
        val repo = SettingsRepository(MemoryStore())
        assertEquals(3, repo.themeIndex)
        assertEquals(AccentColors.DEFAULT.hex, AccentColors.ALL[repo.themeIndex].hex)
    }

    @Test
    fun legacyBlackWhite_migrateToVisibleNeutrals() {
        assertEquals("#1F2430", AccentColors.normalizeLegacyHex("#000000"))
        assertEquals("#DDE1E7", AccentColors.normalizeLegacyHex("#FFFFFF"))
        // 旧存储裸白 → 新表银灰；旧存储裸黑 → 新表石墨。
        val white = MemoryStore().apply { putString("themeHex", "#FFFFFF") }
        val black = MemoryStore().apply { putString("themeHex", "#000000") }
        assertEquals("#DDE1E7", AccentColors.ALL[SettingsRepository(white).themeIndex].hex)
        assertEquals("#1F2430", AccentColors.ALL[SettingsRepository(black).themeIndex].hex)
    }

    @Test
    fun legacyRed_restoredInAll() {
        assertTrue(AccentColors.ALL.any { it.hex == "#EC6865" })
        val idx = AccentColors.ofHex("#EC6865")
        assertEquals("#EC6865", AccentColors.ALL[idx].hex)
    }

    @Test
    fun noPureBlackOrWhiteInPalette() {
        assertFalse(AccentColors.ALL.any { it.hex == "#000000" })
        assertFalse(AccentColors.ALL.any { it.hex == "#FFFFFF" })
    }
}

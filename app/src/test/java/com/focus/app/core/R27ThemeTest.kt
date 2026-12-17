package com.focus.app.core

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class R27ThemeTest {
    @Test fun modeResolvesOrthogonallyToAccent() {
        val blue = AccentColors.ALL[AccentColors.ofHex("#55A5F8")].palette
        val purple = AccentColors.ALL[AccentColors.ofHex("#7E17ED")].palette
        val light = ThemeTokens.light().resolve(ThemeMode.LIGHT, true)
        val dark = ThemeTokens.light().resolve(ThemeMode.DARK, false)
        assertFalse(light.dark)
        assertTrue(dark.dark)
        assertEquals(Color(0xFFF7F7FA), light.bg)
        assertEquals(Color(0xFF1E1E1E), dark.bg)
        assertEquals(Color(0xFF242424), dark.card)
        assertEquals(Color(0xFFF2F2F4), dark.ink)
        // 自动模式跟随系统
        assertTrue(ThemeTokens.light().resolve(ThemeMode.AUTO, true).dark)
        assertFalse(ThemeTokens.light().resolve(ThemeMode.AUTO, false).dark)
        assertTrue(ThemeMode.DARK.isDark(false))
        assertFalse(ThemeMode.LIGHT.isDark(true))
        // 同一个 mode 下 accent 独立变化，不影响 mode 判定
        assertNotEquals(blue.accent, purple.accent)
        assertEquals(blue.accent, AccentColors.ALL[3].palette.accent)
        assertEquals(purple.accent, AccentColors.ALL[4].palette.accent)
    }

    @Test fun accentGridCountsAndGroups() {
        assertEquals(3, AccentColors.ALL.count { it.group == AccentGroup.SEASONAL })
        assertEquals(9, AccentColors.ALL.count { it.group == AccentGroup.DEFAULT })
        assertEquals(7, AccentColors.ALL.count { it.group == AccentGroup.SOFT })
        assertEquals(19, AccentColors.ALL.size)
        // 默认组含黑白单色
        assertTrue(AccentColors.ALL.any { it.group == AccentGroup.DEFAULT && it.hex == "#000000" })
        assertTrue(AccentColors.ALL.any { it.group == AccentGroup.DEFAULT && it.hex == "#FFFFFF" })
        assertEquals(AccentColors.ofHex("#55a5f8"), AccentColors.ofHex("#55A5F8"))
    }

    @Test fun themeModeAndAccentPersistAcrossRestart() {
        val store = MemoryStore()
        val repo = SettingsRepository(store)
        repo.setTheme(AccentColors.ofHex("#7E17ED"))
        repo.setThemeMode(ThemeMode.DARK)
        repo.setPreventSleep(true)
        val reopened = SettingsRepository(store)
        assertEquals("#7E17ED", AccentColors.ALL[reopened.themeIndex].hex)
        assertEquals(ThemeMode.DARK, reopened.themeMode)
        assertTrue(reopened.preventSleep)
        // 旧版本仅存 theme 索引（0=蓝）时的迁移
        val legacy = MemoryStore()
        legacy.putInt("theme", 1)
        assertEquals("#7E17ED", AccentColors.ALL[SettingsRepository(legacy).themeIndex].hex)
    }
}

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
        assertEquals(Color(0xFFF2F2F7), light.bg)
        assertEquals(Color(0xFF000000), dark.bg)
        assertEquals(Color(0xFF1C1C1E), dark.card)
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
        assertEquals(10, AccentColors.ALL.count { it.group == AccentGroup.DEFAULT })
        assertEquals(7, AccentColors.ALL.count { it.group == AccentGroup.SOFT })
        assertEquals(20, AccentColors.ALL.size)
        // 裸黑 / 裸白已替换为可见石墨 / 银灰中性色；#EC6865 已恢复。
        assertFalse(AccentColors.ALL.any { it.hex == "#000000" })
        assertFalse(AccentColors.ALL.any { it.hex == "#FFFFFF" })
        assertTrue(AccentColors.ALL.any { it.hex == "#1F2430" })
        assertTrue(AccentColors.ALL.any { it.hex == "#DDE1E7" })
        assertTrue(AccentColors.ALL.any { it.hex == "#EC6865" })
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
        // 旧版本仅存 theme 索引（0=蓝）时的迁移；旧索引 1 仍对位 #7E17ED。
        val legacy = MemoryStore()
        legacy.putInt("theme", 1)
        assertEquals("#7E17ED", AccentColors.ALL[SettingsRepository(legacy).themeIndex].hex)
    }

    @Test fun setThemeByHexAndColor_persistAndMatchPalette() {
        val store = MemoryStore()
        val repo = SettingsRepository(store)
        repo.setTheme("#EC6865")
        assertEquals("#EC6865", AccentColors.ALL[repo.themeIndex].hex)
        repo.setTheme(AccentColors.forHex("#55A5F8"))
        assertEquals("#55A5F8", AccentColors.ALL[repo.themeIndex].hex)
        // 未知 hex 回退默认蓝，不越界。
        repo.setTheme("#NOTACOLOR")
        assertEquals(3, repo.themeIndex)
    }
}

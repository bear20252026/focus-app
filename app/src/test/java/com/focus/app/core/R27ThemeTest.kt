package com.focus.app.core

import com.focus.app.domain.model.ThemeMode
import com.focus.app.ui.theme.*

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class R27ThemeTest {
    @Test fun modeResolvesOrthogonallyToAccent() {
        val blue = AccentColors.ALL[AccentColors.ofHex("#55A5F8")].palette(dark = false)
        val purple = AccentColors.ALL[AccentColors.ofHex("#7E17ED")].palette(dark = false)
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
        assertEquals(blue.accent, AccentColors.ALL[3].palette(dark = false).accent)
        assertEquals(purple.accent, AccentColors.ALL[4].palette(dark = false).accent)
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

    @Test fun themeModeAndAccentHeldInMemory() = kotlinx.coroutines.runBlocking {
        val repo = com.focus.app.domain.repository.FakeSettingsRepository()
        repo.updateAccentHex(AccentColors.ALL[AccentColors.ofHex("#7E17ED")].hex)
        repo.updateThemeMode(ThemeMode.DARK)
        repo.updatePreventSleep(true)
        val s = repo.settings.value
        assertEquals("#7E17ED", AccentColors.ALL[AccentColors.ofHex(s.accentHex)].hex)
        assertEquals(ThemeMode.DARK, s.themeMode)
        assertTrue(s.preventSleep)
    }

    @Test fun setThemeByHexAndColor_matchPalette() = kotlinx.coroutines.runBlocking {
        val repo = com.focus.app.domain.repository.FakeSettingsRepository()
        repo.updateAccentHex(AccentColors.forHex("#EC6865").hex)
        assertEquals("#EC6865", AccentColors.ALL[AccentColors.ofHex(repo.settings.value.accentHex)].hex)
        repo.updateAccentHex(AccentColors.forHex("#55A5F8").hex)
        assertEquals("#55A5F8", AccentColors.ALL[AccentColors.ofHex(repo.settings.value.accentHex)].hex)
        // 未知 hex 回退默认色，不越界。
        repo.updateAccentHex(AccentColors.forHex("#NOTACOLOR").hex)
        assertEquals(AccentColors.ofHex(AccentColors.DEFAULT.hex), AccentColors.ofHex(repo.settings.value.accentHex))
        assertEquals(3, AccentColors.ofHex(AccentColors.DEFAULT.hex))
    }
}

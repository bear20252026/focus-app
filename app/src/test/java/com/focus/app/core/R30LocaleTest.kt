package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30-P0 issue #6 回归：Lang.SYSTEM 在中文设备按中文判定；默认语言与设置仓一致；
 * 计时 / 日期数字格式化走 Locale.ROOT。
 */
class R30LocaleTest {

    @Test
    fun systemLanguageIsTreatedAsChineseOnZhDevices() {
        assertTrue(LocaleHelper.isZh(Lang.SYSTEM, "zh"))
        assertTrue(LocaleHelper.isZh(Lang.SYSTEM, "zh-CN"))
        assertFalse(LocaleHelper.isZh(Lang.SYSTEM, "en"))
        assertTrue(LocaleHelper.isZh(Lang.ZH, "en"))
        assertFalse(LocaleHelper.isZh(Lang.EN, "zh"))
    }

    @Test
    fun defaultLangMatchesSettingsRepository() {
        val st = AppState(MemoryStore(), FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(Lang.SYSTEM, st.lang)
    }

    @Test
    fun clockFormatUsesRootLocaleDigits() {
        assertEquals("25:00", Repo.formatClock(1500))
        assertEquals("00:07", Repo.formatClock(7))
    }
}

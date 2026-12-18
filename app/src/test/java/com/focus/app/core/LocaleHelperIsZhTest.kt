package com.focus.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** B-22：SYSTEM 语言先解析系统实际语言再判中/英（注入系统语言代码，纯 JVM）。 */
class LocaleHelperIsZhTest {

    @Test
    fun explicitLanguagesAreFixed() {
        assertTrue(LocaleHelper.isZh(Lang.ZH, "en"))
        assertFalse(LocaleHelper.isZh(Lang.EN, "zh"))
    }

    @Test
    fun systemLanguageResolvedBeforeJudging() {
        assertTrue(LocaleHelper.isZh(Lang.SYSTEM, "zh"))
        assertTrue(LocaleHelper.isZh(Lang.SYSTEM, "zh-CN"))
        assertFalse(LocaleHelper.isZh(Lang.SYSTEM, "en"))
        assertFalse(LocaleHelper.isZh(Lang.SYSTEM, "ja"))
    }
}

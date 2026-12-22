package com.focus.app.ui.screens

import com.focus.app.ui.feature.activity.PeriodCardKeys
import com.focus.app.ui.feature.onboarding.onbNextEnabled
import com.focus.app.domain.model.Lang
import com.focus.app.core.LocaleHelper
import com.focus.app.core.TEST_ZONE
import com.focus.app.core.epoch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30 P1 polish / a11y 回归：
 * - 英文日期走 idiomatic `MMM d, yyyy`（不再 `2026/12/18` 斜杠口径）；
 * - 活动页按天 / 累计卡片归类口径；
 * - 引导步门禁口径保持不变。
 */
class R30PolishA11yTest {

    @Test
    fun enDateIsIdiomaticAndNoSlash() {
        val ms = epoch("2026-12-18T10:00:00")
        val en = LocaleHelper.yearMonthDay(Lang.EN, ms, TEST_ZONE)
        assertEquals("Dec 18, 2026", en)
        assertFalse("英文日期不使用斜杠分段", en.contains("/"))
    }

    @Test
    fun zhDateFollowsCjkPattern() {
        val ms = epoch("2026-12-18T10:00:00")
        val zh = LocaleHelper.yearMonthDay(Lang.ZH, ms, TEST_ZONE)
        assertTrue(zh.contains("2026"))
        assertTrue(zh.contains("12"))
        assertTrue(zh.contains("18"))
    }

    @Test
    fun periodCardsAreOnlyRecentAndTask() {
        assertEquals(setOf("recent", "task"), PeriodCardKeys)
        listOf("goal", "summary", "timeline", "week", "slots", "focusTime").forEach {
            assertFalse("$it 属于按天组", PeriodCardKeys.contains(it))
        }
    }

    @Test
    fun onboardingGatePreserved() {
        assertFalse(onbNextEnabled(null))
        assertTrue(onbNextEnabled(0))
        assertTrue(onbNextEnabled(1))
        assertTrue(onbNextEnabled(2))
    }
}

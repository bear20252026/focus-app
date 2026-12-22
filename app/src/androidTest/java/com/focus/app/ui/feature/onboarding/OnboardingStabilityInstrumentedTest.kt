package com.focus.app.ui.feature.onboarding

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focus.app.MainActivity
import com.focus.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingStabilityInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun colorSwatch_10000Switches_doesNotCrash() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val desc = ctx.getString(R.string.onb_color_desc)
        composeRule.waitForIdle()
        val count = composeRule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().size
        assertEquals("引导页应有 12 枚色板", 12, count)
        repeat(10_000) { i ->
            composeRule.onAllNodesWithContentDescription(desc)[i % count].performClick()
            if (i % 500 == 0) {
                composeRule.activityRule.scenario.onActivity { assertFalse("Activity 不应在切换色板时结束", it.isFinishing) }
            }
        }
        composeRule.waitForIdle()
        composeRule.activityRule.scenario.onActivity { assertFalse("Activity 不应在 10000 次切换后结束", it.isFinishing) }
    }
}

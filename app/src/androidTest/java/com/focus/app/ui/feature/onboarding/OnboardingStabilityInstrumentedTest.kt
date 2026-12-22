package com.focus.app.ui.feature.onboarding

import android.content.Context
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focus.app.FocusApplication
import com.focus.app.MainActivity
import com.focus.app.R
import com.focus.app.domain.model.FocusSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingStabilityInstrumentedTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun resetOnboarding() {
        val app = ApplicationProvider.getApplicationContext<FocusApplication>()
        runBlocking {
            app.container.settingsDataStore.update {
                it.copy(
                    onboarded = false,
                    accentHex = FocusSettings.DEFAULT_ACCENT_HEX,
                    appIcon = 0,
                )
            }
        }
    }

    @Test
    fun colorSwatch_10000Switches_doesNotCrash() {
        resetOnboarding()
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val desc = ctx.getString(R.string.onb_color_desc)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitForIdle()
            val nodes = composeRule.onAllNodesWithContentDescription(desc)
            val count = nodes.fetchSemanticsNodes().size
            assertEquals("引导页应有 12 枚色板", 12, count)
            repeat(10_000) { i ->
                composeRule.onAllNodesWithContentDescription(desc)[i % count].performClick()
                if (i % 500 == 0) {
                    scenario.onActivity { assertFalse("Activity 不应在切换色板时结束", it.isFinishing) }
                }
            }
            composeRule.waitForIdle()
            scenario.onActivity { assertFalse("Activity 不应在 10000 次切换后结束", it.isFinishing) }
        }
    }
}

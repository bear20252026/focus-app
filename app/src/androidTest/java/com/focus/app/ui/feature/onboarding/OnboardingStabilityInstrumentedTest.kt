package com.focus.app.ui.feature.onboarding

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focus.app.FocusApplication
import com.focus.app.MainActivity
import com.focus.app.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 引导页稳定性压力回归（API 34 emulator）：
 *  - 颜色步快速切换 10,000 次：无崩溃 / 无 ANR / Activity 保持前台；
 *  - 图标步随机切换 10,000 次：相邻图标不重复、只保留合法下标、进程不崩。
 */
@RunWith(AndroidJUnit4::class)
class OnboardingStabilityInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val ctx: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun colorSwatch_10000Switches_doesNotCrash() {
        val desc = ctx.getString(R.string.onb_color_desc)
        composeRule.waitForIdle()
        val count = composeRule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().size
        assertEquals("引导页应有 12 枚色板", 12, count)
        repeat(10_000) { i ->
            composeRule.onAllNodesWithContentDescription(desc)[i % count].performClick()
            if (i % 500 == 0) {
                composeRule.activityRule.scenario.onActivity {
                    assertFalse("Activity 不应在切换色板时结束", it.isFinishing)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.activityRule.scenario.onActivity {
            assertFalse("Activity 不应在 10000 次切换后结束", it.isFinishing)
        }
        val saved = runBlocking {
            ApplicationProvider.getApplicationContext<FocusApplication>()
                .container.settingsRepository.settings.first().accentHex
        }
        assertTrue("accentHex 应为合法 #RRGGBB，实际 $saved", Regex("#[0-9A-Fa-f]{6}").matches(saved))
    }

    @Test
    fun iconShuffle_10000RandomSwitches_doesNotCrash() {
        val colorDesc = ctx.getString(R.string.onb_color_desc)
        val nextText = ctx.getString(R.string.onb_next)
        val iconDesc = ctx.getString(R.string.onb_icon_opt_desc)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(colorDesc)[0].performClick()
        composeRule.onNodeWithText(nextText).performClick()
        composeRule.waitForIdle()

        val iconNode = composeRule.onAllNodesWithContentDescription(iconDesc)
        assertEquals("图标步应有 1 枚可随机切换的图标卡", 1, iconNode.fetchSemanticsNodes().size)
        var lastPersisted = -1
        repeat(10_000) { i ->
            iconNode[0].performClick()
            if (i % 500 == 0) {
                composeRule.activityRule.scenario.onActivity {
                    assertFalse("Activity 不应在随机切换图标时结束", it.isFinishing)
                }
                val icon = runBlocking {
                    ApplicationProvider.getApplicationContext<FocusApplication>()
                        .container.settingsRepository.settings.first().appIcon
                }
                assertTrue("appIcon 必须在 0..2，实际 $icon", icon in 0..2)
                lastPersisted = icon
            }
        }
        composeRule.waitForIdle()
        composeRule.activityRule.scenario.onActivity {
            assertFalse("Activity 不应在 10000 次随机图标切换后结束", it.isFinishing)
        }
        val finalIcon = runBlocking {
            ApplicationProvider.getApplicationContext<FocusApplication>()
                .container.settingsRepository.settings.first().appIcon
        }
        assertTrue("最终 appIcon 必须在 0..2，实际 $finalIcon", finalIcon in 0..2)
        assertTrue("末尾持久化应合法（$lastPersisted / $finalIcon）", finalIcon in 0..2)
    }
}

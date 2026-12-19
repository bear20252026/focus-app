package com.focus.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 基础无障碍回归（issue #11）：
 *  - 可点击控件必须暴露文本或 contentDescription（icon-only 按钮不得无描述）；
 *  - 主 chrome 触摸目标不小于 48dp。
 *
 * 遍历 Compose 语义树，不依赖坐标；未通过项逐项列出便于定位。
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private data class Node(val label: String, val widthDp: Float, val heightDp: Float)

    @Test
    fun chromeControlsAreDescribedAndReachable() {
        composeRule.onRoot().assertIsDisplayed()
        composeRule.onRoot().printToLog("a11y-root")

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val density = ctx.resources.displayMetrics.density
        val clickable = mutableListOf<Node>()
        collectClickable(composeRule.onRoot().fetchSemanticsNode(), density, clickable)

        val missingDesc = clickable.filter { it.label.isBlank() }
        assertTrue(
            "以下可点击控件缺少文本 / contentDescription: " +
                missingDesc.joinToString { it.label },
            missingDesc.isEmpty(),
        )

        val smallTargets = clickable.filter { it.widthDp < 48f || it.heightDp < 48f }
        assertTrue(
            "以下触摸目标小于 48dp: " +
                smallTargets.joinToString { "${it.label}(${it.widthDp}x${it.heightDp}dp)" },
            smallTargets.isEmpty(),
        )
    }

    private fun collectClickable(
        node: SemanticsNode,
        density: Float,
        out: MutableList<Node>,
    ) {
        if (node.config.contains(SemanticsActions.OnClick)) {
            val text = if (node.config.contains(SemanticsProperties.Text)) {
                node.config[SemanticsProperties.Text].joinToString { it.text }
            } else ""
            val desc = if (node.config.contains(SemanticsProperties.ContentDescription)) {
                node.config[SemanticsProperties.ContentDescription].joinToString { it.text }
            } else ""
            val label = text.ifBlank { desc }
            out.add(
                Node(
                    label = label.ifBlank { node.id.toString() },
                    widthDp = node.size.width / density,
                    heightDp = node.size.height / density,
                ),
            )
        }
        node.children.forEach { collectClickable(it, density, out) }
    }
}

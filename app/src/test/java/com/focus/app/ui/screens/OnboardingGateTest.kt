package com.focus.app.ui.screens

import com.focus.app.ui.feature.onboarding.onbNextEnabled
import com.focus.app.ui.feature.onboarding.randomOtherIcon
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * B-24：引导两步门禁口径统一——颜色步与图标步共用 [onbNextEnabled]：
 * 未主动选择时「下一步」禁用，选中任一项后才启用。纯逻辑，不引 Compose 运行时。
 */
class OnboardingGateTest {

    @Test
    fun nextDisabledUntilChosenForBothSteps() {
        assertFalse(onbNextEnabled(null))
        // 颜色步选中色 / 图标步选中图标，同一门禁函数放行。
        assertTrue(onbNextEnabled(0))
        assertTrue(onbNextEnabled(1))
        assertTrue(onbNextEnabled(2))
    }

    @Test
    fun randomOtherIconNeverRepeatsCurrentAndCoversAllOtherIcons() {
        val random = Random(20261223)
        repeat(30_000) {
            val current = it % 3
            val next = randomOtherIcon(current, random)
            assertTrue("next=$next 必须在 0..2", next in 0..2)
            assertTrue("next=$next 不得与 current=$current 相同", next != current)
        }
        // 每个当前图标在长样本下都应能随机到另外两枚。
        for (current in 0..2) {
            val r = Random(1000 + current)
            val seen = mutableSetOf<Int>()
            repeat(2000) { seen += randomOtherIcon(current, r) }
            assertTrue("从 $current 应能切换出两枚不同图标", seen == (0..2).filter { it != current }.toSet())
        }
        // 越界输入归一化不崩。
        assertTrue(randomOtherIcon(99, random) in 0..2)
        assertTrue(randomOtherIcon(-5, random) in 0..2)
    }
}

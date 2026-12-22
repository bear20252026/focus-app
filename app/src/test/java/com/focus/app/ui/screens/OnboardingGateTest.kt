package com.focus.app.ui.screens

import com.focus.app.ui.feature.onboarding.onbNextEnabled
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}

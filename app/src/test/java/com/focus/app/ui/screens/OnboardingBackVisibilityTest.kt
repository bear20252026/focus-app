package com.focus.app.ui.screens

import com.focus.app.ui.feature.onboarding.onbBackVisible
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WO-1 回归：引导页返回钮可见性（纯逻辑，不依赖 Compose 运行时）。
 *
 * 步骤 0（选色首页步）不显示返回；步骤 1（选图标）、步骤 2（完成态）可回退到上一步。
 * 旧实现 `onboardStep < 2` 会在步骤 0 误显示返回、步骤 2 隐藏返回，与预期相反。
 */
class OnboardingBackVisibilityTest {

    @Test
    fun step0_backHidden() {
        assertFalse(onbBackVisible(0))
    }

    @Test
    fun step1_backVisible() {
        assertTrue(onbBackVisible(1))
    }

    @Test
    fun step2_backVisible() {
        assertTrue(onbBackVisible(2))
    }

    @Test
    fun outOfRange_stepTreatedAsNonZero() {
        // 防御性：负数 / 越界步号不应当被当成首页步而显示返回。
        assertFalse(onbBackVisible(-1))
    }
}

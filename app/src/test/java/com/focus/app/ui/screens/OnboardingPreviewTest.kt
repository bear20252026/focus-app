package com.focus.app.ui.screens

import com.focus.app.R
import com.focus.app.ui.feature.onboarding.onboardingPreviewRes
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * R23 热修：引导页预览位图资源映射与越界归一化断言。
 *
 * 背景：painterResource 不支持 adaptive-icon XML；引导页三枚候选图标必须解析到
 * drawable-nodpi 下的纯位图（ic_onb_1/2/3），不得再回指 mipmap。
 */
class OnboardingPreviewTest {

    @Test
    fun previewResMapsToDrawableBitmaps() {
        assertEquals(R.drawable.ic_onb_1, onboardingPreviewRes(0))
        assertEquals(R.drawable.ic_onb_2, onboardingPreviewRes(1))
        assertEquals(R.drawable.ic_onb_3, onboardingPreviewRes(2))
    }

    @Test
    fun previewResClampsOutOfRange() {
        assertEquals(R.drawable.ic_onb_1, onboardingPreviewRes(-1))
        assertEquals(R.drawable.ic_onb_1, onboardingPreviewRes(Int.MIN_VALUE))
        assertEquals(R.drawable.ic_onb_3, onboardingPreviewRes(3))
        assertEquals(R.drawable.ic_onb_3, onboardingPreviewRes(5))
        assertEquals(R.drawable.ic_onb_3, onboardingPreviewRes(Int.MAX_VALUE))
    }
}

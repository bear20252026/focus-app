package com.focus.app.ui.glass

import androidx.compose.ui.graphics.Color
import com.focus.app.ui.components.HintBarSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 采样缺失兜底（R17 P0-1）锁定：纯 JVM 单测，不依赖 Compose 运行时 / Android Context。
 *
 * 背景：真机上 HintBar 把墨黑实心 base 交给 [GlassSurface]，而采样源为 null / panic 熔断时
 * 身后没有可透内容，深色基底直接画成一整屏黑胶囊。兜底收口见 [glassFallbackBase]：
 * 无采样源时深色基底必须降级为低 alpha 白罩，输出亮度 > 0.8，绝不画黑。
 */
class GlassFallbackTest {

    @Test
    fun darkBase_withoutBackdrop_degradesToLightVeil() {
        val fallback = glassFallbackBase(Color(0xFF000000), Color.White)
        assertTrue(
            "无采样源时深色基底兜底亮度必须 > 0.8，实际=${colorLuminance(fallback)}",
            colorLuminance(fallback) > 0.8f,
        )
    }

    @Test
    fun inkBase_theHintBarColor_degradesToLightVeil() {
        // focusTokens.ink = #000000，与真机黑胶囊同色；锁定它在兜底分支不再是黑色。
        val fallback = glassFallbackBase(Color(0xFF000000), Color.White)
        assertTrue(colorLuminance(fallback) > 0.8f)
    }

    @Test
    fun lightBase_isKeptTranslucentNotOpaque() {
        val fallback = glassFallbackBase(Color(0xFFF7F7FA), Color.White)
        assertTrue("浅色基底兜底 alpha 不得超过 0.26（含 8bit 量化余量）", fallback.alpha <= 0.26f)
        assertTrue(colorLuminance(fallback) > 0.8f)
    }

    @Test
    fun transparentBase_returnsTintVeil() {
        val fallback = glassFallbackBase(Color.Transparent, Color.White)
        assertEquals(Color.White, fallback)
    }

    @Test
    fun hintBar_doesNotFillScreen() {
        // HintBar 布局契约：提示条按内容收缩，不允许撑满整屏（外层无 fillMaxSize）。
        assertFalse("HintBar 不允许 fillMaxSize", HintBarSpec.FILL_SCREEN)
    }
}

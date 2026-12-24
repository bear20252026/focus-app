package com.focus.app.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GlassConfig] 档位 / 采样摘除解析纯函数锁定（纯 JVM 单测，不依赖 Android Bundle / Context）。
 *
 * 防回退约定：
 * - agsl / blur / static（大小写不敏感）解析到对应 [GlassTier]；
 * - auto / 空 / null 解除强制（返回 null）；无法识别的值保持当前值不动；
 * - backdrop `off` 禁用、`on` 恢复；其余保持当前状态。
 */
class GlassConfigParseTest {

    @Test
    fun tier_agslBlurStatic_parseCaseInsensitive() {
        assertEquals(GlassTier.AGSL, GlassConfig.parseTier("agsl", null))
        assertEquals(GlassTier.AGSL, GlassConfig.parseTier("AGSL", null))
        assertEquals(GlassTier.BLUR, GlassConfig.parseTier("blur", null))
        assertEquals(GlassTier.STATIC, GlassConfig.parseTier("static", null))
    }

    @Test
    fun tier_autoBlankLiteralNull_clearsForce() {
        assertNull(GlassConfig.parseTier("auto", GlassTier.AGSL))
        assertNull(GlassConfig.parseTier("", GlassTier.AGSL))
        assertNull(GlassConfig.parseTier("null", GlassTier.AGSL))
    }

    @Test
    fun tier_unknownOrAbsent_keepsCurrent() {
        assertEquals(GlassTier.AGSL, GlassConfig.parseTier("xyz", GlassTier.AGSL))
        assertEquals(GlassTier.BLUR, GlassConfig.parseTier("??", GlassTier.BLUR))
        // 缺省（raw = null）不覆盖既有强制档位。
        assertEquals(GlassTier.AGSL, GlassConfig.parseTier(null, GlassTier.AGSL))
    }

    @Test
    fun backdrop_offOn_parseState() {
        assertTrue(GlassConfig.parseBackdrop("off", false))
        assertFalse(GlassConfig.parseBackdrop("on", true))
    }

    @Test
    fun backdrop_unknown_keepsCurrent() {
        assertTrue(GlassConfig.parseBackdrop("xyz", true))
        assertFalse(GlassConfig.parseBackdrop(null, false))
        assertFalse(GlassConfig.parseBackdrop("", false))
    }

    @Test
    fun systemProperty_tierAndBackdrop_resolveBeforeComposition() {
        // 模拟 MainActivity.onCreate 一次性解析：属性通道直接驱动全局配置。
        System.setProperty(GlassConfig.PROP_TIER_KEY, "static")
        System.setProperty(GlassConfig.PROP_BACKDROP_KEY, "off")
        try {
            assertEquals(GlassTier.STATIC, GlassConfig.applyTierFromSystemProperty())
            assertTrue(GlassConfig.applyBackdropFromSystemProperty())
        } finally {
            System.clearProperty(GlassConfig.PROP_TIER_KEY)
            System.clearProperty(GlassConfig.PROP_BACKDROP_KEY)
            GlassConfig.forceTier = null
            GlassConfig.backdropDisabled = false
        }
    }

    @Test
    fun glassPanicSignature_coversBackdropAndShaderAndRenderEffect() {
        assertTrue(GlassConfig.isGlassPanicSignature("IllegalArgumentException: Corner size in Px must be finite"))
        assertTrue(GlassConfig.isGlassPanicSignature("RuntimeException: AGSL compilation failed"))
        assertTrue(GlassConfig.isGlassPanicSignature("java.lang.RuntimeException: GPU draw failed\n\tat com.kyant.backdrop.effects.BlurKt.draw"))
        assertTrue(GlassConfig.isGlassPanicSignature("RuntimeException: RenderEffect creation failed on Vulkan"))
        assertTrue(GlassConfig.isGlassPanicSignature("java.lang.IllegalStateException: RuntimeShader native crash"))
    }

    @Test
    fun glassPanicSignature_ignoresUnrelatedCrashesInsideGlassSlot() {
        assertFalse(GlassConfig.isGlassPanicSignature("java.lang.NullPointerException at GlassSurface content lambda"))
        assertFalse(GlassConfig.isGlassPanicSignature("java.lang.IllegalStateException: Room database corruption"))
    }
}

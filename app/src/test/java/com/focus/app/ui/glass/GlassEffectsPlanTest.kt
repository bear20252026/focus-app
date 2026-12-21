package com.focus.app.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 玻璃效果计划（档位 → 效果序列）锁定：纯 JVM 单测，不依赖 Compose 运行时 / Android Context。
 *
 * §5.1 管线顺序：背景模糊 → vibrancy 饱和度 → AGSL 凸面透镜 → 后模糊 tint。
 *
 * 防回退约定：
 * - AGSL 档序列必须严格为 [BLUR, VIBRANCY, LENS, COLOR_FILTER]，顺序固定；
 * - BLUR 档序列必须严格为 [BLUR, VIBRANCY, COLOR_FILTER]（无运行时着色器透镜）；
 * - STATIC（<31，无 RenderEffect / 运行时着色器）只含 COLOR_FILTER，不含 BLUR / VIBRANCY / LENS；
 * - 所有档位最后一项必须是 COLOR_FILTER（后模糊 tint 压在 blur / vibrancy / lens 之后）。
 */
class GlassEffectsPlanTest {

    @Test
    fun agslTier_isBlurVibrancyLensColorFilter_inFixedOrder() {
        assertEquals(
            listOf(GlassOp.BLUR, GlassOp.VIBRANCY, GlassOp.LENS, GlassOp.COLOR_FILTER),
            glassOps(GlassTier.AGSL),
        )
    }

    @Test
    fun blurTier_isBlurVibrancyColorFilter_inFixedOrder() {
        assertEquals(
            listOf(GlassOp.BLUR, GlassOp.VIBRANCY, GlassOp.COLOR_FILTER),
            glassOps(GlassTier.BLUR),
        )
        assertFalse("BLUR 档不允许出现 LENS", GlassOp.LENS in glassOps(GlassTier.BLUR))
    }

    @Test
    fun staticTier_containsNoBlurVibrancyLens() {
        val ops = glassOps(GlassTier.STATIC)
        assertFalse("STATIC 档不允许出现 BLUR", GlassOp.BLUR in ops)
        assertFalse("STATIC 档不允许出现 VIBRANCY", GlassOp.VIBRANCY in ops)
        assertFalse("STATIC 档不允许出现 LENS", GlassOp.LENS in ops)
    }

    @Test
    fun staticTier_startsWithColorFilter() {
        val ops = glassOps(GlassTier.STATIC)
        assertTrue(ops.isNotEmpty())
        assertEquals(GlassOp.COLOR_FILTER, ops.first())
    }

    @Test
    fun everyTier_endsWithColorFilter() {
        for (tier in GlassTier.values()) {
            val ops = glassOps(tier)
            assertTrue("档位 $tier 效果序列不能为空", ops.isNotEmpty())
            assertEquals("档位 $tier 最后一项必须是 COLOR_FILTER", GlassOp.COLOR_FILTER, ops.last())
        }
    }

    @Test
    fun blurAndVibrancy_precedeLensAndColorFilter() {
        val ops = glassOps(GlassTier.AGSL)
        assertTrue(ops.indexOf(GlassOp.BLUR) < ops.indexOf(GlassOp.VIBRANCY))
        assertTrue(ops.indexOf(GlassOp.VIBRANCY) < ops.indexOf(GlassOp.LENS))
        assertTrue(ops.indexOf(GlassOp.LENS) < ops.indexOf(GlassOp.COLOR_FILTER))
    }
}

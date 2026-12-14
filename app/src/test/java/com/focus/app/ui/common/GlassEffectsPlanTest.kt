package com.focus.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 玻璃效果计划（档位 → 效果序列）锁定：纯 JVM 单测，不依赖 Compose 运行时 / Android Context。
 *
 * 防回退约定：
 * - AGSL / BLUR 档序列必须严格为 [COLOR_FILTER, BLUR, LENS]，顺序固定；
 * - STATIC（<31，无 RenderEffect / 运行时着色器）不含 BLUR；
 * - 任何档位第一项必须是 COLOR_FILTER（先染色，再模糊 / 折射）。
 */
class GlassEffectsPlanTest {

    @Test
    fun agslTier_isColorFilterBlurLens_inFixedOrder() {
        assertEquals(
            listOf(GlassOp.COLOR_FILTER, GlassOp.BLUR, GlassOp.LENS),
            glassOps(GlassTier.AGSL),
        )
    }

    @Test
    fun blurTier_isColorFilterBlurLens_inFixedOrder() {
        assertEquals(
            listOf(GlassOp.COLOR_FILTER, GlassOp.BLUR, GlassOp.LENS),
            glassOps(GlassTier.BLUR),
        )
    }

    @Test
    fun staticTier_containsNoBlur() {
        val ops = glassOps(GlassTier.STATIC)
        assertFalse("STATIC 档不允许出现 BLUR", GlassOp.BLUR in ops)
    }

    @Test
    fun staticTier_startsWithColorFilter() {
        val ops = glassOps(GlassTier.STATIC)
        assertTrue(ops.isNotEmpty())
        assertEquals(GlassOp.COLOR_FILTER, ops.first())
    }

    @Test
    fun everyTier_startsWithColorFilter() {
        for (tier in GlassTier.values()) {
            val ops = glassOps(tier)
            assertTrue("档位 $tier 效果序列不能为空", ops.isNotEmpty())
            assertEquals("档位 $tier 第一项必须是 COLOR_FILTER", GlassOp.COLOR_FILTER, ops.first())
        }
    }
}

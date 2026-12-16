package com.focus.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R24 液态玻璃「去灰提白」参数口径锁定（纯 JVM 单测，不依赖 Compose 运行时 / Android Context）。
 *
 * 防回退约定：
 * - 各用途档 [GlassRole.whiteAlpha] 必须落在 [VEIL_ALPHA_MIN, VEIL_ALPHA_MAX]（0.65–0.78）；
 * - AGSL / BLUR 档白罩跟随用途档；STATIC 档取 [STATIC_VEIL_ALPHA]；
 * - 按压态在基准上 +[PRESSED_VEIL_BONUS]，结果钳制在区间内、封顶 [VEIL_ALPHA_MAX]；
 * - 采样缺失兜底白罩 [FALLBACK_VEIL_ALPHA] 保持 0.18，不被 R24 提白误抬。
 */
class GlassR24ParamsTest {

    @Test
    fun everyRole_whiteAlpha_isWithinR24VeilRange() {
        for (role in GlassRole.values()) {
            assertTrue(
                "${role.name} whiteAlpha=${role.whiteAlpha} 必须在 0.65–0.78",
                role.whiteAlpha in VEIL_ALPHA_MIN..VEIL_ALPHA_MAX,
            )
        }
    }

    @Test
    fun agslBlur_veilAlpha_followsRole() {
        for (tier in listOf(GlassTier.AGSL, GlassTier.BLUR)) {
            for (role in GlassRole.values()) {
                assertEquals(role.whiteAlpha, glassVeilAlpha(tier, GlassState.Idle, role), 1e-6f)
            }
        }
    }

    @Test
    fun staticTier_veilAlpha_usesStaticVeil() {
        for (role in GlassRole.values()) {
            assertEquals(STATIC_VEIL_ALPHA, glassVeilAlpha(GlassTier.STATIC, GlassState.Idle, role), 1e-6f)
        }
    }

    @Test
    fun pressed_veilAlpha_bonusCappedAtMax() {
        for (role in GlassRole.values()) {
            val v = glassVeilAlpha(GlassTier.AGSL, GlassState.Pressed, role)
            assertTrue("按压 veilAlpha 不得超过 $VEIL_ALPHA_MAX，实际=$v", v <= VEIL_ALPHA_MAX)
            val expected = (role.whiteAlpha + PRESSED_VEIL_BONUS)
                .coerceIn(VEIL_ALPHA_MIN, VEIL_ALPHA_MAX)
            assertEquals(expected, v, 1e-6f)
        }
    }

    @Test
    fun allTiersStates_veilAlphaStayInRange() {
        for (tier in GlassTier.values()) {
            for (state in GlassState.values()) {
                for (role in GlassRole.values()) {
                    val v = glassVeilAlpha(tier, state, role)
                    assertTrue("$tier/$state/$role veilAlpha=$v 越界", v in VEIL_ALPHA_MIN..VEIL_ALPHA_MAX)
                }
            }
        }
    }

    @Test
    fun tabIndicator_veilAlpha_keepsSelectedLabelFromPunchThrough() {
        // 底栏选中片白罩 0.78（区间上界）：压住底层 tab 文字，避免选中片与底字糊在一起。
        assertEquals(0.78f, GlassRole.TabIndicator.whiteAlpha, 1e-6f)
    }

    @Test
    fun fallbackVeilAlpha_keptLowForSamplingMissing() {
        // 采样缺失兜底不走 R24 提白口径，仍是低 alpha 白罩（见 glassFallbackBase）。
        assertEquals(0.18f, FALLBACK_VEIL_ALPHA, 1e-6f)
    }
}

package com.focus.app.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §5.1 液态玻璃光学配方参数锁定（纯 JVM 单测，不依赖 Compose 运行时 / Android Context）。
 *
 * 防回退约定：
 * - 浅色 tint：clear 档（小圆钮 / 选中片）0.14–0.22；bar/capsule 档 0.26–0.32；
 * - 深色 obsidian tint alpha 0.38–0.48；
 * - STATIC 档（API 24–30）兜底罩色：浅色 White α 0.78，深色 #1E1F24 α 0.84；
 * - vibrancy 饱和度增益：浅色 1.45 / 深色 1.35；
 * - 非选中片档位 blur 落在 10–16dp；TabIndicator 无 blur、带透镜与色散开关；
 * - 浅色方向高光 rimHi 0.85、rimLo 0.08；
 * - AGSL / BLUR 档跟随角色配方；STATIC 档取静态配方；按压补偿封顶上界；
 * - 近实心中性 base 被降级为 tint，饱和强调色实心件保留。
 */
class GlassRecipeTest {

    @Test
    fun everyRole_lightTintAlpha_withinClearOrBarRange() {
        for (role in GlassRole.values()) {
            val range = if (role.isClearRole()) {
                TINT_ALPHA_LIGHT_CLEAR_MIN..TINT_ALPHA_LIGHT_CLEAR_MAX
            } else {
                TINT_ALPHA_LIGHT_BAR_MIN..TINT_ALPHA_LIGHT_BAR_MAX
            }
            assertTrue(
                "${role.name} light tint=${role.tintAlphaLight} 必须在 ${range.start}–${range.endInclusive}",
                role.tintAlphaLight in range,
            )
        }
    }

    @Test
    fun everyRole_darkTintAlpha_withinObsidianRange() {
        for (role in GlassRole.values()) {
            assertTrue(
                "${role.name} dark tint=${role.tintAlphaDark} 必须在 0.38–0.48",
                role.tintAlphaDark in TINT_ALPHA_DARK_MIN..TINT_ALPHA_DARK_MAX,
            )
        }
    }

    @Test
    fun vibrancySaturation_matchesLightDarkRecipe() {
        assertEquals(1.45f, VIBRANCY_SATURATION_LIGHT, 1e-6f)
        assertEquals(1.35f, VIBRANCY_SATURATION_DARK, 1e-6f)
    }

    @Test
    fun nonIndicatorRoles_blurWithin10to16dp() {
        for (role in GlassRole.values()) {
            if (role == GlassRole.TabIndicator) continue
            val blur = role.blurDp.value
            assertTrue(
                "${role.name} blur=$blur 必须在 10–16dp",
                blur in 10f..16f,
            )
        }
    }

    @Test
    fun tabIndicator_hasNoBlur_butLensAndChromaticAberration() {
        assertEquals(0.dp, GlassRole.TabIndicator.blurDp)
        assertTrue(GlassRole.TabIndicator.chromaticAberration)
        assertTrue(GlassRole.TabIndicator.lensWidth.value > 0f)
        assertTrue(GlassRole.TabIndicator.lensHeight.value > 0f)
    }

    @Test
    fun lightRim_isDirectionalWithinRanges() {
        for (role in GlassRole.values()) {
            assertTrue(
                "${role.name} rimHi=${role.rimHi} 必须为 0.85",
                role.rimHi in 0.85f..0.85f,
            )
            assertTrue(
                "${role.name} rimLo=${role.rimLo} 必须为 0.08",
                role.rimLo in 0.08f..0.08f,
            )
        }
    }

    @Test
    fun agslBlur_tintAlpha_followsRole() {
        for (tier in listOf(GlassTier.AGSL, GlassTier.BLUR)) {
            for (role in GlassRole.values()) {
                assertEquals(
                    role.tintAlphaLight,
                    glassTintAlpha(tier, GlassState.Idle, role, false),
                    1e-6f,
                )
                assertEquals(
                    role.tintAlphaDark,
                    glassTintAlpha(tier, GlassState.Idle, role, true),
                    1e-6f,
                )
            }
        }
    }

    @Test
    fun staticTier_tintAlpha_usesStaticRecipe() {
        for (role in GlassRole.values()) {
            assertEquals(
                STATIC_TINT_LIGHT,
                glassTintAlpha(GlassTier.STATIC, GlassState.Idle, role, false),
                1e-6f,
            )
            assertEquals(
                STATIC_TINT_DARK,
                glassTintAlpha(GlassTier.STATIC, GlassState.Idle, role, true),
                1e-6f,
            )
        }
    }

    @Test
    fun pressed_tintAlpha_bonusCappedAtMax() {
        for (role in GlassRole.values()) {
            val light = glassTintAlpha(GlassTier.AGSL, GlassState.Pressed, role, false)
            val lightMax = if (role.isClearRole()) TINT_ALPHA_LIGHT_CLEAR_MAX else TINT_ALPHA_LIGHT_BAR_MAX
            assertTrue("浅色按压 tint=$light 不得超过 $lightMax", light <= lightMax)
            val dark = glassTintAlpha(GlassTier.AGSL, GlassState.Pressed, role, true)
            assertTrue("深色按压 tint=$dark 不得超过 $TINT_ALPHA_DARK_MAX", dark <= TINT_ALPHA_DARK_MAX)
        }
    }

    @Test
    fun allTiersStates_tintAlphaStayInThemeRange() {
        for (tier in GlassTier.values()) {
            for (state in GlassState.values()) {
                for (role in GlassRole.values()) {
                    val light = glassTintAlpha(tier, state, role, false)
                    val dark = glassTintAlpha(tier, state, role, true)
                    if (tier == GlassTier.STATIC) {
                        assertEquals(STATIC_TINT_LIGHT, light, 1e-6f)
                        assertEquals(STATIC_TINT_DARK, dark, 1e-6f)
                    } else {
                        val lightRange = if (role.isClearRole()) {
                            TINT_ALPHA_LIGHT_CLEAR_MIN..TINT_ALPHA_LIGHT_CLEAR_MAX
                        } else {
                            TINT_ALPHA_LIGHT_BAR_MIN..TINT_ALPHA_LIGHT_BAR_MAX
                        }
                        assertTrue("$tier/$state/$role 浅色 tint=$light 越界", light in lightRange)
                        assertTrue("$tier/$state/$role 深色 tint=$dark 越界",
                            dark in TINT_ALPHA_DARK_MIN..TINT_ALPHA_DARK_MAX)
                    }
                }
            }
        }
    }

    @Test
    fun opaqueNeutralBase_isDemoted_opaqueAccentKept() {
        assertTrue(glassDemoteBase(Color(0xF2FFFFFF)))
        assertTrue(glassDemoteBase(Color(0xF22A2C30)))
        assertFalse(glassDemoteBase(Color(0xFF54A4F8)))
        assertFalse(glassDemoteBase(Color.Transparent))
    }
}

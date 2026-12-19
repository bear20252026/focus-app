package com.focus.app.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30 液态玻璃光学配方参数锁定（纯 JVM 单测，不依赖 Compose 运行时 / Android Context）。
 *
 * 防回退约定：
 * - 浅色 tint alpha 落在 [TINT_ALPHA_LIGHT_MIN, TINT_ALPHA_LIGHT_MAX]（0.38–0.55）；
 * - 深色 obsidian tint alpha 落在 [TINT_ALPHA_DARK_MIN, TINT_ALPHA_DARK_MAX]（0.50–0.64）；
 * - 非选中片档位 blur 落在 10–16dp；TabIndicator 无 blur、带透镜与色散开关；
 * - 浅色方向高光 rimHi 0.75–0.90、rimLo 0.25–0.35；
 * - AGSL / BLUR 档跟随角色配方；STATIC 档取静态配方；按压补偿封顶上界；
 * - 近实心中性 base 被降级为 tint，饱和强调色实心件保留。
 */
class GlassRecipeTest {

    @Test
    fun everyRole_lightTintAlpha_withinClearRegularRange() {
        for (role in GlassRole.values()) {
            assertTrue(
                "${role.name} light tint=${role.tintAlphaLight} 必须在 0.38–0.55",
                role.tintAlphaLight in TINT_ALPHA_LIGHT_MIN..TINT_ALPHA_LIGHT_MAX,
            )
        }
    }

    @Test
    fun everyRole_darkTintAlpha_withinObsidianRange() {
        for (role in GlassRole.values()) {
            assertTrue(
                "${role.name} dark tint=${role.tintAlphaDark} 必须在 0.50–0.64",
                role.tintAlphaDark in TINT_ALPHA_DARK_MIN..TINT_ALPHA_DARK_MAX,
            )
        }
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
                "${role.name} rimHi=${role.rimHi} 必须在 0.75–0.90",
                role.rimHi in 0.75f..0.90f,
            )
            assertTrue(
                "${role.name} rimLo=${role.rimLo} 必须在 0.25–0.35",
                role.rimLo in 0.25f..0.35f,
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
            assertTrue("浅色按压 tint=$light 不得超过 $TINT_ALPHA_LIGHT_MAX", light <= TINT_ALPHA_LIGHT_MAX)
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
                    assertTrue("$tier/$state/$role 浅色 tint=$light 越界",
                        light in TINT_ALPHA_LIGHT_MIN..TINT_ALPHA_LIGHT_MAX)
                    assertTrue("$tier/$state/$role 深色 tint=$dark 越界",
                        dark in TINT_ALPHA_DARK_MIN..TINT_ALPHA_DARK_MAX)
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

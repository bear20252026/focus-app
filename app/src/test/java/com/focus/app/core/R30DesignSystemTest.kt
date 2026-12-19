package com.focus.app.core

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30 issue #10 设计系统回归（纯 JVM 单测，不依赖 Compose 渲染 / Android Context）。
 *
 * 覆盖：
 * - 明 / 暗色快照为不可变值，互不污染；
 * - 玻璃派生令牌按明暗匹配 R30 E1 光学配方数值；
 * - [ThemeTokens.resolve] 按 mode 解析，不依赖预分配的 light() 接收者；
 * - 深色强调板 mid/ring/light 混向暗卡 #1C1C1E；
 * - 离屏分享卡按自身入参解析令牌，与宿主快照隔离；
 * - 尺寸 / 动效快照从静态常量聚合。
 */
class R30DesignSystemTest {

    @Test
    fun lightAndDarkColorSnapshots_areIndependent() {
        val light = ThemeTokens.light().toFocusColors()
        val dark = ThemeTokens.dark().toFocusColors()

        // 两套快照字段一一对应，且明暗关键表面色不同。
        assertNotEquals(light.bg, dark.bg)
        assertNotEquals(light.card, dark.card)
        assertNotEquals(light.ink, dark.ink)
        assertTrue("明色底板为浅白", light.bg.luminance() > 0.9f)
        assertTrue("暗色底板为近黑", dark.bg.luminance() < 0.1f)

        // 不可变：构造暗色快照不回写明色快照（数据类无共享可变状态）。
        assertEquals(Color(0xFFF2F2F7), light.bg)
        assertEquals(Color(0xFF000000), dark.bg)
    }

    @Test
    fun glassRecipe_lightAndDark_matchE1Numbers() {
        val light = FocusGlassTokens.from(dark = false)
        val dark = FocusGlassTokens.from(dark = true)

        assertFalse(light.dark)
        assertTrue(dark.dark)
        assertEquals(Color.White, light.tint)
        assertEquals(Color(0xFF1C1C1E), dark.tint)
        // 描边高光 / 接触阴影 alpha：浅 0.85/0.10，深 0.20/0.13。
        assertEquals(0.85f, light.rimAlpha, 1e-6f)
        assertEquals(0.20f, dark.rimAlpha, 1e-6f)
        assertEquals(0.10f, light.shadowAlpha, 1e-6f)
        assertEquals(0.13f, dark.shadowAlpha, 1e-6f)
        assertNotEquals(light.navInactive, dark.navInactive)
        assertNotEquals(light.pulseOverlay, dark.pulseOverlay)
        // 静态半径 / 偏移 / 阴影色两端一致。
        assertEquals(light.shadowRadius, dark.shadowRadius)
        assertEquals(light.shadowY, dark.shadowY)
        assertEquals(Color.Black, dark.shadow)
    }

    @Test
    fun resolve_picksModeWithoutPreAllocation() {
        val light = ThemeTokens.light().resolve(ThemeMode.LIGHT, systemDark = true)
        val dark = ThemeTokens.light().resolve(ThemeMode.DARK, systemDark = false)
        val autoDark = ThemeTokens.light().resolve(ThemeMode.AUTO, systemDark = true)
        val autoLight = ThemeTokens.light().resolve(ThemeMode.AUTO, systemDark = false)

        assertFalse(light.dark)
        assertTrue(dark.dark)
        assertTrue(autoDark.dark)
        assertFalse(autoLight.dark)
        assertEquals(Color(0xFFF2F2F7), light.bg)
        assertEquals(Color(0xFF000000), dark.bg)
        assertEquals(dark.bg, autoDark.bg)
        assertEquals(light.bg, autoLight.bg)
    }

    @Test
    fun darkAccentPalette_mixesMidRingLightTowardDarkCard() {
        val accent = AccentColor("#55A5F8", AccentGroup.DEFAULT)
        val light = accent.palette(dark = false)
        val dark = accent.palette(dark = true)

        // 浅色混向白：mid/ring/light 通道偏高；深色混向 #1C1C1E：通道压低。
        assertTrue("浅色 mid 靠近白", light.accentMid.red > 0.5)
        assertTrue("浅色 ring 靠近白", light.accentRing.red > 0.5)
        assertTrue("深色 mid 不向白抬升", dark.accentMid.red < 0.6)
        assertTrue("深色 ring 不向白抬升", dark.accentRing.red < 0.6)
        assertTrue("深色 light 不向白抬升", dark.accentLight.red < 0.6)
        // accent 本体与 onAccent 不随混合目标变化。
        assertEquals(light.accent, dark.accent)
        assertEquals(light.onAccent, dark.onAccent)
    }

    @Test
    fun offscreenShare_resolvesOwnTokens_isolatedFromHost() {
        // 复刻 ShareImageRenderer：按自身 mode / systemDark 解析离屏快照，不读宿主主题。
        val offLight = ThemeTokens.light().resolve(ThemeMode.LIGHT, systemDark = false)
        val offDark = ThemeTokens.dark().resolve(ThemeMode.DARK, systemDark = true)

        val lightColors = offLight.toFocusColors()
        val darkColors = offDark.toFocusColors()
        val lightGlass = FocusGlassTokens.from(dark = offLight.dark)
        val darkGlass = FocusGlassTokens.from(dark = offDark.dark)

        // 离屏明卡取明色板、离屏暗卡取暗色板，互不串色。
        assertEquals(ThemeTokens.light().toFocusColors().card, lightColors.card)
        assertEquals(ThemeTokens.dark().toFocusColors().card, darkColors.card)
        assertFalse(lightGlass.dark)
        assertTrue(darkGlass.dark)
        assertNotEquals(lightColors.card, darkColors.card)
    }

    @Test
    fun dimensAndMotionSnapshots_carryStaticConstants() {
        val dimens = FocusDimensTokens.fromStatic()
        val motion = FocusMotionTokens.fromStatic()

        assertEquals(Tok.cardRadius, dimens.cardRadius)
        assertEquals(Tok.navHeight, dimens.navHeight)
        assertEquals(Tok.h1, dimens.h1)
        assertEquals(Tok.w700, dimens.w700)
        assertEquals(Motion.morphMs, motion.morphMs)
        assertEquals(Motion.tabInMs, motion.tabInMs)
        assertEquals(Motion.pushInMs, motion.pushInMs)
        assertEquals(Motion.overlayInMs, motion.overlayInMs)
    }

    @Test
    fun themeAggregate_holdsAllSubSnapshots() {
        val tokens = ThemeTokens.light()
        val theme = FocusThemeTokens(
            colors = tokens.toFocusColors(),
            glass = FocusGlassTokens.from(dark = tokens.dark),
            dimens = FocusDimensTokens.fromStatic(),
            motion = FocusMotionTokens.fromStatic(),
        )
        assertEquals(tokens.bg, theme.colors.bg)
        assertEquals(FocusGlassTokens.from(false).tint, theme.glass.tint)
        assertEquals(Tok.cardRadius, theme.dimens.cardRadius)
        assertEquals(Motion.morphMs, theme.motion.morphMs)
    }
}

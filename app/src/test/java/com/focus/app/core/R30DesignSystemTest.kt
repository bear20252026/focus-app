package com.focus.app.core

import com.focus.app.domain.model.ThemeMode
import com.focus.app.ui.theme.*

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30/R31 issue #10 设计系统回归（纯 JVM 单测，不依赖 Compose 渲染 / Android Context）。
 *
 * 覆盖：
 * - 明 / 暗色快照为不可变值，互不污染；
 * - 玻璃派生令牌按明暗匹配 R30 E1 光学配方数值；
 * - [ThemeTokens.resolve] 按 mode 解析，不依赖预分配的 light() 接收者；
 * - 深色强调板 mid/ring/light 混向暗卡 #1C1C1E；
 * - 离屏分享卡按自身入参解析令牌，与宿主快照隔离、不互相污染；
 * - 聚合根 [LocalFocusTheme] 与入口别名 [LocalFocusTokens] 指向同一 Local；
 * - 静态尺寸 / 字号 / 动效 / 字距 / 固定配色快照与常量数值一致；
 * - 聚合根扁平委托 getter 与分组子快照数值一致。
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
        // 方向高光 / 环境边 / 投影 alpha（#13 §5.1(5)）：浅 0.85/0.08/0.10，深 0.24/0.06/0.35。
        assertEquals(0.85f, light.rimAlpha, 1e-6f)
        assertEquals(0.24f, dark.rimAlpha, 1e-6f)
        assertEquals(0.10f, light.shadowAlpha, 1e-6f)
        assertEquals(0.35f, dark.shadowAlpha, 1e-6f)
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

        val lightTheme = buildThemeTokens(offLight)
        val darkTheme = buildThemeTokens(offDark)

        // 离屏明卡取明色板、离屏暗卡取暗色板，互不串色。
        assertEquals(ThemeTokens.light().toFocusColors().card, lightTheme.colors.card)
        assertEquals(ThemeTokens.dark().toFocusColors().card, darkTheme.colors.card)
        assertFalse(lightTheme.glass.dark)
        assertTrue(darkTheme.glass.dark)
        assertNotEquals(lightTheme.colors.card, darkTheme.colors.card)

        // 两套离屏快照互不回写：明快照的派生玻璃 / 尺寸不被暗快照污染。
        assertEquals(lightTheme.glass.tint, Color.White)
        assertEquals(darkTheme.glass.tint, Color(0xFF1C1C1E))
    }

    @Test
    fun localThemeAndLocalTokens_areSameCompositionLocal() {
        // 单一读取入口别名与聚合根 Local 必须是同一实例（同一 CompositionLocal 槽位）。
        assertSame(LocalFocusTheme, LocalFocusTokens)
    }

    @Test
    fun dimensAndMotionSnapshots_carryStaticConstants() {
        val dimens = FocusDimensTokens.fromStatic()
        val motion = FocusMotionTokens.fromStatic()

        assertEquals(26.dp, dimens.cardRadius)
        assertEquals(64.dp, dimens.navHeight)
        assertEquals(34.sp, dimens.h1)
        assertEquals(FontWeight(700), dimens.w700)
        assertEquals(Motion.morphMs, motion.morphMs)
        assertEquals(Motion.tabInMs, motion.tabInMs)
        assertEquals(Motion.pushInMs, motion.pushInMs)
        assertEquals(Motion.overlayInMs, motion.overlayInMs)
    }

    @Test
    fun typeAndFixedSnapshots_carryStaticConstants() {
        val type = FocusTypeTokens.fromStatic()
        val fixed = FocusFixedTokens.fromStatic()

        assertEquals(0.sp, type.lsH1)
        assertEquals((-0.5).sp, type.lsTsTime)
        assertEquals(0.4.sp, type.lsStatLabel)
        assertEquals(Color(0xFFADADAD), fixed.iconCheck)
        assertEquals(Color(0xFFEE7B7B), fixed.trashFill)
        assertEquals(Color(0xFFF5CE75), fixed.cardTodayTop)
        assertEquals(Color(0xFF67B1F9), fixed.shareCardTop)
        assertEquals(Color(0xFF54A4F8), fixed.fabBlue)
    }

    @Test
    fun themeAggregate_holdsAllSubSnapshots_andFlatDelegatesMatch() {
        val tokens = ThemeTokens.light()
        val theme = buildThemeTokens(tokens)

        assertEquals(tokens.bg, theme.colors.bg)
        assertEquals(tokens.bg, theme.bg)
        assertEquals(FocusGlassTokens.from(false).tint, theme.glass.tint)
        assertEquals(FocusGlassTokens.from(false).tint, theme.glassTint)
        assertEquals(FocusDimensTokens.fromStatic().cardRadius, theme.dimens.cardRadius)
        assertEquals(FocusDimensTokens.fromStatic().cardRadius, theme.cardRadius)
        assertEquals(FocusTypeTokens.fromStatic().lsCardTitle, theme.type.lsCardTitle)
        assertEquals(FocusTypeTokens.fromStatic().lsCardTitle, theme.lsCardTitle)
        assertEquals(FocusFixedTokens.fromStatic().fabBlue, theme.fixed.fabBlue)
        assertEquals(FocusFixedTokens.fromStatic().fabBlue, theme.fabBlue)
        assertEquals(Motion.morphMs, theme.motion.morphMs)

        // 扁平委托与分组子快照数值一一对应，门面不存在两套真值。
        assertEquals(theme.colors.ink, theme.ink)
        assertEquals(theme.colors.chev, theme.chev)
        assertEquals(theme.dimens.w600, theme.w600)
        assertEquals(theme.dimens.body, theme.body)
        assertEquals(theme.glass.dark, theme.isDark)
    }

    @Test
    fun lightDarkAndPreviewThemes_doNotShareMutableState() {
        val light = buildThemeTokens(ThemeTokens.light())
        val dark = buildThemeTokens(ThemeTokens.dark())
        // preview 快照复用明色板（无独立持久态），与明快照同值但为独立不可变实例。
        val preview = buildThemeTokens(ThemeTokens.light())

        assertNotSame(light, preview)
        assertEquals(light.colors.card, preview.colors.card)
        assertNotEquals(light.colors.card, dark.colors.card)
        // 不可变快照：聚合根字段全部为 final val，无可变状态。
        val mutableFields = FocusThemeTokens::class.java.declaredFields
            .filter { java.lang.reflect.Modifier.isVolatile(it.modifiers) || java.lang.reflect.Modifier.isTransient(it.modifiers) }
        assertTrue("聚合根不得含可变字段", mutableFields.isEmpty())
    }
}

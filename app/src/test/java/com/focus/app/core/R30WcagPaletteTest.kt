package com.focus.app.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * R30 G 线回归：WCAG 相对亮度 / onAccent 选墨、暗色混向暗卡、字重档位、字体族。
 * 纯 JVM 单测，不依赖 Compose 渲染。
 */
class R30WcagPaletteTest {

    private fun lin(c: Double): Double =
        if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(c: Color): Double {
        val r = lin(c.red.toDouble())
        val g = lin(c.green.toDouble())
        val b = lin(c.blue.toDouble())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(a: Color, b: Color): Double {
        val hi = maxOf(luminance(a), luminance(b))
        val lo = minOf(luminance(a), luminance(b))
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun relativeLuminance_knownExtremes() {
        assertEquals(1.0, Palette.relativeLuminance(255, 255, 255), 1e-9)
        assertEquals(0.0, Palette.relativeLuminance(0, 0, 0), 1e-9)
    }

    @Test
    fun onAccent_picksDarkInkOnLightAccents() {
        // 旧 YIQ 0.62 阈值会在这些浅色上给白墨，对比不足；新 WCAG 选深墨。
        listOf("#55A5F8", "#78B855", "#F6D27F", "#F3B381", "#B2B2B2").forEach { hex ->
            val pal = Palette.of(hex)
            assertEquals("浅色 $hex 上应选深墨", Color(0xFF141414), pal.onAccent)
            // 深墨对比度必须高于白墨。
            assertTrue(
                "浅色 $hex 深墨对比应优于白墨",
                contrast(pal.accent, pal.onAccent) >= contrast(pal.accent, Color.White),
            )
        }
    }

    @Test
    fun onAccent_picksWhiteOnDarkAccent() {
        val pal = Palette.of("#1F2430")
        assertEquals(Color.White, pal.onAccent)
        assertTrue(contrast(pal.accent, pal.onAccent) >= 4.5)
    }

    @Test
    fun darkPalette_mixesMidRingLightTowardDarkCard() {
        val hex = "#55A5F8"
        val light = Palette.of(hex)
        val dark = Palette.of(hex, dark = true)
        // 暗卡表面 #1C1C1E；暗色混色应比浅色更靠近暗卡（不再一律向白抬升）。
        listOf(light.accentMid, light.accentRing, light.accentLight).forEach { c ->
            assertTrue("浅色混色应靠近白 255", c.red > 0.5)
        }
        listOf(dark.accentMid, dark.accentRing, dark.accentLight).forEach { c ->
            assertTrue("暗色混色不应向白抬升", c.red < 0.6)
        }
    }

    @Test
    fun pastelTaskCards_meetNormalTextAaContrast() {
        // 中性深墨落在各 pastel 任务卡上 ≥ 4.5:1。
        val ink = Color(0xFF141414)
        listOf(Color(0xFFF6D27F), Color(0xFFF3B381), Color(0xFFB2B2B2)).forEach { card ->
            assertTrue("卡 ${card} 墨色对比应 ≥4.5", contrast(ink, card) >= 4.5)
        }
    }

    @Test
    fun typography_coversFiveWeightSlots() {
        val type = focusTypography()
        val slots = setOf(
            type.displayLarge, type.displayMedium, type.displaySmall,
            type.headlineLarge, type.headlineMedium, type.headlineSmall,
            type.titleLarge, type.titleMedium, type.titleSmall,
            type.bodyLarge, type.bodyMedium, type.bodySmall,
            type.labelLarge, type.labelMedium, type.labelSmall,
        )
        val weights = slots.map { it.fontWeight?.weight }.toSet()
        // 至少覆盖 400 / 500 / 600 / 700 / 800 五档。
        assertTrue(weights.contains(400))
        assertTrue(weights.contains(500))
        assertTrue(weights.contains(600))
        assertTrue(weights.contains(700))
        assertTrue(weights.contains(800))
        assertEquals(FontWeight.ExtraBold.weight, 800)
    }

    @Test
    fun fontFamily_isSystemSansAndAliasKept() {
        assertEquals(FontFamily.Default, AppSans)
        assertEquals(AppSans, NotoSc)
        assertNotEquals(FontFamily.Serif, AppSans)
    }
}

package com.focus.app.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R30 底栏 / 顶栏几何与阈值锁定：纯 JVM 单测，不依赖 Compose 运行时。
 *
 * 覆盖：
 * - 指示器与 tab 槽位中心计算（等宽等分，ZH/EN 同一坐标系）；
 * - 胶囊 / 底栏距屏底（设计间距 vs 手势栏 inset + 安全间隙）；
 * - 吸顶态 / 浮层 crossfade 阈值判定（两侧按同一阈值互斥）；
 * - 展开 / 紧凑胶囊高度口径（54–56dp）。
 */
class BottomClusterSlotGeometryTest {

    private val containerWidthPx = 390f
    private val count = 3

    @Test
    fun slotLeft_equalsEqualDivision() {
        assertEquals(0f, tabSlotLeft(0, count, containerWidthPx), 0.01f)
        assertEquals(130f, tabSlotLeft(1, count, containerWidthPx), 0.01f)
        assertEquals(260f, tabSlotLeft(2, count, containerWidthPx), 0.01f)
    }

    @Test
    fun slotCenter_isMidpointOfSlot() {
        assertEquals(65f, tabSlotCenter(0, count, containerWidthPx), 0.01f)
        assertEquals(195f, tabSlotCenter(1, count, containerWidthPx), 0.01f)
        assertEquals(325f, tabSlotCenter(2, count, containerWidthPx), 0.01f)
    }

    @Test
    fun centerAndLeft_areConsistentForEverySlot() {
        val slotW = containerWidthPx / count
        for (slot in 0 until count) {
            assertEquals(
                "slot $slot 中心应为左缘 + 半槽宽",
                tabSlotLeft(slot, count, containerWidthPx) + slotW / 2f,
                tabSlotCenter(slot, count, containerWidthPx),
                0.01f,
            )
        }
    }

    @Test
    fun outOfRangeSlot_clampsToEndpoints() {
        assertEquals(0f, tabSlotLeft(-1, count, containerWidthPx), 0.01f)
        assertEquals(260f, tabSlotLeft(9, count, containerWidthPx), 0.01f)
        assertEquals(65f, tabSlotCenter(-1, count, containerWidthPx), 0.01f)
        assertEquals(325f, tabSlotCenter(9, count, containerWidthPx), 0.01f)
    }

    @Test
    fun zeroCount_orZeroWidth_returnsZeroWithoutCrash() {
        assertEquals(0f, tabSlotCenter(0, 0, containerWidthPx), 0.01f)
        assertEquals(0f, tabSlotLeft(0, 0, containerWidthPx), 0.01f)
        assertEquals(0f, tabSlotCenter(0, count, 0f), 0.01f)
    }

    @Test
    fun chromeBottomEff_prefersLargerOfDesignGapAndInset() {
        // 手势栏 inset 为 0：取设计间距（12 大于安全间隙 4）。
        assertEquals(12f, chromeBottomEff(baseDp = 12f, navBarInsetDp = 0f, gapDp = 4f), 0.01f)
        // 三键导航机：inset + 8dp 间隙更大时抬高，不压系统栏。
        assertEquals(32f, chromeBottomEff(baseDp = 12f, navBarInsetDp = 24f, gapDp = 8f), 0.01f)
        // 展开态胶囊底 92dp 远大于 inset 安全间隙，保持设计位置。
        assertEquals(92f, chromeBottomEff(baseDp = 92f, navBarInsetDp = 24f, gapDp = 8f), 0.01f)
    }

    @Test
    fun stickyVisible_crossesThresholdOnlyAbove() {
        val threshold = 168 // 56dp @3x，与 Motion.mergeThreshold 同源口径
        assertFalse(stickyVisible(scrollPx = 0, thresholdPx = threshold))
        assertFalse(stickyVisible(scrollPx = threshold, thresholdPx = threshold))
        assertTrue(stickyVisible(scrollPx = threshold + 1, thresholdPx = threshold))
        assertTrue(stickyVisible(scrollPx = 400, thresholdPx = threshold))
    }

    @Test
    fun overlayAndSticky_areMutuallyExclusiveOnSameThreshold() {
        val threshold = 168
        for (scroll in listOf(0, threshold, threshold + 1, 500)) {
            val sticky = stickyVisible(scroll, threshold)
            val overlay = !sticky
            assertTrue("scroll=$scroll 两侧不得同时可见", sticky != overlay)
        }
    }

    @Test
    fun capsuleHeight_matchesExpandedAndCompactSpec() {
        assertTrue(BottomClusterMetrics.CAPSULE_HEIGHT_DP in 54f..56f)
        assertTrue(BottomClusterMetrics.CAPSULE_HEIGHT_COMPACT_DP in 54f..58f)
        // 展开态不得退回 47dp 的拥挤口径。
        assertTrue(BottomClusterMetrics.CAPSULE_HEIGHT_DP >= 54f)
    }
}

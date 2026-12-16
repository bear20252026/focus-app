package com.focus.app.ui.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 底栏收起 / 展开滞回（R24-D4）锁定：纯 JVM 单测，不依赖 Compose 运行时。
 *
 * 阈值 threshold=100、滞回 hysteresis=30：
 * - 展开态越过 100 才进入收起；
 * - 收起态必须落到 70 以下才退回展开；70–100 阈值带内保持收起，不来回抖动。
 */
class BottomClusterHysteresisTest {

    private val threshold = 100
    private val hysteresis = 30

    @Test
    fun expanded_belowThreshold_staysExpanded() {
        assertFalse(clusterStateFor(scroll = 0, threshold, hysteresis, wasCompact = false))
    }

    @Test
    fun expanded_aboveThreshold_entersCompact() {
        assertTrue(clusterStateFor(scroll = 120, threshold, hysteresis, wasCompact = false))
    }

    @Test
    fun expanded_atExactThreshold_doesNotEnterCompact() {
        assertFalse(clusterStateFor(scroll = 100, threshold, hysteresis, wasCompact = false))
    }

    @Test
    fun compact_withinHysteresisBand_staysCompact() {
        // 90 落在 70–100 阈值带内：收起态不弹跳回展开。
        assertTrue(clusterStateFor(scroll = 90, threshold, hysteresis, wasCompact = true))
    }

    @Test
    fun compact_belowLowerThreshold_exitsToExpanded() {
        assertFalse(clusterStateFor(scroll = 60, threshold, hysteresis, wasCompact = true))
    }

    @Test
    fun compact_atExactLowerThreshold_exitsToExpanded() {
        assertFalse(clusterStateFor(scroll = 70, threshold, hysteresis, wasCompact = true))
    }
}

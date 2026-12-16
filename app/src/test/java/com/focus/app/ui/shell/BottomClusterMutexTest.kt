package com.focus.app.ui.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 底栏双态互斥（R17 P0-3）锁定：纯 JVM 单测，不依赖 Compose 运行时。
 *
 * 合并态（compact）= 单圆钮 + 计时胶囊 + 搜索钮；展开态 = 导航 pill + 计时胶囊 + 搜索钮。
 * 任一帧导航 pill 与合并圆钮只允许出现一套，不允许两套几何同时绘制。
 */
class BottomClusterMutexTest {

    @Test
    fun expandedState_showsNavPill_notCompactButton() {
        assertTrue(clusterNavPillVisible(compact = false))
        assertFalse(clusterCompactButtonVisible(compact = false))
    }

    @Test
    fun compactState_showsCompactButton_notNavPill() {
        assertFalse(clusterNavPillVisible(compact = true))
        assertTrue(clusterCompactButtonVisible(compact = true))
    }

    @Test
    fun navPillAndCompactButton_areNeverBothVisible() {
        for (compact in listOf(true, false)) {
            assertFalse(
                "compact=$compact 时导航 pill 与合并圆钮不得同时可见",
                clusterNavPillVisible(compact) && clusterCompactButtonVisible(compact),
            )
        }
    }
}

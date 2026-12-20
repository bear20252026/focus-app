package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R27 活动页卡片编排：顺序 / 去重 / 比较开关 / 未知键过滤在内存持有者内即时生效。
 * 持久化往返由领域 DataStore 仓库承担，不在本纯 JVM 集合内覆盖。
 */
class R27ActivityCardPersistenceTest {

    @Test fun addCardAppearsOnceAndDedupes() {
        val settings = SettingsRepository()
        val order = settings.actOrder.toMutableList()
        if ("week" !in order) order.add("week")
        settings.setActOrder(order)
        // 重复添加不应产生重复键（存储层过滤 distinct）
        settings.setActOrder(settings.actOrder + "week")
        assertEquals(1, settings.actOrder.count { it == "week" })
        assertTrue("week" in settings.actOrder)
    }

    @Test fun removeCardHeldInMemory() {
        val settings = SettingsRepository()
        settings.setActOrder(settings.actOrder + "slots")
        assertTrue("slots" in settings.actOrder)
        settings.setActOrder(settings.actOrder.filter { it != "slots" })
        assertFalse("slots" in settings.actOrder)
    }

    @Test fun compareTogglesHeldInMemory() {
        val settings = SettingsRepository()
        settings.setActCompareWeek(false)
        settings.setActCompareSlots(false)
        assertFalse(settings.actCompareWeek)
        assertFalse(settings.actCompareSlots)
        settings.setActCompareWeek(true)
        assertTrue(settings.actCompareWeek)
    }

    @Test fun reorderFiltersUnknownKeys() {
        val settings = SettingsRepository()
        val base = settings.actOrder
        settings.setActOrder(listOf("week") + base.reversed() + "bogus")
        assertEquals("week", settings.actOrder.first())
        assertFalse("bogus" in settings.actOrder)
    }
}

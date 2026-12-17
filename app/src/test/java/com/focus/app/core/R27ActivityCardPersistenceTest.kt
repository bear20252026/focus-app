package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class R27ActivityCardPersistenceTest {
    @Test fun addCardAppearsOnceAndPersists() {
        val store = MemoryStore()
        val settings = SettingsRepository(store)
        val order = settings.actOrder.toMutableList()
        if ("week" !in order) order.add("week")
        settings.setActOrder(order)
        // 重复添加不应产生重复键（存储层过滤 distinct）
        settings.setActOrder(settings.actOrder + "week")
        assertEquals(1, settings.actOrder.count { it == "week" })
        // 重启：新仓库读回同一 Store
        val reopened = SettingsRepository(store)
        assertTrue("week" in reopened.actOrder)
        assertEquals(settings.actOrder, reopened.actOrder)
    }

    @Test fun removeCardPersists() {
        val store = MemoryStore()
        val settings = SettingsRepository(store)
        settings.setActOrder(settings.actOrder + "slots")
        assertTrue("slots" in settings.actOrder)
        settings.setActOrder(settings.actOrder.filter { it != "slots" })
        assertFalse("slots" in settings.actOrder)
        val reopened = SettingsRepository(store)
        assertFalse("slots" in reopened.actOrder)
    }

    @Test fun compareTogglesPersist() {
        val store = MemoryStore()
        val settings = SettingsRepository(store)
        settings.setActCompareWeek(false)
        settings.setActCompareSlots(false)
        val reopened = SettingsRepository(store)
        assertFalse(reopened.actCompareWeek)
        assertFalse(reopened.actCompareSlots)
        reopened.setActCompareWeek(true)
        assertTrue(SettingsRepository(store).actCompareWeek)
    }

    @Test fun reorderPersistsAndFiltersUnknownKeys() {
        val store = MemoryStore()
        val settings = SettingsRepository(store)
        val base = settings.actOrder
        settings.setActOrder(listOf("week") + base.reversed() + "bogus")
        val reopened = SettingsRepository(store)
        assertEquals("week", reopened.actOrder.first())
        assertFalse("bogus" in reopened.actOrder)
    }
}

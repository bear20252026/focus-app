package com.focus.app.core

import com.focus.app.domain.repository.FakeSettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R27 活动页卡片编排：顺序 / 去重 / 比较开关 / 未知键过滤走领域设置仓库写侧契约。
 * DataStore 磁盘持久化往返由 androidTest 与仪器化测试覆盖。
 */
class R27ActivityCardPersistenceTest {

    @Test fun addCardAppearsOnceAndDedupes() = runBlocking {
        val settings = FakeSettingsRepository()
        val order = settings.settings.value.actOrder.toMutableList()
        if ("week" !in order) order.add("week")
        settings.updateActivityCards(order, settings.settings.value.compareFlags)
        settings.updateActivityCards(settings.settings.value.actOrder + "week", settings.settings.value.compareFlags)
        val actOrder = settings.settings.value.actOrder
        assertEquals(1, actOrder.count { it == "week" })
        assertTrue("week" in actOrder)
    }

    @Test fun removeCardHeldInMemory() = runBlocking {
        val settings = FakeSettingsRepository()
        settings.updateActivityCards(settings.settings.value.actOrder + "slots", settings.settings.value.compareFlags)
        assertTrue("slots" in settings.settings.value.actOrder)
        settings.updateActivityCards(settings.settings.value.actOrder.filter { it != "slots" }, settings.settings.value.compareFlags)
        assertFalse("slots" in settings.settings.value.actOrder)
    }

    @Test fun compareTogglesHeldInMemory() = runBlocking {
        val settings = FakeSettingsRepository()
        var flags = settings.settings.value.compareFlags
        settings.updateActivityCards(settings.settings.value.actOrder, flags.copy(week = false, slots = false))
        flags = settings.settings.value.compareFlags
        assertFalse(flags.week)
        assertFalse(flags.slots)
        settings.updateActivityCards(settings.settings.value.actOrder, flags.copy(week = true))
        assertTrue(settings.settings.value.compareFlags.week)
    }

    @Test fun reorderFiltersUnknownKeys() = runBlocking {
        val settings = FakeSettingsRepository()
        val base = settings.settings.value.actOrder
        settings.updateActivityCards(listOf("week") + base.reversed() + "bogus", settings.settings.value.compareFlags)
        val actOrder = settings.settings.value.actOrder
        assertEquals("week", actOrder.first())
        assertFalse("bogus" in actOrder)
    }
}

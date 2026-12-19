package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 回归：[SettingsRepository] 图标下标钳制与 actOrder 损坏 / 空数组区分。
 *
 * 覆盖 issue #5 §5：
 *  - [SettingsRepository.setAppIcon] 钳制到 `0..COUNT-1`；
 *  - actOrder 损坏 JSON 回退默认卡片序；合法空数组 `[]` 保持空，不补默认。
 */
class P0SettingsRepositoryTest {

    @Test
    fun actOrder_corruptJson_restoresDefaultKeys() {
        val store = MemoryStore()
        store.putString("actOrder", "{broken")
        val repo = SettingsRepository(store)
        assertEquals(ACT_DEFAULT_CARD_KEYS, repo.actOrder)
    }

    @Test
    fun actOrder_validEmptyArray_preservesEmptyList() {
        val store = MemoryStore()
        store.putString("actOrder", "[]")
        val repo = SettingsRepository(store)
        assertTrue(repo.actOrder.isEmpty())
    }

    @Test
    fun actOrder_unknownKeysAreFiltered() {
        val store = MemoryStore()
        store.putString("actOrder", KotlinJsonCodec.encodeStrings(listOf("timeline", "ghost", "goal")))
        val repo = SettingsRepository(store)
        assertEquals(listOf("timeline", "goal"), repo.actOrder)
    }

    @Test
    fun appIcon_outOfRange_isClampedToEndpoints() {
        val store = MemoryStore()
        val repo = SettingsRepository(store)

        repo.setAppIcon(99)
        assertEquals(LauncherIcon.COUNT - 1, repo.appIcon)
        repo.setAppIcon(-5)
        assertEquals(0, repo.appIcon)

        val reloaded = SettingsRepository(store)
        assertEquals(0, reloaded.appIcon)
    }

    @Test
    fun appIcon_inRange_persistsAsIs() {
        val store = MemoryStore()
        val repo = SettingsRepository(store)
        repo.setAppIcon(1)
        assertEquals(1, repo.appIcon)
        assertEquals(1, SettingsRepository(store).appIcon)
        assertFalse(store.getInt("appIcon", -1) == -1)
    }
}

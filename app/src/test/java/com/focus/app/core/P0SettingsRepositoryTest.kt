package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 回归：[SettingsRepository] 图标下标钳制与 actOrder 未知键过滤。
 *
 * 覆盖 issue #5 §5：
 *  - [SettingsRepository.setAppIcon] 钳制到 `0..COUNT-1`；
 *  - actOrder 未知键在读入 / 覆写时过滤；损坏 JSON 与旧数组的一次性恢复由迁移器承担。
 */
class P0SettingsRepositoryTest {

    @Test
    fun actOrder_unknownKeysAreFiltered() {
        val repo = SettingsRepository()
        repo.setActOrder(listOf("timeline", "ghost", "goal"))
        assertEquals(listOf("timeline", "goal"), repo.actOrder)
    }

    @Test
    fun appIcon_outOfRange_isClampedToEndpoints() {
        val repo = SettingsRepository()

        repo.setAppIcon(99)
        assertEquals(LauncherIcon.COUNT - 1, repo.appIcon)
        repo.setAppIcon(-5)
        assertEquals(0, repo.appIcon)
    }

    @Test
    fun appIcon_inRange_heldAsIs() {
        val repo = SettingsRepository()
        repo.setAppIcon(1)
        assertEquals(1, repo.appIcon)
        assertFalse(LauncherIcon.COUNT - 1 == 1)
    }
}

package com.focus.app.core

import com.focus.app.domain.model.FocusSettings
import kotlinx.coroutines.runBlocking
import com.focus.app.domain.repository.FakeSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 回归：设置写侧钳制与 actOrder 未知键过滤（统一走领域 [FocusSettings] 清洗规则与
 * 内存领域假仓库，PR3 后不再有独立 core 设置镜像层）。
 */
class P0SettingsRepositoryTest {

    @Test
    fun actOrder_unknownKeysAreFiltered() {
        val repo = FakeSettingsRepository()
        runBlocking {
            repo.updateActivityCards(
                listOf("timeline", "ghost", "goal"),
                FocusSettings().compareFlags,
            )
        }
        assertEquals(listOf("timeline", "goal"), repo.settings.value.actOrder)
    }

    @Test
    fun appIcon_outOfRange_isClampedToEndpoints() {
        val repo = FakeSettingsRepository()
        runBlocking {
            repo.updateAppIcon(99)
            assertEquals(LauncherIcon.COUNT - 1, repo.settings.value.appIcon)
            repo.updateAppIcon(-5)
            assertEquals(0, repo.settings.value.appIcon)
        }
    }

    @Test
    fun appIcon_inRange_heldAsIs() {
        val repo = FakeSettingsRepository()
        runBlocking { repo.updateAppIcon(1) }
        assertEquals(1, repo.settings.value.appIcon)
        assertFalse(LauncherIcon.COUNT - 1 == 1)
        assertTrue(FocusSettings.clampAppIcon(1) == 1)
    }
}

package com.focus.app.core

import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.repository.FakeSettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R29 P1-03：通知设置开关默认值与领域仓库读写契约；DataStore 持久化往返由仪器化测试覆盖。
 * 旧「reminders」键的一次性迁移由 [LegacyV3Migrator] 在仪器化测试覆盖。
 */
class SettingsNotificationTest {

    @Test
    fun notificationsDefaultOnForFreshInstall() {
        assertTrue(FocusSettings().notifications)
        assertTrue(FakeSettingsRepository().settings.value.notifications)
    }

    @Test
    fun notificationsToggleHeldInMemory() = runBlocking {
        val repo = FakeSettingsRepository()
        repo.updateNotifications(false)
        assertFalse(repo.settings.value.notifications)
        repo.updateNotifications(true)
        assertTrue(repo.settings.value.notifications)
    }
}

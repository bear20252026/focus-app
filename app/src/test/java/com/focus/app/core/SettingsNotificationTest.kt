package com.focus.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R29 P1-03：通知设置开关在内存持有者内即时生效；持久化往返由领域 DataStore 仓库承担。
 * 旧「reminders」键的一次性迁移由 [LegacyV3Migrator] 在仪器化测试覆盖。
 */
class SettingsNotificationTest {

    @Test
    fun notificationsDefaultOnForFreshInstall() {
        val repo = SettingsRepository()
        assertTrue(repo.notifications)
    }

    @Test
    fun notificationsToggleHeldInMemory() {
        val repo = SettingsRepository()
        repo.setNotifications(false)
        assertFalse(repo.notifications)
        repo.setNotifications(true)
        assertTrue(repo.notifications)
    }
}

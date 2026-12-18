package com.focus.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R29 P1-03：通知设置键「notifications」持久化往返 + 旧「reminders」键迁移。
 * 纯 JVM，MemoryStore 注入，不引 Robolectric。
 */
class SettingsNotificationTest {

    @Test
    fun notificationsDefaultOnForFreshInstall() {
        val repo = SettingsRepository(MemoryStore())
        assertTrue(repo.notifications)
    }

    @Test
    fun notificationsRoundTripPersistsAcrossReload() {
        val store = MemoryStore()
        val repo = SettingsRepository(store)
        repo.setNotifications(false)
        assertFalse(repo.notifications)

        val reloaded = SettingsRepository(store)
        assertFalse(reloaded.notifications)

        SettingsRepository(store).setNotifications(true)
        assertTrue(SettingsRepository(store).notifications)
    }

    @Test
    fun legacyRemindersTrueMigratesToNotificationsOn() {
        val store = MemoryStore()
        store.putBoolean("reminders", true)
        assertTrue(SettingsRepository(store).notifications)
    }

    @Test
    fun legacyRemindersFalseMigratesToNotificationsOff() {
        val store = MemoryStore()
        store.putBoolean("reminders", false)
        assertFalse(SettingsRepository(store).notifications)
    }

    @Test
    fun NewNotificationsKeyOverridesLegacyValue() {
        val store = MemoryStore()
        store.putBoolean("reminders", true)
        store.putBoolean("notifications", false)
        assertFalse(SettingsRepository(store).notifications)
    }
}

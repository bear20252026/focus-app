package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 冷启动持久化：任务 / 记录 / 回收站 / 主题 / 语言 / 图标 / 目标 / 计时状态重建后仍在。 */
class PersistenceTest {

    @Test
    fun coldStartRestoresAllState() {
        val store = MemoryStore()
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val a = AppState(store, c)
        repeat(3) { a.addTask(Task(id = "t$it", title = "任务$it", due = a.today)) }
        a.addTask(Task(id = "del", title = "待删除"))
        a.softDeleteTask("del")
        a.setTheme(3)
        a.setLang(Lang.EN)
        a.setAppIcon(2)
        a.setGoal(5)
        a.setWeekStart(1)
        a.setNotifications(true)
        a.setShortBreakMin(8)
        a.setLongBreakMin(25)
        a.setTimerTaskId("t0")
        a.toggleTimer()

        val b = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(3, b.tasks.size)
        assertEquals(1, b.deleted.size)
        assertEquals(3, b.themeIndex)
        assertEquals(Lang.EN, b.lang)
        assertEquals(2, b.appIcon)
        assertEquals(5, b.goal)
        assertEquals(1, b.weekStart)
        assertTrue(b.notifications)
        assertEquals(8, b.shortBreakMin)
        assertEquals(25, b.longBreakMin)
        assertTrue(b.timerRunning)
        assertEquals("t0", b.timerTaskId)
    }

    @Test
    fun recordsPersistAcrossReboot() {
        val store = MemoryStore()
        val c = FixedClock(epoch("2026-12-13T10:00:00"))
        val a = AppState(store, c)
        a.addRecord(Record("t1", 600, 625, 1500, a.today))

        val b = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(1, b.records.size)
        assertEquals(1500, b.records.first().sec)
    }

    @Test
    fun runningTimerCalibratesAfterReboot() {
        val store = MemoryStore()
        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        a.setPhase(1) // focus 25 分钟
        a.toggleTimer()

        // 模拟设备重启：10 分钟后冷启动，按真实流逝时间校准
        val b = AppState(store, FixedClock(epoch("2026-12-13T10:10:00")))
        assertTrue(b.timerRunning)
        assertEquals(25 * 60 - 600, b.timerLeftSec)
    }

    @Test
    fun v1RecordsMigrateToV2WithoutDataLoss() {
        val store = MemoryStore()
        // v1 行：taskId|startMin|endMin|sec|date（无 kind 字段），空 taskId 允许存在。
        store.putString("records", "t1|600|625|1500|2026-12-13\n|700|710|600|2026-12-13")

        val a = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(2, a.records.size)
        a.records.forEach { assertEquals(Record.KIND_FOCUS, it.kind) }
        assertEquals(1500, a.records[0].sec)
        assertEquals("t1", a.records[0].taskId)
        assertEquals(600, a.records[1].sec)
        assertNull(a.records[1].taskId)
        assertEquals("2026-12-13", Repo.recordDate(a.records[0], a.clock.zone()))
        assertEquals(Repo.SCHEMA_VERSION, store.getString("schema"))

        // 再次冷启动：迁移结果保留，记录一条不丢。
        val b = AppState(store, FixedClock(epoch("2026-12-13T10:00:00")))
        assertEquals(2, b.records.size)
        assertEquals(Record.KIND_FOCUS, b.records.first().kind)
        assertEquals(1500, b.records.first().sec)
    }
}

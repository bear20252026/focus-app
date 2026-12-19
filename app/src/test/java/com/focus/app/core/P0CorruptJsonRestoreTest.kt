package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 回归：损坏 v3 JSON 绝不用空列表覆盖存储。
 *
 * 覆盖 issue #5 §1：
 *  - 主文件 JSON 损坏 → 先回退 `.bak`；备份完好则从备份恢复；
 *  - 主备都损坏 → 隔离损坏文件，仓库留空，绝不把 `[]` 写回覆盖；
 *  - 非 JSON 旧 `|` 文本才走 legacy 迁移路径。
 */
class P0CorruptJsonRestoreTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    // ---------- 活动记录 ----------

    @Test
    fun records_primaryCorrupt_fallsBackToBackup() {
        val store = MemoryStore()
        val goodBackup = KotlinJsonCodec.encodeArray(
            listOf(
                mapOf("id" to "r1", "kind" to Record.KIND_FOCUS, "startMs" to 1L, "endMs" to 61_000L, "sec" to 60),
                mapOf("id" to "r2", "kind" to Record.KIND_SHORT, "startMs" to 2L, "endMs" to 62_000L, "sec" to 60),
            ),
        )
        store.putString("records", "[{\"id\":\"r1\",\"kind\":\"focus\",") // 截断的损坏 JSON
        store.putBackupString("records", goodBackup)

        val repo = ActivityRepository(store, clock = clock())
        assertEquals(2, repo.records.size)
        assertEquals("r1", repo.records[0].id)
        assertEquals("r2", repo.records[1].id)
        // 回退成功后不得把空列表覆写回存储。
        assertTrue(store.getString("records") != "[]")
    }

    @Test
    fun records_primaryAndBackupBothCorrupt_quarantinesAndLeavesEmpty() {
        val store = MemoryStore()
        store.putString("records", "[{\"id\":\"r1\",\"kind\":\"focus\",")
        store.putBackupString("records", "}{not-json}{")

        val repo = ActivityRepository(store, clock = clock())
        assertEquals(0, repo.records.size)
        // 隔离后主文件不再可读；仓库没有用 [] 覆写。
        assertNull(store.getString("records"))
    }

    // ---------- 任务 ----------

    @Test
    fun tasks_primaryCorrupt_fallsBackToBackupAndDropsBlankTitle() {
        val store = MemoryStore()
        val goodBackup = KotlinJsonCodec.encodeArray(
            listOf(
                mapOf("id" to "t1", "title" to "写报告", "minutes" to 25),
                mapOf("id" to "t2", "title" to "   ", "minutes" to 25), // 空白标题应被丢弃
            ),
        )
        store.putString("tasks", "[{\"id\":\"t1\",\"title\":\"x\",")
        store.putBackupString("tasks", goodBackup)

        val repo = TaskRepository(store, clock = clock())
        assertEquals(1, repo.tasks.size)
        assertEquals("t1", repo.tasks.first().id)
        assertTrue(store.getString("tasks") != "[]")
    }

    @Test
    fun tasks_primaryAndBackupBothCorrupt_quarantinesAndLeavesEmpty() {
        val store = MemoryStore()
        store.putString("tasks", "{broken")
        store.putBackupString("tasks", "[[[")

        val repo = TaskRepository(store, clock = clock())
        assertEquals(0, repo.tasks.size)
        assertNull(store.getString("tasks"))
    }

    // ---------- 回收站 ----------

    @Test
    fun deleted_primaryCorrupt_fallsBackToBackup() {
        val store = MemoryStore()
        val goodBackup = KotlinJsonCodec.encodeArray(
            listOf(mapOf("id" to "d1", "title" to "已删", "whenLabel" to "2026-12-13")),
        )
        store.putString("deleted", "[{\"id\":\"d1\",")
        store.putBackupString("deleted", goodBackup)

        val repo = TaskRepository(store, clock = clock())
        assertEquals(1, repo.deleted.size)
        assertEquals("d1", repo.deleted.first().id)
    }

    @Test
    fun deleted_primaryAndBackupBothCorrupt_quarantinesAndLeavesEmpty() {
        val store = MemoryStore()
        store.putString("deleted", "{broken")
        store.putBackupString("deleted", "[[[")

        val repo = TaskRepository(store, clock = clock())
        assertEquals(0, repo.deleted.size)
        assertNull(store.getString("deleted"))
    }

    // ---------- 旧 `|` 文本仍走 legacy 迁移，不被误判成 JSON ----------

    @Test
    fun legacyPipeText_isMigratedNotTreatedAsJson() {
        val store = MemoryStore()
        store.putString(
            "records",
            "r1|focus||t1|1797127200000|1797127800000|600\n" +
                "r2|short|||1797127800000|1797128100000|300",
        )
        val repo = ActivityRepository(store, clock = clock())
        assertEquals(2, repo.records.size)
        assertEquals(Repo.SCHEMA_VERSION, store.getString("schema"))
    }
}

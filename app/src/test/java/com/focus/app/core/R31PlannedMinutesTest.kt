package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R31 #7-1：任务 `plannedMinutes` 独立字段的持久化 / 迁移 / 钳制回归。
 *
 * 覆盖：
 *  - v3 JSON 写入读回 roundtrip（plannedMinutes 不丢）；
 *  - 旧 JSON 缺字段时由 segments × minutes 迁移；
 *  - v1/v2 `|` 旧文本迁移；
 *  - 负值 / 超大值钳到 [Repo.PLANNED_MIN_MIN, PLANNED_MIN_MAX]；
 *  - 回收站快照保留 plannedMinutes；
 *  - 纯钳制 / 迁移 helper 边界。
 */
class R31PlannedMinutesTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun plannedMinutesRoundTripPersistsAcrossReopen() {
        val store = MemoryStore()
        val a = AppState(store, clock())
        a.addTask(Task(id = "t1", title = "写报告", minutes = 25, plannedMinutes = 90))

        val b = AppState(store, clock())
        assertEquals(1, b.tasks.size)
        assertEquals(90, b.tasks.first().plannedMinutes)
    }

    @Test
    fun legacyJsonMissingFieldMigratesFromSegmentsTimesMinutes() {
        val store = MemoryStore()
        // 旧 v3 载荷：无 plannedMinutes 键；segments=2、minutes=25 → 迁移 50 分钟。
        store.putString(
            "tasks",
            KotlinJsonCodec.encodeArray(
                listOf(
                    mapOf(
                        "id" to "t1", "title" to "写报告", "note" to "", "due" to null,
                        "slot" to null, "segments" to 2, "minutes" to 25,
                        "done" to false, "deleted" to false, "color" to null,
                    ),
                ),
            ),
        )
        val b = AppState(store, clock())
        assertEquals(1, b.tasks.size)
        assertEquals(50, b.tasks.first().plannedMinutes)
    }

    @Test
    fun legacyPipeTextMigratesPlannedMinutes() {
        val store = MemoryStore()
        // id|title|note|due|slot|segments|minutes|done|deleted|color
        store.putString("tasks", "t1|写报告|备注|2026-12-13|morning|3|20|false|false|")
        val b = AppState(store, clock())
        assertEquals(1, b.tasks.size)
        // 3 × 20 = 60
        assertEquals(60, b.tasks.first().plannedMinutes)
    }

    @Test
    fun negativePlannedMinutesClampsToZero() {
        val store = MemoryStore()
        store.putString(
            "tasks",
            KotlinJsonCodec.encodeArray(
                listOf(
                    mapOf(
                        "id" to "t1", "title" to "A", "segments" to 0, "minutes" to 25,
                        "plannedMinutes" to -12,
                    ),
                ),
            ),
        )
        val b = AppState(store, clock())
        assertEquals(0, b.tasks.first().plannedMinutes)
    }

    @Test
    fun hugePlannedMinutesClampsToMax() {
        val store = MemoryStore()
        store.putString(
            "tasks",
            KotlinJsonCodec.encodeArray(
                listOf(
                    mapOf(
                        "id" to "t1", "title" to "A", "segments" to 0, "minutes" to 25,
                        "plannedMinutes" to 999_999,
                    ),
                ),
            ),
        )
        val b = AppState(store, clock())
        assertEquals(Repo.PLANNED_MIN_MAX, b.tasks.first().plannedMinutes)
    }

    @Test
    fun deletedTaskSnapshotKeepsPlannedMinutes() {
        val store = MemoryStore()
        val a = AppState(store, clock())
        a.addTask(Task(id = "t1", title = "A", minutes = 25, plannedMinutes = 75))
        a.softDeleteTask("t1")

        val b = AppState(store, clock())
        assertEquals(1, b.deleted.size)
        assertEquals(75, b.deleted.first().snapshot?.plannedMinutes)
        // 恢复后快照字段带回活动列表。
        b.restoreTask("t1")
        assertEquals(75, b.tasks.first().plannedMinutes)
    }

    @Test
    fun clampHelperBounds() {
        assertEquals(0, Repo.clampPlannedMinutes(-1))
        assertEquals(0, Repo.clampPlannedMinutes(0))
        assertEquals(30, Repo.clampPlannedMinutes(30))
        assertEquals(Repo.PLANNED_MIN_MAX, Repo.clampPlannedMinutes(Repo.PLANNED_MIN_MAX + 5))
    }

    @Test
    fun legacyMigrationHelperSkipsBadFactors() {
        assertEquals(0, Repo.legacyPlannedMinutes(0, 25))
        assertEquals(50, Repo.legacyPlannedMinutes(2, 25))
        // 负因子按 0 处理，不抛异常。
        assertEquals(0, Repo.legacyPlannedMinutes(-2, 25))
        // 超大乘积收敛到上界。
        assertEquals(Repo.PLANNED_MIN_MAX, Repo.legacyPlannedMinutes(10_000, 10_000))
        assertTrue(Repo.PLANNED_MIN_MAX >= 1440)
    }
}

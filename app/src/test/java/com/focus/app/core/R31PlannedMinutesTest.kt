package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R31 #7-1：任务 `plannedMinutes` 字段在内存持有者内保留 + 钳制 / 迁移 helper 边界回归。
 *
 * 旧 v3 JSON / v1/v2 `|` 文本的一次性迁移由 [LegacyV3Migrator] 在仪器化测试覆盖；
 * 本集合只锁纯 helper 口径与内存快照保留行为。
 */
class R31PlannedMinutesTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun plannedMinutesHeldInMemory() {
        val a = SessionHarness(clock())
        a.addTask(Task(id = "t1", title = "写报告", minutes = 25, plannedMinutes = 90))
        assertEquals(90, a.tasks.first().plannedMinutes)
    }

    @Test
    fun deletedTaskSnapshotKeepsPlannedMinutes() {
        val a = SessionHarness(clock())
        a.addTask(Task(id = "t1", title = "A", minutes = 25, plannedMinutes = 75))
        a.softDeleteTask("t1")

        assertEquals(1, a.deleted.size)
        assertEquals(75, a.deleted.first().snapshot?.plannedMinutes)
        // 恢复后快照字段带回活动列表。
        a.restoreTask("t1")
        assertEquals(75, a.tasks.first().plannedMinutes)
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

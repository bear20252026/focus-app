package com.focus.app.core
import com.focus.app.domain.model.TaskKind

import java.time.ZoneId
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R27 跨页面联动：任务 / 记录变更在同一内存状态内即时流到各派生列表与计数。
 * 跨重启持久化由领域仓库承担，不在本纯 JVM 集合内覆盖。
 */
class R27CrossPageLinkageTest {

    @JvmField
    @Rule
    val tz = FixedTimezoneRule()

    private val zone: ZoneId get() = TEST_ZONE
    private fun state() = SessionHarness(FixedClock(epoch("2026-12-17T10:00:00")))

    @Test fun taskMutationsFlowToAllDerivedListsAndCounts() {
        val st = state()
        val due = isoToMs("2026-12-17", zone)
        val t = st.create("报告", dueMs = due, estMin = 30)
        val existing = checkNotNull(st.taskById(t.id))
        st.updateTask(t.id, existing.copy(segments = 2))
        var c = AppSelectors.taskCounts(st.tasks, st.deleted.size, st.today)
        assertEquals(1, c.today)
        assertEquals(1, c.all)
        assertEquals(1, st.sortedFor(TaskKind.TODAY).size)

        st.complete(t.id)
        c = AppSelectors.taskCounts(st.tasks, st.deleted.size, st.today)
        assertEquals(0, c.today)
        assertEquals(1, c.done)
        assertEquals(1, st.sortedFor(TaskKind.DONE).size)

        st.softDeleteTask(t.id)
        c = AppSelectors.taskCounts(st.tasks, st.deleted.size, st.today)
        assertEquals(1, c.deleted)
        st.restoreTask(t.id)
        assertEquals(0, AppSelectors.taskCounts(st.tasks, st.deleted.size, st.today).deleted)
        assertEquals("2026-12-17", checkNotNull(st.taskById(t.id)).due)
    }

    @Test fun recordsFlowToDashboardActivityAndShareSelectors() {
        val st = state()
        val t = st.create("写代码", dueMs = isoToMs("2026-12-17", zone))
        val start = epoch("2026-12-17T09:00:00")
        st.addRecord(Record(id = "r1", kind = Record.KIND_FOCUS, startMs = start, endMs = start + 1500_000, sec = 1500, taskId = t.id))
        val digest = AppSelectors.activityDigest(st.records, st.today, zone)
        assertEquals(25, digest.today.focusMinutes)
        assertEquals(1, digest.todayStats.sessions)
        assertEquals(25, digest.weekStats.focusMinutes)
        assertEquals(25, digest.monthStats.focusMinutes)
        assertTrue(digest.timeline.isNotEmpty())
    }

    @Test fun emptySourcesProduceRealZeros() {
        val st = state()
        val c = AppSelectors.taskCounts(st.tasks, st.deleted.size, st.today)
        assertEquals(0, c.today + c.due + c.all + c.done + c.deleted)
        val d = AppSelectors.activityDigest(st.records, st.today, zone)
        assertEquals(0, d.today.focusMinutes)
        assertEquals(0, d.todayStats.sessions)
        assertNotNull(d.timeline)
        assertTrue(d.weekBars.isNotEmpty())
    }
}

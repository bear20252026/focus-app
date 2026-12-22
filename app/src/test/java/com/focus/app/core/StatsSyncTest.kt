package com.focus.app.core
import com.focus.app.domain.model.TaskKind

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 增 / 勾完成 / 删除 / 恢复 / 彻底清除后，计数与列表即时同步；统计全部来自真实记录。 */
class StatsSyncTest {

    private fun state() = SessionHarness(FixedClock(epoch("2026-12-13T10:00:00")))

    @Test
    fun addTaskShowsInCountsAndList() {
        val st = state()
        val allBefore = st.count(TaskKind.ALL)
        st.addTask(Task(id = "t1", title = "读一章书", due = st.today))
        assertEquals(allBefore + 1, st.count(TaskKind.ALL))
        assertEquals(1, st.count(TaskKind.TODAY))
        assertTrue(st.tasks.any { it.id == "t1" })
    }

    @Test
    fun toggleDoneMovesBetweenTodayAndDone() {
        val st = state()
        st.addTask(Task(id = "t1", title = "A", due = st.today))
        assertEquals(1, st.count(TaskKind.TODAY))
        assertEquals(0, st.count(TaskKind.DONE))
        st.toggleTaskDone("t1")
        assertEquals(0, st.count(TaskKind.TODAY))
        assertEquals(1, st.count(TaskKind.DONE))
    }

    @Test
    fun softDeleteAddsToRecycleBinAndRestoreBringsBack() {
        val st = state()
        st.addTask(Task(id = "t1", title = "A", due = st.today))
        st.softDeleteTask("t1")
        assertEquals(1, st.deleted.size)
        assertEquals(1, st.count(TaskKind.DELETED))
        assertFalse(st.tasks.any { it.id == "t1" })

        st.restoreTask("t1")
        assertEquals(0, st.deleted.size)
        assertTrue(st.tasks.any { it.id == "t1" })
    }

    @Test
    fun purgeRemovesForever() {
        val st = state()
        st.addTask(Task(id = "t1", title = "A"))
        st.softDeleteTask("t1")
        st.purgeTask("t1")
        assertEquals(0, st.deleted.size)
    }

    @Test
    fun statsAreDerivedFromRealRecords() {
        val st = state()
        st.addRecord(Record("t1", 600, 625, 1500, st.today)) // 25 分钟
        assertEquals(1, st.stats.sessions)
        assertEquals(25, st.stats.focusMinutes)
        assertEquals(1500, st.stats.focusSec)
        assertEquals(1, st.segmentsToday())
        assertEquals(25, st.minutes(DateRange.TODAY))
    }
}

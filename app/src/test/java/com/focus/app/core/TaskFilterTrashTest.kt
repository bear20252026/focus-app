package com.focus.app.core
import com.focus.app.domain.model.TaskKind

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * R30 P1-D 线任务筛选 / 回收站回归锁（纯 JVM，注入 [FixedClock] + [MemoryStore]）。
 *
 * 覆盖：
 * - TODAY 口径 = 今天到期 **或已逾期**（未完成、due <= 今天）；已完成的逾期任务不进 TODAY；
 * - 明天到期不进 TODAY，落在 DUE；
 * - 软删进入回收站；恢复保留 done 状态；彻底删除 / 清空回收站行为正确。
 */
class TaskFilterTrashTest {

    private fun clock() = FixedClock(epoch("2026-12-14T10:00:00"))

    private fun todayTask(st: SessionHarness, title: String, due: String, done: Boolean = false): Task {
        val dueMs = isoToMs(due, st.clock.zone())
        val t = st.create(title, note = "", dueMs = dueMs, estMin = 25)
        if (done) st.toggleTaskDone(t.id)
        return checkNotNull(st.taskById(t.id))
    }

    @Test
    fun todayFilter_includesTodayAndOverdue_excludesDoneAndTomorrow() {
        val st = SessionHarness(clock())
        val today = st.today
        val yesterday = LocalDate.parse(today).minusDays(1).toString()
        val tomorrow = LocalDate.parse(today).plusDays(1).toString()

        val dueToday = todayTask(st, "今天到期", today)
        val overdue = todayTask(st, "已逾期", yesterday)
        val doneOverdue = todayTask(st, "已完成的逾期", yesterday, done = true)
        val dueTomorrow = todayTask(st, "明天到期", tomorrow)

        val todayList = st.filter(TaskKind.TODAY)
        val ids = todayList.map { it.id }.toSet()
        assertTrue("今天到期进 TODAY", ids.contains(dueToday.id))
        assertTrue("逾期进 TODAY", ids.contains(overdue.id))
        assertFalse("已完成的逾期不进 TODAY", ids.contains(doneOverdue.id))
        assertFalse("明天到期不进 TODAY", ids.contains(dueTomorrow.id))
        assertEquals(2, st.count(TaskKind.TODAY))

        val dueList = st.filter(TaskKind.DUE)
        assertTrue("明天到期进 DUE", dueList.any { it.id == dueTomorrow.id })
    }

    @Test
    fun softDeleteMovesToTrash_restoreKeepsDone() {
        val st = SessionHarness(clock())
        val t = todayTask(st, "要删除的任务", st.today, done = true)

        st.softDeleteTask(t.id)
        assertTrue("软删后不在活动列表", st.tasks.none { it.id == t.id })
        assertEquals(1, st.count(TaskKind.DELETED))
        val trashed = st.deleted.first()
        assertEquals("回收站快照保留 done", true, trashed.snapshot?.done)

        st.restoreTask(t.id)
        val restored = checkNotNull(st.taskById(t.id))
        assertTrue("恢复后回到活动列表", restored.done)
        assertEquals(0, st.count(TaskKind.DELETED))
    }

    @Test
    fun purgeRemovesOnlyTrashedTask() {
        val st = SessionHarness(clock())
        val keep = todayTask(st, "保留", st.today)
        val gone = todayTask(st, "删除", st.today)

        st.softDeleteTask(gone.id)
        st.purgeTask(gone.id)

        assertEquals(0, st.count(TaskKind.DELETED))
        assertTrue("未删除任务保留", st.taskById(keep.id) != null)
    }

    @Test
    fun clearDeletedEmptiesTrash() {
        val st = SessionHarness(clock())
        val a = todayTask(st, "甲", st.today)
        val b = todayTask(st, "乙", st.today)
        st.softDeleteTask(a.id)
        st.softDeleteTask(b.id)
        assertEquals(2, st.count(TaskKind.DELETED))

        st.clearDeleted()
        assertEquals(0, st.count(TaskKind.DELETED))
    }

    @Test
    fun predicates_matchTodayOrOverdueRule() {
        val st = SessionHarness(clock())
        val today = st.today
        val yesterday = LocalDate.parse(today).minusDays(1).toString()

        val overdue = todayTask(st, "逾期", yesterday)
        val todayTask2 = todayTask(st, "今天", today)

        assertTrue(TaskPredicates.isOverdue(overdue, today))
        assertFalse(TaskPredicates.isOverdue(todayTask2, today))
        assertTrue(TaskPredicates.isDueTodayOrOverdue(overdue, today))
        assertTrue(TaskPredicates.isDueTodayOrOverdue(todayTask2, today))
    }
}

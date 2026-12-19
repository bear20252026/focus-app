package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R31 #6：任务「完成态」撤销回归。
 *
 * 覆盖：
 *  - 未完成 → 完成后，再次 toggle（撤销）回到未完成，标题 / 时长等字段与原任务一致；
 *  - 撤销决策纯谓词：仅未完成→完成可撤销，取消完成不弹撤销。
 */
class R31CompleteUndoTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun completingThenUndoRestoresInconsistentStateBackToIncomplete() {
        val store = MemoryStore()
        val a = AppState(store, clock())
        val orig = Task(id = "t1", title = "写报告", minutes = 25)
        a.addTask(orig)

        // 未完成 → 完成
        a.toggleTaskDone("t1")
        assertTrue(a.taskById("t1")!!.done)

        // 撤销（再次 toggle）→ 未完成
        a.toggleTaskDone("t1")
        val back = a.taskById("t1")!!
        assertFalse(back.done)
        assertEquals(orig.title, back.title)
        assertEquals(orig.minutes, back.minutes)
        assertEquals(orig.plannedMinutes, back.plannedMinutes)
    }

    @Test
    fun undoOnlyOfferedWhenCompletingAnIncompleteTask() {
        assertTrue(TaskPredicates.shouldOfferDoneUndo(wasDone = false))
        assertFalse(TaskPredicates.shouldOfferDoneUndo(wasDone = true))
    }
}

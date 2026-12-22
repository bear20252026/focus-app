package com.focus.app.ui.feature.tasks

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 任务详情草稿 SavedStateHandle 存活契约（#13 §4.5）：配置变更（同一 handle 重建 VM）
 * 与进程死亡（导出保存态 → 重建 handle）后草稿必须回填，不丢失标题 / 备注 / 到期日 / 时段 / 时长。
 */
class TaskDraftSavedStateTest {

    private val sample = TaskDraft(
        taskId = "t-1",
        title = "写周报",
        note = "汇总本周进展",
        due = "2026-12-21",
        slot = "morning",
        minutes = 30,
        plannedMinutes = 90,
    )

    @Test
    fun `draft survives configuration change and process death`() {
        val h1 = SavedStateHandle()
        val store1 = TaskDraftStore(h1)
        store1.setDraft(sample)

        // 配置变更：同一 handle 上重建 store，草稿回填。
        assertEquals(sample, TaskDraftStore(h1).draft)

        // 进程死亡：导出保存态，重建 handle 注入恢复态，草稿完整还原。
        val restored = SavedStateHandle(store1.snapshot())
        assertEquals(sample, TaskDraftStore(restored).draft)
    }

    @Test
    fun `empty handle reads draft defaults`() {
        val store = TaskDraftStore(SavedStateHandle())
        assertEquals(TaskDraft(), store.draft)
    }

    @Test
    fun `clear removes all draft keys`() {
        val handle = SavedStateHandle()
        val store = TaskDraftStore(handle)
        store.setDraft(sample)
        store.clear()
        assertEquals(TaskDraft(), store.draft)
    }
}

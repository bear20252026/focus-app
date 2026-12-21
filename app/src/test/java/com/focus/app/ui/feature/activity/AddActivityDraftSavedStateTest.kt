package com.focus.app.ui.feature.activity

import androidx.lifecycle.SavedStateHandle
import com.focus.app.domain.model.ActivityRecord
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 添加活动草稿 SavedStateHandle 存活契约（#13 §4.5）：配置变更 / 进程死亡后
 * 类型、标签、起止时间、关联任务与多行工作内容必须回填。
 */
class AddActivityDraftSavedStateTest {

    private val sample = AddActivityDraft(
        kind = ActivityRecord.KIND_READING,
        label = "读书",
        startMs = 1_700_000_000_000L,
        endMs = 1_700_000_900_000L,
        taskId = "t-7",
        detailRows = listOf("第一章", "第二章"),
    )

    @Test
    fun `draft survives configuration change and process death`() {
        val h1 = SavedStateHandle()
        val store1 = AddActivityDraftStore(h1)
        store1.setDraft(sample)

        assertEquals(sample, AddActivityDraftStore(h1).draft)

        val restored = SavedStateHandle(store1.snapshot())
        assertEquals(sample, AddActivityDraftStore(restored).draft)
    }

    @Test
    fun `empty handle reads draft defaults`() {
        val store = AddActivityDraftStore(SavedStateHandle())
        assertEquals(AddActivityDraft(), store.draft)
    }

    @Test
    fun `clear removes all draft keys`() {
        val handle = SavedStateHandle()
        val store = AddActivityDraftStore(handle)
        store.setDraft(sample)
        store.clear()
        assertEquals(AddActivityDraft(), store.draft)
    }
}

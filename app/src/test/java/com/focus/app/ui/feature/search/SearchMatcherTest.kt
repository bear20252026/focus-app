package com.focus.app.ui.feature.search

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.Task
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 搜索匹配纯函数契约（SearchViewModel 读侧逻辑，纯 JVM 可测）。 */
class SearchMatcherTest {

    private val task = Task(id = "t-1", title = "写周报", note = "汇总进展")
    private val record = ActivityRecord(
        id = "r-1",
        kind = ActivityRecord.KIND_READING,
        label = "读书",
        startMs = 0L,
        endMs = 60_000L,
        sec = 60,
        detail = "读完第一章",
    )

    @Test
    fun `blank query matches every task and record`() {
        assertTrue(SearchMatcher.matchTask(task, ""))
        assertTrue(SearchMatcher.matchTask(task, "   "))
        assertTrue(SearchMatcher.matchRecord(record, ""))
    }

    @Test
    fun `task matches title or note case insensitively`() {
        val english = Task(id = "t-2", title = "Weekly Plan", note = "")
        assertTrue(SearchMatcher.matchTask(task, "周报"))
        assertTrue(SearchMatcher.matchTask(english, "weekly"))
        assertFalse(SearchMatcher.matchTask(task, "不存在的关键词"))
    }

    @Test
    fun `record matches label or detail`() {
        assertTrue(SearchMatcher.matchRecord(record, "读书"))
        assertTrue(SearchMatcher.matchRecord(record, "第一章"))
        assertFalse(SearchMatcher.matchRecord(record, "跑步"))
    }
}

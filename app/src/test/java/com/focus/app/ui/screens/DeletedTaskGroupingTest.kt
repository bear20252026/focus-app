package com.focus.app.ui.screens

import com.focus.app.domain.model.DeletedTask
import com.focus.app.ui.feature.tasks.groupDeletedByLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WO-1 回归：回收站条目按日期标签预分组（纯逻辑，不依赖 Compose 运行时 / LazyColumn）。
 *
 * 旧实现在 `items {}` 内变异 `var lastLabel` 判组；本用例锁定 [groupDeletedByLabel] 的口径：
 * - 保留原列表首次出现顺序；
 * - 空 / 空白标签回退到今日标签；
 * - 同标签条目归入同一组，组内顺序保持原列表顺序。
 */
class DeletedTaskGroupingTest {

    private fun deleted(id: String, label: String) = DeletedTask(
        id = id,
        title = "task-$id",
        whenLabel = label,
    )

    @Test
    fun groupsByLabel_preservesFirstOccurrenceOrder() {
        val items = listOf(
            deleted("a", "Today"),
            deleted("b", "Yesterday"),
            deleted("c", "Today"),
            deleted("d", "Older"),
        )

        val groups = groupDeletedByLabel(items, "Today")

        assertEquals(listOf("Today", "Yesterday", "Older"), groups.map { it.label })
        assertEquals(listOf("a", "c"), groups.first { it.label == "Today" }.items.map { it.id })
        assertEquals(listOf("b"), groups.first { it.label == "Yesterday" }.items.map { it.id })
        assertEquals(listOf("d"), groups.first { it.label == "Older" }.items.map { it.id })
    }

    @Test
    fun blankLabelsFallBackToTodayLabel() {
        val items = listOf(
            deleted("a", ""),
            deleted("b", "   "),
            deleted("c", "Yesterday"),
            deleted("d", ""),
        )

        val groups = groupDeletedByLabel(items, "Today")

        assertEquals(listOf("Today", "Yesterday"), groups.map { it.label })
        val todayGroup = groups.first { it.label == "Today" }
        assertEquals(listOf("a", "b", "d"), todayGroup.items.map { it.id })
    }

    @Test
    fun emptyInputYieldsNoGroups() {
        assertTrue(groupDeletedByLabel(emptyList(), "Today").isEmpty())
    }

    @Test
    fun singleGroupContainsAllMatchingItems() {
        val items = listOf(deleted("x", "Yesterday"), deleted("y", "Yesterday"))
        val groups = groupDeletedByLabel(items, "Today")

        assertEquals(1, groups.size)
        assertEquals(listOf("x", "y"), groups.single().items.map { it.id })
    }
}

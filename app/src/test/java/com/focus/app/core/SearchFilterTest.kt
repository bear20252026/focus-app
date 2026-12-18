package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R29 P1-04 / B-22：搜索纯逻辑单测——全量任务过滤（不再截断前 20 条）、
 * 完成态过滤、空查询过滤钮禁用、忽略大小写。纯 JVM，不引 Robolectric。
 */
class SearchFilterTest {

    private fun tasks(n: Int): List<Task> =
        (0 until n).map { i ->
            Task(id = "t$i", title = "任务条目 $i", done = i % 2 == 0)
        }

    @Test
    fun matchesBeyondFirstTwentyAreReachable() {
        val all = tasks(25)
        // 第 25 条（索引 24）标题命中唯一样例；截断前 20 时不应命中。
        val target = all[24].copy(title = "唯一关键词 北极光")
        val list = all.toMutableList().also { it[24] = target }

        val hit = SearchFilter.filter(list, "北极光", SearchFilter.FILTER_ALL)
        assertEquals(1, hit.size)
        assertEquals("t24", hit[0].id)
    }

    @Test
    fun filterAllOpenAndDoneRespectCompletionState() {
        val list = tasks(6) // 索引 0,2,4 done；1,3,5 open
        assertEquals(6, SearchFilter.filter(list, "", SearchFilter.FILTER_ALL).size)
        assertEquals(3, SearchFilter.filter(list, "", SearchFilter.FILTER_OPEN).size)
        assertEquals(3, SearchFilter.filter(list, "", SearchFilter.FILTER_DONE).size)
        assertTrue(SearchFilter.filter(list, "", SearchFilter.FILTER_OPEN).all { !it.done })
        assertTrue(SearchFilter.filter(list, "", SearchFilter.FILTER_DONE).all { it.done })
    }

    @Test
    fun queryIsCaseInsensitive() {
        val list = listOf(Task(id = "a", title = "Write REPORT outline"))
        assertEquals(1, SearchFilter.filter(list, "report", SearchFilter.FILTER_ALL).size)
        assertEquals(1, SearchFilter.filter(list, "REPORT", SearchFilter.FILTER_ALL).size)
    }

    @Test
    fun filterDisabledOnBlankQuery() {
        assertFalse(SearchFilter.filterEnabled(""))
        assertFalse(SearchFilter.filterEnabled("   "))
        assertTrue(SearchFilter.filterEnabled("report"))
    }

    @Test
    fun emptyQueryStillAppliesCompletionFilter() {
        val list = tasks(10) // 偶数索引 done；奇数 open，各 5 条
        assertEquals(5, SearchFilter.filter(list, "   ", SearchFilter.FILTER_OPEN).size)
        assertEquals(5, SearchFilter.filter(list, "   ", SearchFilter.FILTER_DONE).size)
    }
}

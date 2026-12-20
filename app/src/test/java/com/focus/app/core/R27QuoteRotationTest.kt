package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R27 引言库与实例内轮播单测：
 * 1) 100 句完整、非空、纯英文（不含中日韩字符）；
 * 2) 索引推进纯函数 +1，99 → 0 回绕；
 * 3) 同一实例内重复读取 / 重组保持同一句；缓存按实例隔离，不跨实例泄漏。
 *
 * 跨冷启动的上一次下标持久化由领域设置仓库承担，不在本纯 JVM 集合内覆盖。
 */
class R27QuoteRotationTest {

    // ---------- 素材完整性 ----------

    @Test fun library_has_exactly_100_quotes() {
        assertEquals(100, QuotesEn.count)
        assertEquals(100, QuotesEn.items.size)
    }

    @Test fun all_quotes_and_bylines_non_blank_and_ascii_english_only() {
        val cjk = Regex("[\\u3000-\\u303f\\u3400-\\u4dbf\\u4e00-\\u9fff\\uff00-\\uffef]")
        QuotesEn.items.forEachIndexed { i, q ->
            assertTrue("item $i text blank", q.text.isNotBlank())
            assertTrue("item $i byline blank", q.byline.isNotBlank())
            assertFalse("item $i text has CJK: ${q.text}", cjk.containsMatchIn(q.text))
            assertFalse("item $i byline has CJK: ${q.byline}", cjk.containsMatchIn(q.byline))
            assertTrue("item $i byline should start with em dash", q.byline.startsWith("\u2014 "))
            assertFalse("item $i still has raw separator", q.text.contains(" / "))
        }
        assertTrue(QuotesEn.items[0].text.contains("\n"))
        assertTrue(QuotesEn.items[0].text.contains("unforgiving minute"))
        assertEquals("\u2014 Rudyard Kipling, If\u2014", QuotesEn.items[0].byline)
    }

    // ---------- 索引推进纯函数 ----------

    @Test fun next_index_increments_and_wraps_at_100() {
        assertEquals(0, QuotesEn.nextIndex(-1))
        assertEquals(1, QuotesEn.nextIndex(0))
        assertEquals(99, QuotesEn.nextIndex(98))
        assertEquals(0, QuotesEn.nextIndex(99))
    }

    // ---------- 实例内轮播 ----------

    @Test fun fresh_instance_starts_at_first_quote() {
        assertSame(QuotesEn.items[0], QuoteRotation().current())
    }

    @Test fun initial_index_advances_from_given_position() {
        assertSame(QuotesEn.items[1], QuoteRotation(initialIndex = 0).current())
        assertSame(QuotesEn.items[0], QuoteRotation(initialIndex = 99).current())
    }

    @Test fun same_instance_keeps_same_quote_on_repeated_reads() {
        val rotation = QuoteRotation()
        val first = rotation.current()
        repeat(20) { assertSame(first, rotation.current()) }
    }

    @Test fun reset_for_test_clears_instance_cache_only() {
        val rotation = QuoteRotation()
        val first = rotation.current()
        rotation.resetForTest()
        assertNotEquals(first.text, rotation.current())
    }

    @Test fun instances_do_not_share_cache_across_rotations() {
        val first = QuoteRotation().current()
        assertSame(QuotesEn.items[0], first)

        val other = QuoteRotation()
        assertSame(QuotesEn.items[0], other.current())
    }

    @Test fun app_state_quote_memoized_per_instance() {
        val state = AppState(clock())
        val first = state.quote
        assertSame(QuotesEn.items[0], first)
        repeat(5) { assertSame(first, state.quote) }
    }

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))
}

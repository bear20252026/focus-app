package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R27 引言库与冷启动轮播单测：
 * 1) 100 句完整、非空、纯英文（不含中日韩字符）；
 * 2) 每次冷读推进一条（+1，99 → 0 回绕），首启从 0 开始；
 * 3) 同一实例内重复读取 / 重组保持同一句且不再写盘；缓存按实例隔离，不跨实例泄漏。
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
            // 诗句分隔符 " / " 已在静态初始化时折叠成换行，展示串里不得再有原始分隔符。
            assertFalse("item $i still has raw separator", q.text.contains(" / "))
        }
        // 多行诗句折成换行；首句即图3 同款两行。
        assertTrue(QuotesEn.items[0].text.contains("\n"))
        assertTrue(QuotesEn.items[0].text.contains("unforgiving minute"))
        assertEquals("\u2014 Rudyard Kipling, If\u2014", QuotesEn.items[0].byline)
    }

    // ---------- 索引推进纯函数 ----------

    @Test fun next_index_increments_and_wraps_at_100() {
        assertEquals(0, QuotesEn.nextIndex(-1)) // 首启：无历史 → 第 1 条
        assertEquals(1, QuotesEn.nextIndex(0))
        assertEquals(99, QuotesEn.nextIndex(98))
        assertEquals(0, QuotesEn.nextIndex(99)) // 第 100 条之后回绕到第 1 条
    }

    // ---------- 冷读推进 + 持久化 ----------

    @Test fun each_cold_read_advances_once_and_persists() {
        val store = MemoryStore()
        assertEquals(-1, store.getInt(QuoteRotation.KEY, -1)) // 尚无索引（-1）

        // 第 1 次冷读 → 第 1 条
        assertSame(QuotesEn.items[0], QuoteRotation(store).current())
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))

        // 新实例（下一次冷启动）→ 第 2 条
        assertSame(QuotesEn.items[1], QuoteRotation(store).current())
        assertEquals(1, store.getInt(QuoteRotation.KEY, -1))

        // 第 3 次冷读 → 第 3 条
        assertSame(QuotesEn.items[2], QuoteRotation(store).current())
        assertEquals(2, store.getInt(QuoteRotation.KEY, -1))
    }

    @Test fun hundred_cold_reads_cycle_back_to_first() {
        val store = MemoryStore()
        val seen = ArrayList<Quote>()
        repeat(100) {
            seen.add(QuoteRotation(store).current())
        }
        assertEquals(QuotesEn.items, seen) // 第 1..100 条各出现一次
        assertEquals(99, store.getInt(QuoteRotation.KEY, -1))

        // 第 101 次冷读：99 → 0 回绕
        assertSame(QuotesEn.items[0], QuoteRotation(store).current())
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))
    }

    @Test fun wrap_from_stored_99_goes_to_0() {
        val store = MemoryStore()
        store.putInt(QuoteRotation.KEY, 99)
        assertSame(QuotesEn.items[0], QuoteRotation(store).current())
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))
    }

    // ---------- 同一实例内保持不变 ----------

    @Test fun same_instance_keeps_same_quote_on_repeated_reads() {
        val store = MemoryStore()
        val rotation = QuoteRotation(store)
        val first = rotation.current()
        repeat(20) { assertSame(first, rotation.current()) }
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))
    }

    @Test fun reset_for_test_clears_instance_cache_only() {
        val store = MemoryStore()
        val rotation = QuoteRotation(store)
        val first = rotation.current()
        rotation.resetForTest()
        // 清缓存后再次冷读会按持久化下标推进到下一条，缓存不跨实例保留。
        assertNotEquals(first.text, rotation.current())
        assertEquals(1, store.getInt(QuoteRotation.KEY, -1))
    }

    @Test fun instances_do_not_share_cache_across_stores() {
        val store = MemoryStore()
        val first = QuoteRotation(store).current()
        assertSame(QuotesEn.items[0], first)

        // 另一 store 独立计数：不命中本实例缓存，也不被污染。
        val other = MemoryStore()
        assertSame(QuotesEn.items[0], QuoteRotation(other).current())
        assertEquals(0, other.getInt(QuoteRotation.KEY, -1))
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))
    }

    @Test fun app_state_quote_memoized_per_instance() {
        val store = MemoryStore()
        val state = AppState(store)
        val first = state.quote
        assertSame(QuotesEn.items[0], first)
        // 同一 AppState 实例重复读取仍返回同一句，不再写盘。
        repeat(5) { assertSame(first, state.quote) }
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))
    }

    private fun assertSame(expected: Quote, actual: Quote) {
        assertTrue("expected ${expected.byline} but was ${actual.byline}", expected === actual)
    }
}

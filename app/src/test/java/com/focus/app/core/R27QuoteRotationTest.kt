package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * R27 引言库与冷启动轮播单测：
 * 1) 100 句完整、非空、纯英文（不含中日韩字符）；
 * 2) 每次进程冷启动推进一条（+1，99 → 0 回绕），首启从 0 开始；
 * 3) 同一次启动内重复读取 / 重建 AppState / 重复组合均保持同一句，且不再写盘。
 */
class R27QuoteRotationTest {

    @Before fun resetProcess() {
        QuoteRotation.resetForTest()
    }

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

    // ---------- 冷启动推进 + 持久化 ----------

    @Test fun each_cold_start_advances_once_and_persists() {
        val store = MemoryStore()
        assertEquals(-1, store.getInt(QuoteRotation.KEY, -1)) // 尚无索引（-1）

        // 第 1 次启动 → 第 1 条
        assertSame(QuotesEn.items[0], QuoteRotation.current(store))
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))

        // 完全退出后第 2 次启动 → 第 2 条
        QuoteRotation.resetForTest()
        assertSame(QuotesEn.items[1], QuoteRotation.current(store))
        assertEquals(1, store.getInt(QuoteRotation.KEY, -1))

        // 第 3 次启动 → 第 3 条
        QuoteRotation.resetForTest()
        assertSame(QuotesEn.items[2], QuoteRotation.current(store))
        assertEquals(2, store.getInt(QuoteRotation.KEY, -1))
    }

    @Test fun hundred_cold_starts_cycle_back_to_first() {
        val store = MemoryStore()
        val seen = ArrayList<Quote>()
        repeat(100) {
            QuoteRotation.resetForTest()
            seen.add(QuoteRotation.current(store))
        }
        assertEquals(QuotesEn.items, seen) // 第 1..100 条各出现一次
        assertEquals(99, store.getInt(QuoteRotation.KEY, -1))

        // 第 101 次冷启动：99 → 0 回绕
        QuoteRotation.resetForTest()
        assertSame(QuotesEn.items[0], QuoteRotation.current(store))
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))
    }

    @Test fun wrap_from_stored_99_goes_to_0() {
        val store = MemoryStore()
        store.putInt(QuoteRotation.KEY, 99)
        assertSame(QuotesEn.items[0], QuoteRotation.current(store))
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))
    }

    // ---------- 同一次启动内保持不变 ----------

    @Test fun same_process_keeps_same_quote_on_repeated_reads() {
        val store = MemoryStore()
        val first = QuoteRotation.current(store)
        repeat(20) { assertSame(first, QuoteRotation.current(store)) }
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))
    }

    @Test fun same_process_new_appstate_and_other_stores_do_not_advance() {
        val store = MemoryStore()
        val first = AppState(store).quote
        assertSame(QuotesEn.items[0], first)
        // 同进程内重建 AppState（如 Activity recreate / 重组）仍返回同一句，不推进。
        repeat(5) { assertSame(first, AppState(store).quote) }
        assertEquals(0, store.getInt(QuoteRotation.KEY, -1))

        // 同进程即使拿到别的 store，也命中进程缓存，不推进、不污染新 store。
        val other = MemoryStore()
        assertSame(first, QuoteRotation.current(other))
        assertEquals(-1, other.getInt(QuoteRotation.KEY, -1))

        // 下一次冷启动才换成下一条（且与本次不同）。
        QuoteRotation.resetForTest()
        val second = AppState(store).quote
        assertNotEquals(first.text, second.text)
        assertSame(QuotesEn.items[1], second)
        assertEquals(1, store.getInt(QuoteRotation.KEY, -1))
    }

    private fun assertSame(expected: Quote, actual: Quote) {
        assertTrue("expected ${expected.byline} but was ${actual.byline}", expected === actual)
    }
}

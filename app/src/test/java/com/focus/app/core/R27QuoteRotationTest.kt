package com.focus.app.core

import com.focus.app.domain.model.Lang
import com.focus.app.domain.usecase.QuoteCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R27 本地化引言库与实例内轮播单测（#13 §1.7 / WO-4）：
 * 1) ZH / EN 两套条目完整、非空、署名以破折号起头；
 * 2) 索引推进纯函数 +1，对当前语种条数取模回绕；
 * 3) 同一实例内重复读取 / 重组保持同一句；缓存按实例隔离，不跨实例泄漏。
 *
 * 跨冷启动的上一次下标持久化由领域设置仓库承担，不在本纯 JVM 集合内覆盖。
 */
class R27QuoteRotationTest {

    // ---------- 素材完整性 ----------

    @Test fun catalog_hasNonEmptyLocizedSets() {
        assertTrue(QuoteCatalog.count(Lang.ZH) > 0)
        assertTrue(QuoteCatalog.count(Lang.EN) > 0)
        QuoteCatalog.quotes(Lang.ZH).forEachIndexed { i, q ->
            assertTrue("ZH item $i text blank", q.text.isNotBlank())
            assertTrue("ZH item $i byline blank", q.byline.isNotBlank())
            assertTrue("ZH item $i byline should start with em dash", q.byline.startsWith("\u2014 "))
        }
        QuoteCatalog.quotes(Lang.EN).forEachIndexed { i, q ->
            assertTrue("EN item $i text blank", q.text.isNotBlank())
            assertTrue("EN item $i byline blank", q.byline.isNotBlank())
            assertTrue("EN item $i byline should start with em dash", q.byline.startsWith("\u2014 "))
        }
    }

    @Test fun zhSet_isIndependentFromEnSet() {
        // 两套本地化条目互不串色：首条正文不相等。
        assertNotEquals(
            QuoteCatalog.quotes(Lang.ZH)[0].text,
            QuoteCatalog.quotes(Lang.EN)[0].text,
        )
    }

    // ---------- 索引推进纯函数 ----------

    @Test fun next_index_increments_and_wraps_perLanguage() {
        listOf(Lang.ZH, Lang.EN).forEach { lang ->
            val n = QuoteCatalog.count(lang)
            assertEquals(0, QuoteCatalog.nextIndex(-1, lang))
            assertEquals(1, QuoteCatalog.nextIndex(0, lang))
            assertEquals(n - 1, QuoteCatalog.nextIndex(n - 2, lang))
            assertEquals(0, QuoteCatalog.nextIndex(n - 1, lang))
        }
    }

    // ---------- 实例内轮播 ----------

    @Test fun fresh_instance_starts_at_first_quote() {
        assertSame(QuoteCatalog.quotes(Lang.SYSTEM)[0], QuoteRotation().current())
    }

    @Test fun initial_index_advances_from_given_position() {
        assertSame(QuoteCatalog.quotes(Lang.SYSTEM)[1], QuoteRotation(initialIndex = 0).current())
        val last = QuoteCatalog.count(Lang.SYSTEM) - 1
        assertSame(QuoteCatalog.quotes(Lang.SYSTEM)[0], QuoteRotation(initialIndex = last).current())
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
        assertSame(QuoteCatalog.quotes(Lang.SYSTEM)[0], first)

        val other = QuoteRotation()
        assertSame(QuoteCatalog.quotes(Lang.SYSTEM)[0], other.current())
    }

    @Test fun app_state_quote_memoized_per_instance() {
        val state = SessionHarness(clock())
        val first = state.quote
        assertSame(QuoteCatalog.quotes(state.lang)[0], first)
        repeat(5) { assertSame(first, state.quote) }
    }

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))
}

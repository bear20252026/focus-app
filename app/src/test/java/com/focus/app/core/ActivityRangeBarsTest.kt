package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId

/**
 * 近期活动三段区间按日聚合（R17 P0-2）锁定：纯 JVM 单测，数据全部来自 [AppState.records]
 * 与 [Repo.dailyBuckets] 纯函数，不写死计数、不读时钟外的时间源。
 *
 * 覆盖：空数据全 0；过去 10 天正好 10 根柱；本月只算当月（跨月边界剔除）；
 * 周段 7 根；非 focus（休息 / 读书）不计入时段柱。
 */
class ActivityRangeBarsTest {

    @JvmField
    @Rule
    val tz = FixedTimezoneRule()

    private val zone: ZoneId = TEST_ZONE

    @Test
    fun last10_emptyRecords_allBarsZero() {
        val buckets = Repo.dailyBuckets(emptyList(), DateRange.LAST_10, "2026-12-16", zone)
        assertEquals(10, buckets.size)
        assertTrue(buckets.all { it.count == 0 })
    }

    @Test
    fun last10_exactlyTenBars_oldestFirstWindow() {
        val clock = FixedClock(epoch("2026-12-16T10:00:00"))
        val st = SessionHarness(clock)
        st.addRecord(Record("a", 300, 310, 600, "2026-12-16"))

        val buckets = st.dailyBuckets(DateRange.LAST_10)
        assertEquals(10, buckets.size)
        assertEquals("2026-12-07", buckets[0].iso)
        assertEquals("2026-12-16", buckets[9].iso)
        assertEquals(1, buckets[9].count)
        assertEquals(0, buckets[0].count)
    }

    @Test
    fun month_excludesPreviousAndNextMonth() {
        val clock = FixedClock(epoch("2026-03-31T23:00:00"))
        val st = SessionHarness(clock)
        st.addRecord(Record("a", 300, 310, 600, "2026-03-31"))
        st.addRecord(Record("b", 300, 310, 600, "2026-02-28"))
        st.addRecord(Record("c", 300, 310, 600, "2026-04-01"))

        val buckets = st.dailyBuckets(DateRange.MONTH)
        assertEquals(31, buckets.size)
        assertEquals(1, buckets.sumOf { it.count })
        assertEquals(1, st.rangeStats(DateRange.MONTH).sessions)
        assertEquals("2026-03-01", st.rangeStartIso(DateRange.MONTH))
    }

    @Test
    fun month_nonLeapFebruary_hasTwentyEightBars() {
        val buckets = Repo.dailyBuckets(emptyList(), DateRange.MONTH, "2026-02-10", zone)
        assertEquals(28, buckets.size)
        assertEquals("2026-02-01", buckets.first().iso)
        assertEquals("2026-02-28", buckets.last().iso)
    }

    @Test
    fun week_sevenBars_oldestFirst() {
        val clock = FixedClock(epoch("2026-12-16T10:00:00"))
        val st = SessionHarness(clock)
        st.addRecord(Record("x", 700, 725, 1500, "2026-12-16"))
        st.addRecord(Record("y", 100, 110, 600, "2026-12-15"))

        val buckets = st.dailyBuckets(DateRange.WEEK)
        assertEquals(7, buckets.size)
        assertEquals("2026-12-10", buckets[0].iso)
        assertEquals("2026-12-16", buckets[6].iso)
        assertEquals(1, buckets[5].count)
        assertEquals(1, buckets[6].count)
    }

    @Test
    fun nonFocusRecords_notCountedInBars() {
        val clock = FixedClock(epoch("2026-12-16T10:00:00"))
        val st = SessionHarness(clock)
        st.addRecord(Record("s", 300, 310, 300, "2026-12-16").copy(kind = Record.KIND_SHORT))
        st.addRecord(Record("r", 300, 310, 600, "2026-12-16").copy(kind = Record.KIND_READING))

        val buckets = st.dailyBuckets(DateRange.LAST_10)
        assertEquals(0, buckets[9].count)
        assertEquals(0, st.rangeStats(DateRange.LAST_10).sessions)
    }

    @Test
    fun barWidthAndLabelDensityAdaptToBucketCount() {
        // 7 天：宽柱 + 全标签；10 天：中柱 + 全标签；本月：细柱 + 稀疏标签（首尾 + 每 5 天）。
        assertEquals(0, com.focus.app.ui.feature.activity.barWidthMode(7))
        assertEquals(1, com.focus.app.ui.feature.activity.barWidthMode(10))
        assertEquals(2, com.focus.app.ui.feature.activity.barWidthMode(31))
        assertEquals(2, com.focus.app.ui.feature.activity.barWidthMode(28))
        assertTrue(com.focus.app.ui.feature.activity.barLabelVisible(10, 3))
        assertFalse(com.focus.app.ui.feature.activity.barLabelVisible(31, 3))
        assertTrue(com.focus.app.ui.feature.activity.barLabelVisible(31, 0))
        assertTrue(com.focus.app.ui.feature.activity.barLabelVisible(31, 4)) // 第 5 天
        assertTrue(com.focus.app.ui.feature.activity.barLabelVisible(31, 30)) // 末位
        val shown = (0 until 31).count { com.focus.app.ui.feature.activity.barLabelVisible(31, it) }
        assertTrue("本月应稀疏显示标签，实际 $shown", shown <= 9)
    }
}

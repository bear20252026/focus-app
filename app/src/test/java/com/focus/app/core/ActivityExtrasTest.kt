package com.focus.app.core

import android.content.Intent
import com.focus.app.ui.feature.activity.buildShareSpec
import com.focus.app.ui.screens.parts.monthExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 活动扩展闭环：
 *  - 添加活动 → 落库 kind="reading" 记录，当日 / 全区间汇总均可统计到；
 *  - 空白活动名不产生记录。
 */
class ActivityExtrasTest {

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))

    @Test
    fun addReadingActivityPersistsReadingRecord() {
        val st = AppState(clock())
        st.addReadingActivity("读一章书", 25)

        assertEquals(1, st.records.size)
        val r = st.records.first()
        assertEquals(Record.KIND_READING, r.kind)
        assertEquals("读一章书", r.label)
        assertEquals(25 * 60, r.sec)
        assertEquals(null, r.taskId)

        val today = st.summaryOf(st.nowDate)
        assertEquals(1, today.reading.count)
        assertEquals(25 * 60, today.reading.sec)
        assertEquals(25, today.readingMinutes)

        val all = st.rangeSummary(DateRange.ALL)
        assertEquals(1, all.reading.count)
        assertEquals(25 * 60, all.reading.sec)
    }

    @Test
    fun blankReadingActivityIsIgnored() {
        val st = AppState(clock())
        st.addReadingActivity("   ", 25)
        assertTrue(st.records.isEmpty())
    }

    @Test
    fun yearOverviewAggregateComesFromCoreYearMonths() {
        val c = clock()
        val st = AppState(c)
        val base = c.ms
        // 1 月 20 分钟、6 月 30 分钟、12 月 10 分钟（测试 fixtures 注入，屏幕层不写死数字）
        st.addRecord(Record("y1", Record.KIND_FOCUS, null, null,
            base - 320L * 86_400_000L, base - 320L * 86_400_000L + 20 * 60_000L, 20 * 60))
        st.addRecord(Record("y6", Record.KIND_FOCUS, null, null,
            base - 195L * 86_400_000L, base - 195L * 86_400_000L + 30 * 60_000L, 30 * 60))
        st.addRecord(Record("y12", Record.KIND_FOCUS, null, null,
            base - 3L * 86_400_000L, base - 3L * 86_400_000L + 10 * 60_000L, 10 * 60))

        val months = st.yearMonths(st.nowDate.year)
        assertEquals(12, months.size)
        assertEquals(20, months[0])
        assertEquals(30, months[5])
        assertEquals(10, months[11])
        assertEquals(60, months.sum())
    }

    /** 分享意图规格：ACTION_SEND + image/png + EXTRA_STREAM URI + 文案；无图时 stream 为 null。 */
    @Test
    fun shareSpecIsActionSendWithImagePngAndStream() {
        val spec = buildShareSpec("hello", "content://media/external/images/media/1")
        assertEquals(Intent.ACTION_SEND, spec.action)
        assertEquals("image/png", spec.mimeType)
        assertEquals("content://media/external/images/media/1", spec.stream)
        assertEquals("hello", spec.text)

        val noImage = buildShareSpec("hello", null)
        assertEquals(Intent.ACTION_SEND, noImage.action)
        assertEquals("text/plain", noImage.mimeType)
        assertNull(noImage.stream)
        assertEquals("hello", noImage.text)
    }

    /** 月度补充统计：当日两条 focus 记 2 时段 / 1 活跃天；分钟数仍由 yearMonths 聚合。 */
    @Test
    fun monthExtrasCountSessionsAndActiveDaysFromRecords() {
        val c = clock()
        val st = AppState(c)
        val base = c.ms
        st.addRecord(Record("a", Record.KIND_FOCUS, null, null, base, base + 20 * 60_000L, 20 * 60))
        st.addRecord(Record("b", Record.KIND_FOCUS, null, null, base + 20 * 60_000L, base + 40 * 60_000L, 20 * 60))
        st.addRecord(Record("c", Record.KIND_FOCUS, null, null,
            base - 320L * 86_400_000L, base - 320L * 86_400_000L + 15 * 60_000L, 15 * 60))

        val extras = monthExtras(st, st.nowDate.year)
        val cur = st.nowDate.month - 1
        assertEquals(2, extras[cur].sessions)
        assertEquals(1, extras[cur].activeDays)
        val minutes = st.yearMonths(st.nowDate.year)
        assertEquals(40, minutes[cur])
    }
}

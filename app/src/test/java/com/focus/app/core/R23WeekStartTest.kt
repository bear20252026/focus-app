package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * R23-P2 周起始偏好接线回归锁：[AppState.alignedWeekBars] 转发到活动仓库的对齐柱，
 * 锚点随设置项 weekStart（0=周日 … 6=周六）移动。纯 JVM，注入 [FixedClock] + [MemoryStore]。
 */
class R23WeekStartTest {

    private fun clock() = FixedClock(epoch("2026-12-16T10:00:00")) // 周三

    @Test
    fun alignedWeekBars_forwardsToRepository_followsWeekStart() {
        val st = SessionHarness(clock())
        st.addRecord(Record("sun", Record.KIND_FOCUS, null, null,
            epoch("2026-12-13T09:00:00"), epoch("2026-12-13T09:30:00"), 30 * 60))

        // 周日起点：本周锚点 = 2026-12-13（周日），当日 1 条。
        val sundayBars = st.alignedWeekBars()
        assertEquals(7, sundayBars.size)
        assertEquals("2026-12-13", sundayBars.first().iso)
        assertEquals(1, sundayBars.first().count)

        // 周一起点：锚点移到 2026-12-14（周一）。
        st.setWeekStart(1)
        val mondayBars = st.alignedWeekBars()
        assertEquals("2026-12-14", mondayBars.first().iso)
        assertEquals(7, mondayBars.size)
    }
}

package com.focus.app.core

import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * R21-A「线A 数据 / 仓库语义」回归锁（纯 JVM，注入 [FixedClock] + [MemoryStore]，无 Android 依赖）。
 *
 * 对应 R20 验收 §三遗留的 R19 P1/P2 候选：
 *  1. 排序 / 月度归并下沉仓库：[TaskRepository.sortedFor]、[ActivityRepository.monthExtras]；
 *  2. 门面集合对外只读视图：写操作收口到仓库方法，暴露列表随仓库写入即时更新；
 *  3. 记录合法性防御：负时长 / 超 24h 记录不进入统计口径；
 *  4. 周起始锚点：周日 / 周一两种起点本周锚点不同，对齐柱首根柱不同；
 *  5. [TimerCoordinator.toggleMode] 委托统一运行态复位：切换后 running=false、累计归零、totalSec 正确。
 */
class R21RepoLogicTest {

    @JvmField
    @Rule
    val tz = FixedTimezoneRule()

    private fun clock() = FixedClock(epoch("2026-12-13T10:00:00"))
    private val zone: ZoneId get() = TEST_ZONE

    // ---------- 1. 排序下沉仓库 ----------

    @Test
    fun sortedFor_nameOrder_sortsByTitle() {
        val repo = TaskRepository(MemoryStore(), clock = clock())
        repo.create("乙", estMin = 25)
        repo.create("甲", estMin = 25)
        repo.create("丙", estMin = 25)

        val byName = repo.sortedFor(TaskKind.ALL, SortMode.NAME)
        assertEquals(listOf("丙", "甲", "乙").sorted(), byName.map { it.title })
        assertEquals(listOf("丙", "甲", "乙").sorted().first(), byName.first().title)
    }

    @Test
    fun sortedFor_earliestOrder_sortsByDueAscending() {
        val repo = TaskRepository(MemoryStore(), clock = clock())
        repo.create("晚", dueMs = epoch("2026-12-20T09:00:00"))
        repo.create("早", dueMs = epoch("2026-12-14T09:00:00"))

        val earliest = repo.sortedFor(TaskKind.ALL, SortMode.EARLIEST)
        assertEquals("早", earliest.first().title)
        assertEquals("晚", earliest.last().title)
    }

    @Test
    fun sortedFor_manualOrder_keepsInsertion() {
        val repo = TaskRepository(MemoryStore(), clock = clock())
        repo.create("A", estMin = 25)
        repo.create("B", estMin = 25)
        repo.create("C", estMin = 25)
        // addTask 插入队首，MANUAL 保持仓库内顺序，不做二次排序。
        val manual = repo.sortedFor(TaskKind.ALL, SortMode.MANUAL)
        assertEquals(listOf("C", "B", "A"), manual.map { it.title })
    }

    @Test
    fun sortedFor_latestOrder_reversesList() {
        val repo = TaskRepository(MemoryStore(), clock = clock())
        repo.create("A", estMin = 25)
        repo.create("B", estMin = 25)
        // 仓库内顺序为 [B, A]（队首插入）；LATEST 取反 → [A, B]。
        val latest = repo.sortedFor(TaskKind.ALL, SortMode.LATEST)
        assertEquals(listOf("A", "B"), latest.map { it.title })
    }

    // ---------- 2. 月度归并下沉仓库 ----------

    @Test
    fun monthExtras_countsSessionsAndActiveDays() {
        val c = clock()
        val repo = ActivityRepository(MemoryStore(), clock = c)
        val base = c.ms
        // 当月两条 focus 同一活跃日；去年一条 focus 不计入 2026 年。
        repo.addRecord(Record("a", Record.KIND_FOCUS, null, null, base, base + 20 * 60_000L, 20 * 60))
        repo.addRecord(Record("b", Record.KIND_FOCUS, null, null, base + 20 * 60_000L, base + 40 * 60_000L, 20 * 60))
        repo.addRecord(Record("c", Record.KIND_FOCUS, null, null,
            base - 400L * 86_400_000L, base - 400L * 86_400_000L + 15 * 60_000L, 15 * 60))

        val extras = repo.monthExtras(2026)
        // 时钟 2026-12-13 → 当月下标 11。
        assertEquals(2, extras[11].sessions)
        assertEquals(1, extras[11].activeDays)
        // 去年条目不污染 2026 年任何月份。
        assertTrue(extras.dropLast(1).all { it.sessions == 0 && it.activeDays == 0 })
    }

    // ---------- 3. 门面集合只读视图 + 写入即时更新 ----------

    @Test
    fun exposedCollectionsAreReadableViewAndFollowRepositoryWrites() {
        val st = AppState(clock())
        // 静态类型为只读 List；编译期不可经此句柄 add/remove。
        assertTrue(st.tasks is List<*>)
        assertTrue(st.records is List<*>)
        assertTrue(st.deleted is List<*>)

        assertEquals(0, st.tasks.size)
        st.create("只读视图", estMin = 25)
        assertEquals(1, st.tasks.size)
        assertEquals("只读视图", st.tasks.first().title)

        assertEquals(0, st.records.size)
        st.addRecord(Record("r1", Record.KIND_FOCUS, null, null,
            clock().ms, clock().ms + 60_000L, 60))
        assertEquals(1, st.records.size)
        assertEquals(60, st.records.first().sec)
    }

    // ---------- 4. 记录合法性防御 ----------

    @Test
    fun implausibleRecords_areExcludedFromStats() {
        val c = clock()
        val st = AppState(c)
        val base = c.ms
        st.addRecord(Record("ok", Record.KIND_FOCUS, null, null, base, base + 10 * 60_000L, 600))
        st.addRecord(Record("neg", Record.KIND_FOCUS, null, null, base, base + 60_000L, -30))
        st.addRecord(Record("huge", Record.KIND_FOCUS, null, null, base, base + 25 * 3_600_000L, 90_000))

        val stats = st.rangeStats(DateRange.ALL)
        assertEquals("负时长 / 超 24h 记录不计入时段数", 1, stats.sessions)
        assertEquals("只统计合法记录的专注秒数", 600, stats.focusSec)

        val summary = st.rangeSummary(DateRange.ALL)
        assertEquals(600, summary.focus.sec)
    }

    // ---------- 5. 周起始锚点 ----------

    @Test
    fun weekAnchor_differsBetweenSundayAndMondayStart() {
        // 2026-12-16 周三。
        assertEquals("2026-12-13", Repo.weekAnchorIso("2026-12-16", 0, zone)) // 周日起点 → 上周日
        assertEquals("2026-12-14", Repo.weekAnchorIso("2026-12-16", 1, zone)) // 周一起点 → 本周一
    }

    @Test
    fun alignedWeekBars_firstBarFollowsWeekStart() {
        val sundayRec = Record("sun", Record.KIND_FOCUS, null, null,
            epoch("2026-12-13T09:00:00"), epoch("2026-12-13T09:30:00"), 30 * 60)
        val mondayRec = Record("mon", Record.KIND_FOCUS, null, null,
            epoch("2026-12-14T09:00:00"), epoch("2026-12-14T09:30:00"), 30 * 60)
        val records = listOf(sundayRec, mondayRec)

        val sundayBars = Repo.alignedWeekBars(records, "2026-12-16", zone, 0)
        val mondayBars = Repo.alignedWeekBars(records, "2026-12-16", zone, 1)

        assertEquals("2026-12-13", sundayBars.first().iso)
        assertEquals(1, sundayBars.first().count)
        assertEquals("2026-12-14", mondayBars.first().iso)
        assertEquals(1, mondayBars.first().count)
        assertFalse(sundayBars.first().iso == mondayBars.first().iso)
        assertEquals(7, sundayBars.size)
        assertEquals(7, mondayBars.size)
    }

    // ---------- 6. toggleMode 统一复位 ----------

    @Test
    fun toggleMode_resetsRuntimeAndKeepsTaskTotalSec() {
        val st = AppState(clock())
        st.addTask(Task(id = "t1", title = "A", minutes = 30))
        st.setTimerTaskId("t1")
        st.setPhase(1) // 进入 focus 相位

        // focus → break：走 movePhase 统一复位。
        st.toggleMode()
        assertEquals("break", st.timerMode)
        assertFalse(st.timerRunning)

        // break → focus：复位运行态，totalSec 取任务预估时长 30 分钟。
        st.toggleMode()
        assertEquals("focus", st.timerMode)
        assertFalse(st.timerRunning)
        assertEquals(30 * 60, st.timerTotalSec)
        // 累计时长归零：剩余 = 总时长。
        assertEquals(st.timerTotalSec, st.timerLeftSec)
    }
}

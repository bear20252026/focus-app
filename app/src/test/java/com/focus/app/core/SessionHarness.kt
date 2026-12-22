package com.focus.app.core

import com.focus.app.domain.model.Lang as DomainLang
import com.focus.app.domain.model.TaskKind
import com.focus.app.domain.model.ThemeMode as DomainThemeMode
import com.focus.app.domain.timer.PhaseKind
import com.focus.app.domain.timer.TimerCoordinator
import com.focus.app.ui.navigation.ActSheet
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.navigation.fallbackRoute
import com.focus.app.ui.theme.AccentColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 测试用内存会话组合（WO-5 E5）：替代旧 core `AppState` 门面，直接装配生产保留单元——
 * [SettingsRepository] / [TaskRepository] / [ActivityRepository] / [TimerCoordinator] /
 * [Navigator]——并自持会话级瞬态（排序 / 引导步 / 提示 / 活动弹层）。
 *
 * 不进 main 源码：main 侧外壳 / 特性 VM 经 `AppContainer` 仓库与特性状态读写；本组合仅供
 * JVM 单测锁定仓库 / 协调器 / 导航的既有行为断言，API 与旧门面委托口径逐一对齐。
 */
class SessionHarness(
    val clock: Clock = SystemClock,
    onboarded: Boolean = false,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    val settings: SettingsRepository = SettingsRepository(scope = scope)
    val taskRepo: TaskRepository = TaskRepository(clock = clock, scope = scope)
    val activities: ActivityRepository = ActivityRepository(clock = clock, settings = settings, scope = scope)

    val coordinator: TimerCoordinator = TimerCoordinator(
        scope = scope,
        clock = clock,
        settings = settings,
        tasks = taskRepo,
        activities = activities,
        checkpoint = InMemoryCheckpointStore(),
        tickerEnabled = false,
    )

    /** 测试用内存导航栈：复刻旧 `Navigator` 的 push / setTab / pop / 栈语义，类型为 [FocusRoute]。 */
    private val nav = TestNav(onboarded)

    // ---------- 会话级瞬态（排序 / 引导步 / 提示） ----------
    private val sort = mutableMapOf(TaskKind.ALL to SortMode.MANUAL, TaskKind.TODAY to SortMode.EARLIEST, TaskKind.DUE to SortMode.EARLIEST)
    private var _onboardStep: Int = 0
    private var _hint: String? = null

    // ---------- 浮层桥接 ----------
    var overlayBridge: OverlayBridge? = null
    private val localBridge = LocalOverlayBridge()
    private val bridge: OverlayBridge get() = overlayBridge ?: localBridge

    private val quoteRotation = QuoteRotation(langProvider = { settings.lang })

    // ---------- 时钟派生 ----------
    val now: Long get() = clock.nowMs()

    private val calendar: Calendar get() = calendarOf(now, clock.zone())

    val today: String get() = isoDate(calendar)

    val weekdayIndex: Int get() = calendar.get(Calendar.DAY_OF_WEEK) - 1

    val nowDate: DayInfo get() {
        val nowMs = now
        val cal = calendarOf(nowMs, clock.zone())
        return DayInfo(
            ms = nowMs,
            iso = isoDate(cal),
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            weekdayIndex = cal.get(Calendar.DAY_OF_WEEK) - 1,
        )
    }

    val monthStart: String get() = today.substring(0, 7) + "-01"

    val quote: com.focus.app.domain.model.Quote get() = quoteRotation.current()

    // ---------- 设置域转发 ----------
    val shortBreakMin: Int get() = settings.shortBreakMin
    fun setShortBreakMin(min: Int) = settings.setShortBreakMin(min)
    val longBreakMin: Int get() = settings.longBreakMin
    fun setLongBreakMin(min: Int) = settings.setLongBreakMin(min)
    val themeIndex: Int get() = settings.themeIndex
    fun setTheme(i: Int) = settings.setTheme(i)
    fun setTheme(color: AccentColor) = settings.setTheme(color)
    fun setTheme(hex: String) = settings.setTheme(hex)
    val themeMode: DomainThemeMode get() = settings.themeMode
    fun setThemeMode(m: DomainThemeMode) = settings.setThemeMode(m)
    val preventSleep: Boolean get() = settings.preventSleep
    fun setPreventSleep(b: Boolean) = settings.setPreventSleep(b)
    val lang: DomainLang get() = settings.lang
    fun setLang(l: DomainLang) = settings.setLang(l)
    val goal: Int get() = settings.goal
    fun setGoal(n: Int) = settings.setGoal(n)
    val weekStart: Int get() = settings.weekStart
    fun setWeekStart(i: Int) = settings.setWeekStart(i)
    val notifications: Boolean get() = settings.notifications
    fun setNotifications(b: Boolean) = settings.setNotifications(b)
    val appIcon: Int get() = settings.appIcon
    fun setAppIcon(i: Int) = settings.setAppIcon(i)

    val dashOrder: List<String> get() = settings.dashOrder
    val dashHidden: Set<String> get() = settings.dashHidden
    fun setDashOrder(order: List<String>) = settings.setDashOrder(order)
    fun setDashHidden(hidden: Set<String>) = settings.setDashHidden(hidden)
    fun toggleDashHidden(key: String) = settings.toggleDashHidden(key)

    val actOrder: List<String> get() = settings.actOrder
    fun setActOrder(order: List<String>) = settings.setActOrder(order)
    fun addActCard(key: String) = settings.addActCard(key)
    fun removeActCard(key: String) = settings.removeActCard(key)
    fun moveActCard(key: String, dir: Int) = settings.moveActCard(key, dir)
    val actCompareWeek: Boolean get() = settings.actCompareWeek
    fun setActCompareWeek(v: Boolean) = settings.setActCompareWeek(v)
    val actCompareSlots: Boolean get() = settings.actCompareSlots
    fun setActCompareSlots(v: Boolean) = settings.setActCompareSlots(v)
    val actCompareFocusTime: Boolean get() = settings.actCompareFocusTime
    fun setActCompareFocusTime(v: Boolean) = settings.setActCompareFocusTime(v)

    // ---------- 任务 / 活动记录转发 ----------
    val tasks: List<Task> get() = taskRepo.tasks
    val records: List<Record> get() = activities.records
    val recordsVersion: Int get() = activities.recordsVersion
    val deleted: List<DeletedTask> get() = taskRepo.deleted

    fun addTask(t: Task) = taskRepo.addTask(t)
    fun create(title: String, note: String = "", dueMs: Long? = null, slot: String? = null, estMin: Int = 25): Task =
        taskRepo.create(title, note, dueMs, slot, estMin)
    fun toggleTaskDone(id: String) = taskRepo.toggleTaskDone(id)
    fun complete(id: String) = taskRepo.complete(id)
    fun uncomplete(id: String) = taskRepo.uncomplete(id)
    fun softDeleteTask(id: String) = taskRepo.softDeleteTask(id)
    fun restoreTask(id: String) = taskRepo.restoreTask(id)
    fun purgeTask(id: String) = taskRepo.purgeTask(id)
    fun clearDeleted() = taskRepo.clearDeleted()
    fun updateTask(id: String, patch: Task) = taskRepo.updateTask(id, patch)
    fun updateTitle(id: String, title: String) = taskRepo.updateTitle(id, title)
    fun move(id: String, targetIndex: Int) = taskRepo.move(id, targetIndex)
    fun taskById(id: String): Task? = taskRepo.taskById(id)
    fun count(kind: TaskKind): Int = taskRepo.count(kind)
    fun filter(kind: TaskKind): List<Task> = taskRepo.filter(kind)
    fun sortedFor(kind: TaskKind): List<Task> = taskRepo.sortedFor(kind, sortFor(kind))

    fun addRecord(r: Record) = activities.addRecord(r)
    fun monthExtras(year: Int): List<MonthExtra> = activities.monthExtras(year)
    fun addReadingActivity(label: String, minutes: Int): RecordResult = activities.addReadingActivity(label, minutes)
    fun addManualRecord(
        kind: String,
        startMs: Long,
        endMs: Long,
        taskId: String? = null,
        detail: String? = null,
    ): RecordResult = activities.addManualRecord(kind, startMs, endMs, taskId, detail)

    val stats: Stats get() = activities.stats
    fun segmentsToday(): Int = activities.segmentsToday()
    fun minutes(range: DateRange): Int = activities.minutes(range)
    fun weekBars(): List<Int> = activities.weekBars()
    fun alignedWeekBars(): List<DayBucket> = activities.alignedWeekBars()
    fun timelineToday(): List<TimelineSegment> = activities.timelineToday()
    fun yearMonths(year: Int): List<Int> = activities.yearMonths(year)
    fun rangeSummary(range: DateRange): Summary = activities.rangeSummary(range)
    fun summaryOf(day: DayInfo): Summary = activities.summaryOf(day)
    fun rangeStats(range: DateRange): Stats = activities.rangeStats(range)
    fun dailyBuckets(range: DateRange): List<DayBucket> = activities.dailyBuckets(range)
    fun alignedWeekMinuteBars(): List<DayBucket> = activities.alignedWeekMinuteBars()
    fun dailyMinuteBuckets(range: DateRange): List<DayBucket> = activities.dailyMinuteBuckets(range)
    fun alignedWeekStats(): Stats = activities.alignedWeekStats()
    fun rangeStartIso(range: DateRange): String = activities.rangeStartIso(range)

    // ---------- 计时转发 ----------
    val timerPhase: Int get() = coordinator.state.value.phaseIndex
    val timerTotalSec: Int get() = coordinator.state.value.totalSec
    val timerTick: Long get() = coordinator.tick
    val timerLeftSec: Int get() = coordinator.liveLeftSec()
    val timerRunning: Boolean get() = coordinator.state.value.running
    val timerTaskId: String get() = coordinator.state.value.linkedTaskId.orEmpty()
    val timerOpen: Boolean get() = coordinator.isOpen
    val timerMode: String
        get() = if (coordinator.state.value.phaseKind == PhaseKind.FOCUS) "focus" else "break"
    val timerProgress: Float get() = coordinator.liveProgress()

    fun phaseKind(index: Int): String = coordinator.phaseKind(index)

    fun pollCompletion(): PhaseCompletion? = coordinator.pollCompletion()?.let {
        PhaseCompletion(
            completedPhase = it.completedPhase,
            completedKind = it.completedKind,
            nextPhase = it.nextPhase,
            nextKind = it.nextKind,
            seq = it.seq,
        )
    }

    fun openTimer() = coordinator.openTimer()
    fun closeTimer() = coordinator.closeTimer()
    fun finishEarly() = coordinator.finishEarly()
    fun toggleTimer() = coordinator.toggleStartPause()
    fun next() = coordinator.nextPhase()
    fun prev() = coordinator.prevPhase()
    fun setPhase(i: Int) = coordinator.setPhase(i)
    fun addMinutes(min: Int) = coordinator.addMinutes(min)
    fun setCustomDuration(min: Int) = coordinator.setCustomDuration(min)
    fun setTimerTaskId(id: String) = coordinator.setLinkedTask(id)
    fun toggleMode() = coordinator.toggleMode()
    internal fun tick() = coordinator.step()
    fun pulse() = coordinator.step()

    // ---------- 导航 ----------
    val route: FocusRoute get() = nav.route
    val prevRoute: FocusRoute? get() = nav.prevRoute
    val backStackList: List<FocusRoute> get() = nav.backStack.toList()

    fun push(r: FocusRoute) = nav.push(r)
    fun setTab(r: FocusRoute) = nav.setTab(r)

    fun canGoBack(): Boolean =
        nav.canGoBack(bridge.hasOverlay() || coordinator.isOpen)

    fun pop() = nav.pop()

    // ---------- 会话 UI 态 ----------
    fun sortFor(kind: TaskKind): SortMode = sort[kind] ?: SortMode.MANUAL
    fun setSort(kind: TaskKind, mode: SortMode) { sort[kind] = mode }

    val onboardStep: Int get() = _onboardStep
    fun setOnboardStep(i: Int) { _onboardStep = i }

    fun markOnboarded() { /* 纯内存测试：无持久化 */ }

    // ---------- 浮层 ----------
    fun openActSheet(s: ActSheet) = bridge.openActSheet(s)
    fun closeActSheet() = bridge.closeActSheet()
    val actSheet: ActSheet get() = bridge.actSheet()

    val hint: String? get() = _hint
    fun showHint(feature: String) { _hint = feature }
    fun clearHint() { _hint = null }
}

/** 测试内存导航栈：旧 `Navigator` 的纯 JVM 复刻，不依赖 Compose / Android 回退栈。 */
private class TestNav(onboarded: Boolean) {
    var route: FocusRoute = if (onboarded) FocusRoute.Dashboard else FocusRoute.Onboarding
    var prevRoute: FocusRoute? = null
    val backStack = mutableListOf<FocusRoute>()

    fun push(r: FocusRoute) {
        backStack.add(route)
        prevRoute = route
        route = r
    }

    fun setTab(r: FocusRoute) {
        backStack.clear()
        prevRoute = null
        route = r
    }

    fun canGoBack(hasOverlay: Boolean): Boolean = backStack.isNotEmpty() || hasOverlay

    fun pop() {
        val target = backStack.removeLastOrNull()
        prevRoute = route
        route = target ?: fallbackRoute(route) ?: route
    }
}


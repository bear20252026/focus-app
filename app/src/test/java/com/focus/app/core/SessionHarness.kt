package com.focus.app.core

import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.model.Lang as DomainLang
import com.focus.app.domain.model.TaskKind
import com.focus.app.domain.model.ThemeMode as DomainThemeMode
import com.focus.app.domain.repository.FakeActivityRepository
import com.focus.app.domain.repository.FakeSettingsRepository
import com.focus.app.domain.repository.FakeTaskRepository
import com.focus.app.domain.timer.PhaseKind
import com.focus.app.domain.timer.TimerCoordinator
import com.focus.app.ui.navigation.ActSheet
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.navigation.fallbackRoute
import com.focus.app.ui.theme.AccentColor
import com.focus.app.ui.theme.AccentColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Calendar
import java.util.UUID

/**
 * 测试用内存会话组合：直接装配生产 [TimerCoordinator] 与 `domain.repository` 内存假仓库
 * （[FakeSettingsRepository] / [FakeTaskRepository] / [FakeActivityRepository]），统计聚合复用 [Repo] 纯函数。
 *
 * PR3 退役 `core/*Repository` Compose 镜像后，本测试夹具不再包装任何 main 侧镜像仓库；
 * 对外的会话式便捷方法仅供既有 JVM 断言调用，不在生产源码出现。
 */
class SessionHarness(
    val clock: Clock = SystemClock,
    onboarded: Boolean = false,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private val settingsRepo = FakeSettingsRepository()
    private val tasksDomain = FakeTaskRepository()
    private val activitiesDomain = FakeActivityRepository()

    val coordinator: TimerCoordinator = TimerCoordinator(
        scope = scope,
        clock = clock,
        settings = settingsRepo,
        tasks = tasksDomain,
        activities = activitiesDomain,
        checkpoint = InMemoryCheckpointStore(),
        tickerEnabled = false,
    )

    private val nav = TestNav(onboarded)

    private val sort = mutableMapOf(TaskKind.ALL to SortMode.MANUAL, TaskKind.TODAY to SortMode.EARLIEST, TaskKind.DUE to SortMode.EARLIEST)
    private var _onboardStep: Int = 0
    private var _hint: String? = null
    private var _recordsVersion: Int = 0

    var overlayBridge: OverlayBridge? = null
    private val localBridge = LocalOverlayBridge()
    private val bridge: OverlayBridge get() = overlayBridge ?: localBridge

    private val quoteRotation = QuoteRotation(langProvider = { settingsRepo.settings.value.lang })

    private val curSettings: FocusSettings get() = settingsRepo.settings.value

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

    // ---------- 设置域 ----------
    val shortBreakMin: Int get() = curSettings.shortBreakMin
    fun setShortBreakMin(min: Int) = runBlocking {
        settingsRepo.updateBreakDurations(min, curSettings.longBreakMin)
    }

    val longBreakMin: Int get() = curSettings.longBreakMin
    fun setLongBreakMin(min: Int) = runBlocking {
        settingsRepo.updateBreakDurations(curSettings.shortBreakMin, min)
    }

    val themeIndex: Int get() = AccentColors.ofHex(curSettings.accentHex)
    fun setTheme(i: Int) {
        val clamped = i.coerceIn(0, AccentColors.ALL.size - 1)
        setTheme(AccentColors.ALL[clamped])
    }
    fun setTheme(color: AccentColor) = runBlocking { settingsRepo.updateAccentHex(color.hex) }
    fun setTheme(hex: String) = setTheme(AccentColors.forHex(hex))

    val themeMode: DomainThemeMode get() = curSettings.themeMode
    fun setThemeMode(m: DomainThemeMode) = runBlocking { settingsRepo.updateThemeMode(m) }
    val preventSleep: Boolean get() = curSettings.preventSleep
    fun setPreventSleep(b: Boolean) = runBlocking { settingsRepo.updatePreventSleep(b) }
    val lang: DomainLang get() = curSettings.lang
    fun setLang(l: DomainLang) = runBlocking { settingsRepo.updateLang(l) }
    val goal: Int get() = curSettings.dailyGoal
    fun setGoal(n: Int) = runBlocking { settingsRepo.updateDailyGoal(n) }
    val weekStart: Int get() = curSettings.weekStart
    fun setWeekStart(i: Int) = runBlocking { settingsRepo.updateWeekStart(i) }
    val notifications: Boolean get() = curSettings.notifications
    fun setNotifications(b: Boolean) = runBlocking { settingsRepo.updateNotifications(b) }
    val appIcon: Int get() = curSettings.appIcon
    fun setAppIcon(i: Int) = runBlocking { settingsRepo.updateAppIcon(i) }

    private val dashKeys: List<String> = FocusSettings.DEFAULT_DASH_ORDER
    val dashOrder: List<String> get() = curSettings.dashOrder
    val dashHidden: Set<String> get() = curSettings.dashHidden
    fun setDashOrder(order: List<String>) {
        val cleaned = order.filter { it in dashKeys }.distinct()
        val missing = dashKeys.filter { it !in cleaned }
        runBlocking { settingsRepo.updateDashboardLayout(cleaned + missing, curSettings.dashHidden) }
    }
    fun setDashHidden(hidden: Set<String>) = runBlocking {
        settingsRepo.updateDashboardLayout(curSettings.dashOrder, hidden)
    }
    fun toggleDashHidden(key: String) {
        val next = if (key in dashHidden) dashHidden - key else dashHidden + key
        setDashHidden(next)
    }

    val actOrder: List<String> get() = curSettings.actOrder
    fun setActOrder(order: List<String>) = runBlocking {
        settingsRepo.updateActivityCards(order.filter { it in ACT_ALL_CARD_KEYS }.distinct(), curSettings.compareFlags)
    }
    fun addActCard(key: String) { if (key !in actOrder) setActOrder(actOrder + key) }
    fun removeActCard(key: String) = setActOrder(actOrder.filter { it != key })
    fun moveActCard(key: String, dir: Int) {
        val idx = actOrder.indexOf(key)
        if (idx < 0) return
        val j = (idx + dir).coerceIn(0, actOrder.lastIndex)
        if (j == idx) return
        val list = actOrder.toMutableList()
        list.add(j, list.removeAt(idx))
        setActOrder(list)
    }
    private val _actFlags get() = curSettings.compareFlags
    val actCompareWeek: Boolean get() = _actFlags.week
    fun setActCompareWeek(v: Boolean) = runBlocking {
        settingsRepo.updateActivityCards(curSettings.actOrder, _actFlags.copy(week = v))
    }
    val actCompareSlots: Boolean get() = _actFlags.slots
    fun setActCompareSlots(v: Boolean) = runBlocking {
        settingsRepo.updateActivityCards(curSettings.actOrder, _actFlags.copy(slots = v))
    }
    val actCompareFocusTime: Boolean get() = _actFlags.focusTime
    fun setActCompareFocusTime(v: Boolean) = runBlocking {
        settingsRepo.updateActivityCards(curSettings.actOrder, _actFlags.copy(focusTime = v))
    }

    // ---------- 任务 / 回收站 ----------
    private fun activeList(): List<Task> =
        runBlocking { tasksDomain.observeActiveTasks().first() }.map { it.toCore() }

    private fun deletedList(): List<DeletedTask> =
        runBlocking { tasksDomain.observeDeletedTasks().first() }.map { it.toCore() }

    private fun recordsList(): List<Record> =
        runBlocking { activitiesDomain.observeRecords(0L, Long.MAX_VALUE).first() }.map { it.toCore() }

    val tasks: List<Task> get() = activeList()
    val records: List<Record> get() = recordsList()
    val recordsVersion: Int get() = _recordsVersion
    val deleted: List<DeletedTask> get() = deletedList()

    fun addTask(t: Task) = runBlocking {
        val oldOrder = tasksDomain.observeActiveTasks().first().map { it.id }.filter { it != t.id }
        tasksDomain.upsert(t.toDomain())
        tasksDomain.reorder(listOf(t.id) + oldOrder)
    }

    fun create(title: String, note: String = "", dueMs: Long? = null, slot: String? = null, estMin: Int = 25): Task {
        val due = dueMs?.let { isoDate(calendarOf(it, clock.zone())) }
        val t = Task(
            id = UUID.randomUUID().toString(), title = title.trim(), note = note, due = due, slot = slot,
            segments = 0, minutes = estMin.coerceAtLeast(1),
        )
        addTask(t)
        return t
    }

    fun toggleTaskDone(id: String) = runBlocking { tasksDomain.toggleDone(id) }
    fun complete(id: String) = setDone(id, true)
    fun uncomplete(id: String) = setDone(id, false)
    private fun setDone(id: String, done: Boolean) = runBlocking {
        val cur = tasksDomain.observeActiveTasks().first().firstOrNull { it.id == id } ?: return@runBlocking
        if (cur.done != done) tasksDomain.toggleDone(id)
    }

    fun softDeleteTask(id: String) = runBlocking { tasksDomain.softDelete(id) }
    fun restoreTask(id: String) = runBlocking { tasksDomain.restore(id) }
    fun purgeTask(id: String) = runBlocking { tasksDomain.purge(id) }
    fun clearDeleted() = runBlocking { tasksDomain.clearTrash() }

    fun updateTask(id: String, patch: Task) = runBlocking {
        if (patch.id != id) return@runBlocking
        val beforeIds = tasksDomain.observeActiveTasks().first().map { it.id }
        if (id !in beforeIds) return@runBlocking
        tasksDomain.upsert(patch.toDomain())
        tasksDomain.reorder(beforeIds)
    }

    fun updateTitle(id: String, title: String) = runBlocking {
        val cur = tasksDomain.observeActiveTasks().first().firstOrNull { it.id == id } ?: return@runBlocking
        val ids = tasksDomain.observeActiveTasks().first().map { it.id }
        tasksDomain.upsert(cur.copy(title = title.trim()))
        tasksDomain.reorder(ids)
    }

    fun move(id: String, targetIndex: Int) = runBlocking {
        val ids = tasksDomain.observeActiveTasks().first().map { it.id }.toMutableList()
        val i = ids.indexOf(id)
        if (i < 0) return@runBlocking
        val item = ids.removeAt(i)
        ids.add(targetIndex.coerceIn(0, ids.size), item)
        tasksDomain.reorder(ids)
    }

    fun taskById(id: String): Task? = activeList().firstOrNull { it.id == id }

    fun count(kind: TaskKind): Int = when (kind) {
        TaskKind.DELETED -> deleted.size
        TaskKind.TODAY -> filter(TaskKind.TODAY).size
        else -> Repo.count(tasks, kind, deleted.size, today)
    }

    fun filter(kind: TaskKind): List<Task> = when (kind) {
        TaskKind.TODAY -> tasks.filter { TaskPredicates.isDueTodayOrOverdue(it, today) }
        else -> Repo.filter(tasks, kind, today)
    }

    fun sortedFor(kind: TaskKind, mode: SortMode): List<Task> = Repo.sort(filter(kind), mode)

    // ---------- 活动记录 ----------
    fun addRecord(r: Record): RecordResult {
        val res = runBlocking { activitiesDomain.addValidated(r.toDomain()) }
        return when (res) {
            is com.focus.app.domain.model.RecordResult.Accepted -> {
                _recordsVersion++
                RecordResult.Accepted
            }
            is com.focus.app.domain.model.RecordResult.Rejected -> RecordResult.Rejected(res.reason)
        }
    }

    fun monthExtras(year: Int): List<MonthExtra> = Repo.monthExtras(records, year, clock.zone())

    fun addReadingActivity(label: String, minutes: Int): RecordResult {
        val name = label.trim()
        if (name.isEmpty()) return RecordResult.Rejected(RecordGateReason.INVALID)
        val mins = minutes.coerceIn(1, 180)
        val end = clock.nowMs()
        return addRecord(
            Record(
                id = UUID.randomUUID().toString(),
                kind = Record.KIND_READING,
                label = name,
                taskId = null,
                startMs = end - mins * 60_000L,
                endMs = end,
                sec = mins * 60,
            ),
        )
    }

    fun addManualRecord(
        kind: String,
        startMs: Long,
        endMs: Long,
        taskId: String? = null,
        detail: String? = null,
    ): RecordResult {
        val clampedEnd = maxOf(startMs, endMs)
        val sec = ((clampedEnd - startMs) / 1000).toInt().coerceAtLeast(1)
        val cleanDetail = detail?.trim().orEmpty().ifEmpty { null }
        return addRecord(
            Record(
                id = UUID.randomUUID().toString(),
                kind = kind,
                label = null,
                taskId = taskId?.takeIf { kind == Record.KIND_FOCUS },
                startMs = startMs,
                endMs = clampedEnd,
                sec = sec,
                detail = cleanDetail,
            ),
        )
    }

    val stats: Stats get() = Repo.rangeStats(records, DateRange.ALL, today, clock.zone())
    fun segmentsToday(): Int = Repo.sessions(records, DateRange.TODAY, today, clock.zone())
    fun minutes(range: DateRange): Int = Repo.minutes(records, range, today, clock.zone())
    fun weekBars(): List<Int> = Repo.weekBars(records, today, clock.zone())
    fun alignedWeekBars(): List<DayBucket> =
        Repo.alignedWeekBars(records, today, clock.zone(), weekStart)
    fun timelineToday(): List<TimelineSegment> = Repo.timelineToday(records, today, clock.zone())
    fun yearMonths(year: Int): List<Int> = Repo.yearMonths(records, year, clock.zone())
    fun rangeSummary(range: DateRange): Summary =
        Repo.summarize(records) { Repo.inRange(it, range, today, clock.zone()) }
    fun summaryOf(day: DayInfo): Summary =
        Repo.summarize(records) { Repo.recordDate(it, clock.zone()) == day.iso }
    fun rangeStats(range: DateRange): Stats = Repo.rangeStats(records, range, today, clock.zone())
    fun dailyBuckets(range: DateRange): List<DayBucket> =
        Repo.dailyBuckets(records, range, today, clock.zone())
    fun alignedWeekMinuteBars(): List<DayBucket> =
        Repo.alignedWeekMinutes(records, today, clock.zone(), weekStart)
    fun dailyMinuteBuckets(range: DateRange): List<DayBucket> =
        Repo.dailyBucketMinutes(records, range, today, clock.zone())
    fun alignedWeekStats(): Stats =
        Repo.alignedWeekStats(records, today, clock.zone(), weekStart)
    fun rangeStartIso(range: DateRange): String = Repo.rangeStartIso(range, today, clock.zone())

    // ---------- 计时 ----------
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

    fun openActSheet(s: ActSheet) = bridge.openActSheet(s)
    fun closeActSheet() = bridge.closeActSheet()
    val actSheet: ActSheet get() = bridge.actSheet()

    val hint: String? get() = _hint
    fun showHint(feature: String) { _hint = feature }
    fun clearHint() { _hint = null }
}

/** 测试内存导航栈：纯 JVM 栈语义，不依赖 Compose / Android 回退栈。 */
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

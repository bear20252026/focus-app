package com.focus.app.core

import com.focus.app.domain.model.Lang as DomainLang
import com.focus.app.domain.model.Quote
import com.focus.app.domain.model.ThemeMode as DomainThemeMode
import com.focus.app.domain.repository.ActivityRepository as DomainActivityRepository
import com.focus.app.domain.repository.SettingsRepository as DomainSettingsRepository
import com.focus.app.domain.repository.TaskRepository as DomainTaskRepository
import com.focus.app.domain.timer.TimerCheckpointStore
import com.focus.app.domain.timer.TimerCoordinator
import com.focus.app.ui.theme.AccentColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/** 当天日期派生信息；屏幕取数只读，不得再自行取系统时间 / 建日历。 */
data class DayInfo(
    val ms: Long,
    val iso: String,
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
    val weekdayIndex: Int,
)

/**
 * 外壳桥接浮层钩子（core 定义接口，shell 侧实现并注入）。
 *
 * 分层红线：core 不得反向依赖 `com.focus.app.ui`；屏幕侧的气泡 / sheet / 滚轮 / 确认胶囊
 * 由外壳 `UiBridge` 持有，启动时把自身注册到 [AppState.overlayBridge]。`canGoBack()` 与
 * 返回拦截链经这一个接口读浮层态，避免在 core 内再写一份 shell 枚举。
 */
interface OverlayBridge {
    /** 是否存在任一已展开的浮层（气泡 / sheet / 滚轮 / 确认胶囊 / 详情草稿 / 活动弹层）。 */
    fun hasOverlay(): Boolean

    /** 按层级收起当前最外层浮层；true 表示有浮层被收起，false 表示无可收浮层。 */
    fun dismissTopmost(): Boolean

    /** 活动弹层（添加 / 分享）；[ActSheet.NONE] 表示关闭。 */
    fun actSheet(): ActSheet

    /** 打开活动弹层。 */
    fun openActSheet(sheet: ActSheet)

    /** 关闭活动弹层。 */
    fun closeActSheet()
}

/**
 * 全局唯一状态容器（组合门面）。
 *
 * R29 起按职责拆分到内部领域 facade：[Navigator]（导航）、[OverlayFacade]（浮层）、
 * [SessionUiState]（会话临时态）、[SettingsFacade]（设置域）、[TaskSession]（任务会话）、
 * [ActivitySession]（活动会话）、[TimerSession]（计时会话）。本类只做组装与委托转发，
 * 对外方法 / 属性签名、行为与派生值语义保持不变，屏幕侧调用方式零改动。
 *
 * WO-3 起状态容器不再持有文件存储 / JSON 编解码：三个内存持有者为 UI 同步读侧，
 * 生产路径绑定领域仓库做后台持久化；纯 JVM / 测试路径不传领域仓库，状态完全驻留内存。
 *
 * @param clock 唯一时间源；生产默认 [SystemClock]，测试注入 [FixedClock]
 * @param initial 测试 fixtures 灌入的初始数据；生产不传，首启为空
 * @param coordinator 生产由 `AppContainer` 共享注入；无注入时在本状态内构造关闭节拍器的引擎
 * @param settings/tasks/activities 生产复用容器已装配的同一组内存持有者
 * @param scope 生产传入进程级作用域；测试 / 无注入时内部自建监督作用域
 * @param onboarded 引导是否已完成（决定首屏路由）
 */
class AppState(
    val clock: Clock = SystemClock,
    initial: Persisted? = null,
    coordinator: TimerCoordinator? = null,
    settings: SettingsRepository? = null,
    tasks: TaskRepository? = null,
    activities: ActivityRepository? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    onboarded: Boolean = false,
    private val domainSettings: DomainSettingsRepository? = null,
    domainTasks: DomainTaskRepository? = null,
    domainActivities: DomainActivityRepository? = null,
    val container: com.focus.app.AppContainer? = null,
) {
    /** 生产入口：复用 `AppContainer` 已装配的同一组内存持有者与共享协调器。 */
    constructor(container: com.focus.app.AppContainer) : this(
        clock = SystemClock,
        coordinator = container.timerCoordinator,
        settings = container.coreSettings,
        tasks = container.coreTasks,
        activities = container.coreActivities,
        scope = container.appScope,
        onboarded = container.settingsRepository.settings.value.onboarded,
        domainSettings = container.settingsRepository,
        domainTasks = container.taskRepository,
        domainActivities = container.activityRepository,
        container = container,
    )

    private val vm = FocusContainer(
        clock = clock,
        initial = initial,
        scope = scope,
        settings = settings,
        tasks = tasks,
        activities = activities,
        domainSettings = domainSettings,
        domainTasks = domainTasks,
        domainActivities = domainActivities,
    )
    /**
     * 计时协调器：生产由 `AppContainer` 共享注入；测试 / 无注入时在本状态内构造一份
     * 关闭节拍器的引擎实例，避免 Activity / ViewModel 持有第二份运行中计时器。
     */
    private val timerCoordinator: TimerCoordinator = coordinator ?: TimerCoordinator(
        // 回退实例仅用于测试 / 独立状态：Unconfined 让构造期检查点恢复与持久化同步完成，
        // 不产生与测试断言竞争的后台协程；生产实例由 AppContainer 注入共享协调器。
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        clock = clock,
        settings = vm.settings,
        tasks = vm.tasks,
        activities = vm.activities,
        checkpoint = InMemoryCheckpointStore(),
        tickerEnabled = false,
    )
    private val settingsFacade = SettingsFacade(vm.settings)
    private val taskSession = TaskSession(vm.tasks)
    private val activitySession = ActivitySession(vm.activities)
    private val timerSession = TimerSession(timerCoordinator)
    private val navigator = Navigator(onboarded)
    private val overlay = OverlayFacade()
    private val session = SessionUiState()

    init {
        // 冷启动竞态收口：领域设置流在 DataStore 首次读盘完成前，`.value` 仍是默认快照
        // （onboarded=false），Navigator 据此先落到 Onboarding；持久化侧晚到的 emission
        // 若已标记完成引导、且仍在 Onboarding 根页、栈为空，则对账回 Dashboard，避免完成引导后
        // 强杀重启又回退到引导页。纯 JVM / 测试路径不注入领域仓库，不挂此收集器，行为不变。
        domainSettings?.let { repo ->
            scope.launch {
                repo.settings.collect { s ->
                    if (s.onboarded && navigator.route == Route.Onboarding && backStackList.isEmpty()) {
                        navigator.setTab(Route.Dashboard)
                    }
                }
            }
        }
    }

    private val quoteRotation = QuoteRotation(langProvider = { settingsFacade.lang })

    /**
     * 本次实例的仪表板引言。首次读取时推进一次，同一实例内重组 / 切 Tab / 旋转
     * 都返回同一条；构造期不读盘，跨实例不共享缓存。
     */
    val quote: Quote get() = quoteRotation.current()

    // ---------- 时钟派生（每次读取都从时钟现算，跨天自动变） ----------
    val now: Long get() = clock.nowMs()

    private val calendar: Calendar get() = calendarOf(now, clock.zone())

    /** 今天，ISO `yyyy-MM-dd`；不缓存成常量。 */
    val today: String get() = isoDate(calendar)

    val weekdayIndex: Int get() = calendar.get(Calendar.DAY_OF_WEEK) - 1

    val nowDate: DayInfo get() {
        // 只读一次系统时间：ms / iso / 日历字段共用同一时间戳，避免跨午夜两次取 now 不一致。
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

    /** 本月第一天 ISO。 */
    val monthStart: String get() = today.substring(0, 7) + "-01"

    // ---------- 设置域转发 ----------
    val shortBreakMin: Int get() = settingsFacade.shortBreakMin
    fun setShortBreakMin(min: Int) = settingsFacade.setShortBreakMin(min)

    val longBreakMin: Int get() = settingsFacade.longBreakMin
    fun setLongBreakMin(min: Int) = settingsFacade.setLongBreakMin(min)

    val themeIndex: Int get() = settingsFacade.themeIndex
    fun setTheme(i: Int) = settingsFacade.setTheme(i)
    fun setTheme(color: AccentColor) = settingsFacade.setTheme(color)
    fun setTheme(hex: String) = settingsFacade.setTheme(hex)
    val themeMode: DomainThemeMode get() = settingsFacade.themeMode
    fun setThemeMode(m: DomainThemeMode) = settingsFacade.setThemeMode(m)
    val preventSleep: Boolean get() = settingsFacade.preventSleep
    fun setPreventSleep(b: Boolean) = settingsFacade.setPreventSleep(b)

    val lang: DomainLang get() = settingsFacade.lang
    fun setLang(l: DomainLang) = settingsFacade.setLang(l)

    val goal: Int get() = settingsFacade.goal
    fun setGoal(n: Int) = settingsFacade.setGoal(n)

    val weekStart: Int get() = settingsFacade.weekStart
    fun setWeekStart(i: Int) = settingsFacade.setWeekStart(i)

    val notifications: Boolean get() = settingsFacade.notifications
    fun setNotifications(b: Boolean) = settingsFacade.setNotifications(b)

    val appIcon: Int get() = settingsFacade.appIcon
    fun setAppIcon(i: Int) = settingsFacade.setAppIcon(i)

    // ---------- Dashboard 编辑态转发（C4） ----------
    val dashOrder: List<String> get() = settingsFacade.dashOrder
    val dashHidden: Set<String> get() = settingsFacade.dashHidden
    fun setDashOrder(order: List<String>) = settingsFacade.setDashOrder(order)
    fun setDashHidden(hidden: Set<String>) = settingsFacade.setDashHidden(hidden)
    fun toggleDashHidden(key: String) = settingsFacade.toggleDashHidden(key)

    // ---------- R27 活动页卡片编排 / 新增 / 比较指标（持久化） ----------
    val actOrder: List<String> get() = settingsFacade.actOrder
    fun setActOrder(order: List<String>) = settingsFacade.setActOrder(order)
    fun addActCard(key: String) = settingsFacade.addActCard(key)
    fun removeActCard(key: String) = settingsFacade.removeActCard(key)
    fun moveActCard(key: String, dir: Int) = settingsFacade.moveActCard(key, dir)
    val actCompareWeek: Boolean get() = settingsFacade.actCompareWeek
    fun setActCompareWeek(v: Boolean) = settingsFacade.setActCompareWeek(v)
    val actCompareSlots: Boolean get() = settingsFacade.actCompareSlots
    fun setActCompareSlots(v: Boolean) = settingsFacade.setActCompareSlots(v)
    val actCompareFocusTime: Boolean get() = settingsFacade.actCompareFocusTime
    fun setActCompareFocusTime(v: Boolean) = settingsFacade.setActCompareFocusTime(v)

    // ---------- 任务列表 / 回收站转发 ----------
    val tasks = taskSession.tasks
    val records = activitySession.records
    /** 记录变更版本号：派生 remember 以此为键失效（见 [ActivityRepository.recordsVersion]）。 */
    val recordsVersion: Int get() = activitySession.recordsVersion
    val deleted = taskSession.deleted

    fun addTask(t: Task) = taskSession.addTask(t)
    fun create(title: String, note: String = "", dueMs: Long? = null, slot: String? = null, estMin: Int = 25): Task =
        taskSession.create(title, note, dueMs, slot, estMin)
    fun toggleTaskDone(id: String) = taskSession.toggleTaskDone(id)
    fun complete(id: String) = taskSession.complete(id)
    fun uncomplete(id: String) = taskSession.uncomplete(id)
    fun softDeleteTask(id: String) = taskSession.softDeleteTask(id)
    fun restoreTask(id: String) = taskSession.restoreTask(id)
    fun purgeTask(id: String) = taskSession.purgeTask(id)
    fun clearDeleted() = taskSession.clearDeleted()
    fun updateTask(id: String, patch: Task) = taskSession.updateTask(id, patch)
    fun updateTitle(id: String, title: String) = taskSession.updateTitle(id, title)
    fun move(id: String, targetIndex: Int) = taskSession.move(id, targetIndex)
    fun taskById(id: String): Task? = taskSession.taskById(id)
    fun count(kind: TaskKind): Int = taskSession.count(kind)
    fun filter(kind: TaskKind): List<Task> = taskSession.filter(kind)
    /** #9：按类型过滤 + 排序整链下沉仓库，UI 只读结果。 */
    fun sortedFor(kind: TaskKind): List<Task> = taskSession.sortedFor(kind, session.sortFor(kind))

    // ---------- 活动记录 / 统计转发 ----------
    fun addRecord(r: Record): RecordResult = activitySession.addRecord(r)
    /** #9：月度时段数/活跃天数归并下沉仓库。 */
    fun monthExtras(year: Int): List<MonthExtra> = activitySession.monthExtras(year)
    fun addReadingActivity(label: String, minutes: Int): RecordResult =
        activitySession.addReadingActivity(label, minutes)
    fun addManualRecord(
        kind: String,
        startMs: Long,
        endMs: Long,
        taskId: String? = null,
        detail: String? = null,
    ): RecordResult = activitySession.addManualRecord(kind, startMs, endMs, taskId, detail)

    val stats: Stats get() = activitySession.stats
    fun segmentsToday(): Int = activitySession.segmentsToday()
    fun minutes(range: DateRange): Int = activitySession.minutes(range)
    fun weekBars(): List<Int> = activitySession.weekBars()
    /** 按周起始日对齐的本周 7 根柱转发（周起始偏好取自设置仓库）。 */
    fun alignedWeekBars(): List<DayBucket> = activitySession.alignedWeekBars()
    fun timelineToday(): List<TimelineSegment> = activitySession.timelineToday()
    fun yearMonths(year: Int): List<Int> = activitySession.yearMonths(year)
    fun rangeSummary(range: DateRange): Summary = activitySession.rangeSummary(range)
    fun summaryOf(day: DayInfo): Summary = activitySession.summaryOf(day)
    fun rangeStats(range: DateRange): Stats = activitySession.rangeStats(range)
    fun dailyBuckets(range: DateRange): List<DayBucket> = activitySession.dailyBuckets(range)
    fun alignedWeekMinuteBars(): List<DayBucket> = activitySession.alignedWeekMinuteBars()
    fun dailyMinuteBuckets(range: DateRange): List<DayBucket> = activitySession.dailyMinuteBuckets(range)
    fun alignedWeekStats(): Stats = activitySession.alignedWeekStats()
    fun rangeStartIso(range: DateRange): String = activitySession.rangeStartIso(range)

    // ---------- 计时转发 ----------
    val timerPhase: Int get() = timerSession.timerPhase
    val timerTotalSec: Int get() = timerSession.timerTotalSec
    val timerTick: Long get() = timerSession.timerTick
    val timerLeftSec: Int get() = timerSession.timerLeftSec
    val timerRunning: Boolean get() = timerSession.timerRunning
    val timerTaskId: String get() = timerSession.timerTaskId
    val timerOpen: Boolean get() = timerSession.timerOpen
    val timerMode: String get() = timerSession.timerMode
    val timerProgress: Float get() = timerSession.timerProgress
    fun phaseKind(index: Int): String = timerSession.phaseKind(index)

    /** 取走最近一次自然完成事件（一次性）；无新事件返回 null。 */
    fun pollCompletion(): PhaseCompletion? = timerSession.pollCompletion()

    fun openTimer() = timerSession.openTimer()
    fun closeTimer() = timerSession.closeTimer()
    fun finishEarly() = timerSession.finishEarly()
    fun toggleTimer() = timerSession.toggleTimer()
    fun next() = timerSession.next()
    fun prev() = timerSession.prev()
    fun setPhase(i: Int) = timerSession.setPhase(i)
    fun addMinutes(min: Int) = timerSession.addMinutes(min)
    fun setCustomDuration(min: Int) = timerSession.setCustomDuration(min)
    fun setTimerTaskId(id: String) = timerSession.setTimerTaskId(id)
    fun toggleMode() = timerSession.toggleMode()
    internal fun tick() = timerSession.tick()

    /** 对外脉冲：前台服务在后台也按时间戳模型推进相位（不做自减）。 */
    fun pulse() = timerSession.pulse()

    // ---------- 导航 ----------
    val route: Route get() = navigator.route
    val prevRoute: Route? get() = navigator.prevRoute
    val backStackList: List<Route> get() = navigator.backStackList

    fun push(r: Route) = navigator.push(r)
    fun setTab(r: Route) = navigator.setTab(r)

    /**
     * 返回键是否需要被应用收掉：真栈非空（子页逐层回退），或计时面板 / 活动弹层 /
     * 外壳桥接浮层打开。false 时 BackHandler 不拦截，直接放行系统退出；判定只此一处，
     * UI 层不得另写一份枚举。
     */
    fun canGoBack(): Boolean =
        navigator.canGoBack(overlay.hasOverlay() || timerSession.timerOpen)

    fun pop() = navigator.pop()

    /** 最近一次导航方向（PUSH / POP / TAB），外壳转场据此选推入 / 退回 / 切页签。 */
    val navDirection: NavDirection get() = navigator.direction

    // ---------- 会话 UI 态 ----------
    fun sortFor(kind: TaskKind): SortMode = session.sortFor(kind)
    fun setSort(kind: TaskKind, mode: SortMode) = session.setSort(kind, mode)

    val onboardStep: Int get() = session.onboardStep
    fun setOnboardStep(i: Int) = session.setOnboardStep(i)

    /** 引导完成后置 true 并持久化；再次启动不再进引导页。 */
    fun markOnboarded() {
        domainSettings?.let { d -> scope.launch { d.markOnboarded() } }
    }

    // ---------- 浮层桥接 ----------
    /**
     * 外壳桥接浮层钩子；shell 侧创建 `UiBridge` 后注册到这里。
     * 主线程一次性注入；未注册（纯业务 / 测试场景）按无浮层处理，判定不被空指针打断。
     */
    var overlayBridge: OverlayBridge?
        get() = overlay.overlayBridge
        set(value) { overlay.overlayBridge = value }

    val actSheet: ActSheet get() = overlay.actSheet
    fun openActSheet(s: ActSheet) = overlay.openActSheet(s)
    fun closeActSheet() = overlay.closeActSheet()

    // ---------- 业务态提示 ----------
    val hint: String? get() = session.hint

    /** 触发一条业务态提示；重复点击同一键也会刷新展示。 */
    fun showHint(feature: String) = session.showHint(feature)

    /** 提示行自动消失 / 手动关闭。 */
    fun clearHint() = session.clearHint()
}

/** 纯 JVM / 测试用内存检查点存储：每实例持有，不触达磁盘。 */
internal class InMemoryCheckpointStore : TimerCheckpointStore {
    private var raw: String? = null
    override suspend fun loadCheckpoint(): String? = raw
    override suspend fun saveCheckpoint(checkpoint: String?) { raw = checkpoint }
}

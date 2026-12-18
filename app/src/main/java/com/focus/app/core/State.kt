package com.focus.app.core

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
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
 * 组合门面：把计时控制器 / 任务仓库 / 活动仓库 / 设置仓库组装到一起。
 * 屏幕内只面向 [AppState] 门面，不直接持有本类。
 */
class AppViewModel(
    store: Store,
    codec: JsonCodec,
    clock: Clock,
    initial: Persisted? = null,
) {
    val settings = SettingsRepository(store, codec, initial)
    val tasks = TaskRepository(store, codec, clock, initial)
    val activities = ActivityRepository(store, codec, clock, initial)
    val timer = TimerController(
        clock, settings, activities, tasks, store, codec, initial?.timer,
    )
}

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
 * 全局唯一状态容器；屏幕内不得再建业务状态。
 *
 * 门面保留原有方法签名，内部实现已拆到 [AppViewModel] 持有的四个仓库 / 控制器；
 * 屏幕侧调用方式不变。
 *
 * @param store 持久化层；生产用 [FileStore]，测试可传 [MemoryStore]
 * @param clock 唯一时间源；生产默认 [SystemClock]，测试注入 [FixedClock]
 * @param initial 测试 fixtures 灌入的初始数据；生产不传，首启为空
 */
class AppState(
    private val store: Store,
    val clock: Clock = SystemClock,
    initial: Persisted? = null,
    codec: JsonCodec = KotlinJsonCodec,
) {
    /** Android 入口：文件原子写 + 系统时钟。 */
    constructor(context: Context, clock: Clock = SystemClock) :
        this(FileStore(context), clock, null, OrgJsonCodec())

    /** 纯 JVM / 测试入口：内存存储 + 可注入时钟 + fixtures。 */
    constructor(clock: Clock = SystemClock, initial: Persisted? = null) :
        this(MemoryStore(), clock, initial, KotlinJsonCodec)

    /** 生产首启：0 任务 0 记录 默认设置；不引用任何测试 seed 数据。 */
    companion object {
        fun empty(store: Store, clock: Clock = SystemClock): AppState =
            AppState(store, clock, null, KotlinJsonCodec)
    }

    private val vm = AppViewModel(store, codec, clock, initial)

    /**
     * R27：本次进程的仪表板引言。进程内唯一一次推进（[QuoteRotation.current] 带进程级缓存）：
     * 冷启动 +1 并持久化，同一启动内的重组 / 切 Tab / 旋转都返回同一条，不随时间或页面变化。
     */
    val quote: Quote = QuoteRotation.current(store)

    // ---------- 时钟派生（每次读取都从时钟现算，跨天自动变） ----------
    val now: Long get() = clock.nowMs()

    private val calendar: Calendar get() = calendarOf(now, clock.zone())

    /** 今天，ISO `yyyy-MM-dd`；不缓存成常量。 */
    val today: String get() = isoDate(calendar)

    val weekdayIndex: Int get() = calendar.get(Calendar.DAY_OF_WEEK) - 1

    val nowDate: DayInfo get() {
        val cal = calendar
        return DayInfo(
            ms = now,
            iso = isoDate(cal),
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            weekdayIndex = cal.get(Calendar.DAY_OF_WEEK) - 1,
        )
    }

    /** 本月第一天 ISO。 */
    val monthStart: String get() = today.substring(0, 7) + "-01"

    // ---------- 设置转发 ----------
    val shortBreakMin: Int get() = vm.settings.shortBreakMin
    fun setShortBreakMin(min: Int) = vm.settings.setShortBreakMin(min)

    val longBreakMin: Int get() = vm.settings.longBreakMin
    fun setLongBreakMin(min: Int) = vm.settings.setLongBreakMin(min)

    val themeIndex: Int get() = vm.settings.themeIndex
    val palette: Palette get() = vm.settings.palette
    fun setTheme(i: Int) = vm.settings.setTheme(i)
    val themeMode: ThemeMode get() = vm.settings.themeMode
    fun setThemeMode(m: ThemeMode) = vm.settings.setThemeMode(m)
    val preventSleep: Boolean get() = vm.settings.preventSleep
    fun setPreventSleep(b: Boolean) = vm.settings.setPreventSleep(b)

    val lang: Lang get() = vm.settings.lang
    fun setLang(l: Lang) = vm.settings.setLang(l)

    val goal: Int get() = vm.settings.goal
    fun setGoal(n: Int) = vm.settings.setGoal(n)

    val weekStart: Int get() = vm.settings.weekStart
    fun setWeekStart(i: Int) = vm.settings.setWeekStart(i)

    val notifications: Boolean get() = vm.settings.notifications
    fun setNotifications(b: Boolean) = vm.settings.setNotifications(b)

    val appIcon: Int get() = vm.settings.appIcon
    fun setAppIcon(i: Int) = vm.settings.setAppIcon(i)

    // ---------- Dashboard 编辑态转发（C4） ----------
    val dashOrder: List<String> get() = vm.settings.dashOrder
    val dashHidden: Set<String> get() = vm.settings.dashHidden
    fun setDashOrder(order: List<String>) = vm.settings.setDashOrder(order)
    fun setDashHidden(hidden: Set<String>) = vm.settings.setDashHidden(hidden)
    fun toggleDashHidden(key: String) = vm.settings.toggleDashHidden(key)

    // ---------- R27 活动页卡片编排 / 新增 / 比较指标（持久化） ----------
    val actOrder: List<String> get() = vm.settings.actOrder
    fun setActOrder(order: List<String>) = vm.settings.setActOrder(order)
    fun addActCard(key: String) {
        if (key in ACT_ALL_CARD_KEYS && key !in actOrder) setActOrder(actOrder + key)
    }
    fun removeActCard(key: String) = setActOrder(actOrder.filter { it != key })
    fun moveActCard(key: String, dir: Int) {
        val idx = actOrder.indexOf(key)
        if (idx < 0) return
        val j = (idx + dir).coerceIn(0, actOrder.lastIndex)
        if (j == idx) return
        val list = actOrder.toMutableList()
        val item = list.removeAt(idx)
        list.add(j, item)
        setActOrder(list)
    }
    val actCompareWeek: Boolean get() = vm.settings.actCompareWeek
    fun setActCompareWeek(v: Boolean) = vm.settings.setActCompareWeek(v)
    val actCompareSlots: Boolean get() = vm.settings.actCompareSlots
    fun setActCompareSlots(v: Boolean) = vm.settings.setActCompareSlots(v)
    val actCompareFocusTime: Boolean get() = vm.settings.actCompareFocusTime
    fun setActCompareFocusTime(v: Boolean) = vm.settings.setActCompareFocusTime(v)

    // ---------- 任务列表 / 回收站转发 ----------
    // R23 #10：别名在构造时绑定仓库侧的只读包装对象（[ReadOnlyList]），读元素经包装转发到源
    // SnapshotStateList——仓库写入后外部经此句柄仍读到最新元素；包装不实现 MutableList，
    // 外部强转或变改均被拒。
    val tasks = vm.tasks.tasks
    val records = vm.activities.records
    val deleted = vm.tasks.deleted

    fun addTask(t: Task) = vm.tasks.addTask(t)
    fun create(title: String, note: String = "", dueMs: Long? = null, slot: String? = null, estMin: Int = 25): Task =
        vm.tasks.create(title, note, dueMs, slot, estMin)
    fun toggleTaskDone(id: String) = vm.tasks.toggleTaskDone(id)
    fun toggleDone(id: String) = vm.tasks.toggleDone(id)
    fun complete(id: String) = vm.tasks.complete(id)
    fun uncomplete(id: String) = vm.tasks.uncomplete(id)
    fun softDeleteTask(id: String) = vm.tasks.softDeleteTask(id)
    fun softDelete(id: String) = vm.tasks.softDelete(id)
    fun restoreTask(id: String) = vm.tasks.restoreTask(id)
    fun restore(id: String) = vm.tasks.restore(id)
    fun purgeTask(id: String) = vm.tasks.purgeTask(id)
    fun purge(id: String) = vm.tasks.purge(id)
    fun clearDeleted() = vm.tasks.clearDeleted()
    fun updateTask(id: String, patch: Task) = vm.tasks.updateTask(id, patch)
    fun updateTitle(id: String, title: String) = vm.tasks.updateTitle(id, title)
    fun move(id: String, targetIndex: Int) = vm.tasks.move(id, targetIndex)
    fun taskById(id: String): Task? = vm.tasks.taskById(id)
    fun count(kind: TaskKind): Int = vm.tasks.count(kind)
    fun filter(kind: TaskKind): List<Task> = vm.tasks.filter(kind)
    /** #9：按类型过滤 + 排序整链下沉仓库，UI 只读结果。 */
    fun sortedFor(kind: TaskKind): List<Task> = vm.tasks.sortedFor(kind, sortFor(kind))

    // ---------- 活动记录 / 统计转发 ----------
    fun addRecord(r: Record): RecordResult = vm.activities.addRecord(r)
    /** #9：月度时段数/活跃天数归并下沉仓库。 */
    fun monthExtras(year: Int): List<MonthExtra> = vm.activities.monthExtras(year)
    fun addReadingActivity(label: String, minutes: Int) = vm.activities.addReadingActivity(label, minutes)
    fun addManualRecord(
        kind: String,
        startMs: Long,
        endMs: Long,
        taskId: String? = null,
        detail: String? = null,
    ): RecordResult = vm.activities.addManualRecord(kind, startMs, endMs, taskId, detail)

    val stats: Stats get() = vm.activities.stats
    fun segmentsToday(): Int = vm.activities.segmentsToday()
    fun minutes(range: DateRange): Int = vm.activities.minutes(range)
    fun weekBars(): List<Int> = vm.activities.weekBars()
    val week: List<Int> get() = vm.activities.week
    /** 按周起始日对齐的本周 7 根柱转发（周起始偏好取自设置仓库）。 */
    fun alignedWeekBars(): List<DayBucket> = vm.activities.alignedWeekBars()
    fun timelineToday(): List<TimelineSegment> = vm.activities.timelineToday()
    fun yearMonths(year: Int): List<Int> = vm.activities.yearMonths(year)
    fun rangeSummary(range: DateRange): Summary = vm.activities.rangeSummary(range)
    fun summaryOf(day: DayInfo): Summary = vm.activities.summaryOf(day)
    fun rangeStats(range: DateRange): Stats = vm.activities.rangeStats(range)
    fun dailyBuckets(range: DateRange): List<DayBucket> = vm.activities.dailyBuckets(range)
    fun alignedWeekMinuteBars(): List<DayBucket> = vm.activities.alignedWeekMinuteBars()
    fun dailyMinuteBuckets(range: DateRange): List<DayBucket> = vm.activities.dailyMinuteBuckets(range)
    fun alignedWeekStats(): Stats = vm.activities.alignedWeekStats()
    fun rangeStartIso(range: DateRange): String = vm.activities.rangeStartIso(range)

    // ---------- 计时转发 ----------
    val timerPhase: Int get() = vm.timer.timerPhase
    val timerTotalSec: Int get() = vm.timer.timerTotalSec
    val timerTick: Long get() = vm.timer.timerTick
    val timerLeftSec: Int get() = vm.timer.timerLeftSec
    val timerRunning: Boolean get() = vm.timer.timerRunning
    val timerTaskId: String get() = vm.timer.timerTaskId
    val timerOpen: Boolean get() = vm.timer.timerOpen
    val timerMode: String get() = vm.timer.timerMode
    val timerProgress: Float get() = vm.timer.timerProgress
    fun phaseKind(index: Int): String = vm.timer.phaseKind(index)
    fun openTimer() = vm.timer.openTimer()
    fun closeTimer() = vm.timer.closeTimer()
    fun finishEarly() = vm.timer.finishEarly()
    fun toggleTimer() = vm.timer.toggleTimer()
    fun next() = vm.timer.next()
    fun prev() = vm.timer.prev()
    fun setPhase(i: Int) = vm.timer.setPhase(i)
    fun addMinutes(min: Int) = vm.timer.addMinutes(min)
    fun setCustomDuration(min: Int) = vm.timer.setCustomDuration(min)
    fun setTimerTaskId(id: String) = vm.timer.setTimerTaskId(id)
    fun toggleMode() = vm.timer.toggleMode()
    internal fun tick() = vm.timer.tick()

    /** 对外脉冲：前台服务在后台也按时间戳模型推进相位（不做自减）。 */
    fun pulse() = vm.timer.tick()

    /** 唯一计时驱动；由 MainActivity 挂载一次，屏幕不得另建循环。 */
    @Composable
    fun TimerDriver() {
        LaunchedEffect(Unit) { while (true) { delay(200); tick() } }
    }

    // ---------- 导航 ----------
    private val _route = mutableStateOf<Route>(
        if (store.getBoolean("onboarded", false)) Route.Dashboard else Route.Onboarding,
    )
    /** 仅作转场动画读的“上一屏”提示；不参与回退目标计算，回退目标只能取自 [backStack]。 */
    private val _prev = mutableStateOf<Route?>(null)
    /** 真后退栈：push 压入当前页，pop 出栈末位；setTab 清空。 */
    private val backStack = mutableStateListOf<Route>()

    /**
     * 外壳桥接浮层钩子：shell 侧创建 `UiBridge` 后注册到这里；core 不持有其具体类型。
     * 未注册（纯业务 / 测试场景）时按无浮层处理，判定不被空指针打断。
     */
    var overlayBridge: OverlayBridge? = null

    val route: Route get() = _route.value
    val prevRoute: Route? get() = _prev.value
    val backStackList: List<Route> get() = backStack.toList()

    fun push(r: Route) { backStack.add(_route.value); _prev.value = _route.value; _route.value = r }
    fun setTab(r: Route) { backStack.clear(); _prev.value = null; _route.value = r }

    /**
     * 返回键是否需要被应用收掉：真栈非空（子页逐层回退），或计时面板 / 活动弹层打开，
     * 或外壳桥接浮层（气泡 / sheet / 滚轮 / 确认胶囊 / 详情草稿）打开。
     * false 时 BackHandler 不拦截，直接放行系统退出；判定只此一处，UI 层不得另写一份枚举。
     */
    fun canGoBack(): Boolean =
        backStack.isNotEmpty() || timerOpen || actSheet != ActSheet.NONE ||
            overlayBridge?.hasOverlay() == true

    /**
     * 真栈 pop：回退目标从 [backStack] 末位取出；[canGoBack] 为 false 时 BackHandler 不会触发本方法。
     * 栈空防御：非 tab 根页按 [fallbackRoute] 收束到归属 tab；tab 页栈空不动，交系统退出。
     */
    fun pop() {
        val target = backStack.removeLastOrNull()
        if (target != null) {
            _prev.value = _route.value
            _route.value = target
        } else {
            val fallback = fallbackRoute(_route.value)
            if (fallback != null) {
                _prev.value = _route.value
                _route.value = fallback
            } else {
                _prev.value = null
            }
        }
    }

    // ---------- 其它屏幕态 ----------
    private val _sort = mutableStateMapOf<TaskKind, SortMode>()
    init {
        _sort[TaskKind.ALL] = SortMode.MANUAL
        _sort[TaskKind.TODAY] = SortMode.EARLIEST
        _sort[TaskKind.DUE] = SortMode.EARLIEST
    }

    fun sortFor(kind: TaskKind): SortMode = _sort[kind] ?: SortMode.MANUAL
    fun setSort(kind: TaskKind, mode: SortMode) { _sort[kind] = mode }

    private val _onboardStep = mutableStateOf(0)
    val onboardStep: Int get() = _onboardStep.value
    fun setOnboardStep(i: Int) { _onboardStep.value = i }

    /** 引导完成后置 true 并持久化；再次启动不再进引导页。 */
    fun markOnboarded() { store.putBoolean("onboarded", true) }

    // ---------- 活动页弹层（添加活动 / 分享活动） ----------
    // 单一来源：bridge 注册后状态落在外壳 [OverlayBridge]（UiBridge）；core 不持重复 MutableState。
    // bridge 未注册（纯业务 / 测试 / 预览场景）时退回本字段兜底，判定不被空指针打断。
    private val _actSheetFallback = mutableStateOf(ActSheet.NONE)
    val actSheet: ActSheet get() = overlayBridge?.actSheet() ?: _actSheetFallback.value
    fun openActSheet(s: ActSheet) {
        overlayBridge?.openActSheet(s) ?: run { _actSheetFallback.value = s }
    }
    fun closeActSheet() {
        overlayBridge?.closeActSheet() ?: run { _actSheetFallback.value = ActSheet.NONE }
    }

    // ---------- 业务态提示 ----------
    /**
     * 业务态提示键（稳定 id，不直接存文案；UI 层把键映射到 string 资源，中英成对）。
     * R17 起通道只承载真实业务态（关联任务缺失 / 分享失败）；「功能未接入」占位入口已全部删除。
     */
    private val _hint = mutableStateOf<String?>(null)
    val hint: String? get() = _hint.value

    /** 触发一条业务态提示；重复点击同一键也会刷新展示。 */
    fun showHint(feature: String) { _hint.value = feature }

    /** 提示行自动消失 / 手动关闭。 */
    fun clearHint() { _hint.value = null }
}

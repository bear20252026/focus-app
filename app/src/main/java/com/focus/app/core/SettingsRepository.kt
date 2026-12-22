package com.focus.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.focus.app.domain.repository.SettingsRepository as DomainSettingsRepository
import com.focus.app.domain.model.ActivityCompareFlags as DomainCompareFlags
import com.focus.app.domain.model.Lang as DomainLang
import com.focus.app.domain.model.ThemeMode as DomainThemeMode
import com.focus.app.ui.theme.AccentColor
import com.focus.app.ui.theme.AccentColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 设置内存持有者（UI 同步读侧）。
 *
 * WO-3 起不再持有文件存储 / JSON 编解码；本地 Compose 状态即唯一内存态。
 * 生产路径绑定领域仓库（DataStore 后端）：变更先乐观更新本地，再在后台转发到领域仓库；
 * 领域设置流回灌后以持久化侧为准刷新。纯 JVM / 测试路径不传领域仓库，状态驻留内存。
 */
class SettingsRepository(
    private val initial: Persisted? = null,
    private val scope: CoroutineScope? = null,
    private val domain: DomainSettingsRepository? = null,
) {
    // ---------- 休息时长（冷启动读回；相位时长随设置生效） ----------
    private var _shortBreakMin by mutableStateOf(initial?.shortBreakMin ?: 5)
    val shortBreakMin: Int get() = _shortBreakMin
    fun setShortBreakMin(min: Int) {
        _shortBreakMin = min.coerceIn(1, 120)
        forward { updateBreakDurations(_shortBreakMin, _longBreakMin) }
    }

    private var _longBreakMin by mutableStateOf(initial?.longBreakMin ?: 20)
    val longBreakMin: Int get() = _longBreakMin
    fun setLongBreakMin(min: Int) {
        _longBreakMin = min.coerceIn(1, 120)
        forward { updateBreakDurations(_shortBreakMin, _longBreakMin) }
    }

    // ---------- 主题：ThemeMode（浅/深/自动）× AccentColor 两维正交 ----------

    private var _themeHex by mutableStateOf(AccentColors.DEFAULT.hex)
    val themeIndex: Int get() = AccentColors.ofHex(_themeHex)

    /** 主入口：按 [AccentColor] 落库（hex 唯一来源，UI 不再按索引对位）。 */
    fun setTheme(color: AccentColor) {
        _themeHex = color.hex
        forward { updateAccentHex(_themeHex) }
    }

    /** 按 hex 落库；非法 / 未知 hex 回退默认色。 */
    fun setTheme(hex: String) {
        setTheme(AccentColors.forHex(hex))
    }

    /** 兼容重载：按全量表索引落库；越界钳制。新代码优先走 [setTheme(AccentColor)]。 */
    fun setTheme(i: Int) {
        val clamped = i.coerceIn(0, AccentColors.ALL.size - 1)
        setTheme(AccentColors.ALL[clamped])
    }

    private var _themeMode by mutableStateOf(DomainThemeMode.LIGHT)
    val themeMode: DomainThemeMode get() = _themeMode
    fun setThemeMode(m: DomainThemeMode) {
        _themeMode = m
        forward { updateThemeMode(m) }
    }

    private var _preventSleep by mutableStateOf(false)
    val preventSleep: Boolean get() = _preventSleep
    fun setPreventSleep(b: Boolean) {
        _preventSleep = b
        forward { updatePreventSleep(b) }
    }

    // ---------- 语言 ----------
    private var _lang by mutableStateOf(initial?.lang?.toDomain() ?: DomainLang.SYSTEM)
    val lang: DomainLang get() = _lang
    fun setLang(l: DomainLang) {
        _lang = l
        forward { updateLang(l) }
    }

    // ---------- 每日目标（可配置项，非统计结果） ----------
    private var _goal by mutableStateOf(initial?.goal ?: Repo.GOAL_DEFAULT)
    val goal: Int get() = _goal
    fun setGoal(n: Int) {
        _goal = n.coerceAtLeast(1)
        forward { updateDailyGoal(_goal) }
    }

    // ---------- 周起始日（0 = 周日 … 6 = 周六） ----------
    private var _weekStart by mutableStateOf(initial?.weekStart ?: 0)
    val weekStart: Int get() = _weekStart
    fun setWeekStart(i: Int) {
        _weekStart = i.coerceIn(0, 6)
        forward { updateWeekStart(_weekStart) }
    }

    // ---------- 通知开关（R29 P1-03） ----------
    private var _notifications by mutableStateOf(initial?.notifications ?: true)
    val notifications: Boolean get() = _notifications
    fun setNotifications(b: Boolean) {
        _notifications = b
        forward { updateNotifications(b) }
    }

    // ---------- 应用图标 ----------
    private var _appIcon by mutableStateOf(
        (initial?.appIcon ?: 0).coerceIn(0, LauncherIcon.COUNT - 1),
    )
    val appIcon: Int get() = _appIcon
    fun setAppIcon(i: Int) {
        _appIcon = i.coerceIn(0, LauncherIcon.COUNT - 1)
        forward { updateAppIcon(_appIcon) }
    }

    // ---------- Dashboard 编辑态：顺序 + 显隐（C4 真落库） ----------
    /** 合法卡片键；未知 / 损坏键在读回时丢弃，避免旧数据污染布局。 */
    val dashKeys: List<String> = listOf(DASH_OVERVIEW, DASH_TIMELINE)

    private var _dashOrder by mutableStateOf(dashKeys)
    val dashOrder: List<String> get() = _dashOrder

    private var _dashHidden by mutableStateOf<Set<String>>(emptySet())
    val dashHidden: Set<String> get() = _dashHidden

    /** 整组覆写顺序（编辑面板上移 / 下移后落库）。 */
    fun setDashOrder(order: List<String>) {
        val cleaned = order.filter { it in dashKeys }.distinct()
        val missing = dashKeys.filter { it !in cleaned }
        _dashOrder = cleaned + missing
        forward { updateDashboardLayout(_dashOrder, _dashHidden) }
    }

    /** 整组覆写显隐集合。 */
    fun setDashHidden(hidden: Set<String>) {
        _dashHidden = hidden.filter { it in dashKeys }.toSet()
        forward { updateDashboardLayout(_dashOrder, _dashHidden) }
    }

    /** 单卡片显隐切换；切换后即时落库。 */
    fun toggleDashHidden(key: String) {
        val next = if (key in _dashHidden) _dashHidden - key else _dashHidden + key
        setDashHidden(next)
    }

    // ---------- R27 活动页卡片编排 / 新增 / 比较指标开关（真落库） ----------
    private var _actOrder by mutableStateOf(ACT_DEFAULT_CARD_KEYS)
    val actOrder: List<String> get() = _actOrder

    fun setActOrder(order: List<String>) {
        _actOrder = order.filter { it in ACT_ALL_CARD_KEYS }.distinct()
        forward { updateActivityCards(_actOrder, compareFlags()) }
    }

    /** 新增活动卡片（仅合法键、去重）。 */
    fun addActCard(key: String) {
        if (key in ACT_ALL_CARD_KEYS && key !in _actOrder) setActOrder(_actOrder + key)
    }

    fun removeActCard(key: String) = setActOrder(_actOrder.filter { it != key })

    /** 活动卡片顺序移动（纯列表交换，越界钳制）。 */
    fun moveActCard(key: String, dir: Int) {
        val idx = _actOrder.indexOf(key)
        if (idx < 0) return
        val j = (idx + dir).coerceIn(0, _actOrder.lastIndex)
        if (j == idx) return
        val list = _actOrder.toMutableList()
        val item = list.removeAt(idx)
        list.add(j, item)
        setActOrder(list)
    }

    private var _actCompareWeek by mutableStateOf(true)
    val actCompareWeek: Boolean get() = _actCompareWeek
    fun setActCompareWeek(v: Boolean) {
        _actCompareWeek = v
        forward { updateActivityCards(_actOrder, compareFlags()) }
    }

    private var _actCompareSlots by mutableStateOf(true)
    val actCompareSlots: Boolean get() = _actCompareSlots
    fun setActCompareSlots(v: Boolean) {
        _actCompareSlots = v
        forward { updateActivityCards(_actOrder, compareFlags()) }
    }

    private var _actCompareFocusTime by mutableStateOf(true)
    val actCompareFocusTime: Boolean get() = _actCompareFocusTime
    fun setActCompareFocusTime(v: Boolean) {
        _actCompareFocusTime = v
        forward { updateActivityCards(_actOrder, compareFlags()) }
    }

    private fun compareFlags() = DomainCompareFlags(
        week = _actCompareWeek,
        slots = _actCompareSlots,
        focusTime = _actCompareFocusTime,
    )

    init {
        bindDomain()
    }

    /** 订阅领域设置流：回灌持久化侧最新值。 */
    private fun bindDomain() {
        val repo = domain ?: return
        val s = scope ?: return
        s.launch {
            repo.settings.collect { s ->
                _themeMode = s.themeMode
                _themeHex = AccentColors.normalizeLegacyHex(s.accentHex) ?: AccentColors.DEFAULT.hex
                _shortBreakMin = s.shortBreakMin
                _longBreakMin = s.longBreakMin
                _goal = s.dailyGoal
                _weekStart = s.weekStart
                _notifications = s.notifications
                _preventSleep = s.preventSleep
                _appIcon = s.appIcon
                _lang = s.lang
                _dashOrder = s.dashOrder.filter { it in dashKeys }.ifEmpty { dashKeys }
                _dashHidden = s.dashHidden.filter { it in dashKeys }.toSet()
                _actOrder = s.actOrder.filter { it in ACT_ALL_CARD_KEYS }
                _actCompareWeek = s.compareFlags.week
                _actCompareSlots = s.compareFlags.slots
                _actCompareFocusTime = s.compareFlags.focusTime
            }
        }
    }

    private fun forward(action: suspend DomainSettingsRepository.() -> Unit) {
        val repo = domain ?: return
        val s = scope ?: return
        s.launch { action(repo) }
    }

    companion object {
        const val DASH_OVERVIEW = "overview"
        const val DASH_TIMELINE = "timeline"
    }
}

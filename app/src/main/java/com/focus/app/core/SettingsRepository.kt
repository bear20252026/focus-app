package com.focus.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 设置仓库：休息时长 / 主题 / 语言 / 目标 / 周起始 / 提醒开关 / 应用图标，
 * 以及 Dashboard 卡片显隐与排序的编辑态落库（C4）。
 * 标量经 [Store] 持久化；Dashboard 两组列表以 JSON 文本存同一 Store。
 */
class SettingsRepository(
    private val store: Store,
    private val codec: JsonCodec = KotlinJsonCodec,
    initial: Persisted? = null,
) {
    // ---------- 休息时长（冷启动读回；相位时长随设置生效） ----------
    private var _shortBreakMin by mutableStateOf(initial?.shortBreakMin ?: store.getInt("shortBreakMin", 5))
    val shortBreakMin: Int get() = _shortBreakMin
    fun setShortBreakMin(min: Int) {
        _shortBreakMin = min.coerceIn(1, 120)
        store.putInt("shortBreakMin", _shortBreakMin)
    }

    private var _longBreakMin by mutableStateOf(initial?.longBreakMin ?: store.getInt("longBreakMin", 20))
    val longBreakMin: Int get() = _longBreakMin
    fun setLongBreakMin(min: Int) {
        _longBreakMin = min.coerceIn(1, 120)
        store.putInt("longBreakMin", _longBreakMin)
    }

    // ---------- 主题：ThemeMode（浅/深/自动）× AccentColor 两维正交 ----------

    /** 旧 `theme` 整数索引 → hex（v1 12 色表）；越界钳制，再交 [AccentColors] 归一化。 */
    private fun legacyIndexHex(idx: Int): String {
        val clamped = idx.coerceIn(0, AccentColors.LEGACY_HEXES.size - 1)
        return AccentColors.LEGACY_HEXES[clamped]
    }

    /** 把任意旧存储值归一化为 [AccentColors.ALL] 内合法 hex；损坏回退默认色。 */
    private fun resolveHex(savedHex: String?, legacyIdx: Int): String {
        AccentColors.normalizeLegacyHex(savedHex)?.let { normalized ->
            if (AccentColors.ALL.any { it.hex.equals(normalized, true) }) return normalized.uppercase()
        }
        val legacy = AccentColors.normalizeLegacyHex(legacyIndexHex(legacyIdx))
        if (legacy != null && AccentColors.ALL.any { it.hex.equals(legacy, true) }) return legacy.uppercase()
        return AccentColors.DEFAULT.hex
    }

    private var _themeHex by mutableStateOf(
        run {
            val saved = store.getString("themeHex")
            resolveHex(saved, initial?.themeIndex ?: store.getInt("theme", 0))
        },
    )
    val themeIndex: Int get() = AccentColors.ofHex(_themeHex)
    val palette: Palette get() = AccentColors.ALL[themeIndex].palette

    /** 主入口：按 [AccentColor] 落库（hex 唯一来源，UI 不再按索引对位）。 */
    fun setTheme(color: AccentColor) {
        _themeHex = color.hex
        store.putString("themeHex", _themeHex)
    }

    /** 按 hex 落库；非法 / 未知 hex 回退默认色。 */
    fun setTheme(hex: String) {
        setTheme(AccentColors.forHex(hex))
    }

    /** 兼容重载：按旧全量表索引落库；越界钳制。新代码优先走 [setTheme(AccentColor)]。 */
    fun setTheme(i: Int) {
        val clamped = i.coerceIn(0, AccentColors.ALL.size - 1)
        setTheme(AccentColors.ALL[clamped])
    }

    private var _themeMode by mutableStateOf(
        runCatching { ThemeMode.valueOf(store.getString("themeMode") ?: ThemeMode.LIGHT.name) }
            .getOrDefault(ThemeMode.LIGHT),
    )
    val themeMode: ThemeMode get() = _themeMode
    fun setThemeMode(m: ThemeMode) {
        _themeMode = m
        store.putString("themeMode", m.name)
    }

    private var _preventSleep by mutableStateOf(store.getBoolean("preventSleep", false))
    val preventSleep: Boolean get() = _preventSleep
    fun setPreventSleep(b: Boolean) {
        _preventSleep = b
        store.putBoolean("preventSleep", b)
    }

    // ---------- 语言 ----------
    private var _lang by mutableStateOf(initial?.lang ?: readSavedLang())
    val lang: Lang get() = _lang
    fun setLang(l: Lang) {
        _lang = l
        store.putString("lang", l.name)
    }

    private fun readSavedLang(): Lang {
        // 默认与 LocaleHelper 一致：未保存跟随系统（SYSTEM），避免英文设备首启资源英文而状态报 ZH。
        val v = store.getString("lang") ?: return Lang.SYSTEM
        return runCatching { Lang.valueOf(v) }.getOrDefault(Lang.SYSTEM)
    }

    // ---------- 每日目标（可配置项，非统计结果） ----------
    private var _goal by mutableStateOf(initial?.goal ?: store.getInt("goal", Repo.GOAL_DEFAULT))
    val goal: Int get() = _goal
    fun setGoal(n: Int) {
        _goal = n.coerceAtLeast(1)
        store.putInt("goal", _goal)
    }

    // ---------- 周起始日（0 = 周日 … 6 = 周六） ----------
    private var _weekStart by mutableStateOf(initial?.weekStart ?: store.getInt("weekStart", 0))
    val weekStart: Int get() = _weekStart
    fun setWeekStart(i: Int) {
        _weekStart = i.coerceIn(0, 6)
        store.putInt("weekStart", _weekStart)
    }

    // ---------- 通知开关（R29 P1-03） ----------
    // 旧版「reminders」键把通知与智能提醒合为一布尔；R29 拆出真实通知键「notifications」：
    // 相位完成通知 / 常驻状态通知由 TimerService 真实读取本键决定是否发通知。
    // 智能提醒调度（AlarmManager/WorkManager）本轮未闭环，对应无消费的假开关行已撤下，
    // 说明见 docs/evidence/r29_entry_fixes.md。
    private var _notifications by mutableStateOf(initial?.notifications ?: readNotifications())
    val notifications: Boolean get() = _notifications
    fun setNotifications(b: Boolean) {
        _notifications = b
        store.putBoolean("notifications", b)
    }

    private fun readNotifications(): Boolean {
        // 迁移：新键未写过时回读旧 reminders 键；旧键也缺省则默认开启（相位完成提醒属核心体验）。
        val legacy = store.getBoolean("reminders", true)
        return store.getBoolean("notifications", legacy)
    }

    // ---------- 应用图标 ----------
    private var _appIcon by mutableStateOf(
        initial?.appIcon ?: store.getInt("appIcon", 0).coerceIn(0, LauncherIcon.COUNT - 1),
    )
    val appIcon: Int get() = _appIcon
    fun setAppIcon(i: Int) {
        _appIcon = i.coerceIn(0, LauncherIcon.COUNT - 1)
        store.putInt("appIcon", _appIcon)
    }

    // ---------- Dashboard 编辑态：顺序 + 显隐（C4 真落库） ----------
    /** 合法卡片键；未知 / 损坏键在读回时丢弃，避免旧数据污染布局。 */
    val dashKeys: List<String> = listOf(DASH_OVERVIEW, DASH_TIMELINE)

    private var _dashOrder by mutableStateOf(readDashOrder())
    val dashOrder: List<String> get() = _dashOrder

    private var _dashHidden by mutableStateOf(readDashHidden())
    val dashHidden: Set<String> get() = _dashHidden

    private fun readDashOrder(): List<String> {
        val saved = store.getString("dashOrder") ?: return dashKeys
        val parsed = runCatching { codec.decodeStrings(saved) }.getOrDefault(emptyList())
        val cleaned = parsed.filter { it in dashKeys }.distinct()
        if (cleaned.isEmpty()) return dashKeys
        // 已保存的排在前，缺省补齐在后；未识别键丢弃。
        val missing = dashKeys.filter { it !in cleaned }
        return cleaned + missing
    }

    private fun readDashHidden(): Set<String> {
        val saved = store.getString("dashHidden") ?: return emptySet()
        val parsed = runCatching { codec.decodeStrings(saved) }.getOrDefault(emptyList())
        return parsed.filter { it in dashKeys }.toSet()
    }

    /** 整组覆写顺序（编辑面板上移 / 下移后落库）。 */
    fun setDashOrder(order: List<String>) {
        val cleaned = order.filter { it in dashKeys }.distinct()
        val missing = dashKeys.filter { it !in cleaned }
        _dashOrder = cleaned + missing
        store.putString("dashOrder", codec.encodeStrings(_dashOrder))
    }

    /** 整组覆写显隐集合。 */
    fun setDashHidden(hidden: Set<String>) {
        _dashHidden = hidden.filter { it in dashKeys }.toSet()
        store.putString("dashHidden", codec.encodeStrings(_dashHidden.toList()))
    }

    /** 单卡片显隐切换；切换后即时落库。 */
    fun toggleDashHidden(key: String) {
        val next = if (key in _dashHidden) _dashHidden - key else _dashHidden + key
        setDashHidden(next)
    }

    // ---------- R27 活动页卡片编排 / 新增 / 比较指标开关（真落库） ----------
    private var _actOrder by mutableStateOf(readActOrder())
    val actOrder: List<String> get() = _actOrder

    private fun readActOrder(): List<String> {
        val saved = store.getString("actOrder") ?: return ACT_DEFAULT_CARD_KEYS
        val parsed = runCatching { codec.decodeStrings(saved) }.getOrNull()
            ?: run {
                // 损坏 JSON（截断 / 坏转义 / 非数组）回退默认序；合法空数组 [] 保持空，不补默认。
                WarnLog.w(TAG, "actOrder JSON 损坏，回退默认卡片序")
                return ACT_DEFAULT_CARD_KEYS
            }
        return parsed.filter { it in ACT_ALL_CARD_KEYS }.distinct()
    }

    fun setActOrder(order: List<String>) {
        _actOrder = order.filter { it in ACT_ALL_CARD_KEYS }.distinct()
        store.putString("actOrder", codec.encodeStrings(_actOrder))
    }

    private var _actCompareWeek by mutableStateOf(store.getBoolean("actCompareWeek", true))
    val actCompareWeek: Boolean get() = _actCompareWeek
    fun setActCompareWeek(v: Boolean) {
        _actCompareWeek = v
        store.putBoolean("actCompareWeek", v)
    }

    private var _actCompareSlots by mutableStateOf(store.getBoolean("actCompareSlots", true))
    val actCompareSlots: Boolean get() = _actCompareSlots
    fun setActCompareSlots(v: Boolean) {
        _actCompareSlots = v
        store.putBoolean("actCompareSlots", v)
    }

    private var _actCompareFocusTime by mutableStateOf(store.getBoolean("actCompareFocusTime", true))
    val actCompareFocusTime: Boolean get() = _actCompareFocusTime
    fun setActCompareFocusTime(v: Boolean) {
        _actCompareFocusTime = v
        store.putBoolean("actCompareFocusTime", v)
    }

    companion object {
        const val DASH_OVERVIEW = "overview"
        const val DASH_TIMELINE = "timeline"
        private const val TAG = "SettingsRepository"
    }
}

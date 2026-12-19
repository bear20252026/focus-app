package com.focus.app.core

/**
 * 设置域 facade：休息时长 / 主题 / 语言 / 目标 / 周起始 / 提醒 / 图标，
 * 以及 Dashboard 与活动页卡片编排（顺序 / 显隐 / 比较指标开关）的持久化读写。
 *
 * 门面 [AppState] 只做委托转发；实际落库口径在 [SettingsRepository]。
 */
internal class SettingsFacade(private val settings: SettingsRepository) {

    // ---------- 休息时长 ----------
    val shortBreakMin: Int get() = settings.shortBreakMin
    fun setShortBreakMin(min: Int) = settings.setShortBreakMin(min)

    val longBreakMin: Int get() = settings.longBreakMin
    fun setLongBreakMin(min: Int) = settings.setLongBreakMin(min)

    // ---------- 主题 ----------
    val themeIndex: Int get() = settings.themeIndex
    val palette: Palette get() = settings.palette
    fun setTheme(i: Int) = settings.setTheme(i)
    fun setTheme(color: AccentColor) = settings.setTheme(color)
    fun setTheme(hex: String) = settings.setTheme(hex)
    val themeMode: ThemeMode get() = settings.themeMode
    fun setThemeMode(m: ThemeMode) = settings.setThemeMode(m)
    val preventSleep: Boolean get() = settings.preventSleep
    fun setPreventSleep(b: Boolean) = settings.setPreventSleep(b)

    // ---------- 语言 / 目标 / 周起始 / 提醒 / 图标 ----------
    val lang: Lang get() = settings.lang
    fun setLang(l: Lang) = settings.setLang(l)

    val goal: Int get() = settings.goal
    fun setGoal(n: Int) = settings.setGoal(n)

    val weekStart: Int get() = settings.weekStart
    fun setWeekStart(i: Int) = settings.setWeekStart(i)

    val notifications: Boolean get() = settings.notifications
    fun setNotifications(b: Boolean) = settings.setNotifications(b)

    val appIcon: Int get() = settings.appIcon
    fun setAppIcon(i: Int) = settings.setAppIcon(i)

    // ---------- Dashboard 编辑态 ----------
    val dashOrder: List<String> get() = settings.dashOrder
    val dashHidden: Set<String> get() = settings.dashHidden
    fun setDashOrder(order: List<String>) = settings.setDashOrder(order)
    fun setDashHidden(hidden: Set<String>) = settings.setDashHidden(hidden)
    fun toggleDashHidden(key: String) = settings.toggleDashHidden(key)

    // ---------- 活动页卡片编排 ----------
    val actOrder: List<String> get() = settings.actOrder
    fun setActOrder(order: List<String>) = settings.setActOrder(order)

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

    val actCompareWeek: Boolean get() = settings.actCompareWeek
    fun setActCompareWeek(v: Boolean) = settings.setActCompareWeek(v)
    val actCompareSlots: Boolean get() = settings.actCompareSlots
    fun setActCompareSlots(v: Boolean) = settings.setActCompareSlots(v)
    val actCompareFocusTime: Boolean get() = settings.actCompareFocusTime
    fun setActCompareFocusTime(v: Boolean) = settings.setActCompareFocusTime(v)
}

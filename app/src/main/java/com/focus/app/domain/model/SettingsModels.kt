package com.focus.app.domain.model

/** 外观模式：与强调色两维正交（ThemeMode × AccentColor）。 */
enum class ThemeMode { LIGHT, DARK, AUTO }

/** 语言偏好：跟随系统 / 中文 / 英文。 */
enum class Lang { SYSTEM, ZH, EN }

/** 活动页比较指标开关（周对比 / 时段对比 / 专注时间对比）。 */
data class ActivityCompareFlags(
    val week: Boolean = true,
    val slots: Boolean = true,
    val focusTime: Boolean = true,
)

/**
 * 全部可持久化设置的不可快照常量表（纯 Kotlin，无 Android / Compose 依赖）。
 *
 * 涵盖主题两维、休息时长、每日目标、周起始、通知、防息屏、应用图标、语言、
 * 引导态、Dashboard / 活动页卡片编排与引言下标——与旧版 Store 各键一一对应。
 */
data class FocusSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentHex: String = DEFAULT_ACCENT_HEX,
    val shortBreakMin: Int = DEFAULT_SHORT_BREAK,
    val longBreakMin: Int = DEFAULT_LONG_BREAK,
    val dailyGoal: Int = DEFAULT_GOAL,
    val weekStart: Int = 0,
    val notifications: Boolean = true,
    val preventSleep: Boolean = false,
    val appIcon: Int = 0,
    val lang: Lang = Lang.SYSTEM,
    val onboarded: Boolean = false,
    val onboardStep: Int = 0,
    val dashOrder: List<String> = DEFAULT_DASH_ORDER,
    val dashHidden: Set<String> = emptySet(),
    val actOrder: List<String> = DEFAULT_ACT_ORDER,
    val compareFlags: ActivityCompareFlags = ActivityCompareFlags(),
    val quoteIndex: Int = -1,
) {
    /** 数值 / 区间与卡片布局清洗：供 DataStore 写侧与纯 JVM 单测共用同一套边界规则。 */
    fun sanitized(): FocusSettings = copy(
        shortBreakMin = shortBreakMin.coerceIn(1, 120),
        longBreakMin = longBreakMin.coerceIn(1, 120),
        dailyGoal = dailyGoal.coerceAtLeast(1),
        weekStart = weekStart.coerceIn(0, 6),
        appIcon = clampAppIcon(appIcon),
        onboardStep = onboardStep.coerceIn(0, 2),
        dashOrder = cleanDashOrder(dashOrder),
        dashHidden = cleanDashHidden(dashHidden),
        actOrder = cleanActOrder(actOrder),
    )

    companion object {
        const val DEFAULT_ACCENT_HEX = "#55A5F8"
        const val DEFAULT_SHORT_BREAK = 5
        const val DEFAULT_LONG_BREAK = 20
        const val DEFAULT_GOAL = 3
        const val MAX_APP_ICON = 2

        val DEFAULT_DASH_ORDER: List<String> = listOf("overview", "timeline")
        val DEFAULT_ACT_ORDER: List<String> = listOf("goal", "summary", "recent", "task", "timeline")
        val ACT_ALL_CARD_KEYS: List<String> = listOf(
            "goal", "summary", "recent", "task", "timeline", "week", "slots", "focusTime",
        )

        fun clampAppIcon(index: Int): Int = index.coerceIn(0, MAX_APP_ICON)

        fun cleanDashOrder(order: List<String>): List<String> =
            order.filter { it in DEFAULT_DASH_ORDER }.distinct().ifEmpty { DEFAULT_DASH_ORDER }

        fun cleanDashHidden(hidden: Set<String>): Set<String> =
            hidden.filter { it in DEFAULT_DASH_ORDER }.toSet()

        fun cleanActOrder(order: List<String>): List<String> =
            order.filter { it in ACT_ALL_CARD_KEYS }.distinct().ifEmpty { DEFAULT_ACT_ORDER }
    }
}

package com.focus.app.core

import java.time.LocalDate

/** 活动页大标题类型：今天 / 昨天 / 前天 / 更早（完整日期）。 */
enum class ActivityDateKind { TODAY, YESTERDAY, DAY_BEFORE, FULL }

/**
 * R27 活动页大标题随所选日期变化的纯映射（不依赖 Context，便于 JVM 单测锁定）：
 * 今天 / 昨天 / 前天走调用方传入的本地化标签；更早显示完整日期（zh：YYYY年M月D日；en：MMM d, yyyy）。
 */
object ActivityDateTitle {

    /** 选中日相对今天的天数差：0=今天，-1=昨天，-2=前天，< -2 更早；未来为正。 */
    fun offsetDays(todayIso: String, selectedIso: String): Int =
        (LocalDate.parse(selectedIso).toEpochDay() - LocalDate.parse(todayIso).toEpochDay()).toInt()

    fun kind(offsetDays: Int): ActivityDateKind = when (offsetDays) {
        0 -> ActivityDateKind.TODAY
        -1 -> ActivityDateKind.YESTERDAY
        -2 -> ActivityDateKind.DAY_BEFORE
        else -> ActivityDateKind.FULL
    }

    fun label(
        lang: Lang,
        offsetDays: Int,
        selectedMs: Long,
        todayLabel: String,
        yesterdayLabel: String,
        dayBeforeLabel: String,
    ): String = when (kind(offsetDays)) {
        ActivityDateKind.TODAY -> todayLabel
        ActivityDateKind.YESTERDAY -> yesterdayLabel
        ActivityDateKind.DAY_BEFORE -> dayBeforeLabel
        ActivityDateKind.FULL -> LocaleHelper.yearMonthDay(lang, selectedMs)
    }
}

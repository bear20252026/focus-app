package com.focus.app.core

import java.time.ZoneId
import java.util.Calendar
import java.util.TimeZone

/**
 * 唯一时间源。生产代码只能从 [AppState.clock] 取时间，禁止再直接调用
 * `System.currentTimeMillis()` / `Date()`；测试通过 [FixedClock] 注入固定时间。
 */
interface Clock {
    /** 当前时刻（epoch 毫秒）。 */
    fun nowMs(): Long

    /** 所属时区；默认跟随系统。 */
    fun zone(): ZoneId = ZoneId.systemDefault()
}

/** 生产时钟：包装系统墙钟。 */
object SystemClock : Clock {
    override fun nowMs(): Long = System.currentTimeMillis()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

/** 测试时钟：手动拨动毫秒数；固定时间只允许从测试入口注入。 */
class FixedClock(var ms: Long, private val zone: ZoneId? = null) : Clock {
    override fun nowMs(): Long = ms
    override fun zone(): ZoneId = zone ?: ZoneId.systemDefault()
}

/** 从毫秒数取日历实例（按时钟时区）。 */
internal fun calendarOf(ms: Long, zone: ZoneId): Calendar =
    Calendar.getInstance(TimeZone.getTimeZone(zone)).apply { timeInMillis = ms }

/** 日历 → ISO `yyyy-MM-dd`（零填充，字典序可直接比较）。 */
internal fun isoDate(cal: Calendar): String = "%04d-%02d-%02d".format(
    cal.get(Calendar.YEAR),
    cal.get(Calendar.MONTH) + 1,
    cal.get(Calendar.DAY_OF_MONTH),
)

/** ISO 日期按天偏移；入参出参均为 `yyyy-MM-dd`。 */
internal fun shiftDay(iso: String, days: Int, zone: ZoneId): String {
    val cal = calendarOf(isoToMs(iso, zone), zone)
    cal.add(Calendar.DAY_OF_YEAR, days)
    return isoDate(cal)
}

/** ISO 日期 → 毫秒（当天 00:00）。 */
internal fun isoToMs(iso: String, zone: ZoneId): Long {
    val parts = iso.split("-")
    val y = parts[0].toIntOrNull() ?: return 0L
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
    val cal = Calendar.getInstance(TimeZone.getTimeZone(zone))
    cal.clear()
    cal.set(y, m - 1, d, 0, 0, 0)
    return cal.timeInMillis
}

/** 一天内的分钟数（0–1439），由毫秒数推导，替代旧实现里的 `Date().hours*60+minutes`。 */
internal fun minuteOfDay(ms: Long, zone: ZoneId): Int {
    val cal = calendarOf(ms, zone)
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

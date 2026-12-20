package com.focus.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * 唯一时间源。生产代码只能从 [AppState.clock] 取时间，禁止再直接调用
 * `System.currentTimeMillis()` / `Date()`；测试通过 [FixedClock] 注入固定时间。
 *
 * 继承领域层 [com.focus.app.domain.clock.Clock]，使既有 core 时钟可直接注入
 * 领域仓库（WO-3 §4.2）；接口方法签名与领域时钟保持一致。
 */
interface Clock : com.focus.app.domain.clock.Clock {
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

/** 从毫秒数取日历实例（按时区）。仅留给仍依赖 [Calendar] 的存量调用点；新日期计算走下方 java.time 重载。 */
internal fun calendarOf(ms: Long, zone: ZoneId): Calendar =
    Calendar.getInstance(TimeZone.getTimeZone(zone)).apply { timeInMillis = ms }

/** 日历 → ISO `yyyy-MM-dd`（零填充，字典序可直接比较；Locale.ROOT 防非 ASCII 数字方言）。 */
internal fun isoDate(cal: Calendar): String = String.format(
    Locale.ROOT,
    "%04d-%02d-%02d",
    cal.get(Calendar.YEAR),
    cal.get(Calendar.MONTH) + 1,
    cal.get(Calendar.DAY_OF_MONTH),
)

/**
 * 毫秒 → ISO `yyyy-MM-dd`（按时区显式折算，java.time 口径）。
 * DST 边界：[LocalDate.ofInstant] 按 zone 偏移归日；23h/25h 切换日的归属日由偏移后的墙钟日期决定。
 */
internal fun localDateIso(ms: Long, zone: ZoneId): String =
    LocalDate.ofInstant(Instant.ofEpochMilli(ms), zone).toString()

/** ISO 日期按天偏移；入参出参均为 `yyyy-MM-dd`；按 zone 折算到当日起点再偏移，DST 日归属由 zone 决定。 */
internal fun shiftDay(iso: String, days: Int, zone: ZoneId): String =
    LocalDate.parse(iso).atStartOfDay(zone).plusDays(days.toLong()).toLocalDate().toString()

/** ISO 日期 → 毫秒（当天 00:00，按 zone 折算；DST 缺口日由 atStartOfDay 归一到合法偏移）。 */
internal fun isoToMs(iso: String, zone: ZoneId): Long =
    LocalDate.parse(iso).atStartOfDay(zone).toInstant().toEpochMilli()

/** 一天内的分钟数（0–1439），由毫秒数按时区墙钟折算；替代旧实现里的 `Date().hours*60+minutes`。 */
internal fun minuteOfDay(ms: Long, zone: ZoneId): Int {
    val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(ms), zone)
    return zdt.hour * 60 + zdt.minute
}

/**
 * ISO 日期 → 星期下标：周日=0 … 周六=6（与 [Calendar.DAY_OF_WEEK] 减一口径一致）。纯日历推算，不读时区。
 */
internal fun isoWeekdayIndex(iso: String): Int =
    LocalDate.parse(iso).dayOfWeek.value % 7

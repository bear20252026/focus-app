package com.focus.app.core

import android.content.Context
import android.content.res.Configuration
import com.focus.app.R
import com.focus.app.domain.model.Lang as DomainLang
import java.io.File
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 语言选择；SYSTEM 跟随系统。与 [DomainLang] 同一枚举（#13 §1.6 单一类型树）。 */
typealias Lang = DomainLang

/**
 * 语言与本地化唯一入口。屏幕层禁止自行拼日期、星期、时长文案（DEV_SPEC §9.3）。
 * 时间优先传毫秒数（来自 [AppState.now]）；旧的 [Date] 重载仅为待迁移屏幕保留。
 */
object LocaleHelper {

    fun toLocale(lang: Lang): Locale = when (lang) {
        Lang.SYSTEM -> Locale.getDefault()
        Lang.ZH -> Locale("zh")
        Lang.EN -> Locale("en")
    }

    /**
     * 读取已保存语言（B-12 单一来源）：以 Store 文件快照 `filesDir/focus/lang` 为准，
     * 旧 SharedPreferences 仅作 v1/v2 迁移回退；未保存时跟随系统（默认 SYSTEM）。
     * attachBaseContext 早于 AppState 构造，直接读文件盘面，与仓库落库口径一致。
     */
    fun readSavedLang(ctx: Context): Lang {
        val fileValue = runCatching {
            File(ctx.filesDir, "focus/lang").takeIf { it.exists() }?.readText()?.trim()
        }.getOrNull()
        if (!fileValue.isNullOrBlank()) {
            return runCatching { Lang.valueOf(fileValue) }.getOrDefault(Lang.SYSTEM)
        }
        val v = runCatching {
            ctx.getSharedPreferences("focus", Context.MODE_PRIVATE).getString("lang", null)
        }.getOrNull() ?: return Lang.SYSTEM
        return runCatching { Lang.valueOf(v) }.getOrDefault(Lang.SYSTEM)
    }

    /** 目标语言的 Configuration；SYSTEM 或与当前一致时返回 null（调用方据此跳过任何替换）。 */
    fun configFor(base: Context, lang: Lang): Configuration? {
        if (lang == Lang.SYSTEM) return null
        val target = toLocale(lang)
        val cur = base.resources.configuration.locales
        val current = if (cur.isEmpty()) Locale.getDefault() else cur[0]
        if (current.language == target.language) return null
        return Configuration(base.resources.configuration).apply { setLocale(target) }
    }

    /** 用目标语言包装 Context；不引入 appcompat，不在 Compose 树内改 locale。
     *  SYSTEM / 与当前一致时**原样返回 base**，绝不无条件 createConfigurationContext
     *  ——替换 Activity 的 baseContext 会丢 Display/主题资源关联，是启动崩溃的头号原因。 */
    fun wrap(base: Context, lang: Lang): Context {
        val cfg = configFor(base, lang) ?: return base
        return runCatching { base.createConfigurationContext(cfg) }.getOrNull() ?: base
    }

    private fun localeOf(ctx: Context): Locale {
        val list = ctx.resources.configuration.locales
        return if (list.isEmpty) Locale.getDefault() else list[0]
    }

    private fun isZh(ctx: Context): Boolean = localeOf(ctx).language == "zh"

    /** Context 区域 → 内部语言；非中文按英文（与现有 isZh 分支口径一致）。 */
    private fun langOf(ctx: Context): Lang = if (isZh(ctx)) Lang.ZH else Lang.EN

    /** 当前系统语言代码；纯 JVM 判定统一走 [isZh]。 */
    private fun systemLanguage(): String = Locale.getDefault().language

    /** 星期全名，如 星期日 / Sunday；按语言纯格式化（不依赖 Context，便于纯 JVM 单测）。 */
    fun dayName(lang: Lang, ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        SimpleDateFormat("EEEE", toLocale(lang)).withZone(zone).format(Date(ms))

    /** 星期全名，如 星期日 / Sunday。 */
    fun dayName(ctx: Context, ms: Long): String = dayName(langOf(ctx), ms)

    fun dayName(ctx: Context, date: Date): String = dayName(ctx, date.time)

    /** 月日，如 12月13日 / Dec 13；按语言纯格式化（不依赖 Context，便于纯 JVM 单测）。 */
    fun monthDay(lang: Lang, ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val pattern = if (isZh(lang, systemLanguage())) "M月d日" else "MMM d"
        return SimpleDateFormat(pattern, toLocale(lang)).withZone(zone).format(Date(ms))
    }

    /** 月日，如 12月13日 / Dec 13。 */
    fun monthDay(ctx: Context, ms: Long): String = monthDay(langOf(ctx), ms)

    fun monthDay(ctx: Context, date: Date): String = monthDay(ctx, date.time)

    /** 年月日（如 `yyyy年M月d日` / `MMM d, yyyy`），数字由时钟传入。 */
    fun yearMonthDay(ctx: Context, ms: Long): String = yearMonthDay(langOf(ctx), ms)

    fun yearMonthDay(ctx: Context, date: Date): String = yearMonthDay(ctx, date.time)

    /** 年月日（按已选语言，不依赖 mock Context 区域）；数字由时钟传入。 */
    fun yearMonthDay(lang: Lang, ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val pattern = if (isZh(lang, systemLanguage())) "yyyy年M月d日" else "MMM d, yyyy"
        return SimpleDateFormat(pattern, toLocale(lang)).withZone(zone).format(Date(ms))
    }

    /** 时长，如 25 分钟 / 25 min；文案走资源，不拼字符串。 */
    fun durationMin(ctx: Context, minutes: Int): String =
        ctx.getString(R.string.common_minutes, minutes)

    /** 计时器 mm:ss，与语言无关；核心侧格式化出口为 [Repo.formatClock]。 */
    fun clock(sec: Int): String = Repo.formatClock(sec)

    /** 时间线刻度 HH:00，与语言无关；数字按 Locale.ROOT 格式化，避免非 ASCII 数字方言。 */
    fun hourLabel(hour: Int): String = String.format(Locale.ROOT, "%02d:00", hour)

    /**
     * 中/英判定：SYSTEM 先解析系统实际语言再判中/英（B-22）。
     * [systemLanguage] 注入系统语言代码（如 `Locale.getDefault().language`），便于纯 JVM 单测。
     */
    fun isZh(lang: Lang, systemLanguage: String): Boolean = when (lang) {
        Lang.ZH -> true
        Lang.EN -> false
        Lang.SYSTEM -> systemLanguage.startsWith("zh")
    }

    /** 排序用 ISO 日期 yyyy-MM-dd（Locale.US，保证字典序可比）；按时区显式折算（B-13）。 */
    fun isoDate(ms: Long, zone: ZoneId): String = isoDate(calendarOf(ms, zone))

    /** 兼容旧入口：未传入时区时回退系统默认时区；新调用点应传 `clock.zone()`。 */
    fun isoDate(ms: Long): String = isoDate(ms, ZoneId.systemDefault())

    fun isoDate(date: Date): String = isoDate(date.time)

    private fun SimpleDateFormat.withZone(zone: ZoneId): SimpleDateFormat = apply {
        timeZone = TimeZone.getTimeZone(zone)
    }
}

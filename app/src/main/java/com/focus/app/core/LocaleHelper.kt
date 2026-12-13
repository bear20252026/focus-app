package com.focus.app.core

import android.content.Context
import android.content.res.Configuration
import com.focus.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 语言选择；SYSTEM 跟随系统。 */
enum class Lang { SYSTEM, ZH, EN }

/**
 * 语言与本地化唯一入口。屏幕层禁止自行拼日期、星期、时长文案（DEV_SPEC §9.3）。
 */
object LocaleHelper {

    fun toLocale(lang: Lang): Locale = when (lang) {
        Lang.SYSTEM -> Locale.getDefault()
        Lang.ZH -> Locale("zh")
        Lang.EN -> Locale("en")
    }

    /** 读取已保存语言；attachBaseContext 时机拿不到 AppState，必须独立可读。 */
    fun readSavedLang(ctx: Context): Lang {
        val v = ctx.getSharedPreferences("focus", Context.MODE_PRIVATE)
            .getString("lang", null) ?: return Lang.SYSTEM
        return runCatching { Lang.valueOf(v) }.getOrDefault(Lang.SYSTEM)
    }

    /** 用目标语言包装 Context；不引入 appcompat，不在 Compose 树内改 locale。 */
    fun wrap(base: Context, lang: Lang): Context {
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(toLocale(lang))
        return base.createConfigurationContext(cfg)
    }

    private fun localeOf(ctx: Context): Locale {
        val list = ctx.resources.configuration.locales
        return if (list.isEmpty) Locale.getDefault() else list[0]
    }

    private fun isZh(ctx: Context): Boolean = localeOf(ctx).language == "zh"

    /** 星期全名，如 星期日 / Sunday。 */
    fun dayName(ctx: Context, date: Date): String =
        SimpleDateFormat("EEEE", localeOf(ctx)).format(date)

    /** 月日，如 12月13日 / Dec 13。 */
    fun monthDay(ctx: Context, date: Date): String {
        val pattern = if (isZh(ctx)) "M月d日" else "MMM d"
        return SimpleDateFormat(pattern, localeOf(ctx)).format(date)
    }

    /** 年月日，如 2026年12月13日 / Dec 13, 2026。 */
    fun yearMonthDay(ctx: Context, date: Date): String {
        val pattern = if (isZh(ctx)) "yyyy年M月d日" else "MMM d, yyyy"
        return SimpleDateFormat(pattern, localeOf(ctx)).format(date)
    }

    /** 时长，如 25 分钟 / 25 min；文案走资源，不拼字符串。 */
    fun durationMin(ctx: Context, minutes: Int): String =
        ctx.getString(R.string.common_minutes, minutes)

    /** 计时器 mm:ss，与语言无关。 */
    fun clock(sec: Int): String =
        "%02d:%02d".format(sec / 60, sec % 60)

    /** 时间线刻度 HH:00，与语言无关。 */
    fun hourLabel(hour: Int): String =
        "%02d:00".format(hour)

    /** 排序用 ISO 日期 yyyy-MM-dd（Locale.US，保证字典序可比）。 */
    fun isoDate(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
}

package com.focus.app.core

import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

/**
 * 测试固定时区：全部单测统一在该时区口径下解析时间戳 / 归日，避免依赖 runner 系统默认时区
 * （CI 多为 UTC，本地可能为负时区）导致跨午夜 / 跨日断言漂移。
 * 与 App 主 locale（zh-CN）对齐，取 Asia/Shanghai。
 */
val TEST_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

/** 测试辅助：`yyyy-MM-dd'T'HH:mm:ss` → epoch 毫秒（按固定 [TEST_ZONE] 解析，不读系统默认时区）。 */
internal fun epoch(iso: String): Long {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone(TEST_ZONE)
    return fmt.parse(iso)?.time ?: error("bad timestamp: $iso")
}

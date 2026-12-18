package com.focus.app.core

import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

/**
 * 测试固定时区：需要显式注入 ZoneId 的用例统一取该值（Asia/Shanghai，与 App 主 locale 对齐）。
 * 配合 [FixedTimezoneRule]：Rule 在用例执行期把 JVM 默认时区也固定为该值，
 * 使 `epoch()` 解析口径与 `FixedClock.zone()` 口径一致，不随 runner 系统时区漂移。
 */
val TEST_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

/**
 * 测试辅助：`yyyy-MM-dd'T'HH:mm:ss` → epoch 毫秒。
 * 解析时区取 JVM 默认时区；默认时区由 [FixedTimezoneRule] 在用例期固定为 [TEST_ZONE]，
 * 与 FixedClock 的默认时区口径一致，避免一处按默认、一处按固定造成的跨日偏移。
 */
internal fun epoch(iso: String): Long {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    fmt.timeZone = TimeZone.getDefault()
    return fmt.parse(iso)?.time ?: error("bad timestamp: $iso")
}

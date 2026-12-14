package com.focus.app.core

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** 测试辅助：`yyyy-MM-dd'T'HH:mm:ss` → epoch 毫秒（默认时区，与时钟默认时区一致）。 */
internal fun epoch(iso: String): Long {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    fmt.timeZone = TimeZone.getDefault()
    return fmt.parse(iso)?.time ?: error("bad timestamp: $iso")
}

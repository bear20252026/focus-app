package com.focus.app.core

import org.junit.Rule
import org.junit.rules.ExternalResource
import java.util.TimeZone

/**
 * JUnit Rule：每个用例执行前把 JVM 默认时区固定为 [TEST_ZONE]，用例结束后还原原默认时区。
 *
 * 覆盖主代码里仍读 `ZoneId.systemDefault()` / `TimeZone.getDefault()` 的存量路径
 * （如 `FixedClock.zone()`、`LocaleHelper.yearMonthDay`），保证在非 UTC runner
 * （负时区开发机 / 本地化构建）上跨午夜、跨日断言也不漂移；既有断言语义不变。
 */
class FixedTimezoneRule : ExternalResource() {

    private var saved: TimeZone? = null

    override fun before() {
        saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(TEST_ZONE))
    }

    override fun after() {
        saved?.let { TimeZone.setDefault(it) }
        saved = null
    }
}

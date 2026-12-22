package com.focus.app.domain.clock

import java.time.ZoneId

/**
 * 唯一时间源（领域层纯 Kotlin）。生产代码只从 [Clock] 取时间，
 * 测试通过 [FixedClock] 注入固定时刻；不引用 Android 框架或 Compose 状态类型。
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

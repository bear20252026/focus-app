package com.focus.app.shot

import com.focus.app.core.AppState
import com.focus.app.core.DeletedTask
import com.focus.app.core.FixedClock
import com.focus.app.core.Persisted
import com.focus.app.core.Record
import com.focus.app.core.Task
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 原型示例数据 fixtures。只允许从测试入口注入（`AppState(clock = FixedClock(...), initial = Fixtures.xxx)`），
 * 生产首启必须为空；这里的示例任务 / 记录 / 回收站条目不进入生产路径。
 */
object Fixtures {

    const val FIXTURE_DAY = "2026-12-13"

    private val fixtureDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

    /** fixtures 对应的固定时刻（中午 12:00，便于时间轴胶囊落在可视区间）。 */
    val FIXTURE_MS: Long get() = fixtureDateFormat.parse("${FIXTURE_DAY}T12:00:00")!!.time

    /** 与原型截图对齐的示例任务 / 记录；[day] 为注入时钟当天的 ISO 日期。 */
    fun persisted(day: String = FIXTURE_DAY): Persisted = Persisted(
        tasks = listOf(
            Task(
                id = "t1", title = "读一章书", note = "", due = day,
                segments = 1, minutes = 25, done = false, color = "var(--accent)",
            ),
            Task(
                id = "t2", title = "新任务", note = "", due = null,
                segments = 0, minutes = 25, done = false, color = "var(--accent)",
            ),
        ),
        records = listOf(Record("t1", 719, 721, 105, day)),
        deleted = listOf(DeletedTask("d1", "读一章书", day)),
        themeIndex = 0,
        appIcon = 0,
        goal = 3,
    )

    /** 用固定时钟 + fixtures 构造测试态。 */
    fun state(ms: Long = FIXTURE_MS, day: String = FIXTURE_DAY): AppState =
        AppState(FixedClock(ms), persisted(day))
}

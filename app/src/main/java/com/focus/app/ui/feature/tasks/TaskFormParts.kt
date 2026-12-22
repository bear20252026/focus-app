package com.focus.app.ui.feature.tasks

import com.focus.app.domain.model.TaskKind

/**
 * 任务表单 / 到期日历纯派生函数（从旧 `ui/screens/parts/TaskSheets*Parts.kt` 迁入，行为等价）。
 * 不依赖 Compose / Android 框架，可供 JVM 单测锁定。
 *
 * 轮子索引 / 月历天数 / 首列下标等纯函数已在同包 [TaskSheets.kt] 提供，此处不再重复定义。
 */

/**
 * Time 模式总分钟 → 时段数：按单段 [sessionMinutes] 向上取整，钳到 0..20。
 * 旧折算口径（R30 保留供既有测试与兼容）；R31 起 Time 模式直接编辑 plannedMinutes，不再折算 segments。
 */
internal fun plannedMinutesToSegments(hrs: Int, mins: Int, sessionMinutes: Int = 25): Int {
    val total = (hrs.coerceAtLeast(0) * 60) + mins.coerceAtLeast(0)
    return ((total + sessionMinutes - 1) / sessionMinutes).coerceIn(0, 20)
}

/** 吸顶顶栏所需的任务子页配置（标题 / 右侧钮形态），供浮层 StickyTopBar 读取。 */
internal data class StickyBarConfig(val title: Int, val trash: Boolean, val sortable: Boolean)

/**
 * 各任务子页的顶栏形态：标题串、是否显示回收站钮、是否可排序。
 * 与同包 [TaskListScreen] 的内部列表配置口径一致（仅取顶栏所需三态）。
 */
internal fun stickyBarConfig(kind: TaskKind): StickyBarConfig = when (kind) {
    TaskKind.ALL -> StickyBarConfig(com.focus.app.R.string.tasks_title_all, trash = false, sortable = true)
    TaskKind.TODAY -> StickyBarConfig(com.focus.app.R.string.tasks_title_today, trash = false, sortable = true)
    TaskKind.DUE -> StickyBarConfig(com.focus.app.R.string.tasks_title_due, trash = false, sortable = true)
    TaskKind.DONE -> StickyBarConfig(com.focus.app.R.string.tasks_title_done, trash = false, sortable = false)
    TaskKind.DELETED -> StickyBarConfig(com.focus.app.R.string.tasks_title_deleted, trash = true, sortable = false)
}

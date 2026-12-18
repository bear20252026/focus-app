package com.focus.app.core

/**
 * 搜索纯逻辑（不依赖 Compose / Android 框架，供 JVM 单测锁定）。
 *
 * R29 P1-04：对全量任务过滤 / 计数，不再截断前 20 条；结果列表由 UI 层懒加载渲染。
 *
 * @see FILTER_ALL 全部；[FILTER_OPEN] 未完成；[FILTER_DONE] 已完成
 */
object SearchFilter {
    const val FILTER_ALL = 0
    const val FILTER_OPEN = 1
    const val FILTER_DONE = 2

    /** 空查询时过滤钮不可用：过滤分段仅在有查询时可见、可切换（B-22）。 */
    fun filterEnabled(query: String): Boolean = query.trim().isNotEmpty()

    /** 单条任务是否命中：标题包含查询（忽略大小写）且符合完成态过滤。 */
    fun matches(task: Task, query: String, filter: Int): Boolean {
        val q = query.trim()
        val matchesQuery = q.isEmpty() || task.title.contains(q, ignoreCase = true)
        val matchesFilter = when (filter) {
            FILTER_OPEN -> !task.done
            FILTER_DONE -> task.done
            else -> true
        }
        return matchesQuery && matchesFilter
    }

    /** 全量任务过滤结果（保持原顺序）。 */
    fun filter(tasks: List<Task>, query: String, filter: Int): List<Task> =
        tasks.filter { matches(it, query, filter) }
}

package com.focus.app.ui.common

/**
 * 时间数值滚轮的无限循环映射（R25，纯函数，供 JVM 单测锁定）：
 *
 * - 列表用「真实值列表重复 [LOOPS] 圈」拉长（仅 Lazy 声明，不额外分配）；
 * - [anchor] 把当前值对到靠中间的一处索引（index % count == value），上下都能长距离连滚；
 * - [valueAt] 把任意索引（含负数）映回 `0 until count`，实现 23→00、59→00、00→23 闭环；
 * - 日期（年/月/日）与自定义时长小时保持有界，不走本映射。
 */
internal object WheelCycle {

    /** 环回圈数：足够长滚，同时 total 不逼近 Int 溢出。 */
    const val LOOPS: Int = 1000

    /** 循环列表总条目数（仅 Lazy 计数，不实际分配）。 */
    fun total(count: Int): Int {
        require(count > 0) { "count must be > 0" }
        return count * LOOPS
    }

    /** 把真实值 [value] 对到循环列表中部的一处索引（0 ≤ 结果 < total 且结果 % count == value）。 */
    fun anchor(count: Int, value: Int): Int {
        require(count > 0) { "count must be > 0" }
        return (LOOPS / 2) * count + Math.floorMod(value, count)
    }

    /** 索引 → 真实值：对任意正负索引取 floorMod，永不越界。 */
    fun valueAt(index: Int, count: Int): Int {
        require(count > 0) { "count must be > 0" }
        return Math.floorMod(index, count)
    }
}

package com.focus.app.core

/**
 * R27：仪表板时间线的自适应窗口与几何（纯 JVM，可单测）。
 *
 * 规则（对齐设计稿 390×844 单小时视图 + 用户 11:48/11:56 → 11:00–12:00 示例）：
 * - 有记录：窗口包住当天最早 start 到最晚 end，按 30 分钟刻度向外取整；
 *   - 原始跨度 ≤ 60 分钟：保持紧凑 1 小时窗（不足 60 分钟时以整点/半点 end 为右界往前补满 60 分钟，
 *     如 11:48–11:56 → 11:30–12:00 → 补满 → 11:00–12:00）；
 *   - 原始跨度 > 60 分钟：上下各外扩 30 分钟缓冲，再按 30 分钟取整；
 * - 无记录：当前时刻所在半小时起算的 1 小时默认窗（23:30 之后回退到 23:00–24:00）。
 * - 几何：1 小时 = [HOUR_DP] dp（设计稿 1 小时刻度间距 ≈ 400dp），1 分钟线性映射；
 *   事件条高度按起止分钟映射，最低 [MIN_PILL_DP]；可视高度上限 [MAX_VIEWPORT_DP]，
 *   超出后只用内部滚动，不再无限拉长卡片。
 */
data class TimelineWindow(val startMin: Int, val endMin: Int) {
    val spanMin: Int get() = endMin - startMin
    val hours: Float get() = spanMin / 60f
}

object TimelineLayout {
    const val HALF_MIN = 30
    const val MIN_WINDOW_MIN = 60
    const val PAD_MIN = 30
    const val DAY_MIN = 1440
    const val HOUR_DP = 400f
    const val MAX_VIEWPORT_DP = 420f
    const val MIN_PILL_DP = 20f
    const val GUTTER_DP = 46f
    const val TOP_PAD_DP = 12f
    const val BOTTOM_PAD_DP = 12f

    private fun floorHalf(min: Int): Int = (min / HALF_MIN) * HALF_MIN
    private fun ceilHalf(min: Int): Int = ((min + HALF_MIN - 1) / HALF_MIN) * HALF_MIN

    fun windowFor(earliestMin: Int?, latestMin: Int?, nowMin: Int): TimelineWindow {
        if (earliestMin == null || latestMin == null) {
            val base = floorHalf(nowMin.coerceIn(0, DAY_MIN - 1))
            val start = if (base + MIN_WINDOW_MIN > DAY_MIN) DAY_MIN - MIN_WINDOW_MIN else base
            return TimelineWindow(start, start + MIN_WINDOW_MIN)
        }
        val rawStart = floorHalf(earliestMin.coerceIn(0, DAY_MIN))
        val rawEnd = ceilHalf(latestMin.coerceIn(0, DAY_MIN)).coerceAtLeast(rawStart + 1)
        if (rawEnd - rawStart <= MIN_WINDOW_MIN) {
            // 紧凑 1 小时窗：右界对齐到 end 的整点/半点，往前补满 60 分钟（11:48–11:56 → 11:00–12:00）。
            var start = rawEnd - MIN_WINDOW_MIN
            var end = rawEnd
            if (start < 0) { start = 0; end = MIN_WINDOW_MIN }
            if (end > DAY_MIN) { end = DAY_MIN; start = DAY_MIN - MIN_WINDOW_MIN }
            return TimelineWindow(start, end)
        }
        // 跨多小时：上下各留 30 分钟缓冲，按半小时取整并夹在当天 [00:00, 24:00] 内。
        var start = floorHalf(earliestMin - PAD_MIN).coerceAtLeast(0)
        var end = ceilHalf(latestMin + PAD_MIN).coerceAtMost(DAY_MIN)
        if (end - start < MIN_WINDOW_MIN) {
            start = (end - MIN_WINDOW_MIN).coerceAtLeast(0)
            if (end - start < MIN_WINDOW_MIN) end = (start + MIN_WINDOW_MIN).coerceAtMost(DAY_MIN)
        }
        return TimelineWindow(start, end)
    }

    /** 分钟 → dp（窗口顶部为 0）。 */
    fun yDp(min: Int, windowStart: Int): Float =
        (min - windowStart).coerceAtLeast(0) * (HOUR_DP / 60f)

    /** 事件条高度：按起止分钟映射，至少 [MIN_PILL_DP]；不越过窗口底部。 */
    fun pillHeightDp(startMin: Int, endMin: Int, windowEnd: Int): Float {
        val durMin = (endMin.coerceAtMost(windowEnd) - startMin).coerceAtLeast(1)
        return (durMin * (HOUR_DP / 60f)).coerceAtLeast(MIN_PILL_DP)
    }

    /** 整窗高度（dp）。 */
    fun contentHeightDp(win: TimelineWindow): Float = win.hours * HOUR_DP

    /** 可视高度（dp）：上限 [MAX_VIEWPORT_DP]，超出走内部滚动。 */
    fun viewportHeightDp(win: TimelineWindow): Float =
        contentHeightDp(win).coerceAtMost(MAX_VIEWPORT_DP)

    /** 是否需要对时间线内部滚动。 */
    fun needsScroll(win: TimelineWindow): Boolean = contentHeightDp(win) > MAX_VIEWPORT_DP

    /** 窗口内需要画的刻度（每 30 分钟一个，含首尾）。 */
    fun ticks(win: TimelineWindow): List<Int> {
        val out = ArrayList<Int>()
        var t = win.startMin
        while (t <= win.endMin) { out.add(t); t += HALF_MIN }
        return out
    }

    /**
     * 贪心分道：按开始时间排序，放进第一条「已结束 ≤ 本段开始」的道；否则新开一道。
     * 返回与入参同序的 lane 下标；[laneCount] 给总道数（无重叠时全部为 0，共 1 道）。
     */
    fun assignLanes(segs: List<TimelineSegment>): Pair<List<Int>, Int> {
        if (segs.isEmpty()) return Pair(emptyList(), 0)
        val order = segs.indices.sortedWith(compareBy<TimelineSegment> { segs[it].startMin }.thenBy { segs[it].endMin })
        val laneEnds = ArrayList<Int>()
        val lanes = IntArray(segs.size)
        for (i in order) {
            val s = segs[i]
            var lane = -1
            for (l in laneEnds.indices) {
                if (laneEnds[l] <= s.startMin) { lane = l; break }
            }
            if (lane < 0) { lane = laneEnds.size; laneEnds.add(s.endMin) } else { laneEnds[lane] = s.endMin }
            lanes[i] = lane
        }
        return Pair(lanes.toList(), laneEnds.size)
    }
}

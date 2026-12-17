package com.focus.app.core

/**
 * R27：引言轮播的进程级状态（"每次完全退出 App 后重新启动换一句"）。
 *
 * 语义：
 * - [current] 在一次进程生命周期内只推进 / 读取一次。冷启动（进程首次构造 AppState）时从
 *   [Store] 读出上次展示的下标（键 [KEY]，首启缺省 -1），+1 取模回绕得到本次下标，回写持久化，
 *   并把选中的 [Quote] 缓存在进程级 [cached] 中；
 * - 同一次启动内，无论切 Tab、进出页面、返回、旋转 / Activity recreate、Composable 重组，
 *   都命中同一个 [cached]，绝不更换、也不再写盘；
 * - 只有进程被杀（完全退出）后再次冷启动，[cached] 清空，才会推进到下一条。
 *
 * 不做时间轮换、不在 Composable 内随机；纯 JVM 可测：单测可注入 [MemoryStore] 并调用
 * [resetForTest] 模拟"下一次进程"。
 */
object QuoteRotation {
    /** 持久化键：上一次展示的引言下标（0..99；首启无此键）。 */
    const val KEY = "quoteIndex"

    @Volatile
    private var cached: Quote? = null

    /** 本次进程展示的引言；首次调用即完成"读取→+1→回写→缓存"。 */
    @Synchronized
    fun current(store: Store): Quote {
        cached?.let { return it }
        val next = QuotesEn.nextIndex(store.getInt(KEY, -1))
        store.putInt(KEY, next)
        val quote = QuotesEn.items[next]
        cached = quote
        return quote
    }

    /** 仅供单测模拟"进程冷启动"：清空进程级缓存（不清持久化）。 */
    @Synchronized
    internal fun resetForTest() {
        cached = null
    }
}
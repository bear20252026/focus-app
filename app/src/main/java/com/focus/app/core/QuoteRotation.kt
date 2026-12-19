package com.focus.app.core

/**
 * 引言轮播：按状态容器实例持有轮换状态，避免进程级全局缓存跨 [AppState] 实例泄漏，
 * 也不在状态容器构造期做磁盘读写（首次读取 `quote` 时才惰性解析）。
 *
 * 语义：
 * - 首次读取时从 [Store] 读出上次下标（键 [KEY]，首启缺省 -1），+1 取模回绕，回写持久化，
 *   并把选中 [Quote] 缓存在本实例；
 * - 同一实例内重复读取 / 重组都命中同一缓存，不再写盘；
 * - 实例销毁（进程退出 / 状态容器释放）后缓存随之释放，不跨实例保留。
 *
 * 纯 JVM 可测：单测可注入 [MemoryStore] 并调用 [resetForTest] 模拟同一实例再次冷读。
 */
class QuoteRotation(private val store: Store) {

    @Volatile
    private var cached: Quote? = null

    /** 本次实例展示的引言；首次调用即完成"读取→+1→回写→缓存"。 */
    @Synchronized
    fun current(): Quote {
        cached?.let { return it }
        val next = QuotesEn.nextIndex(store.getInt(KEY, -1))
        store.putInt(KEY, next)
        val quote = QuotesEn.items[next]
        cached = quote
        return quote
    }

    /** 仅供单测：清空实例缓存（不清持久化），模拟再次冷读。 */
    @Synchronized
    internal fun resetForTest() {
        cached = null
    }

    companion object {
        /** 持久化键：上一次展示的引言下标（0..99；首启无此键）。 */
        const val KEY = "quoteIndex"
    }
}

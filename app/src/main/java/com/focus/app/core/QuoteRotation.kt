package com.focus.app.core

/**
 * 引言轮播：按状态容器实例持有轮换状态，避免进程级全局缓存跨 [AppState] 实例泄漏。
 *
 * 语义：
 * - 首次读取时把上次下标（首启缺省 -1）+1 取模回绕，选中 [Quote] 缓存在本实例；
 * - 同一实例内重复读取 / 重组都命中同一缓存；
 * - 实例销毁（进程退出 / 状态容器释放）后缓存随之释放，不跨实例保留。
 *
 * 纯内存实现：不直接读写持久化层；上次下标由外层按需从设置域传入。
 */
class QuoteRotation(initialIndex: Int = -1) {

    @Volatile
    private var cached: Quote? = null

    private var lastIndex: Int = initialIndex

    /** 本次实例展示的引言；首次调用即完成"读取→+1→缓存"。 */
    @Synchronized
    fun current(): Quote {
        cached?.let { return it }
        lastIndex = QuotesEn.nextIndex(lastIndex)
        val quote = QuotesEn.items[lastIndex]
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

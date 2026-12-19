package com.focus.app.core

/**
 * 运行期不可变只读列表视图（R23 #10）。
 *
 * 编译期类型为 [List] 本就不暴露 mutator；但裸传 SnapshotStateList 时，外部 `as MutableList`
 * 强转仍可 add/remove/clear——编译期只读 ≠ 运行期不可变。本包装：
 * - 读操作（size/get/iterator/contains/…）全部经 [source] 转发，在 Compose 组合中读取
 *   SnapshotStateList 元素仍建立快照订阅；
 * - 类型只实现 [List]，不实现 [MutableList]：外部强转 MutableList 直接被拒（ClassCastException）；
 * - [toMutableList] 等复制口径返回新副本，改动副本不影响仓库源列表。
 *
 * 版本号由仓库写入时自增并经 [versionProvider] 读取；`equals`/`hashCode` 纳入版本，
 * 使依赖列表身份/相等性的派生缓存在写入后能正确失效（UI 侧主路径仍以 `recordsVersion` 为 remember 键）。
 */
internal class ReadOnlyList<T>(
    private val source: List<T>,
    private val versionProvider: () -> Int,
) : List<T> by source {

    private val version: Int get() = versionProvider()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ReadOnlyList<*>) return false
        return version == other.version && source == other.source
    }

    override fun hashCode(): Int = 31 * version + source.hashCode()

    override fun toString(): String = source.toString()
}

/**
 * 工厂：把源列表包成只读视图。仓库侧应持有包装对象并复用同一实例（避免每次读取新建对象），
 * 读元素仍经包装转发到源列表，仓库写入后外部经此句柄读到最新数据。
 */
internal fun <T> readOnlyView(source: List<T>, versionProvider: () -> Int): List<T> =
    ReadOnlyList(source, versionProvider)

/** 单参重载：尚无版本号计数的仓库使用（版本恒为 0）。 */
internal fun <T> readOnlyView(source: List<T>): List<T> = ReadOnlyList(source, { 0 })

package com.focus.app.core

import android.content.Context

/**
 * 玻璃熔断标志持久化仓库（core 所有；ui 层不再自行构造第二份 [FileStore]）。
 *
 * 键名与旧版保持不变：`glass_panic_disabled` / `glass_panic_version`。
 * 熔断只对当前 versionCode 生效；升级到别的版本号后由 [clear] 解除，给修复后的代码一次机会。
 * 版本号按 Long 口径持久化（字符串落盘），避免 int 溢出导致跨版本误判。
 */
class PanicFlags(private val store: Store) {

    /** 当前版本是否已处于熔断态。 */
    fun isActive(version: Long): Boolean =
        store.getBoolean(KEY_DISABLED, false) && storedVersion() == version

    /** 是否为其它版本号熔断（新版本启动时需解除上一次的熔断）。 */
    fun disabledForOtherVersion(version: Long): Boolean =
        store.getBoolean(KEY_DISABLED, false) && storedVersion() != version

    /** 置位熔断并记录当前版本号。 */
    fun engage(version: Long) {
        store.putBoolean(KEY_DISABLED, true)
        store.putString(KEY_VERSION, version.toString())
    }

    /** 解除熔断。 */
    fun clear() {
        store.putBoolean(KEY_DISABLED, false)
        store.putString(KEY_VERSION, (-1L).toString())
    }

    private fun storedVersion(): Long =
        store.getString(KEY_VERSION)?.toLongOrNull() ?: -1L

    companion object {
        const val KEY_DISABLED = "glass_panic_disabled"
        const val KEY_VERSION = "glass_panic_version"

        /** Android 入口：包一份 core 内的 [FileStore]，ui/common 不直接持有文件存储。 */
        fun fromContext(ctx: Context): PanicFlags =
            // 熔断标记是崩溃关键路径：保持同步刷盘（R25 起 FileStore 默认为异步 IO 队列）。
            PanicFlags(FileStore(ctx, asyncWrites = false))
    }
}

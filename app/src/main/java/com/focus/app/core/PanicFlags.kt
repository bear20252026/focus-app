package com.focus.app.core

import android.content.Context

/**
 * 玻璃熔断标志内存持有者（core 所有）。
 *
 * 键名与旧版保持不变：`glass_panic_disabled` / `glass_panic_version`。
 * 熔断只对当前 versionCode 生效；升级到别的版本号后由 [clear] 解除，给修复后的代码一次机会。
 * 版本号按 Long 口径记录，避免 int 溢出导致跨版本误判。
 *
 * WO-3 起不再持有文件存储：熔断态为进程内安全兜底；持久化由后续设置域统一收口。
 */
class PanicFlags(
    private var disabled: Boolean = false,
    private var storedVersion: Long = -1L,
) {

    /** 当前版本是否已处于熔断态。 */
    fun isActive(version: Long): Boolean = disabled && storedVersion == version

    /** 是否为其它版本号熔断（新版本启动时需解除上一次的熔断）。 */
    fun disabledForOtherVersion(version: Long): Boolean = disabled && storedVersion != version

    /** 置位熔断并记录当前版本号。 */
    fun engage(version: Long) {
        disabled = true
        storedVersion = version
    }

    /** 解除熔断。 */
    fun clear() {
        disabled = false
        storedVersion = -1L
    }

    companion object {
        const val KEY_DISABLED = "glass_panic_disabled"
        const val KEY_VERSION = "glass_panic_version"

        /** Android 入口：进程内持有者；ui/common 不直接构造第二份持久化存储。 */
        fun fromContext(ctx: Context): PanicFlags = PanicFlags()
    }
}

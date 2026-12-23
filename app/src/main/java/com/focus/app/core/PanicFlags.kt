package com.focus.app.core

import android.content.Context
import android.content.SharedPreferences

/**
 * 玻璃熔断标志持久化持有者（core 所有）。
 *
 * 键名与旧版保持不变：`glass_panic_disabled` / `glass_panic_version`，存放于专用
 * 偏好文件 `focus_glass_panic`，与崩溃现场 `crash/last.txt` 解耦——即使 [CrashLog]
 * 弹窗清除 `last.txt` 或进程被杀，本版本熔断态仍然保留；升级到别的 versionCode 后
 * 由 [GlassConfig] 调 [clear] 自动解除。
 *
 * 写盘使用同步 `commit()`：熔断态必须在进程可能再次崩溃前真正落盘，不能走异步 `apply()`
 * 丢失最后写入。读取仅查内存缓存值，首载由 `checkPanic` 在 IO 线程触发，不阻塞主线程。
 */
class PanicFlags private constructor(
    private val store: Store,
) {

    /** 纯内存构造：供纯 JVM 逻辑单测使用，不触平台存储。 */
    constructor() : this(MemoryStore())

    /** 显式传入偏好存储：供 Android 入口与可持久化单测共用同一套读写逻辑。 */
    constructor(prefs: SharedPreferences) : this(PrefsStore(prefs))

    /** 当前版本是否已处于熔断态。 */
    fun isActive(version: Long): Boolean = store.readDisabled() && store.readVersion() == version

    /** 是否为其它版本号熔断（新版本启动时需解除上一次的熔断）。 */
    fun disabledForOtherVersion(version: Long): Boolean =
        store.readDisabled() && store.readVersion() != version

    /** 置位熔断并持久化当前版本号。 */
    fun engage(version: Long) {
        store.write(disabled = true, version = version)
    }

    /** 解除熔断并持久化复位。 */
    fun clear() {
        store.write(disabled = false, version = -1L)
    }

    private interface Store {
        fun readDisabled(): Boolean
        fun readVersion(): Long
        fun write(disabled: Boolean, version: Long)
    }

    private class MemoryStore : Store {
        private var disabled: Boolean = false
        private var version: Long = -1L
        override fun readDisabled(): Boolean = disabled
        override fun readVersion(): Long = version
        override fun write(disabled: Boolean, version: Long) {
            this.disabled = disabled
            this.version = version
        }
    }

    private class PrefsStore(private val prefs: SharedPreferences) : Store {
        override fun readDisabled(): Boolean = prefs.getBoolean(KEY_DISABLED, false)
        override fun readVersion(): Long = prefs.getLong(KEY_VERSION, -1L)
        override fun write(disabled: Boolean, version: Long) {
            prefs.edit()
                .putBoolean(KEY_DISABLED, disabled)
                .putLong(KEY_VERSION, version)
                .commit()
        }
    }

    companion object {
        const val PREFS_NAME = "focus_glass_panic"
        const val KEY_DISABLED = "glass_panic_disabled"
        const val KEY_VERSION = "glass_panic_version"

        /** Android 生产入口：专用偏好文件持久化，进程重启后熔断状态仍在。 */
        fun fromContext(ctx: Context): PanicFlags {
            val appCtx = ctx.applicationContext ?: ctx
            return PanicFlags(appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
        }

        /** 偏好注入入口：与 [fromContext]（Context）共用同一存储实现，供纯 JVM 持久化单测直接调用。 */
        fun fromContext(prefs: SharedPreferences): PanicFlags = PanicFlags(prefs)
    }
}

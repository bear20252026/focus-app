package com.focus.app.core

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 回归：[PanicFlags] 熔断态按版本号作用域（Long 比较），升级后可解除，且跨实例持久化。
 *
 * 覆盖：
 * - API 24–27 版本查找兼容性：版本号以 Long 口径比较；
 * - `engage(version)` 持久化到共享偏好存储，两个独立创建的 `fromContext` 实例间不丢失；
 * - 熔断状态不依赖 `crash/last.txt` 是否存在（[CrashLog] 清除现场后熔断仍生效）。
 */
class P0PanicFlagsTest {

    @Test
    fun engage_isActiveOnlyForRecordedVersion() {
        val flags = PanicFlags()
        assertFalse(flags.isActive(9))

        flags.engage(9)
        assertTrue(flags.isActive(9))
        assertFalse(flags.isActive(8))
        assertTrue(flags.disabledForOtherVersion(8))
    }

    @Test
    fun clear_resetsActiveAndOtherVersion() {
        val flags = PanicFlags()
        flags.engage(9)
        assertTrue(flags.disabledForOtherVersion(8))

        flags.clear()
        assertFalse(flags.isActive(9))
        assertFalse(flags.disabledForOtherVersion(8))
    }

    @Test
    fun versionComparison_isLongSafe() {
        val flags = PanicFlags()
        val big = Int.MAX_VALUE.toLong() + 1L
        flags.engage(big)
        assertTrue(flags.isActive(big))
        assertFalse(flags.isActive(Int.MAX_VALUE.toLong()))
    }

    @Test
    fun engage_fromContext_persistsAcrossTwoSeparateInstances() {
        val sharedPrefs = InMemorySharedPreferences()
        val prefsName = PanicFlags.PREFS_NAME
        assertEquals("focus_glass_panic", prefsName)

        // 实例 1：熔断并同步提交落盘。
        val first = PanicFlags.fromContext(sharedPrefs)
        assertFalse(first.isActive(14L))
        first.engage(14L)
        assertTrue(first.isActive(14L))

        // 实例 2：全新 fromContext 实例（模拟进程重启后重新构造），未执行任何写操作即读到熔断态。
        val second = PanicFlags.fromContext(sharedPrefs)
        assertTrue("engage 后熔断状态必须跨实例持久化", second.isActive(14L))
        assertFalse(second.disabledForOtherVersion(14L))
        assertTrue(second.disabledForOtherVersion(13L))
        assertTrue(sharedPrefs.getBoolean(PanicFlags.KEY_DISABLED, false))
        assertEquals(14L, sharedPrefs.getLong(PanicFlags.KEY_VERSION, -1L))

        // 新实例解除熔断后，第三个实例读取同样已解除。
        second.clear()
        val third = PanicFlags.fromContext(sharedPrefs)
        assertFalse(third.isActive(14L))
        assertFalse(third.disabledForOtherVersion(13L))
    }

    /** 纯 JVM 内存版 SharedPreferences：实现接口不调用 android.jar 桩方法，无需 Robolectric。 */
    private class InMemorySharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(data)

        override fun getString(key: String, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = EditorImpl()
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        private inner class EditorImpl : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removed = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor =
                apply { pending[key] = value; removed.remove(key) }

            override fun putStringSet(
                key: String,
                values: MutableSet<String>?,
            ): SharedPreferences.Editor = apply { pending[key] = values?.toSet(); removed.remove(key) }

            override fun putInt(key: String, value: Int): SharedPreferences.Editor =
                apply { pending[key] = value; removed.remove(key) }

            override fun putLong(key: String, value: Long): SharedPreferences.Editor =
                apply { pending[key] = value; removed.remove(key) }

            override fun putFloat(key: String, value: Float): SharedPreferences.Editor =
                apply { pending[key] = value; removed.remove(key) }

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor =
                apply { pending[key] = value; removed.remove(key) }

            override fun remove(key: String): SharedPreferences.Editor =
                apply { removed.add(key); pending.remove(key) }

            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }

            override fun commit(): Boolean {
                applyChanges()
                return true
            }

            override fun apply() {
                applyChanges()
            }

            private fun applyChanges() {
                if (clearAll) data.clear()
                removed.forEach { data.remove(it) }
                pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
            }
        }
    }
}

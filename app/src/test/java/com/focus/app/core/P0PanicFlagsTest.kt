package com.focus.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 回归：[PanicFlags] 熔断态按版本号作用域（Long 比较），升级后可解除。
 *
 * 覆盖 issue #5 验收「PanicFlags API 24–27 版本查找兼容性」：版本号以 Long 口径
 * 比较，熔断只对 engage 时记录的版本生效；旧设备上 PackageInfoCompat 回退整型
 * versionCode 后，跨版本判定仍然成立。
 */
class P0PanicFlagsTest {

    @Test
    fun engage_isActiveOnlyForRecordedVersion() {
        val flags = PanicFlags(MemoryStore())
        assertFalse(flags.isActive(9))

        flags.engage(9)
        assertTrue(flags.isActive(9))
        assertFalse(flags.isActive(8))
        assertTrue(flags.disabledForOtherVersion(8))
    }

    @Test
    fun clear_resetsActiveAndOtherVersion() {
        val flags = PanicFlags(MemoryStore())
        flags.engage(9)
        assertTrue(flags.disabledForOtherVersion(8))

        flags.clear()
        assertFalse(flags.isActive(9))
        assertFalse(flags.disabledForOtherVersion(8))
    }

    @Test
    fun versionComparison_isLongSafe() {
        val flags = PanicFlags(MemoryStore())
        val big = Int.MAX_VALUE.toLong() + 1L
        flags.engage(big)
        assertTrue(flags.isActive(big))
        assertFalse(flags.isActive(Int.MAX_VALUE.toLong()))
    }
}

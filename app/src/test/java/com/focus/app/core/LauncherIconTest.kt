package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 下标 → activity-alias 组件名映射（纯 JVM，不触 Android Context）。
 * Manifest 中三个 alias 的 android:name 必须与这里的 Launcher1/2/3 对齐。
 */
class LauncherIconTest {

    @Test
    fun indexMapsToAliasClassName() {
        assertEquals("Launcher1", LauncherIcon.aliasClassName(0))
        assertEquals("Launcher2", LauncherIcon.aliasClassName(1))
        assertEquals("Launcher3", LauncherIcon.aliasClassName(2))
    }

    @Test
    fun outOfRangeClampsToEndpoints() {
        assertEquals("Launcher1", LauncherIcon.aliasClassName(-1))
        assertEquals("Launcher1", LauncherIcon.aliasClassName(Int.MIN_VALUE))
        assertEquals("Launcher3", LauncherIcon.aliasClassName(3))
        assertEquals("Launcher3", LauncherIcon.aliasClassName(99))
    }

    @Test
    fun aliasCountMatchesManifestEntries() {
        assertEquals(3, LauncherIcon.COUNT)
    }
}

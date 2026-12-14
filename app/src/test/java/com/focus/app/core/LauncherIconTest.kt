package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    // ---------- planSwitch 纯函数：三条根因断言 ----------

    /** 断言①：非空结果的第一步必定先启用目标，绝不先禁用旧入口。 */
    @Test
    fun firstStepAlwaysEnablesTarget() {
        for (current in 0 until LauncherIcon.COUNT) {
            for (target in 0 until LauncherIcon.COUNT) {
                if (current == target) continue
                val steps = LauncherIcon.planSwitch(current, target)
                assertTrue("current=$current target=$target 切换计划不能为空", steps.isNotEmpty())
                assertEquals(
                    "current=$current target=$target 首步必须是启用目标",
                    LauncherIcon.SwitchStep(target, true),
                    steps.first(),
                )
            }
        }
    }

    /** 断言②：任意前缀执行后，启用集合 ≥ 1，任何时刻都不出现零启用窗口。 */
    @Test
    fun everyPrefixKeepsAtLeastOneEnabled() {
        for (current in 0 until LauncherIcon.COUNT) {
            for (target in 0 until LauncherIcon.COUNT) {
                if (current == target) continue
                val steps = LauncherIcon.planSwitch(current, target)
                for (k in 1..steps.size) {
                    val simulated = mutableSetOf(current)
                    steps.take(k).forEach { step ->
                        if (step.enabled) simulated.add(step.index) else simulated.remove(step.index)
                    }
                    assertTrue(
                        "current=$current target=$target prefix=$k 启用集合=$simulated 为空（零启用窗口）",
                        simulated.isNotEmpty(),
                    )
                }
            }
        }
    }

    /** 断言③：current == target 时幂等返回空列表，不发任何组件命令。 */
    @Test
    fun planSwitchIsIdempotentWhenCurrentEqualsTarget() {
        for (i in 0 until LauncherIcon.COUNT) {
            assertTrue(
                "current=target=$i 应返回 emptyList",
                LauncherIcon.planSwitch(i, i).isEmpty(),
            )
        }
    }

    /** 越界入参归一化：current/target 被夹到端点，不抛异常；相等时仍幂等为空。 */
    @Test
    fun planSwitchClampsOutOfRange() {
        assertTrue(LauncherIcon.planSwitch(-7, 2).isNotEmpty())
        assertTrue(LauncherIcon.planSwitch(99, 0).isNotEmpty())
        assertTrue(LauncherIcon.planSwitch(-1, -1).isEmpty())
        assertTrue(LauncherIcon.planSwitch(3, 3).isEmpty())
    }
}

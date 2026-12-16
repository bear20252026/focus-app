package com.focus.app.core

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 下标 → activity-alias 组件名映射、生效状态判定与切换计划（纯 JVM，不触 Android Context）。
 * Manifest 中三个 alias 的 android:name / android:enabled 必须与这里对齐。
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

    /** Manifest 默认值：只有 Launcher1 为 true，Launcher2/3 为 false。 */
    @Test
    fun manifestDefaultsMatchLauncher1EnabledOnly() {
        assertTrue(LauncherIcon.manifestDefaultEnabled(0))
        assertFalse(LauncherIcon.manifestDefaultEnabled(1))
        assertFalse(LauncherIcon.manifestDefaultEnabled(2))
    }

    // ---------- effectiveEnabled 纯函数：四态 + Manifest 默认回退 ----------

    @Test
    fun enabledStateAlwaysEffective() {
        assertTrue(
            LauncherIcon.effectiveEnabled(0, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, false),
        )
        assertTrue(
            LauncherIcon.effectiveEnabled(1, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, true),
        )
    }

    @Test
    fun disabledFamilyNeverEffective() {
        val disabledStates = listOf(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED,
        )
        for (state in disabledStates) {
            assertTrue("state=$state 应按禁用处理", !LauncherIcon.effectiveEnabled(0, state, true))
            assertFalse(LauncherIcon.effectiveEnabled(1, state, false))
        }
    }

    @Test
    fun defaultStateFallsBackToManifest() {
        assertTrue(
            LauncherIcon.effectiveEnabled(0, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, true),
        )
        assertFalse(
            LauncherIcon.effectiveEnabled(1, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, false),
        )
    }

    // ---------- planSwitch 纯函数：根因断言 ----------

    /** 模拟执行计划：从 [effective] 出发，逐步应用 SwitchStep，返回最终启用集合。 */
    private fun simulate(effective: Set<Int>, steps: List<LauncherIcon.SwitchStep>): MutableSet<Int> {
        val sim = effective.toMutableSet()
        steps.forEach { step ->
            if (step.enabled) sim.add(step.index) else sim.remove(step.index)
        }
        return sim
    }

    /** 用例①：新装包 DEFAULT（仅 0 生效）切到 2 → 最终仅 2 生效。 */
    @Test
    fun defaultOnlyZeroSwitchesToTwo() {
        val steps = LauncherIcon.planSwitch(setOf(0), 2)
        assertEquals(LauncherIcon.SwitchStep(2, true), steps.first())
        assertEquals(setOf(2), simulate(setOf(0), steps))
    }

    /** 用例②：旧版遗留 {0,1} 双启用，切到 2 → 最终仅 2 生效，多余入口被关掉。 */
    @Test
    fun legacyDoubleEnabledSwitchesToTwo() {
        val steps = LauncherIcon.planSwitch(setOf(0, 1), 2)
        assertEquals(LauncherIcon.SwitchStep(2, true), steps.first())
        assertEquals(setOf(2), simulate(setOf(0, 1), steps))
    }

    /** 用例③：从 2 切回 0 → 最终仅 0 生效。 */
    @Test
    fun switchBackFromTwoToZero() {
        val steps = LauncherIcon.planSwitch(setOf(2), 0)
        assertEquals(LauncherIcon.SwitchStep(0, true), steps.first())
        assertEquals(setOf(0), simulate(setOf(2), steps))
    }

    /** 用例④：目标已恰为唯一生效项时幂等返回空列表。 */
    @Test
    fun planSwitchIsIdempotentWhenAlreadyTarget() {
        for (i in 0 until LauncherIcon.COUNT) {
            assertTrue(
                "effective={$i} target=$i 应返回 emptyList",
                LauncherIcon.planSwitch(setOf(i), i).isEmpty(),
            )
        }
    }

    /** 断言①：非空结果的第一步必定先启用目标，绝不先禁用旧入口。 */
    @Test
    fun firstStepAlwaysEnablesTarget() {
        for (effective in allEffectiveSets()) {
            for (target in 0 until LauncherIcon.COUNT) {
                val steps = LauncherIcon.planSwitch(effective, target)
                if (steps.isEmpty()) continue
                assertEquals(
                    "effective=$effective target=$target 首步必须是启用目标",
                    LauncherIcon.SwitchStep(target, true),
                    steps.first(),
                )
            }
        }
    }

    /** 断言②：任意前缀执行后启用集合 ≥ 1，任何时刻都不出现零启用窗口。 */
    @Test
    fun everyPrefixKeepsAtLeastOneEnabled() {
        for (effective in allEffectiveSets()) {
            for (target in 0 until LauncherIcon.COUNT) {
                val steps = LauncherIcon.planSwitch(effective, target)
                for (k in 1..steps.size) {
                    val simulated = effective.toMutableSet()
                    steps.take(k).forEach { step ->
                        if (step.enabled) simulated.add(step.index) else simulated.remove(step.index)
                    }
                    assertTrue(
                        "effective=$effective target=$target prefix=$k 启用集合=$simulated 为空",
                        simulated.isNotEmpty(),
                    )
                }
            }
        }
    }

    /** 断言③：任意输入执行完计划后，最终启用数恒为 1。 */
    @Test
    fun finalEnabledSetAlwaysSingleton() {
        for (effective in allEffectiveSets()) {
            for (target in 0 until LauncherIcon.COUNT) {
                val steps = LauncherIcon.planSwitch(effective, target)
                val final = simulate(effective, steps)
                assertEquals(
                    "effective=$effective target=$target 最终启用集合=$final 大小应为 1",
                    1,
                    final.size,
                )
                assertEquals(target.coerceIn(0, LauncherIcon.COUNT - 1), final.first())
            }
        }
    }

    /** 越界入参归一化：target 被夹到端点，不抛异常；已恰为目标时仍幂等为空。 */
    @Test
    fun planSwitchClampsOutOfRange() {
        assertTrue(LauncherIcon.planSwitch(setOf(0), 99).isNotEmpty())
        assertTrue(LauncherIcon.planSwitch(setOf(2), -7).isNotEmpty())
        assertTrue(LauncherIcon.planSwitch(emptySet(), -1).isNotEmpty())
        assertTrue(LauncherIcon.planSwitch(setOf(0, 1), 3).isNotEmpty())
    }

    // ---------- reconcile 幂等短路：冷启动一致时 0 次 PackageManager 写 ----------

    /** 用例①：状态已正确（effective == {selected}）→ 无需修，plan 为空（0 写操作）。 */
    @Test
    fun reconcileNoWriteWhenAlreadyTarget() {
        for (i in 0 until LauncherIcon.COUNT) {
            assertFalse(
                "effective={$i} selected=$i 不应需要对账",
                LauncherIcon.needsReconcile(i, setOf(i)),
            )
            assertTrue(
                "effective={$i} selected=$i 计划应为空",
                LauncherIcon.reconcilePlan(i, setOf(i)).isEmpty(),
            )
        }
    }

    /** 用例②：遗留双启用 {0,1}、selected=1 → 需要修，计划执行后仅 {1} 生效。 */
    @Test
    fun reconcileFixesLegacyDoubleEnabledToSelected() {
        val effective = setOf(0, 1)
        assertTrue(LauncherIcon.needsReconcile(1, effective))
        val plan = LauncherIcon.reconcilePlan(1, effective)
        assertEquals(LauncherIcon.SwitchStep(1, true), plan.first())
        assertEquals(setOf(1), simulate(effective, plan))
    }

    /** 用例③：selected 缺失（空集 / {0} 对 selected=2）→ 需要修，plan 非空。 */
    @Test
    fun reconcileNeedsFixWhenSelectedMissing() {
        assertTrue(LauncherIcon.needsReconcile(2, emptySet()))
        assertTrue(LauncherIcon.needsReconcile(2, setOf(0)))
        assertTrue(LauncherIcon.reconcilePlan(2, emptySet()).isNotEmpty())
        assertTrue(LauncherIcon.reconcilePlan(2, setOf(0)).isNotEmpty())
    }

    /** 用例④：首次安装 Manifest 默认仅 {0} 生效、selected=0 → 一致，无需写。 */
    @Test
    fun reconcileNoWriteOnFreshInstallDefaultZero() {
        assertFalse(LauncherIcon.needsReconcile(0, setOf(0)))
        assertTrue(LauncherIcon.reconcilePlan(0, setOf(0)).isEmpty())
    }

    /** 计数器 fake：注入式 reconcile 重载一致路径 writer 0 次调用（0 次写）。 */
    @Test
    fun reconcileInjectableWriterNotCalledWhenConsistent() {
        var writes = 0
        LauncherIcon.reconcile(
            reader = { setOf(1) },
            writer = { writes += 1 },
            selected = 1,
        )
        assertEquals(0, writes)
    }

    /** 计数器 fake：不一致路径 writer 调用 1 次，计划执行后最终仅 selected 生效。 */
    @Test
    fun reconcileInjectableWriterCalledOnceWhenInconsistent() {
        var writes = 0
        var finalPlan: List<LauncherIcon.SwitchStep> = emptyList()
        LauncherIcon.reconcile(
            reader = { setOf(0, 1) },
            writer = { writes += 1; finalPlan = it },
            selected = 1,
        )
        assertEquals(1, writes)
        assertEquals(setOf(1), simulate(setOf(0, 1), finalPlan))
    }

    /** 枚举三个下标全部 2^3 生效子集（含空集、双启用、三启用等异常遗留形态）。 */
    private fun allEffectiveSets(): List<Set<Int>> = buildList {
        for (mask in 0 until (1 shl LauncherIcon.COUNT)) {
            add(buildSet {
                for (i in 0 until LauncherIcon.COUNT) {
                    if (mask and (1 shl i) != 0) add(i)
                }
            })
        }
    }
}

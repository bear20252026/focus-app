package com.focus.app.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.PrintWriter
import java.io.StringWriter

/**
 * 三套桌面图标的 activity-alias 映射与运行时切换。
 *
 * Manifest 中三个 alias：`Launcher1/2/3`，targetActivity 均为 `.MainActivity`；
 * 同一时刻只启用一个，其余两个禁用。下标 0/1/2 与引导页三枚候选一一对应。
 *
 * 硬不变量（由 [planSwitch] / [effectiveEnabled] 的单测锁定）：
 *  - 切换完成后**恰好只有 1 个 alias 生效**，不留到下次冷启动对账；
 *  - 执行过程中任一步前缀的启用数 ≥ 1，绝不出现「零启用」中间窗口；
 *  - 目标已生效且其余全部禁用时，[apply] 幂等返回，不发任何组件命令。
 */
object LauncherIcon {
    const val COUNT = 3

    /**
     * 进程级对象：只使用 applicationContext，不持有 Activity/View，无 Activity 泄漏。
     * 每次切换起一个一次性 IO 作用域完成落盘 / 回读，不保留常驻 SupervisorJob，
     * 避免进程内永不取消的生命周期（A-15）。
     */

    /** 一次切换计划中的单步：[index] 为 alias 下标，[enabled] 为目标状态。 */
    data class SwitchStep(val index: Int, val enabled: Boolean)

    /**
     * Manifest `android:enabled` 默认值：只有 Launcher1（下标 0）为 true，
     * Launcher2/3（下标 1/2）为 false。组件处于 STATE_DEFAULT 时回退到这张表。
     */
    private val manifestDefaultEnabled = booleanArrayOf(true, false, false)

    /** 下标（含越界归一化）→ alias 简单类名，与 Manifest 的 android:name 对齐。 */
    fun aliasClassName(index: Int): String =
        "Launcher${index.coerceIn(0, COUNT - 1) + 1}"

    /** 下标 → 全限定类名。Manifest 用 `.LauncherN` 相对写法，运行期必须补包名，
     *  否则 ComponentName 拿到的是裸名 "Launcher1"，setComponentEnabledSetting 会抛 IllegalArgumentException。 */
    fun aliasFqcn(context: Context, index: Int): String =
        context.packageName + "." + aliasClassName(index)

    /** 下标 → 完整 [ComponentName]；包名取 Context，保证与安装包一致。 */
    fun aliasComponent(context: Context, index: Int): ComponentName =
        ComponentName(context, aliasFqcn(context, index))

    /**
     * 纯函数（无 Android 依赖，可直接单测）：根据组件设置状态与 Manifest 默认值判定是否生效。
     *
     *  - [PackageManager.COMPONENT_ENABLED_STATE_ENABLED] → 生效；
     *  - [PackageManager.COMPONENT_ENABLED_STATE_DISABLED] /
     *    [PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER] /
     *    [PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED] → 不生效；
     *  - [PackageManager.COMPONENT_ENABLED_STATE_DEFAULT] → 按 Manifest `android:enabled`
     *    （即 [manifestDefault]）回退；未知状态同样回退默认值。
     */
    @Suppress("UNUSED_PARAMETER")
    fun effectiveEnabled(index: Int, settingState: Int, manifestDefault: Boolean): Boolean =
        when (settingState) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> manifestDefault
            else -> manifestDefault
        }

    /** 下标对应的 Manifest 默认 enabled 值（仅测试 / 诊断用）。 */
    fun manifestDefaultEnabled(index: Int): Boolean =
        manifestDefaultEnabled[index.coerceIn(0, COUNT - 1)]

    /**
     * 读取系统当前实际生效的 alias 下标集合。
     * 单个组件查询异常时按 STATE_DEFAULT 处理，不抛异常向上传。
     */
    fun readEffectiveSet(context: Context): Set<Int> {
        val pm = context.packageManager
        val out = mutableSetOf<Int>()
        repeat(COUNT) { i ->
            val state = runCatching {
                pm.getComponentEnabledSetting(aliasComponent(context, i))
            }.getOrNull() ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            if (effectiveEnabled(i, state, manifestDefaultEnabled[i])) out.add(i)
        }
        return out
    }

    /** 若当前恰好只有一个 alias 生效，返回其下标；零个或多个生效时返回 null。 */
    fun effectiveSelectedIndex(context: Context): Int? {
        val set = readEffectiveSet(context)
        return if (set.size == 1) set.first() else null
    }

    /**
     * 纯函数（无 Android 依赖，可直接单测）：计算从 [effective]（当前实际生效集合）
     * 切到 [target] 的步骤序列。
     *
     * 三条必须成立的断言：
     *  ① 非空结果的第一步必定是 [SwitchStep(target, enabled = true)]——先启用目标，绝不先禁用；
     *  ② 任意前缀执行后，处于启用状态的 alias 数量 ≥ 1（任何时刻都不出现零启用）；
     *  ③ [effective] 已恰好等于 `{target}` 时返回 [emptyList]（幂等，什么都不做）。
     *
     * 兼容旧版遗留：[effective] 可能含多个显式 ENABLED 的别名（旧版双启用），
     * 计划会把多余者在目标启用后逐个禁用，最终集合恰为 `{target}`。
     */
    fun planSwitch(effective: Set<Int>, target: Int): List<SwitchStep> {
        val t = target.coerceIn(0, COUNT - 1)
        val eff = effective.filter { it in 0 until COUNT }.toSet()
        if (eff == setOf(t)) return emptyList()
        val others = (0 until COUNT).filter { it != t }.sorted()
        return listOf(SwitchStep(t, true)) + others.map { SwitchStep(it, false) }
    }

    /** 切换过程的持久化：已选下标。用独立 prefs，避免依赖 Store 生命周期。 */
    private const val PREFS = "icon_switch"
    private const val KEY_SELECTED = "selected"

    /** 历史遗留：旧版用于记下待下线的旧入口；现仅作日志兜底，不再作为对账依据。 */
    private const val KEY_STALE = "stale"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 强制只保留 [target] 生效：先显式 ENABLED 目标，再把其余别名全部显式 DISABLED。
     *  原本是 DEFAULT 的 Launcher1 也必须显式设 DISABLED，才能盖过 Manifest 默认值。 */
    private fun forceOnlyTarget(ctx: Context, target: Int) {
        val pm = ctx.packageManager
        val flags = PackageManager.DONT_KILL_APP
        pm.setComponentEnabledSetting(
            aliasComponent(ctx, target),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            flags,
        )
        (0 until COUNT).filter { it != target }.forEach { i ->
            pm.setComponentEnabledSetting(
                aliasComponent(ctx, i),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                flags,
            )
        }
    }

    /**
     * 切换到下标 [index] 对应的 alias。
     *
     * 序列：
     *  ① 读取当前生效集合；若已恰好只有目标生效 → 幂等返回；
     *  ② 先 `ENABLED(target, DONT_KILL_APP)`；
     *  ③ 立即把所有其它 alias 显式 `DISABLED`（含 Manifest DEFAULT 的 Launcher1）；
     *  ④ 回读确认「target 生效 && 其余都不生效」；不满足则短 delay(300) 后重试一轮，
     *     仍失败则记录异常——**不等待下次冷启动**；
     *  ⑤ 持久化 selected 下标。
     *
     * 全程 [runCatching] 兜底，异常写入 [CrashLog] 的 last.txt，不向外抛。
     */
    fun apply(context: Context, index: Int) {
        val appCtx = context.applicationContext ?: context
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val target = index.coerceIn(0, COUNT - 1)
                prefs(appCtx).edit().putInt(KEY_SELECTED, target).apply()

                val effective = readEffectiveSet(appCtx)
                if (effective == setOf(target)) return@launch

                val steps = planSwitch(effective, target)
                val pm = appCtx.packageManager
                val flags = PackageManager.DONT_KILL_APP
                steps.forEach { step ->
                    val state = if (step.enabled) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    }
                    pm.setComponentEnabledSetting(aliasComponent(appCtx, step.index), state, flags)
                }

                // 回读确认；不满足则短等后重试一轮，绝不等下次冷启动。
                var verified = readEffectiveSet(appCtx) == setOf(target)
                if (!verified) {
                    delay(300)
                    forceOnlyTarget(appCtx, target)
                    verified = readEffectiveSet(appCtx) == setOf(target)
                }
                if (!verified) {
                    val after = readEffectiveSet(appCtx)
                    recordFailure(
                        appCtx,
                        IllegalStateException("alias $target 切换后生效集合=$after，期望仅 {$target}"),
                    )
                }
            }.onFailure { recordFailure(appCtx, it) }
        }
    }

    /**
     * 纯函数（无 Android 依赖，可直接单测）：冷启动对账是否需要写系统。
     *
     * 当 [effective] 已恰好等于 `{selected}`（含首次安装 Manifest 默认仅 {0} 生效、
     * selected=0 的情形）时返回 false——对账路径 0 次 `PackageManager` 写操作；
     * 多余启用 / 缺失 / 遗留双启用等不一致形态才返回 true。
     */
    fun needsReconcile(selected: Int, effective: Set<Int>): Boolean {
        val t = selected.coerceIn(0, COUNT - 1)
        return effective != setOf(t)
    }

    /**
     * 纯函数（无 Android 依赖，可直接单测）：冷启动对账计划。
     * 决策复用 [planSwitch]：已一致时返回 [emptyList]，不一致时先启用目标、再逐个禁用其余。
     */
    fun reconcilePlan(selected: Int, effective: Set<Int>): List<SwitchStep> =
        planSwitch(effective, selected)

    /**
     * 可测重载：[reader] 回读当前生效集合，[writer] 消费对账计划。
     * 一致路径 [writer] 绝不被调用（测试可注入计数器 fake 断言 0 次写）；
     * Android 入口只负责读 prefs / 生效集合并薄调用本重载。
     */
    internal fun reconcile(
        reader: () -> Set<Int>,
        writer: (List<SwitchStep>) -> Unit,
        selected: Int,
    ) {
        val effective = reader()
        val plan = reconcilePlan(selected, effective)
        if (plan.isNotEmpty()) writer(plan)
    }

    /**
     * 冷启动对账：先比对当前生效集合与 selected——**一致时直接短路返回，不发任何
     * `PackageManager.setComponentEnabledSetting` 写命令**，避免国产 ROM 冷启动
     * 被反复组件写操作随机杀掉任务栈；不一致（多余启用 / 缺失 / 遗留双启用）才
     * 把非 selected 的 alias 强制 DISABLED（显式覆盖 Manifest DEFAULT），不依赖 KEY_STALE。
     */
    fun reconcile(activity: android.app.Activity) {
        val p = prefs(activity)
        val stored = p.getInt(KEY_SELECTED, -1)
        val effective = readEffectiveSet(activity)
        val selected = when {
            stored in 0 until COUNT -> stored
            effective.size == 1 -> effective.first()
            else -> 0
        }.coerceIn(0, COUNT - 1)

        runCatching {
            reconcile(
                reader = { effective },
                writer = { forceOnlyTarget(activity, selected) },
                selected = selected,
            )
            // 历史 stale 键清理；保留常量仅作日志兜底。
            p.edit().remove(KEY_STALE).apply()
        }.onFailure { recordFailure(activity, it) }
    }

    /** 把切换过程中的异常堆栈追加到 CrashLog 的 last.txt（复用其公开 [CrashLog.file] 入口）。 */
    private fun recordFailure(ctx: Context, t: Throwable) {
        runCatching {
            val sw = StringWriter()
            t.printStackTrace(PrintWriter(sw))
            CrashLog.file(ctx).appendText(
                buildString {
                    appendLine("time=${System.currentTimeMillis()}")
                    appendLine("where=LauncherIcon.apply")
                    appendLine(sw.toString())
                },
            )
        }
    }
}

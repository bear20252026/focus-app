package com.focus.app.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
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
 *
 * 线程模型：所有 PackageManager 读写经进程级单一 [lock] 串行化，执行在 IO 线程；
 * 快速连点不会并发争抢 alias 启用 / 禁用。已选下标以 [SettingsRepository] 的
 * `appIcon` 为单一数据源；旧 `icon_switch` SharedPreferences 仅做一次性清理，
 * 不再作为对账依据。
 */
object LauncherIcon {
    const val COUNT = 3

    /** 串行化所有 alias 读写：并发切换排队执行，后写不覆盖先写的组件状态。 */
    private val lock = Mutex()

    /** fire-and-forget [apply] 的承载作用域：UNDISPATCHED 启动立即挂到同一 [lock] FIFO 队尾。 */
    private val applyScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

    /** 切换过程的持久化已退役：旧 `icon_switch` prefs 键仅在首次进入时清理，不再读写。 */
    private const val LEGACY_PREFS = "icon_switch"
    private const val LEGACY_KEY_SELECTED = "selected"
    private const val LEGACY_KEY_STALE = "stale"

    /** 一次性清理旧 prefs 遗留键；不读、不写、不作为对账依据。 */
    private fun retireLegacyPrefs(ctx: Context) {
        runCatching {
            ctx.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(LEGACY_KEY_SELECTED)
                .remove(LEGACY_KEY_STALE)
                .apply()
        }
    }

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

    /** 执行切换计划：先启用目标，再逐个禁用其余别名。 */
    private fun applySteps(ctx: Context, target: Int, steps: List<SwitchStep>) {
        val pm = ctx.packageManager
        val flags = PackageManager.DONT_KILL_APP
        steps.forEach { step ->
            val state = if (step.enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(aliasComponent(ctx, step.index), state, flags)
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
     *     仍失败则记录诊断文件——**不等待下次冷启动**；
     *  ⑤ 已选下标不落旧 prefs，单一数据源为 [SettingsRepository] 的 `appIcon`。
     *
     * 全程在 IO 线程经单一 [lock] FIFO 串行化；异常只写独立诊断文件，不进 [CrashLog] 的 last.txt，
     * 不会在下次启动误弹「应用崩溃」对话框。
     * [apply] 为 fire-and-forget（测试预置等非关键路径）；关键路径用可等待的 [applyNow]。
     */
    fun apply(context: Context, index: Int) {
        val appCtx = context.applicationContext ?: context
        // UNDISPATCHED 保证协程同步执行到 lock.withLock 并入队（或立即持锁），调用顺序即执行顺序。
        applyScope.launch(start = CoroutineStart.UNDISPATCHED) { applyNow(appCtx, index) }
    }

    /**
     * 挂起执行一次 alias 切换并等待回读完成；与 [apply] 共用同一 [lock] 严格 FIFO，后调用绝不先执行。
     *
     * @return `true` 表示本次相对初始生效集合执行了切换尝试（调用方若担心当前 alias 被禁用连带结束
     *  ActivityRecord，可据此做显式 MainActivity 重启）；`false` 表示初始已恰好只有目标生效、无需变更。
     */
    suspend fun applyNow(context: Context, index: Int): Boolean {
        val appCtx = context.applicationContext ?: context
        val target = index.coerceIn(0, COUNT - 1)
        return lock.withLock {
            withContext(Dispatchers.IO) { switchLocked(appCtx, target) }
        }
    }

    /**
     * 仅启用目标 alias（DONT_KILL_APP），绝不禁用当前生效的其它 alias。
     * 供用户显式确认换图标（Finish / 设置点选）时立即调用：不触碰正在前台承载 ActivityRecord 的
     * 旧 alias，避免系统因禁用当前组件连带回收整个任务把用户踢回桌面。旧 alias 由 [retireStaleAliases] 退后台时再退役。
     */
    suspend fun enableAliasNow(context: Context, index: Int) {
        val appCtx = context.applicationContext ?: context
        val target = index.coerceIn(0, COUNT - 1)
        lock.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    retireLegacyPrefs(appCtx)
                    if (target in readEffectiveSet(appCtx)) return@runCatching
                    appCtx.packageManager.setComponentEnabledSetting(
                        aliasComponent(appCtx, target),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }.onFailure { recordDiag(appCtx, it) }
            }
        }
    }

    /**
     * 退后台（MainActivity.onStop）安全退役旧 alias：只保留 [selected] 一个生效。
     *
     * 安全门（三条同时满足才写）：
     *  ① [selected] 当前已在生效集合中——证明用户已显式确认过该图标（排除仅预览写 DataStore 或外部改库）；
     *  ② 生效集合尚未收敛为仅 [selected]；
     *  ③ 与 [enableAliasNow] 共用同一 [lock] FIFO 且排在先前排队的启用请求之后执行，绝不出现零启用窗口。
     * 冷启动绝不调用本方法；调用方在配置变更（旋转）的 onStop 中也不调用。
     */
    fun retireStaleAliases(context: Context, selected: Int) {
        val appCtx = context.applicationContext ?: context
        val target = selected.coerceIn(0, COUNT - 1)
        applyScope.launch(start = CoroutineStart.UNDISPATCHED) {
            lock.withLock {
                withContext(Dispatchers.IO) {
                    val effective = readEffectiveSet(appCtx)
                    if (target in effective && effective != setOf(target)) {
                        switchLocked(appCtx, target)
                    }
                }
            }
        }
    }

    private suspend fun switchLocked(appCtx: Context, target: Int): Boolean {
        var changed = false
        runCatching {
            retireLegacyPrefs(appCtx)
            val effective = readEffectiveSet(appCtx)
            if (effective == setOf(target)) return@runCatching
            changed = true

            applySteps(appCtx, target, planSwitch(effective, target))

            // 回读确认；不满足则短等后重试一轮，绝不等下次冷启动。
            var verified = readEffectiveSet(appCtx) == setOf(target)
            if (!verified) {
                delay(300)
                forceOnlyTarget(appCtx, target)
                verified = readEffectiveSet(appCtx) == setOf(target)
            }
            if (!verified) {
                recordDiag(
                    appCtx,
                    IllegalStateException("alias $target 切换后生效集合=${readEffectiveSet(appCtx)}，期望仅 {$target}"),
                )
            }
        }.onFailure { recordDiag(appCtx, it) }
        return changed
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
     * Android 入口只负责读生效集合并薄调用本重载。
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
     * 冷启动对账：在 IO 线程经单一 [lock] 串行化，**不在主线程做 PackageManager IPC**。
     * [selected] 直接取自 [SettingsRepository] 的 `appIcon`（单一数据源）；一致时短路返回，
     * 不发任何 `setComponentEnabledSetting` 写命令；不一致（多余启用 / 缺失 / 遗留双启用）
     * 才把非 selected 的 alias 强制 DISABLED（显式覆盖 Manifest DEFAULT）。
     *
     * 与 [apply] 共用同一把锁，不会出现「异步 apply 与同步 reconcile」争抢 alias 状态的竞态。
     */
    fun reconcile(ctx: Context, selected: Int) {
        apply(ctx, selected)
    }

    /**
     * 独立诊断文件（`crash/icon-switch.txt`）：覆盖写、不追加，避免无限膨胀。
     * 绝不写入 [CrashLog] 的 last.txt——非致命的图标切换失败不能在下次启动误报崩溃。
     */
    private fun recordDiag(ctx: Context, t: Throwable) {
        runCatching {
            val dir = File(ctx.filesDir, "crash").apply { mkdirs() }
            val sw = StringWriter()
            t.printStackTrace(PrintWriter(sw))
            File(dir, "icon-switch.txt").writeText(
                buildString {
                    appendLine("time=${System.currentTimeMillis()}")
                    appendLine("where=LauncherIcon")
                    appendLine(sw.toString())
                },
            )
        }
    }
}

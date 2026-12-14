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
 * 切换安全模型（本类的硬不变量，由 [planSwitch] 的单测锁定）：
 *  - 先启用目标，回读确认后，再延迟禁用旧入口；任何时刻处于启用状态的 alias ≥ 1，
 *    绝不出现「零启用」中间窗口（旧实现先禁用旧入口会把当前任务入口抽掉，导致首切闪退）。
 */
object LauncherIcon {
    const val COUNT = 3

    /** IO 调度作用域：组件启用/禁用与等待都不占主线程。 */
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 一次切换计划中的单步：[index] 为 alias 下标，[enabled] 为目标状态。 */
    data class SwitchStep(val index: Int, val enabled: Boolean)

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
     * 纯函数（无 Android 依赖，可直接单测）：计算从 [current] 切到 [target] 的步骤序列。
     *
     * 三条必须成立的断言：
     *  ① 非空结果的第一步必定是 [SwitchStep(target, enabled = true)]——先启用目标，绝不先禁用；
     *  ② 任意前缀执行后，处于启用状态的 alias 数量 ≥ 1（任何时刻都不出现零启用）；
     *  ③ `current == target` 时返回 [emptyList]（幂等，什么都不做）。
     */
    fun planSwitch(current: Int, target: Int): List<SwitchStep> {
        val c = current.coerceIn(0, COUNT - 1)
        val t = target.coerceIn(0, COUNT - 1)
        if (c == t) return emptyList()
        val others = (0 until COUNT)
            .filter { it != t }
            // 旧入口排到最后禁用：目标启用后的共存期内，旧入口尽量晚下线。
            .sortedWith(compareBy({ it == c }, { it }))
        return listOf(SwitchStep(t, true)) + others.map { SwitchStep(it, false) }
    }

    /** 读取系统当前处于 ENABLED 的 alias 下标；零个启用、查询异常或越界时返回 null。 */
    fun enabledAliasIndex(context: Context): Int? {
        val pm = context.packageManager
        repeat(COUNT) { i ->
            val state = runCatching {
                pm.getComponentEnabledSetting(aliasComponent(context, i))
            }.getOrNull() ?: return null
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return i
        }
        return null
    }

    /**
     * 切换到下标 [index] 对应的 alias（同名公开入口，内部按 [planSwitch] 执行）。
     *
     *  - 幂等：先用 [PackageManager.getComponentEnabledSetting] 读当前真实状态，
     *    已等于目标则直接 return，不发任何命令；
     *  - 顺序：先 enable(target) → 回读确认已 enabled（未确认不进入禁用阶段）→
     *    `delay(800)` 双入口共存 → 再逐个 disable 其余；
     *  - 线程：整个序列跑在 [Dispatchers.IO]；
     *  - 全程 [runCatching] 兜底，异常写入 [CrashLog] 的 last.txt，不向外抛。
     */
    fun apply(context: Context, index: Int) {
        val appCtx = context.applicationContext ?: context
        ioScope.launch {
            runCatching {
                val target = index.coerceIn(0, COUNT - 1)
                val pm = appCtx.packageManager
                val current = enabledAliasIndex(appCtx)

                // 幂等：系统当前启用的 alias 已经就是目标，不做任何 PM 写操作。
                if (current == target) return@launch

                val steps: List<SwitchStep> = if (current == null) {
                    // 异常态（零启用）兜底：先把目标顶起来，再清其余。
                    listOf(SwitchStep(target, true)) +
                        (0 until COUNT).filter { it != target }.map { SwitchStep(it, false) }
                } else {
                    planSwitch(current, target)
                }

                for (step in steps) {
                    val cn = aliasComponent(appCtx, step.index)
                    pm.setComponentEnabledSetting(
                        cn,
                        if (step.enabled) {
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        } else {
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                        },
                        PackageManager.DONT_KILL_APP,
                    )

                    if (step.enabled) {
                        // 回读确认目标确实已启用；确认前绝不进入禁用阶段。
                        var confirmed = false
                        repeat(3) { attempt ->
                            val state = runCatching { pm.getComponentEnabledSetting(cn) }.getOrNull()
                            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                                confirmed = true
                                return@repeat
                            }
                            if (attempt < 2) delay(100)
                        }
                        if (!confirmed) {
                            recordFailure(
                                appCtx,
                                IllegalStateException("alias ${step.index} enable 未回读确认，中止本次切换"),
                            )
                            return@launch
                        }
                        // 目标已在线；800ms 内目标 + 旧入口共存（两个同时启用是安全的，零启用才致命）。
                        delay(800)
                    }
                }
            }.onFailure { recordFailure(appCtx, it) }
        }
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

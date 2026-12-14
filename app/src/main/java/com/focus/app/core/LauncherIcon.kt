package com.focus.app.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * 三套桌面图标的 activity-alias 映射与运行时切换。
 *
 * Manifest 中三个 alias：`Launcher1/2/3`，targetActivity 均为 `.MainActivity`；
 * 同一时刻只启用一个，其余两个禁用。下标 0/1/2 与引导页三枚候选一一对应。
 */
object LauncherIcon {
    const val COUNT = 3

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

    /** 启用选中 alias、禁用另外两个；[PackageManager.DONT_KILL_APP] 切换时不杀进程。 */
    fun apply(context: Context, index: Int) {
        val target = index.coerceIn(0, COUNT - 1)
        val pm = context.packageManager
        repeat(COUNT) { i ->
            val state = if (i == target) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(aliasComponent(context, i), state, PackageManager.DONT_KILL_APP)
        }
    }
}

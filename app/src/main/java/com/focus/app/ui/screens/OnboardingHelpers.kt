package com.focus.app.ui.screens

import com.focus.app.R
import com.focus.app.core.LauncherIcon

/** 下一步是否可点：本步内已主动选择任一图标才启用，未选择保持灰色禁用。 */
internal fun onbNextEnabled(chosen: Int?): Boolean = chosen != null

/** 返回钮是否可见：步骤 0 为首页步不显示返回；步骤 1、2 可回退到上一步。纯逻辑，供 JVM 单测锁定。 */
internal fun onbBackVisible(step: Int): Boolean = step > 0

/** 下标 → launcher mipmap 资源名（与 Manifest 三个 activity-alias 一一对齐）。 */
internal fun launcherIconStem(index: Int): String =
    "ic_launcher_${index.coerceIn(0, LauncherIcon.COUNT - 1) + 1}"

/**
 * 下标 → 引导页预览用纯位图 drawable。
 * Compose painterResource 不支持 adaptive-icon XML（API26+ 下 mipmap-anydpi-v26
 * 会覆盖同名 PNG，解析即 IllegalArgumentException），预览一律走 drawable-nodpi 位图。
 */
internal fun onboardingPreviewRes(index: Int): Int = when (index.coerceIn(0, 2)) {
    0 -> R.drawable.ic_onb_1
    1 -> R.drawable.ic_onb_2
    else -> R.drawable.ic_onb_3
}

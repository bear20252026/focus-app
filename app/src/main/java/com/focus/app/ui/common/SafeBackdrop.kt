package com.focus.app.ui.common

import androidx.compose.runtime.Composable
import com.focus.app.core.Route
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 内容层安全采样源收口（R19 维度 5 · 5.1.2 / 5.5 P1 三屏嵌套录制层）。
 *
 * ## 采样拓扑（与 R15 栈溢出回退保持一致，不得改动）
 * - 外壳 [AppShell] 的录制层只把 [LocalBackdrop] 下发给**浮层兄弟子树**；内容子树
 *   不回读外壳录制层，避免「录制层 ↔ 消费层」互为父子成环。
 * - 固定头 / 顶栏的玻璃控件在 R18 / R21-C 陆续提升到外壳 [GlassOverlayLayer]（浮层兄弟
 *   子树，直接采样外壳录制层，不构成自引用）；只有保留屏内固定 band 的屏幕才自建一层
 *   屏内录制层喂给 band 内玻璃消费者。
 *
 * ## 本 helper 做了什么
 * 收口屏内录制层的创建逻辑与双条件判定：
 * - [GlassConfig.backdropDisabled]（`glass_backdrop=off` 摘除通道）置位：返回 null，不建层；
 * - [GlassConfig.panicDisabled]（崩溃熔断）置位：返回 null，不建层；
 * - 其余：[rememberLayerBackdrop] 建屏内录制层。
 *
 * ## 保守约束
 * - 条件判定与原三屏写法逐字一致（未再包外层 `remember {}`）；`rememberLayerBackdrop`
 *   内部是否自带 remember 属外部 AAR，仓内无法核实，按 R19 附录 5.5 P2 留待后续验证。
 * - `backdropDisabled` / `panicDisabled` 均为启动一次性读取、运行时不翻转，
 *   条件分支内创建在当前生产路径不会触发 Compose 槽位错位。
 */
@Composable
internal fun rememberSafeBackdrop(): LayerBackdrop? {
    return if (!GlassConfig.backdropDisabled && !GlassConfig.panicDisabled) {
        rememberLayerBackdrop()
    } else {
        null
    }
}

/**
 * 路由 → 屏内自录层数量预算（R21-C 拓扑收敛锁定，纯函数，供 JVM 单测断言每帧层数）。
 *
 * - 0：固定头 / 顶栏玻璃控件已提升到外壳浮层，屏内录制子树无玻璃消费者，不再自建录制层；
 * - 1：屏内保留 1 层录制——固定 band 含非玻璃结构件（大标题 / 日期条 / 渐变羽化），
 *   整 band 提升需在外壳复刻测量高度与留白，无设备回归验证前暂留，不并入外壳层以免成环。
 *
 * 一帧录制层数上限 = 外壳 1 层 + 本预算最大值（1）= 2 层。
 */
internal fun innerBackdropBudget(route: Route): Int = when (route) {
    Route.Activity -> 1
    Route.Tasks, Route.ActivityAdd -> 0
    else -> 0
}

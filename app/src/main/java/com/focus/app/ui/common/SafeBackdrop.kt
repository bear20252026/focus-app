package com.focus.app.ui.common

import androidx.compose.runtime.Composable
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 内容层安全采样源收口（R19 维度 5 · 5.1.2 / 5.5 P1 三屏嵌套录制层）。
 *
 * ## 采样拓扑（与 R15 栈溢出回退保持一致，不得改动）
 * - 外壳 [AppShell] 的录制层只把 [LocalBackdrop] 下发给**浮层兄弟子树**；内容子树
 *   不回读外壳录制层，避免「录制层 ↔ 消费层」互为父子成环。
 * - 因此三屏（Activity / AddActivity / TasksOverview）各自为固定头 / 顶栏兄弟节点
 *   提供一个**屏内录制层**：被录制的滚动表单子树内不挂任何回读本源的消费者，
 *   采样源只通过 `CompositionLocalProvider(LocalBackdrop provides …)` 下发给头兄弟。
 *
 * ## 本 helper 做了什么
 * 收口三屏重复的创建逻辑与双条件判定：
 * - [GlassConfig.backdropDisabled]（`glass_backdrop=off` 摘除通道）置位：返回 null，不建层；
 * - [GlassConfig.panicDisabled]（崩溃熔断）置位：返回 null，不建层；
 * - 其余：[rememberLayerBackdrop] 建屏内录制层。
 *
 * ## 保守约束
 * - 层数语义与改动前一致：仍为「外壳 1 层 + 每屏最多 1 层」，本文件只去重，不改变拓扑。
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

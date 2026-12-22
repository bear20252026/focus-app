package com.focus.app.ui.glass


import com.focus.app.ui.navigation.FocusRoute

/**
 * 内容层安全采样源收口（R19 维度 5 · 5.1.2 / 5.5 P1 三屏嵌套录制层）。
 *
 * ## 采样拓扑（与 R15 栈溢出回退保持一致，不得改动）
 * - 外壳 [AppShell] 的录制层只把 [LocalBackdrop] 下发给**浮层兄弟子树**；内容子树
 *   不回读外壳录制层，避免「录制层 ↔ 消费层」互为父子成环。
 * - 固定头 / 顶栏 / 活动页固定 band 的玻璃控件陆续提升到外壳 [GlassOverlayLayer]（浮层兄弟
 *   子树，直接采样外壳录制层，不构成自引用）；屏内不再自建任何录制层。
 *
 * ## 历史备注
 * R19–R21 期间本文件曾提供 `rememberSafeBackdrop()`：按 `GlassConfig.backdropDisabled` /
 * `panicDisabled` 双条件判定在屏内自建一层录制层。R23 #5 活动页 band 提升到浮层后，
 * 仓内已无屏内录制层调用点，该 helper 随之删除；采样摘除 / 熔断判定仍收口在 [GlassConfig]
 * 与外壳 [AppShell] 的录制层创建逻辑里。
 */

/**
 * 路由 → 屏内自录层数量预算（R23 #5 拓扑收敛锁定，纯函数，供 JVM 单测断言每帧层数）。
 *
 * - 恒为 0：所有固定头 / 顶栏 / 活动页固定 band 的玻璃消费者都在外壳浮层兄弟子树，
 *   屏内录制子树无玻璃消费者，不再自建录制层。
 *
 * 一帧录制层数上限 = 外壳 1 层 + 本预算最大值（0）= 1 层；浮层兄弟读外壳采样源，不另建层。
 */
internal fun innerBackdropBudget(route: FocusRoute): Int = 0

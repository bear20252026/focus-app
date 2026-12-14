# 桌面图标切换「第一次必闪退」根因与修复证据

- 日期：2026-12-14
- 模块：`com.focus.app.core.LauncherIcon` / `MainActivity`
- 判定标准：**切换全过程任何时刻处于启用状态的 launcher alias 数量 ≥ 1**；旧实现存在「零启用窗口」，新实现由单测三条断言锁定。

## 1. 根因一句话

旧 `apply()` 按 `i=0,1,2` 顺序循环，**先禁用旧入口、后启用目标入口**，在目标 alias 尚未启用前的那一步把当前任务唯一可用的 launcher alias 置为 DISABLED，系统判定任务无可用入口而回收任务，表现为切换当次闪退；冷启动又无条件再跑一次这套危险的启用/禁用，进一步放大概率。

## 2. 旧实现：零启用窗口出现在哪一步

旧 `core/LauncherIcon.kt`（修复前）第 30–41 行：

```kotlin
fun apply(context: Context, index: Int) {
    val target = index.coerceIn(0, COUNT - 1)
    val pm = context.packageManager
    repeat(COUNT) { i ->                                   // 第 33 行：按 i=0,1,2 顺序循环
        val state = if (i == target) ENABLED else DISABLED // 第 34-38 行
        pm.setComponentEnabledSetting(aliasComponent(context, i), state, DONT_KILL_APP) // 第 39 行
    }
}
```

以 **初始启用 Launcher1（下标 0）、目标 target=1（Launcher2）** 为例，逐步状态：

| 步骤 | 动作（旧循环顺序） | 执行后启用集合 | 说明 |
| --- | --- | --- | --- |
| 初始 | — | `{L1}` | 冷启/上次切换后的真实状态 |
| 循环 i=0 | `setComponentEnabledSetting(L1, DISABLED)`（旧第 33/39 行，i=0 ≠ target=1） | `{}` **零启用** | **致命窗口**：目标 L2 还没启用，旧入口先被下线 |
| 循环 i=1 | `setComponentEnabledSetting(L2, ENABLED)` | `{L2}` | 目标此时才上线 |
| 循环 i=2 | `setComponentEnabledSetting(L3, DISABLED)` | `{L2}` | 收尾 |

target=2（Launcher3）同理：i=0 先把 L1 禁用 → `{}`；i=1 禁用本来就关着的 L2 → 仍是 `{}`；i=2 才启用 L3。**零启用窗口出现在旧代码第 33 行循环的 i=0 这一步**，与目标是不是当前下标无关——只要 target ≠ 0，第一步就先禁用唯一在线的旧入口。

零启用为什么会闪退：承载当前任务（设置页/引导页）的 Activity alias 被禁用后，系统认为该任务已无可用 launcher 入口，回收当前任务；用户侧看到的就是点切换图标那一次必闪退。

放大因素（旧 `MainActivity.kt` 第 57–58 行）：

```kotlin
// 按持久化的 appIcon 落一次桌面图标；后续在引导页切换时即时应用。
runCatching { LauncherIcon.apply(this, st.appIcon) }
```

每次冷启动**无条件** `apply(...)`，即使用户根本没换图标，也在启动阶段跑一遍上述「先禁后启」，把零启用窗口的触发机会从「每次切换」扩大到「每次冷启」。

## 3. 新实现时序：目标先上线，旧入口最后下线

新 `core/LauncherIcon.kt`：

- 纯函数 `planSwitch(current, target)`（第 54 行）生成步骤序列；
- `apply()`（第 87 行）在 `Dispatchers.IO` 作用域（第 28、89 行）内按序列执行；
- 幂等：先 `enabledAliasIndex()`（第 66 行）读 PM 真实状态，已等于 target 直接 return（第 93–95 行）；
- 顺序：先 `enable(target)` → 回读 `getComponentEnabledSetting` 确认已 ENABLED（第 120–134 行，未确认则中止、不进入禁用阶段）→ `delay(800)` 双入口共存（第 137 行）→ 再逐个 disable 其余，旧入口排在最后；
- 全程 `runCatching` 兜底，异常经 `recordFailure()`（第 145 行）追加到 `CrashLog` 的 last.txt（第 140 行）。

仍以初始 `{L1}`、target=1（L2）为例：

| 步骤 | 动作（新序列） | 执行后启用集合 | 说明 |
| --- | --- | --- | --- |
| 0 | 读 PM 真实状态，current=0 ≠ target=1，继续；current==target 则此处直接 return | `{L1}` | 幂等对账 |
| 1 | `enable(L2)` + 回读确认 ENABLED | `{L1, L2}` | **目标先上线**，双入口共存 |
| 2 | `delay(800)`（共存期，不做禁用） | `{L1, L2}` | 800ms 内目标始终在线 |
| 3 | `disable(L3)`（非旧入口先收） | `{L1}` | 目标 L2 仍在线 |
| 4 | `disable(L1)`（旧入口最后下线） | `{L2}` | 收尾，全程 ≥1 启用 |

任意时刻启用集合：`{L1}` → `{L1,L2}` → `{L1,L2}` → `{L1}` → `{L2}`，**不存在空集**。两个 alias 同时启用是安全的，零启用才致命。

`MainActivity.kt` 冷启动改为对账（第 57–62 行）：读 `settings.appIcon` → 读 PM 当前启用的 alias，**一致则跳过、不发任何 PM 命令**；不一致才 `apply()`。正常启动路径零风险。

## 4. 三条断言如何锁定根因

纯函数 `planSwitch(current, target)` 无 Android 依赖，单测直接枚举 0/1/2 全组合断言（`app/src/test/java/com/focus/app/core/LauncherIconTest.kt`）：

| # | 不变量 | 单测方法 | 锁定的旧 bug |
| --- | --- | --- | --- |
| ① | 非空结果的第一步必定是 `SwitchStep(target, enabled = true)`——先启用目标，绝不先禁用 | `firstStepAlwaysEnablesTarget` | 旧循环 i=0 先禁用旧入口的顺序错误 |
| ② | 任意前缀 `take(k)` 执行后，启用集合 ≥ 1（模拟从 current 初始集出发逐步套用前缀） | `everyPrefixKeepsAtLeastOneEnabled` | 零启用窗口本身：任意中间态都不允许空集 |
| ③ | `current == target` 返回 `emptyList()`，幂等不发命令 | `planSwitchIsIdempotentWhenCurrentEqualsTarget` | 冷启/重复触发时无谓的组件启用禁用 |

补充用例 `planSwitchClampsOutOfRange`：越界入参被夹到端点、不抛异常；相等时仍幂等为空。

## 5. 改动文件清单（绝对路径）

| 文件 | 改动 |
| --- | --- |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/core/LauncherIcon.kt` | 新增 `SwitchStep`/`planSwitch`/`enabledAliasIndex`；重写 `apply`：IO 调度、幂等对账、先启用并回读确认 → 延迟 800ms → 再禁用其余；异常落 CrashLog |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/MainActivity.kt` | 冷启动不再无条件 apply；改为 PM 状态与 `appIcon` 对账，不一致才切换 |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/test/java/com/focus/app/core/LauncherIconTest.kt` | 新增 planSwitch 三条根因断言 + 越界归一化用例（保留原有映射用例） |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/tools/check_launcher_assets.py` | 新增：断言 3 套图标 × 5 密度位图 + anydpi-v26 自适应 XML 齐全，并交叉核对 Manifest alias 引用可解析；缺失退出码 1 |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/AndroidManifest.xml` | 未改动：核对后三个 alias（Launcher1 enabled=true，Launcher2/3 enabled=false）与代码下标对齐，无需补齐 |

## 6. 验证记录

环境变量：`JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2`，`ANDROID_HOME=/home/user/.toolchain/sdk`。

| 验证项 | 命令 | 结果 | 日志 |
| --- | --- | --- | --- |
| 单元测试 | `./gradlew :app:testDebugUnitTest --offline --rerun-tasks` | BUILD SUCCESSFUL；全工程 75 用例，0 失败 0 错误 0 跳过；`LauncherIconTest` 7 用例全过 | `docs/evidence/icon_test.log` |
| 构建 | `./gradlew :app:assembleDebug --offline` | BUILD SUCCESSFUL；产物 `app/build/outputs/apk/debug/app-debug.apk`（40,001,406 字节） | `docs/evidence/icon_assemble.log` |
| 资源断言 | `python3 tools/check_launcher_assets.py` | 退出码 0；43 项 PASS（30 位图 + 6 自适应 XML + 3 alias 计数 + 6 引用解析） | `docs/evidence/icon_assets.log` |

> 说明：测试报告原始 XML 位于 `app/build/test-results/testDebugUnitTest/`，可与上述日志交叉复核。

# Shell 修复证据：子页返回灰罩阻塞（P0-1）+ 三处内容层玻璃真采样（P0-2）+ 探针移除（P1）

- 基线分支：`feat/glass-backdrop-diag`；工作分支：`feat/shell-fix`。
- 改动范围：`app/src/main/java/com/focus/app/ui/**`、`app/src/test/**`、`docs/evidence/*`；未碰 `tools/shots.sh`、`shots.yml`、`build.gradle.kts`、`res/`。
- 构建环境：`JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2`，`ANDROID_HOME=/home/user/.toolchain/sdk`，`./gradlew ... --offline --no-daemon`。
- 配套日志：`shell_fix_build.log`（assembleDebug）、`shell_fix_test.log`（单测）、`shell_fix_gates.log`（五道闸门）、`shell_fix_grep.txt`（GlassDiag 探针 grep）。
- 本机无 adb / 无 kvm，渲染类验证留待 CI；本批仅本地可做的 JVM 单测 / 静态闸门。

---

## P0-1 灰罩阻塞：根因与修法

### 1.1 状态侧排查（bridge 复位是否覆盖全）

`AppShell.kt` 的路由绑定复位已存在：`LaunchedEffect(route) { bridge.reset() }`。
逐字段核对 `UiBridge.reset()`，12 个弹层字段全部在复位清单内：

| 归属屏 | bridge 字段 | reset 复位值 |
| --- | --- | --- |
| TaskList | `showSort` / `showDeleteConfirm` / `actionFor` | `false` / `false` / `null` |
| Detail | `detailSub` / `draft` | `null` / `null` |
| ActivityAdd | `addOverlay` / `discardAsked` / `addKind` / `addDirty` / `addStartMs` / `addEndMs` | `NONE` / `false` / `KIND_FOCUS` / `false` / `0L` / `0L` |
| Settings | `setSheet` | `None` |

全仓扫描 `mutableStateOf/List/Set`：其余局部态均为表单字段（分享框、日期选择、时段数）、布局高度（`headerHeight`）、按压态、日期条选中值、Dashboard 编辑镜像，**没有任何 bridge 之外的弹层可见态**挂遮罩。TaskList 三个触发态全部读 bridge，无屏幕局部 remember 残留弹层。

### 1.2 真正阻塞点：`BubbleOverlay` 遮罩无条件常驻

文件：`ui/common/Interactions.kt`，组件 `BubbleOverlay`。

改前结构：

```kotlin
Box(modifier.fillMaxSize()) {
    // 遮罩 Box 无条件挂载，与 visible 无关
    Box(
        Modifier
            .matchParentSize()
            .background(scrim)
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
    )
    AnimatedVisibility(visible = visible, ...) { /* 气泡面板 */ }
}
```

- `AnimatedVisibility(visible)` 只包住气泡面板；**遮罩 Box 不随 `visible` 关闭**。
- 关闭态遮罩仍做两件事：① 整尺寸绘制 `BubbleScrim`（`0x29121418`，约 16% 黑）；② `pointerInput(Unit)` 的点击侦测常驻，命中区域内全部触点被它吞掉。

### 1.3 可复现因果链（哪个状态 / 为什么路由切换清不掉）

1. 总览点「今日」→ 路由压到 `Route.TaskList(TODAY)`；`TaskListPopups` 在浮层层挂载，内部三个 `PopOverlay`（排序 / 清空确认 / 恢复删除）→ 三个 `BubbleOverlay`。
2. 三个气泡初始 `visible=false`，但各自遮罩按 1.2 无条件组合：三层 `BubbleScrim` 叠成整页灰罩，最上层遮罩的 `pointerInput` 拦截全部点击。
3. 子页内返回钮 / 任务行点击落到遮罩上，到不了下层组合；表现为「进子页后回不到总览、整页灰罩点不动」。
4. **为什么 `bridge.reset()` 清不掉它**：遮罩不读任何 bridge / 路由状态，是纯组合层挂载；复位钩子只能清 bridge 字段，清不到组合层上这块常驻遮罩。遮罩随宿主组合树挂载/卸载，而宿主在 TaskList 路由期间一直挂着，所以子页生命周期内遮罩一直在。

### 1.4 修法

`BubbleOverlay` 遮罩改为 `if (visible)` 条件挂载：不可见时既不绘制灰罩，也不挂 `pointerInput` 触点拦截；面板退出仍走原有 `AnimatedVisibility` 动画。

- `ui/common/Interactions.kt:147–159`（`BubbleOverlay` 遮罩条件挂载）。

同模式审计：`BottomSheetHost`（`Interactions.kt`）遮罩虽也是 `matchParentSize + pointerInput`，但宿主仅在弹层打开时组合（`detailSub` / `setSheet` / `actSheet` 非空才进），关闭即随宿主卸载，不存在跨路由残留，本轮未改。

### 1.5 新增单测（纯 JVM，`./gradlew :app:testDebugUnitTest` 本地可跑）

文件：`app/src/test/java/com/focus/app/ui/shell/UiBridgeResetTest.kt`

| 测试名 | 覆盖 |
| --- | --- |
| `reset_clearsEveryPopupField` | 12 个弹层字段全部置脏后 `reset()`，逐字段断言回到关闭 / 默认值 |
| `enterTaskListThenBack_bridgeHasNoOpenPopup` | 模拟「进 TaskList → 返回」链路（等价 `LaunchedEffect(route)` 触发的复位钩子），返回后断言无任何展开态 |

断言覆盖全部 12 字段（不只是单个）：`showSort`、`showDeleteConfirm`、`actionFor`、`detailSub`、`draft`、`addOverlay`、`discardAsked`、`addKind`、`addDirty`、`addStartMs`、`addEndMs`、`setSheet`。

---

## P0-2 三处内容层玻璃补真采样

统一结构（每屏自建 `LayerBackdrop`，录制本屏滚动内容；固定头 / 悬浮件作为兄弟节点消费采样源；`LocalBackdrop` 只在固定头这一支 provide，被录制子树内的节点拿不到同一个 bd，避免录制层 ↔ 消费层互为父子成环——上轮栈溢出的成因）。

```kotlin
val screenBackdrop = if (!GlassConfig.backdropDisabled && !GlassConfig.panicDisabled)
    rememberLayerBackdrop() else null

Box(mod.fillMaxSize()) {
    Box(if (screenBackdrop != null) Modifier.layerBackdrop(screenBackdrop) else Modifier) {
        /* 被录制子树：滚动内容；内部不挂回读本源的消费者 */
    }
    CompositionLocalProvider(LocalBackdrop provides screenBackdrop) {
        /* 固定头 / 悬浮件兄弟，消费 bd 真采样 */
    }
}
```

### 2.1 ActivityScreen（活动页顶栏胶囊）

文件：`ui/screens/ActivityScreen.kt`

| 位置 | 结构 |
| --- | --- |
| `:90` | `screenBackdrop` 自建采样源 |
| `:98` | 录制子树 Box（`layerBackdrop`）：GoalCard / SummaryCard / RecentCard / TaskActivityCard / ActivityTimelineCard / BottomPills |
| `:118` | 固定头兄弟 `CompositionLocalProvider`：`ActivityTopBar` + 标题 + WeekStrip |
| `:151` | 顶栏胶囊底板 `GlassSurface`（Bar 档，真采样） |
| `:146` | 顶栏设置 `CircleBtn`（Atoms 玻璃面，同支真采样） |

### 2.2 TasksOverview（任务页顶栏）

文件：`ui/screens/TasksOverview.kt`

| 位置 | 结构 |
| --- | --- |
| `:62` | `screenBackdrop` 自建采样源 |
| `:70` | 录制子树 Box（`layerBackdrop`）：标题 / 四统计卡 / 已删除入口 |
| `:141` | 顶栏兄弟 `CompositionLocalProvider`：设置 `CircleBtn` |
| `:143` | 设置 `CircleBtn`（Atoms 玻璃面，真采样） |

内容列顶部占位 `12.dp + Tok.btnSize`，让出悬浮顶栏，标题位置与改版前一致。

### 2.3 AddActivity（添加活动浮层顶栏）

文件：`ui/screens/AddActivity.kt`、`ui/screens/parts/AddActivityParts.kt`

| 位置 | 结构 |
| --- | --- |
| `:147` | `screenBackdrop` 自建采样源 |
| `:155` | 录制子树 Box（`layerBackdrop`）：时段卡 / 时间线卡 / 工作内容行 |
| `:242` | 顶栏兄弟 `CompositionLocalProvider`：关闭钮 + 标题 + 保存钮 |
| `:249` | 关闭 `CircleBtn`（Atoms 玻璃面，真采样） |
| `parts/AddActivityParts.kt:224` | `SaveCheckBtn` 玻璃面（SmallButton，同支真采样） |

内容列顶部占位 `Tok.screenPadTop + Tok.btnSize`，让出悬浮顶栏。

### 2.4 录制子树成环安全核对

三处被录制子树内均无回读 `LocalBackdrop` 的玻璃消费者：卡片走 `Card`（白底 shadow）/ `PressableRow` / 私有 `PillBtn`，无 `GlassSurface`；玻璃消费者只出现在固定头兄弟支。

### 2.5 仍为白罩的内容层玻璃清单（本轮未补，可接受）

以下节点所在屏未建本屏 `LayerBackdrop`，`LocalBackdrop.current == null`，`GlassSurface` 走白罩兜底；下一轮按屏补自建采样源结构后即可真采样。

| file:line | 组件 | 未补原因 |
| --- | --- | --- |
| `ui/screens/TaskListScreens.kt:77` | 子页顶栏返回 `CircleBtn`（Atoms.kt:137 玻璃面 SmallButton） | 本轮只补点名三处；TaskList 屏未建本屏录制层 |
| `ui/screens/TaskListScreens.kt:82` | 子页顶栏清空 `CircleBtn` | 同上 |
| `ui/screens/TaskListScreens.kt:86` | 子页顶栏排序 `CircleBtn` | 同上 |
| `ui/screens/Dashboard.kt:104` | Dashboard 顶栏设置 `CircleBtn` | Dashboard 屏未建本屏录制层，不在本轮点名范围 |
| `ui/screens/Dashboard.kt:108` | Dashboard 顶栏编辑 `SquareBtn`（Atoms.kt:164 玻璃面） | 同上 |
| `ui/screens/TaskDetail.kt:112` | Detail 顶栏返回 `CircleBtn` | Detail 屏未建本屏录制层，不在本轮点名范围 |
| `ui/screens/SettingsScreen.kt:98` | Settings 顶栏返回 `CircleBtn` | Settings 屏未建本屏录制层，不在本轮点名范围 |

浮层层节点（气泡 / 底部弹层 / 计时面板 / actSheet 弹层）由外壳全局浮层根 provide 采样源，走真采样，不在白罩清单内。

---

## P1 诊断探针移除

- 删除 `AppShell.kt` 的 `glass-diag` 文件写入（`FileStore.putString`）与 `GlassDiag` logcat（`android.util.Log.i`）。
- `GlassConfig.applyTierFromIntent` / `applyBackdropFromIntent` / `applyBackdropFromSystemProperty` 三个调试解析通道保留，默认关闭，不暴露到生产 UI；未为出图关掉真采样或删玻璃。
- 同步移除已无用的 `FileStore` import。
- `grep -rn "GlassDiag\|glass-diag" app/src/main app/src/test`：零命中（见 `shell_fix_grep.txt`）。

---

## 本地验证结果

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 构建 | `:app:assembleDebug --offline --no-daemon` | BUILD SUCCESSFUL |
| 单测 | `:app:testDebugUnitTest --offline --no-daemon` | 102 tests / 0 failures / 0 errors / 0 skipped（基线 100 + 新增 2） |
| 规范闸门 | `python3 tools/spec_lint.py` | 退出码 0，FAIL 0（WARN 893 为既有项） |
| 图标闸门 | `python3 tools/icon_gate.py` | 退出码 0，全部通过 |
| 颜色闸门 | `python3 tools/color_gate.py` | 退出码 0，全部通过 |
| Path 闸门 | `python3 tools/path_lint.py` | 退出码 0，checked=57 bad=0 |
| 启动资源闸门 | `python3 tools/check_launcher_assets.py` | 退出码 0，全部通过 |

渲染类验证（真玻璃帧 / 灰罩不复现 / 顶栏采样）留待合并后统一在 CI 跑，本地未自行触发出图脚本。

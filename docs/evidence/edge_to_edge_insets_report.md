# 线 A 验收报告：删假状态栏 · 真边到边 · 全面 insets 化 · 清小数坐标

- 项目：`FocusApp`（Kotlin + Compose 原生 Android，AGP 9.5.3 / Compose BOM 2026.12.00）
- 本条线对应 Issue #4「四不作假」第 1 条（不画假系统组件）与第 3 条（不写死屏幕坐标）。
- 改动时间：2026-12-14。

## 0. 构建 / 单测 / lint 结果

| 验收项 | 命令 | 退出码 | 结果 |
| --- | --- | --- | --- |
| `:app:assembleDebug` | `flock -w 900 /tmp/focusapp-build.lock env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 /home/user/.toolchain/gradle-9.9.3/bin/gradle :app:assembleDebug --offline` | **0** | BUILD SUCCESSFUL |
| `:app:testDebugUnitTest` | 同上，任务名 `:app:testDebugUnitTest --offline` | **0** | BUILD SUCCESSFUL，**52 用例 / 0 failures / 0 errors** |
| `tools/path_lint.py` | `python3 tools/path_lint.py` | **0 命中** | `checked=57 bad=0 PASS` |

> 构建栈：Gradle 9.9.3（gradle-8.7 已不可用于新 AGP），JDK 17.0.21.1。

## 1. 假状态栏移除（不作假第 1 条）

### 1.1 修复前（旧快照）

旧实现自绘了一条 44dp 假状态栏（时间 / 月牙 / 点阵 / WiFi / 电量），同时 `MainActivity` 把系统状态栏 `hide(statusBars())` 隐藏。旧 CI 快照 `docs/shots/emulator/02-dashboard.png` 顶部那一行 `10:23` + 右侧点阵/WiFi/电量，就是自绘假栏；系统真栏被隐藏，真机上存在双层时间 / 假图标与真信号不一致的风险。

### 1.2 修复后（代码证据）

| 动作 | 文件 | 说明 |
| --- | --- | --- |
| 删除整文件 | `ui/common/StatusBar.kt` | 自绘时间 / 月牙 / 点阵 / WiFi / 电量全部移除，文件已删（195 行） |
| 删挂载 | `ui/shell/AppShell.kt` | 移除 `import …StatusBar` 与浮层里的 `StatusBar(st)` 调用 |
| 删隐藏栏代码 | `MainActivity.kt` | 移除 `WindowCompat.setDecorFitsSystemWindows(false)`、`WindowInsetsControllerCompat.hide(statusBars())` 及相关 import |
| 真·边到边 | `MainActivity.kt` | 改用标准 `enableEdgeToEdge()`：`statusBarStyle = SystemBarStyle.light(TRANSPARENT, TRANSPARENT)`、`navigationBarStyle = SystemBarStyle.light(TRANSPARENT, TRANSPARENT)`（浅底深色图标）；未手写第二套 decorFitsSystemWindows |

### 1.3 出图说明（如实上报）

- 本环境 `adb devices` 为空，SDK 下无 emulator / system-image，**未能出真机 / 模拟器新截图**。
- 修复前对照图沿用旧 CI 快照 `docs/shots/emulator/02-dashboard.png`；修复后界面需待线 2 的 CI 出图流水线（或接入设备）后补拍。
- 结构上：系统栏由 `enableEdgeToEdge` 保留可见，Compose 侧不再存在任何自绘时间 / 电量 / WiFi 组件，叠字与假信号在代码层已消除。

## 2. Insets 报告

### 2.1 采用的方式

- 内容层统一在外壳注入：`AppShell` 的 `ScreenContentLayer` 根 `Box` 加 `.statusBarsPadding()`（`AppShell.kt:181`），所有路由的内容列从真状态栏下方开始；与 `ActivityScreen.kt:67` 注释约定的「inset 由 AppShell 线 A 统一注入」一致。
- 浮层按自身层级各自避让：吸顶顶栏、计时面板、提示行是独立于内容层的全屏浮层，各自加自己的 inset。
- 底部：FAB 加 `.navigationBarsPadding()`；计时面板底部控制行加 `.navigationBarsPadding()`；`BottomCluster.kt` 本就自行叠加 `WindowInsets.navigationBars` 底距（阶段 2 所有权，未改）。

### 2.2 已挂载的 inset 清单

| 位置 | 文件:行 | 修饰符 | 层级 / 说明 |
| --- | --- | --- | --- |
| 内容层根容器 | `ui/shell/AppShell.kt:181` | `.statusBarsPadding()` | 所有路由内容列统一避让系统状态栏 |
| 吸顶顶栏（浮层） | `ui/shell/AppShell.kt:311` | `.statusBarsPadding()` | 紧凑态顶栏覆盖在内容顶部，单独避让状态栏 |
| 任务总览 FAB（浮层） | `ui/shell/AppShell.kt:229` | `.navigationBarsPadding()` | 右下角悬浮钮避让系统导航栏 |
| 计时全屏面板（浮层） | `ui/shell/TimerSheet.kt:88` | `.statusBarsPadding()` | 模态面板顶部避让状态栏 |
| 计时面板底部控制行 | `ui/shell/TimerSheet.kt:194` | `.navigationBarsPadding()` | 上一/暂停/下一按钮避让导航栏 |
| 全局提示行（最上层浮层） | `ui/common/Hint.kt:73` | `.statusBarsPadding()` | Toast 顶部避让状态栏 |

> 旁证（非本条线改动）：`ui/screens/Onboarding.kt:65` 已有 `.navigationBarsPadding()`，属线 B 在途改动，未触碰。

### 2.3 删掉的写死顶部偏移

| 文件:行 | 原值 | 处理 |
| --- | --- | --- |
| `ui/shell/AppShell.kt:303`（原） | `.padding(top = 44.dp)`（假状态栏高度偏移） | 改为 `.statusBarsPadding()` |
| `ui/shell/TimerSheet.kt:86`（原） | `.padding(top = Tok.screenPadTop)`（46dp 假栏预留） | `.statusBarsPadding()` + 残余间距 `top = 12.dp` |
| `ui/common/Hint.kt:72`（原） | `.padding(top = 60.dp)`（写死顶偏移） | `.statusBarsPadding()` + `top = 12.dp` |
| `ui/screens/SettingsScreen.kt:89`（原） | `top = 70.dp`（写死顶偏移） | 外壳统一 inset，残余 `top = 12.dp` |
| `ui/screens/Dashboard.kt:75`（原） | `top = Tok.screenPadTop`（46dp 假栏预留） | 外壳统一 inset，残余 `top = 12.dp` |
| `ui/screens/TasksOverview.kt:60`（原） | `top = Tok.screenPadTop` | 外壳统一 inset，残余 `top = 12.dp` |
| `ui/screens/SearchScreen.kt:74`（原） | `top = Tok.screenPadTop` | 外壳统一 inset，残余 `top = 12.dp` |
| `ui/screens/TaskDetail.kt:99`（原） | `top = Tok.screenPadTop` | 外壳统一 inset，残余 `top = 12.dp` |
| `ui/screens/TaskListScreens.kt:68`（原） | `top = Tok.screenPadTop` | 外壳统一 inset，残余 `top = 12.dp` |
| `ui/screens/ActivityExtras.kt:565`（原，年度概览页） | `top = Tok.screenPadTop` | 外壳统一 inset，残余 `top = 12.dp` |

### 2.4 底部 padding 说明

- 内容列表底部预留 `Tok.screenPadBottom = 196.dp` / `Tok.screenPadBottomNoNav = 40.dp` 仍在 `Tokens.kt`（冻结，不在本条线改动范围）；底部簇 `BottomCluster.kt` 已自行叠加导航栏 inset。
- 搜索屏 `bottom = 120.dp` 为该路由（无底部簇）的滚动收尾间距，非系统栏避让值，本轮保留。

## 3. 小数坐标清单（`\d+\.\d+\.dp` 全仓扫描）

扫描命令：`grep -rnE "[0-9]+\.[0-9]+\.dp" app/src/main --include=*.kt`

### 3.1 本条线已处理

| 文件:行 | 原值 | 处理方式 | 理由 |
| --- | --- | --- | --- |
| `ui/common/StatusBar.kt:64` | `start = 32.3.dp, end = 26.7.dp` | 随假状态栏文件整体删除 | 自绘假栏废弃，无需归一 |
| `ui/shell/AppShell.kt:226`（原） | `bottom = 154.7.dp`（FAB 距底） | 改为 `bottom = Tok.capExpandedBottom + Tok.capExpandedHeight + 16.dp`（token 派生整数：92 + 47 + 16 = 155dp） | 消除设计稿硬换算小数；取值锚定底部簇 token，不再写死屏幕坐标 |
| `ui/screens/TasksOverview.kt:80`（原） | `top = 7.6.dp, bottom = 19.9.dp` | 归一为 `top = 8.dp, bottom = 20.dp` | 卡片标题纵向间距，取整视觉无差 |
| `ui/screens/TasksOverview.kt:137`（原） | `.height(52.3.dp)` | 归一为 `.height(52.dp)` | 整行高度，取整 |
| `ui/screens/TasksOverview.kt:193`（原） | `top = 5.6.dp` | 归一为 `top = 6.dp` | 统计卡图标内边距，取整 |

### 3.2 保留项（逐条写明理由）

| 文件:行 | 原值 | 判定 | 理由 |
| --- | --- | --- | --- |
| `core/Tokens.kt:143` | `capExpandedStart = 22.3.dp` | 保留 | `core/Tokens.kt` 在所有权冻结清单内（本条线不许碰）；底部簇几何 token，待设计 token 线后续收口 |
| `core/Tokens.kt:144` | `capExpandedEnd = 22.3.dp` | 保留 | 同上 |
| `ui/shell/BottomCluster.kt:102` | `22.3.dp`（capStart 展开态） | 保留 | `BottomCluster.kt` 属阶段 2 玻璃线所有权，未越界 |
| `ui/shell/BottomCluster.kt:103` | `22.3.dp`（capEnd 展开态） | 保留 | 同上 |
| `ui/shell/BottomCluster.kt:126` | `start = 21.7.dp`（导航 pill 左距） | 保留 | 同上 |
| `ui/shell/BottomCluster.kt:127` | `end = 21.7.dp`（导航 pill 右距） | 保留 | 同上 |
| `ui/screens/ActivityExtras.kt:408` | `Stroke(2.5.dp.toPx())` | 保留 | 描边线宽（stroke width），属允许小数的几何量（线宽 / 圆角 / 分隔线一类） |
| `ui/screens/Onboarding.kt:296` | `horizontal = 4.5.dp`（分页圆点间距） | 保留 | `Onboarding.kt` 属线 B 所有权，未越界 |

### 3.3 不计入本清单的同名数字

- `ui/common/Glyphs.kt` 内 `7.6 / 5.6 / 2.8` 等为 24dp 视口内的矢量路径坐标（`Path` 数据），不是 Compose `dp` 布局值，不属于「写死屏幕坐标」。
- `*.sp` 行距 / 字号小数未纳入本清单（任务限定 `dp` 坐标）。

## 4. 所有权边界与遗留

### 4.1 本条线拥有并改动

`MainActivity.kt`、`ui/shell/AppShell.kt`、`ui/shell/TimerSheet.kt`、`ui/common/Hint.kt`，以及上述 6 个允许仅改 padding 的屏幕：`Dashboard.kt`、`TasksOverview.kt`、`SearchScreen.kt`、`SettingsScreen.kt`、`TaskDetail.kt`、`TaskListScreens.kt`、`ActivityExtras.kt`（仅年度概览屏顶部间距）。

### 4.2 未触碰（按硬边界）

- `ui/screens/ActivityScreen.kt`（线 C）：其 Header 仍保留 `Tok.screenPadTop` 46dp 占位，注释已写明待线 A insets 化后收口；外壳 status inset 已由本条线注入，Header 不会被真状态栏压住，46dp 残余间距由线 C 后续收口。
- `ui/screens/AddActivity.kt` / `Onboarding*.kt` / 分享 sheet（线 B）：顶部仍用 `Tok.screenPadTop`，本轮未改其布局结构。
- `ui/common/Glass.kt`、`ui/shell/BottomCluster.kt`（阶段 2 玻璃）。
- `core/State.kt`、`core/Tokens.kt`、构建文件、`tools/*`。

### 4.3 待后续补验

- 真机 / 模拟器截图：状态栏单行为系统真实时间 + WiFi + 电量，无叠字、无假图标；待 CI 出图流水线或接入设备后补拍。
- 线 B / 线 C 收口各自屏幕内残留的 `Tok.screenPadTop` 固定顶距。
- 阶段 2 收口 `BottomCluster.kt` 与 `Tokens.kt` 内的 `22.3 / 21.7` 小数几何值。

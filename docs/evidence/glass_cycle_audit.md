# 玻璃采样拓扑只读审计：进主界面即 RenderThread 栈溢出（prepareTreeImpl 512 帧自递归）

- 审计日期：2026-12-15；分支 `feat/glass-backdrop-diag`，HEAD `605ae7e`，工作树 clean。
- 边界：只读审计。未改任何 `app/src`、未跑 CI、未写 git。本文件是唯一新增产物。
- 崩溃签名（三轮同型，已由 `docs/evidence/nav-r2/static-crash-buffer.txt`、`nav-r1/auto/crash-buffer.txt` 复核）：
  `SIGSEGV SEGV_ACCERR`，`Cause: stack pointer is not in a rw map; likely due to stack overflow`；
  进程 `com.focus.app`，线程 `RenderThread`；backtrace 512 帧交替落在
  `libhwui.so RenderNode::prepareTreeImpl`（`+23` 入口 / `+12020` 子节点回调），0 帧 App 自身 `.so` 符号，无 Java 异常栈。
  auto（AGSL）、强制 static 三组同型；static 档摘掉了 BLUR/LENS 算子但仍崩（`docs/evidence/shots_nav_rewrite.md` §9.2/§9.4）。

---

## 1. 文字版拓扑树（谁在采样子树内、谁在外）

```
AppShell (AppShell.kt:107)
├─ CompositionLocalProvider(LocalContext, LocalBackdrop = backdrop)   AppShell.kt:169
│   └─ Box(fillMaxSize, bg)                                            AppShell.kt:170
│       │
│       ├─【内容层 · 被采样录制子树】                                   AppShell.kt:181-185
│       │   └─ Box(Modifier.layerBackdrop(backdrop))                    AppShell.kt:182
│       │       └─ Box(graphicsLayer { scaleX/scaleY = backdropScale })  AppShell.kt:174-177
│       │           └─ ScreenContentLayer                                AppShell.kt:178
│       │               └─ AnimatedContent(route) → 各屏幕 Column(verticalScroll)
│       │                   · DashboardScreen / TasksOverview / ActivityScreen /
│       │                     TaskListScreen / ActivityAddScreen / SettingsScreen /
│       │                     TaskDetail / YearOverview / SearchScreen / Onboarding …
│       │
│       └─【浮层兄弟子树 · 采样层之外】                                  AppShell.kt:187
│           └─ GlassOverlayLayer (Box fillMaxSize)                     AppShell.kt:333/340
│               ├─ StickyTopBar（吸顶顶栏背板 + 圆钮）                  AppShell.kt:344
│               ├─ BottomCluster（导航 pill / 选中片 / 计时胶囊 / 内圆钮 / 搜索圆钮） AppShell.kt:347
│               ├─ FocusFab（仅 Tasks 路由）                            AppShell.kt:360
│               ├─ TimerSheet（计时面板，timerOpen 时）                   AppShell.kt:368
│               ├─ ActivityAddSheet / ActivityShareSheet（actSheet）    AppShell.kt:372-373
│               ├─ TaskListPopups / DetailPopups / AddActivityPopups / SettingsPopups  AppShell.kt:380-383
│               └─ HintBar（提示行）                                     AppShell.kt:388
```

**结构结论（静态可定）**：
- 采样源只有一个：`AppShell.kt:167 rememberLayerBackdrop()`；录制挂载点 `AppShell.kt:182 Modifier.layerBackdrop(backdrop)`。
- 设计意图（`docs/evidence/glass_impl.md` §3）：录制内容层最终画面；浮层兄弟节点用 `drawBackdrop` 采样该画面；**内容层自身不应出现采样消费者**。
- 实际偏差：内容屏内仍挂了一批玻璃控件（见 §3 表内列），它们位于被录制的子树内，却回读同一个 backdrop —— 这是假设组 A 的直接结构性疑点。

---

## 2. `drawBackdrop` 调用点全表

### 2.1 直接 modifier 调用（全仓 1 处）

| file:line | 所在组件 | 父节点链 | 是否在被采样子树内 |
|---|---|---|---|
| `ui/common/Glass.kt:422` `Modifier.drawBackdrop(backdrop = source, …)` | `GlassSurface`（定义 `Glass.kt:393`；`source = LocalBackdrop.current` `Glass.kt:406`；守卫 `Glass.kt:421`） | 每个 `GlassSurface` 实例 → 其调用方 | 随调用方而定（见 2.2） |

> 说明：历史记录里的「25 调用点」指玻璃表面（`GlassSurface` 及其封装件）的实例化点；真正直接调 `drawBackdrop` 的 modifier 只有 `Glass.kt:422` 这一处。

### 2.2 玻璃表面实例化点（按挂载位置分类）

#### A. 落在被录制内容子树内（采样消费者在采样源自己的子树里）—— 13 处

| # | file:line | 封装件 / 表面 | 所在 Composable | 父链（自顶向下） |
|---|---|---|---|---|
| 1 | `ui/screens/Dashboard.kt:104` | `CircleBtn` → `Atoms.kt:137` GlassSurface | `DashboardScreen` | 内容 Box → Column(verticalScroll) → Row(SpaceBetween) → CircleBtn |
| 2 | `ui/screens/Dashboard.kt:108` | `SquareBtn` → `Atoms.kt:164` GlassSurface | `DashboardScreen` | 同上 Row → SquareBtn |
| 3 | `ui/screens/TasksOverview.kt:69` | `CircleBtn` → `Atoms.kt:137` | `TasksOverviewScreen` | 内容 Box → Column(verticalScroll) → Row(End) → CircleBtn |
| 4 | `ui/screens/ActivityScreen.kt:128` | `CircleBtn` → `Atoms.kt:137` | `ActivityTopBar`（ActivityScreen 固定前景 Header） | 内容 Box → Header Column → Row → CircleBtn |
| 5 | `ui/screens/ActivityScreen.kt:133` | `GlassSurface`（工具胶囊背板） | `ActivityTopBar` | 同上 Row → GlassSurface |
| 6 | `ui/screens/TaskListScreens.kt:77` | `CircleBtn` → `Atoms.kt:137` | `TaskListScreen` | 内容 Box → Column(verticalScroll) → Row → CircleBtn |
| 7 | `ui/screens/TaskListScreens.kt:82` | `CircleBtn` → `Atoms.kt:137` | `TaskListScreen` | 同上 Row → CircleBtn |
| 8 | `ui/screens/TaskListScreens.kt:86` | `CircleBtn` → `Atoms.kt:137` | `TaskListScreen` | 同上 Row → CircleBtn |
| 9 | `ui/screens/AddActivity.kt:152` | `CircleBtn` → `Atoms.kt:137` | `ActivityAddScreen` | 内容 Box → Column(verticalScroll) → Row → CircleBtn |
| 10 | `ui/screens/parts/AddActivityParts.kt:224` | `SaveCheckBtn` → GlassSurface | `SaveCheckBtn`，被 `ActivityAddScreen` 顶栏 Row 调用（`AddActivity.kt:160`） | 同 #9 Row → SaveCheckBtn |
| 11 | `ui/screens/SettingsScreen.kt:98` | `CircleBtn` → `Atoms.kt:137` | `SettingsScreen` | 内容 Box → Column(verticalScroll) → CircleBtn |
| 12 | `ui/screens/TaskDetail.kt:112` | `CircleBtn` → `Atoms.kt:137` | `TaskDetail` | 内容 Box → Column(verticalScroll) → Row → CircleBtn |
| 13 | `ui/screens/ActivityExtras.kt:353` | `CircleBtn` → `Atoms.kt:137` | `YearOverviewScreen` | 内容 Box → Column(verticalScroll) → Row → CircleBtn |

#### B. 落在浮层兄弟子树（采样层之外，符合设计）—— 16 处直接构造 + 封装件

| # | file:line | 封装件 / 表面 | 所在 Composable | 挂载链（外壳浮层） |
|---|---|---|---|---|
| 14 | `ui/shell/AppShell.kt:446` | `GlassSurface`（吸顶背板） | `StickyTopBar` | `GlassOverlayLayer` → Box → StickyTopBar |
| 15 | `ui/shell/BottomCluster.kt:165` | `GlassSurface`（导航 pill 背板） | `BottomCluster` | `GlassOverlayLayer` → BottomCluster → Row → Box |
| 16 | `ui/shell/BottomCluster.kt:172` → `ui/common/Glass.kt:507` | `GlassTabIndicator` → GlassSurface（选中片） | `BottomCluster` | 同上导航 pill Box |
| 17 | `ui/shell/BottomCluster.kt:215` | `GlassSurface`（计时胶囊背板） | `BottomCluster` | `GlassOverlayLayer` → BottomCluster → 胶囊 Box |
| 18 | `ui/shell/BottomCluster.kt:311` | `GlassSurface`（胶囊内模式圆钮） | `BottomCluster` | 胶囊内圆环 Box |
| 19 | `ui/shell/BottomCluster.kt:347` | `NavCircleBtn` → GlassSurface（搜索圆钮） | `NavCircleBtn` | 导航 Row 右缘 |
| 20 | `ui/shell/TimerSheet.kt:142` | `GlassSurface`（面板背板） | `TimerSheet` | `GlassOverlayLayer` → TimerSheet |
| 21 | `ui/shell/TimerSheet.kt:155` | `GlassSurface`（面板把手条） | `TimerSheet` | 面板 Column 内 |
| 22 | `ui/common/Hint.kt:75` | `GlassSurface`（提示胶囊） | `HintBar` | `GlassOverlayLayer` → HintBar |
| 23 | `ui/screens/TaskListScreens.kt:216` | `GlassSurface`（气泡底板） | `PopOverlay` ← `TaskListPopups` | `GlassOverlayLayer` → `TaskListPopups`（AppShell.kt:380） |
| 24 | `ui/screens/AddActivity.kt:282` | `GlassSurface`（类型菜单底板） | `AddActivityPopups` | `GlassOverlayLayer` → `AddActivityPopups`（AppShell.kt:382） |
| 25 | `ui/screens/AddActivity.kt:328` | `GlassSurface`（放弃更改胶囊底板） | `AddActivityPopups` | 同上 |
| 26 | `ui/screens/TaskSheets.kt:94` | `GlassSurface`（Sheet 底板）；`SheetIconBtn` `:120/:127` → `Atoms.kt:371` | `TaskSheet` ← Due/Alloc/DurSheet ← `DetailPopups` | `GlassOverlayLayer` → `DetailPopups`（AppShell.kt:381） |
| 27 | `ui/screens/ActivityExtras.kt:450` | `GlassSurface`（SheetScaffold 底板）；把手 `:459` | `SheetScaffold` ← ActivityAddSheet/ActivityShareSheet | `GlassOverlayLayer`（AppShell.kt:372-373） |
| 28 | `ui/screens/parts/SettingsParts.kt:64` | `GlassSurface`（SettingsSheet 底板） | `SettingsSheet` ← Session/ThemeSheet ← `SettingsPopups` | `GlassOverlayLayer`（AppShell.kt:383） |
| 29 | `ui/screens/parts/AddActivityParts.kt:157` | `GlassSurface`（TimeWheel 底板） | `TimeWheel` ← `AddActivityPopups` | `GlassOverlayLayer`（AppShell.kt:382） |

#### C. 共享封装件（归属随调用方）

| 封装件 | 内部 GlassSurface 行号 | 说明 |
|---|---|---|
| `CircleBtn` | `Atoms.kt:137` | 内容屏与浮层都在用；归属见 A/B 两表 |
| `SquareBtn` | `Atoms.kt:164` | 仅 Dashboard:108（A 表 #2） |
| `PillBtn` | `Atoms.kt:341` | 主按钮；当前调用方均不在玻璃链路内（`ActivityParts.kt:274/278` 另有同名私有 Plain 按钮，无 GlassSurface） |
| `SheetIconBtn` | `Atoms.kt:371` | 仅弹层 Sheet 头部（B 表 #26） |
| `FocusFab` | `Atoms.kt:440` | 仅 `AppShell.kt:360` 浮层 |

### 2.3 嵌套采样层核查（假设 A4）

- 全仓 `rememberLayerBackdrop()` 仅 `AppShell.kt:167` 一处；`Modifier.layerBackdrop(...)` 仅 `AppShell.kt:182` 一处；
  `LocalBackdrop` provide 仅 `AppShell.kt:169` 一处。
- **不存在第二个 backdrop 实例，也不存在子屏幕内自建采样层互相采样的情况。**

---

## 3. 假设组 A 核查：采样层自引用

### A1. 是否存在 `drawBackdrop` 节点落在被录制的那棵子树内？—— **是，13 处（§2.2 A 表）**

- 录制端：`AppShell.kt:182` `Box(Modifier.layerBackdrop(backdrop))` 包住 `ScreenContentLayer`（:178）。
- 消费端：`Glass.kt:406` 取 `LocalBackdrop.current`；`:421` 非空且未熔断即进 `:422 drawBackdrop`。
- 中间下发：`AppShell.kt:169` 把同一个 `backdrop` 经 `CompositionLocalProvider` 给了内容层与浮层两层。
- 典型「骑在内容上的浮动元素被放进内容层」：`ActivityScreen.kt:128/:133`（固定前景 Header 的圆钮 + 工具胶囊）、
  各屏顶栏 Row 的 `CircleBtn`/`SquareBtn`（Dashboard:104/108、TasksOverview:69、TaskListScreens:77/82/86、
  AddActivity:152、SettingsScreen:98、TaskDetail:112、YearOverview:353）。按原设计它们应与内容层做兄弟，实际落在录制子树内。

### A2. 库侧回链（exportedBackdrop）

- 库 `DrawBackdropNode` 构造签名含一个 `LayerBackdrop` 类型参数（反编译 AAR 字节码可见第 5 参；
  节点字段含 `layerBlock` / `recordBackdropBlock` / `drawBackdropLayer`）。
- 当前 `Glass.kt:422-447` 的 `drawBackdrop(...)` **没有传** `exportedBackdrop`；本工程也只有一个 backdrop 实例，
  不构成双源互采。此条列为待库源码核对项，静态阶段不能坐实。

---

## 4. 假设组 B 核查：Composable / Modifier 递归套娃

### B1. glass 容器里再套 glass 子项、层数随数据增长 —— **静态排除**

- 各列表行均为普通 `PressableRow` / `Card` / `StatCard`（`TaskListScreens.kt:254`、`Dashboard.kt:260/329`、
  `TasksOverview.kt:184` 等），行内不挂 `GlassSurface`。
- 唯一的玻璃套玻璃是弹层内的把手条：`ActivityExtras.kt:450 → :459`、`TimerSheet.kt:142 → :155`，
  固定两层，不随数据量增长。
- 未发现「一个 `GlassSurface` 内 `forEach` 渲染 N 个玻璃子卡」的结构。

### B2. 无界约束下的嵌套滚动 / 度量递归 —— **静态排除**

- 无 `LazyColumn` 套 `LazyColumn`；无 `verticalScroll` 套 `verticalScroll`；无 `nestedScroll` 自嵌套。
- 每个内容屏单一滚动容器（Dashboard:90、TasksOverview:59、ActivityScreen:86、TaskListScreens:69、
  AddActivity:144、SettingsScreen:92、TaskDetail:97、SearchScreen:71、ActivityExtras:346）。
- 弹层内 `LazyColumn`（TaskSheets:228、AddActivityParts:190）位于 overlay 宿主内，不与外层内容滚动容器嵌套。

### B3. 外层 graphicsLayer 变换包裹录制子树 + 内层 RenderEffect 叠加 —— **部分存在，证据弱**

- 外层变换：`AppShell.kt:174-177` 对内容录制层整体做 `scaleX/scaleY`；`AppShell.kt:266` 对出屏页做 translationX；
  `Interactions.kt:253`、`TimerSheet.kt:127`、`Interactions.kt:186`、`TasksOverview.kt:186` 均为纯位移动效层。
- App 代码内**没有**自有 `RenderEffect` / `renderEffect`（grep 无命中）；背景模糊 / 折射全部在库的 backdrop effect 内。
- 反证：static 档只保留 `COLOR_FILTER`（`Glass.kt:320-322`），三轮实验 static 仍同型崩溃；
  说明 BLUR / LENS 这两个效果算子不是触发点。外层单独一个 scale 变换不构成环。

### B4. 首屏玻璃实例数量级（几十个上百 → RenderNode 深度线性堆叠）—— **静态排除**

- 冷启 Dashboard 实测可见玻璃节点：内容侧 2（Dashboard:104、108）；浮层侧 BottomCluster 5
  （165 / 172 / 215 / 311 / 347）；`StickyTopBar` 初始 `alpha ≤ 0.01` 提前 return（AppShell.kt:422）；
  FocusFab 仅 Tasks 路由；TimerSheet/HintBar 隐藏。合计约 **7 个**。
- 全量页面浮层玻璃约 20 个。兄弟节点只增加 RenderNode 宽度，不增加树深；数量级不支撑 512 层。

---

## 5. Ranked 假设（按可能性排序）

### H1（最高）：采样子树内的玻璃消费节点回读同一录制层，hwui 层图自引用成环

**证据（file:line）**
- 录制端：`AppShell.kt:167` 建唯一 `LayerBackdrop`；`AppShell.kt:182` `layerBackdrop` 包住内容层；
  `AppShell.kt:169` 同一实例经 `LocalBackdrop` 下发整树。
- 消费端：`Glass.kt:406` 读源；`Glass.kt:421` 守卫；`Glass.kt:422` `drawBackdrop` 采样。
- 13 个消费节点位于录制子树内（§2.2 A 表 #1–#13），覆盖 Dashboard / Tasks / Activity / TaskList /
  AddActivity / Settings / Detail / YearOverview 八条路由。

**为什么会走到 512 帧**：录制层 `recordLayer` 录制其子树时，子节点的 `drawBackdrop` 回读同一个
`LayerBackdrop` 的画面；库 `DrawBackdropNode` 为消费节点自建内部层（字节码含 `layerBlock` /
`recordBackdropBlock` / `drawBackdropLayer`）。若该消费层在录制期反向挂回录制层，hwui
`prepareTreeImpl` 沿子节点链 A→B→A 交替递归，直到 RenderThread 栈守卫截断 —— 与 backtrace 中
`prepareTreeImpl+23` ↔ `+12020` 两帧交替、512 帧封顶的形态吻合。512 是栈保护截断位，不代表真实树深。

**如何证伪 / 证实**
1. 走现有摘除通道冷启：`--es glass_backdrop off`（`GlassConfig.backdropDisabled`，`Glass.kt:150/207/221`；
   旁路分支 `AppShell.kt:183-184`）。此模式下不建 backdrop、`LocalBackdrop` 为 null、不挂 `layerBackdrop`，
   玻璃走 `Glass.kt:448-450` 兜底白罩。
2. 若摘采样后不再崩 → 采样链坐实（H1 成立）；若仍在主界面同型栈溢出 → 排除 H1，转 H7/B 类方向。

**不确定点**：库 AAR 字节码中未发现直接操作 hwui `RenderNode` 子列表的调用；原生成环的确切回边
（录制层 ↔ 消费层 GraphicsLayer 的父子关系）在静态层面无法证实，需带符号栈的环境或库源码核对。

### H2（次）：库 `exportedBackdrop` 回链 / 嵌套采样链

**证据**：库 `DrawBackdropNode` 构造含 `LayerBackdrop` 形参；当前 `Glass.kt:422` 调用未传该参。
**为什么可能致环**：若库默认把消费层回写进源 backdrop，多层叠加时可能互相采样。
**现状反证**：全仓仅一个 backdrop 实例（§2.3），无双源互采条件。
**证伪**：核对库 2.0.2 源码 / 反编译 `DrawBackdropNode`，确认 `exportedBackdrop` 默认行为；本工程侧无需改动。

### H3（弱）：外层 scale 变换 + 内层逐玻璃效果层叠加，触发 API 34 hwui 递归路径

**证据**：`AppShell.kt:174-177` 外层 scale 包录制子树；库 blur/lens 在每个玻璃节点内部建层。
**反证**：static 档（仅 COLOR_FILTER）三轮仍崩；App 代码无自有 `RenderEffect`。
**证伪**：把 `glass_tier` 固定 static 且 `glass_backdrop` 开，与纯 static 对照（已做，仍崩，已削弱此条）。

### H4（已静态排除）：glass 容器递归套娃、层数随数据增长
见 §4-B1：列表行均为普通件；玻璃套玻璃仅固定两层的弹层把手。

### H5（已静态排除）：嵌套滚动 / 无界约束度量递归
见 §4-B2：无 Lazy/Lazy、无 scroll/scroll 嵌套。

### H6（已静态排除）：玻璃数量上百导致 RenderNode 深度线性堆叠
见 §4-B4：冷启约 7 个，全量约 20 个；兄弟节点不增树深。

### H7（兜底，低概率）：Compose 转场 / 状态动画在首帧复制出深层节点
`AnimatedContent` 双槽位同时组合（`AppShell.kt:207`）属正常机制；无证据表明其产生自引用。
仅当 H1 被摘除实验证伪后再考虑：在带符号栈环境抓 hwui 之上的 App 帧，定位具体 Composable。

---

## 6. 最小修法草案（未动代码；标注改动位置与预期影响面）

### 修法 1（推荐，破环 + 回归原设计）：`LocalBackdrop` 只下发给浮层兄弟，内容子树拿 null

**现状**
- `AppShell.kt:169` 一个 `CompositionLocalProvider` 同时包住内容 Box（:182）与浮层 Box（:187）；
  内容侧玻璃因此能读到采样源。

**改成的结构**
1. 根 Box（:170）之下：内容分支（`contentBox()` :173-180 / `layerBackdrop` :182）**不再**接收 `LocalBackdrop`；
2. 浮层分支：在 `GlassOverlayLayer` 根（`AppShell.kt:340` 的 `Box`）内层套
   `CompositionLocalProvider(LocalBackdrop provides backdrop)`；
3. 内容侧 13 个玻璃节点（§2.2 A 表）自动走 `Glass.kt:448-450` 兜底分支（低 alpha 白罩，不采样、不建效果层）；
   浮层 16 处保持真采样。

**为什么能破环**：被录制子树内不再存在任何回读 backdrop 的节点，自引用边被切断；录制层只录内容，浮层只采样录制结果，
与 `docs/evidence/glass_impl.md` §3 的设计意图一致。

**改动行号 / 影响面**
- 结构调整集中在 `AppShell.kt:169-187`（provider 拆分 + 浮层根内补 provider）；`Glass.kt` 无需改。
- 视觉降级：内容屏顶栏圆钮 / 工具胶囊失去背景模糊与折射（退化为白罩）；布局、尺寸、手势、浮层玻璃均不变。
- 回归风险：低；纯 CompositionLocal 归属调整，不碰状态与导航。

### 修法 2（临时止血 / 判别实验，不是修复）：复用现有 `backdropDisabled` 旁路

- 代码已具备：`AppShell.kt:166-167` 开关读取、`:181-185` else 旁路；`Glass.kt:421` 守卫。
- CI / 真机 A/B 直接 `--es glass_backdrop off` 冷启即可判别采样链是否为触发点；此路径不解决视觉，只用于定位。

### 备选（若 H1 坐实且要求保留内容侧玻璃）
把内容屏内固定前景的骑层控件（`ActivityScreen` Header、各屏顶栏 Row）逐个迁到 `GlassOverlayLayer`，
作为内容 Box 的兄弟节点挂载。改动面逐屏较大，属于第二阶段重构，不在本轮只读审计范围内。

---

## 7. 静态推断 vs 需 CI / 真机验证

### 静态已经可以确定
- 采样源 / 录制挂载 / 下发链路的位置与归属（§1、§2.3）。
- 13 个玻璃消费节点在录制子树内、16 处在浮层子树（§2.2 表）。
- 不存在第二个 `layerBackdrop` / 嵌套采样层（§2.3）。
- 不存在 glass 列表套娃、不存在滚动容器嵌套、App 代码无自有 RenderEffect（§4-B1/B2/B3）。
- 冷启玻璃节点数量级约 7，不支撑「数量堆出 512 层」（§4-B4）。

### 必须 CI / 带符号栈环境验证
1. **`glass_backdrop=off` A/B**：摘除采样链后是否止崩。这是当前区分 H1 与 H7 的关键实验（现有开关已具备，未跑过该对照）。
2. **库内部层关系**：`DrawBackdropNode` 的内部 GraphicsLayer / `recordBackdropBlock` 是否在录制期回挂录制层；
   需库 2.0.2 源码或反编译核对（本机无 javap / 反编译器，网络源不可达）。
3. 若摘除采样后仍崩：在带符号栈环境抓 `prepareTreeImpl` 之上的 App 帧，定位具体 Composable / Modifier，
   再按 H7 方向查转场与动画层。
4. static 档结论边界：`shots_nav_rewrite.md` §9.4 已记录 —— static 只摘掉 BLUR/LENS，未摘录制/采样，
   「static 仍崩」不能用来排除 backdrop 环。

### 记录为设计意图、不判 bug 的写法
- 浮层玻璃（BottomCluster / TimerSheet / StickyTopBar / HintBar / 各 Popup Sheet）挂在 overlay 兄弟子树，
  是原设计要求的正确位置。
- 弹层底板包把手玻璃（`ActivityExtras.kt:450→459`、`TimerSheet.kt:142→155`）是固定两层的视觉设计，
  不是递归套娃。

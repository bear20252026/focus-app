# B 线 · 操控质感六项 — 交付报告（任务 4）

工程：`FocusApp`（Kotlin + Compose，BOM 2026.12.00 / foundation 1.13.1），`main` 分支。
复用件集中在新建 `app/src/main/java/com/focus/app/ui/common/Interactions.kt`（`core/` 归另一条线在拆，本轮未改 `core/`；动效常量先落 ui 内 `UiMotion`，注释标注“待并入 Motion”）。

> 本机无 KVM / adb 无设备：真机截图、帧率、触觉实测本机出不了，下文逐项标注；`tools/shots.sh` 仅追加了可选动效帧序列采样（`B_MOTION_SAMPLE=1` 启用）。

---

## 0. 验收门禁结果（本轮最终态）

| 门禁 | 结果 |
|---|---|
| `:app:assembleDebug` | **BUILD SUCCESSFUL**（EXIT=0） |
| `:app:testDebugUnitTest` | **65 tests / 0 failures / 0 errors / 0 skipped**（含 `PersistenceTest` 4、`MigrationPersistenceTest` 13，本快照全绿；未复现对方 WIP 的 2 个失败） |
| `path_lint.py` | **checked=57 bad=0**，PASS |
| `icon_gate.py` | **41/41 PASS，0 FAIL** |
| `color_gate.py` | **11 PASS**（danger + 12 主题色为 N/A 未渲染，不计 FAIL） |

---

## 1. 六项逐项：改动前 → 改动后 + spring 参数 + 文件:行

### B1. 推入转场 + 左缘跟手返回

**改动前**：`ScreenContentLayer` 用 `key(route)` 直出，路由切换无推入动画；返回仅靠 `BackHandler`，无左缘手势跟手。

**改动后**（`ui/shell/AppShell.kt`）：
- **双页推入**：`AnimatedContent(targetState = route)`，推入（`st.prevRoute != null`）时新页 `slideInHorizontally` 从屏宽滑入、旧页 `slideOutHorizontally` 滑到 `-widthPx/4`（即 -25%）；弹簧 `spring(dampingRatio = 0.92f, stiffness = 360f)`。
  - spring 常量：`UiMotion.pushDampingRatio = 0.92f`、`UiMotion.pushStiffness = 360f`（`Interactions.kt:48-49`）。
  - 实现：`AppShell.kt:179-182`（`pushSpec`）、`AppShell.kt:191-212`（`transitionSpec`）。
- **左缘侧滑返回**：左缘 `24dp` 起手区（`UiMotion.edgeZone = 24.dp`，`Interactions.kt:51`），`detectHorizontalDragGestures` 起手坐标 `start.x <= edgePx` 才生效；水平位移 `1:1` 跟手（`offsetX` 实时 `snapTo`，不等松手）；松手按**位移阈值**判定：`dragX > 屏宽 × 30%`（`UiMotion.closeWidthFraction = 0.30f`）即 `st.pop()`，未达阈值 `spring` 回弹到 0。
  - 回弹弹簧复用 `pushSpec`（0.92/360）；取消（`onDragCancel`）同样回弹，不卡住、不直接关闭。
  - 实现：`AppShell.kt:249-279`。
- **已知缺口（如实标注）**：
  - 速度阈值 `800dp/s` **未实现**：本版本 `detectHorizontalDragGestures` 的 `onDragEnd` 无速度形参（`onDragStart:(Offset)->Unit`、`onDragEnd:()->Unit`、`onDragCancel:()->Unit`，drag 回调 `(PointerInputChange, Float)->Unit`），拿不到速度；现仅位移 >30% 判定。`UiMotion.closeVelocityDp = 800f` 已留常量待手势 API 可取速度后接入。
  - 旧页「叠暗幕 alpha 0 → 0.08」**未接线**：AnimatedContent 两层难以定向给旧页叠遮罩；现旧页仅平移到 -25%，未叠 0.08 暗幕。
  - `ActivityScreen.kt` / `ActivityParts.kt` 无自有转场，路由转场统一在 `AppShell`，无需再统一。

### B2. 气泡从锚点弹性展开

**改动前**：各弹层用零散 `AnimatedVisibility` / fade / scale，锚点与回弹不一致。

**改动后**（`ui/common/Interactions.kt` `BubbleOverlay`）：
- `TransformOrigin(1f, 0f)`（右上锚点）；入场 `scale 0.6 → 1f` + `alpha 0 → 1`；弹簧 `spring(dampingRatio = 0.78f, stiffness = 420f)`。
  - 常量：`UiMotion.bubbleDampingRatio = 0.78f`、`bubbleStiffness = 420f`、`bubbleFromScale = 0.6f`（`Interactions.kt:58-61`）。
- **关闭反向缩回锚点**：`exit = fadeOut(spring) + scaleOut(targetScale = 0.6f, spring)`，是缩回锚点而非直接淡出。
- 实现：`Interactions.kt:135-185`。
- **四类菜单接线**：
  - 任务子页排序 / 清空确认 / 恢复·彻底删除：`TaskListScreens.kt` `PopOverlay` 包 `BubbleOverlay`，锚点 `TopEnd`（`TaskListScreens.kt:209-223`）；三个浮层 `visible=` 常驻以保住退出缩回动画（`141-194`）。
  - 添加活动类型菜单：`AddActivity.kt:276-299`，锚点 `TopEnd`；起止时间滚轮：`AddActivity.kt:302-315`，锚点 `TopCenter`。
  - 删除确认 / 恢复·彻底删除：同 `TaskListScreens.kt:147-194`。
  - 任务详情弹层 / 设置会话·主题：按原型视觉走**底部 sheet**（B3 `BottomSheetHost`），不是气泡；未套 `BubbleOverlay`。

### B3. Sheet 跟手 + fling 关闭 + 回弹

**改动前**：部分面板拖动后 `dragY = 0` 硬跳归零；无跟手、无回弹弹簧、无下层微缩。

**改动后**：
- 共用宿主 `BottomSheetHost`（`Interactions.kt:200-277`）：
  - 竖直拖动 `1:1` 跟手（`offsetY` 实时 `snapTo`，不等松手）；
  - 松手判定：位移 > 面板高度 `40%`（`UiMotion.sheetCloseHeightFraction = 0.40f`）即关闭；未达阈值 `spring` 回弹到 0（`sheetReboundDamping = 0.85f / stiffness = 320f`），**禁止 `dragY = 0` 硬跳**；`onDragCancel` 同样回弹；
  - 打开期间下层整体 `1.0 → 0.96`（`UiMotion.backdropScaleClosed = 0.96f`），关闭反向；
  - 常量：`Interactions.kt:64-70`。
- **接线**：
  - 任务 sheet（到期日 / 时段分配 / 时长）：`TaskSheets.kt:85`（`TaskSheet` → `BottomSheetHost`，三张详情 sheet 间接受益）。
  - 设置会话 / 主题 sheet：`SettingsScreen.kt:326`。
  - 分享 sheet：`ActivityExtras.kt:668`。
  - 计时面板 `TimerSheet.kt`：全屏面板自管 `Animatable offsetY`，40% 高度关闭、弹簧回弹（`0.85/320`），替代原硬 `dragY=0f`（`TimerSheet.kt:83-129`）。
- **已知缺口（如实标注）**：
  - 速度阈值 `1200dp/s` **未实现**：同 B1，`detectVerticalDragGestures` 的 `onDragEnd` 无速度形参；现仅位移 >40% 高度判定。`UiMotion.sheetCloseVelocityDp = 1200f` 已留常量。
  - `TimerSheet` 为全屏面板 + 遮罩，**未对下层做 0.96 微缩**（浮层架构下够不到下层 `graphicsLayer`）；`BottomSheetHost` 三 sheet 已做下层微缩。
  - 添加活动类型菜单 / 时间滚轮属 B2 气泡，非可拖拽 sheet。

### B4. Tab 液态滑块

**改动前**：选中片位移走 tween / 线性，无横向拉伸，展开↔合并态几何走默认线性插值。

**改动后**：
- 选中片位置弹簧滑动：`morphAnim` 从 tween 改 `spring(dampingRatio = 0.76f, stiffness = 350f)`；`UiMotion.tabDampingRatio = 0.76f`、`tabStiffness = 350f`（`Interactions.kt:73-74`）。
  - 实现：`BottomCluster.kt:97-110`（`morphAnim` 弹簧）。
- **液态横向拉伸**：指示器宽度在行程中段 `sin(π·morph)` 峰值放大 ×1.14（液态带 1.08~1.15），落位前轻微回弹 -0.05；位置在旧/新槽位间按 `Motion.morph` 插值。
  - 实现：`Glass.kt:459-464`（`stretch = sin(PI·morph)·0.14f`，`rebound` -0.05）；指示片视觉 `GlassTabIndicator` `Glass.kt:438-479`。
- **展开 ↔ 合并态几何弹簧**：`capStart/capEnd/capBottom/capHeight/padH/padV/iconSize/innerSize/playSize` 由 `animateDpAsState` 改 `compactSpring`（0.76/350），不用默认线性 tween（`BottomCluster.kt:113-128`）。
- **边界遵守**：仅在指示器加动效插值，未改 `GlassRole` / blur / lens / 色散 / 白罩参数（`Glass.kt` 档位参数档属 A 线，B 线未动）。

### B5. 触觉 + 滚轮吸附

集中出口 `Haptics` / `rememberHaptics()`（`Interactions.kt:91-107`）。
- **类型映射（不伪造常量）**：Compose `HapticFeedbackType` 仅 `LongPress` / `TextHandleMove`，无 `CLOCK_TICK` / `CONTEXT_CLICK`：
  - `tick()`（设计语义 CLOCK_TICK）→ `TextHandleMove`（可用枚举中最轻、最接近连续触点反馈）；
  - `click()`（设计语义 CONTEXT_CLICK）→ `LongPress`（最接近 impact / 确认点击）。
- **滚轮吸附**：`rememberSnapFlingBehavior(lazyListState)`，每格对齐。
  - `AddActivity.kt:485`（时间滚轮 `WheelColumn`）；`TaskSheets.kt:228`（分钟 `WheelPicker`）。

### B6. 数字 `tnum` + 图标线宽统一

**tnum（集中函数）**：
- 集中样式 `tnumStyle: TextStyle = TextStyle(fontFamily = NotoSc, fontFeatureSettings = "tnum")`，定义于 `Interactions.kt:117-120`；各屏 `style = tnumStyle` 复用，未在 20 处各写一遍。
- 调用清单见 §3。

**图标线宽**：见 §4。

---

## 2. 触觉清单（文件:行 / 触发场景 / HapticFeedbackType 映射）

| # | 文件:行 | 触发场景 | 设计语义 | 实际调用 / 原生类型 |
|---|---|---|---|---|
| 1 | `ui/shell/TimerSheet.kt:245` | 播放 / 暂停（全屏计时面板主钮） | CONTEXT_CLICK | `haptics.click()` → `LongPress` |
| 2 | `ui/shell/BottomCluster.kt:260` | 播放 / 暂停（底栏计时胶囊） | CONTEXT_CLICK | `haptics.click()` → `LongPress` |
| 3 | `ui/screens/TaskListScreens.kt:261` | 勾选任务（圆形勾选钮） | CONTEXT_CLICK | `rowHaptics.click()` → `LongPress` |
| 4 | `ui/common/Atoms.kt:425` | FAB 主操作（`FocusFab`） | CONTEXT_CLICK | `fabHaptics.click()` → `LongPress` |
| 5 | `ui/shell/BottomCluster.kt:391` | 切底部 tab（NavItem） | CLOCK_TICK | `navHaptics.tick()` → `TextHandleMove` |
| 6 | `ui/screens/AddActivity.kt:479` | 时间滚轮每格（`WheelColumn`） | CLOCK_TICK | `wheelHaptics.tick()` → `TextHandleMove` |
| 7 | `ui/screens/TaskSheets.kt:175` | 分段控件（详情「时段分配」分段；共享组件亦被 `SearchScreen:75` 复用） | CLOCK_TICK | `segHaptics.tick()` → `TextHandleMove` |
| 8 | `ui/screens/TaskSheets.kt:211` | 分钟滚轮每格（`WheelPicker`） | CLOCK_TICK | `wheelHaptics.tick()` → `TextHandleMove` |
| 9 | `ui/screens/SettingsScreen.kt:263` | 语言分段选择 | CLOCK_TICK | `segHaptics.tick()` → `TextHandleMove` |
| 10 | `ui/screens/SettingsScreen.kt:399` | 周起始日选择 | CLOCK_TICK | `dayHaptics.tick()` → `TextHandleMove` |
| 11 | `ui/screens/SettingsScreen.kt:470` | 主题色板选择 | CLOCK_TICK | `swatchHaptics.tick()` → `TextHandleMove` |

- 全仓 `HapticFeedback` 调用数：**11 处**（`click` 4 + `tick` 7），逐处可指，见上表。
- **未挂载 / 缺口**：
  - **切日期 tick**：`ActivityParts.kt` `WeekStrip`（`86-110`）当前为纯展示条，无 `onClick` / 日期选择交互（无 `setSelectedDate` 类 API），挂不了日期切换 tick；待原型落地日期选择后补。
  - 触觉为平台反馈，本机无设备未实测；映射关系见上。

---

## 3. `tnum` 清单

**集中函数**：`ui/common/Interactions.kt:117-120`（`internal val tnumStyle`，`fontFeatureSettings = "tnum"`）。

**调用文件（9 个屏幕/壳文件）+ 覆盖位置**：

| 文件 | 覆盖数字位置（行号） |
|---|---|
| `ui/shell/TimerSheet.kt:205` | 计时倒计时 `LocaleHelper.clock(timerLeftSec)` |
| `ui/shell/BottomCluster.kt:233` | 底栏胶囊计时 `LocaleHelper.clock(timerLeftSec)` |
| `ui/screens/ActivityScreen.kt:182,228,256` | 周汇总时长行、纵轴刻度 `goal-i`、任务活动汇总行 |
| `ui/screens/Dashboard.kt:275,308` | 当日时段数、统计格数值 |
| `ui/screens/ActivityParts.kt:106,134,169,215,217` | 日号、今日计数、汇总统计值、时间范围 `clockMin`、时段时长 |
| `ui/screens/ActivityExtras.kt:279,327,381,397,614,635,649` | 进度卡时段数、月报统计行、分享卡两列、年度概览活跃天数 / 时段数 / 时长 |
| `ui/screens/AddActivity.kt:190,388,403,407,422,436,491` | 分钟数、时间胶囊 `clockText`、时间轴小时刻度、条目标签、滚轮 `%02d` |
| `ui/screens/TaskSheets.kt:238,378,498` | 滚轮数字、日历日号、分钟文案 |
| `ui/screens/NewTask.kt:161` | 新建任务统计格数值 |

**grep 复核**：`tnumStyle` 引用 **40 处**（不含定义处）；覆盖 10 个文件（含定义文件 `Interactions.kt`）。
- 未走 `TextStyle` 的路径：分享卡 `Canvas.drawText(...count...)`（`ActivityExtras.kt:508/510`）Canvas 文本不接 `TextStyle`，tnum 不适用，已标注。

---

## 4. 图标线宽审计

**渲染链路**：`Ico.*` → `Glyph`（`Glyphs.kt:65-77`）→ `painterResource` 加载 `res/drawable/ic_*.xml`；线宽在 XML `strokeWidth`。`Icons.kt` 仅做资源映射，无 Kotlin 侧 `Stroke(...)` 线宽。`Glyphs.parts`（`Part.Stroke`）是“改造前对照基准”，**不参与渲染**。

**全量描边图标（25 个）**：`strokeLineCap = round`、`strokeLineJoin = round`，无缺线宽、无缺 cap/join。

**非 2.0dp 线宽清单（14 个）— 与原型 `../focus-app.html` SVG 逐一比对，全部一致，故保持不改**：

| XML | XML 线宽 | 原型 SVG 线宽 | 说明 |
|---|---|---|---|
| `ic_book_fx.xml` | 1.1 | 1.1 | 书本白色细节细线（固定白层） |
| `ic_tasks_fx.xml` | 1.6 | 1.6 | 任务白对勾细节（固定白层） |
| `ic_tray.xml` | 1.7 | 1.7 | 托盘描边 |
| `ic_tasks.xml` | 1.8 | 1.8 | 任务横线 |
| `ic_sun.xml` | 1.8 | 1.8 | 太阳光芒 |
| `ic_cal_dots.xml` | 1.9 | 1.9 | 日历点阵框 |
| `ic_clock.xml` | 2.2 | 2.2 | 时钟 |
| `ic_search.xml` | 2.2 | 2.2 | 搜索 |
| `ic_check_circle.xml` | 2.4 | 2.4 | 勾选圈 |
| `ic_next.xml` | 2.4 | 2.4 | 右箭头 |
| `ic_plus.xml` | 2.4 | 2.4 | 加号 |
| `ic_prev.xml` | 2.4 | 2.4 | 左箭头 |
| `ic_x.xml` | 2.4 | 2.4 | 关闭 X |
| `ic_check.xml` | 3.0 | 3.0 | 对勾 |

**基线 2.0dp**：`alarm / calendar / hourglass / lock / mic / realtime / share / sort / speaker / trash / x_circle`（11 个描边图标线宽 2.0，round/round）。

**未压平到 2.0 的原因**：原型 SVG 自身线宽本就不一（1.1/1.6/1.7/1.8/1.9/2/2.2/2.4/3），`icon_gate` 以原型渲染图为基准比对墨迹面积比 / 错配率；把线宽一律压到 2.0 会与原型失配、有打破 41/41 的风险。复核后 `icon_gate` 仍 **41/41 PASS**。
- 填充型图标（无 `strokeWidth`，靠 `fillColor`/固定色）：`access / bars / bell / book / bulb / cloud / coffee / dots / grid / heart / home / inbox / lamp / pause / pie / play / star / trash_fill / user` 等，无线宽概念，不在描边统一范围。
- 分享卡装饰徽章内联 Canvas（`ActivityExtras.kt:415` 绿色上折 2.5dp、`431` 双折 2.0dp）不在 41 图标网格内、不经 `icon_gate`，未改。

---

## 5. 采样脚本（`tools/shots.sh`，仅追加）

未删 A 线已有采样函数；文件末尾追加可选 B 线动效帧序列，`B_MOTION_SAMPLE=1` 启用：
- `capture_push_sequence()`：仪表板 → 设置，录屏每 8 帧抽 1，核验推入新页滑入 / 旧页 -25%。
- `capture_sheet_drag()`：活动 → 分享 sheet，跟手下拉帧序列，核验 1:1 跟手与回弹。
- 无设备时 `screenrecord` 无产出，记 `mark_unreachable`，不编帧率 / 截图。

---

## 6. 未决 / 本机不可出项（如实标注）

1. **速度阈值（已实现，复审回执见 §7）**：B1 800dp/s、B3 1200dp/s，改用 `draggable` + `onDragStopped(velocity)` 取速度。
2. **旧页 0.08 暗幕（已接线，§7）**：遮罩挂旧页槽位层，不挂全局。
3. **TimerSheet 下层 0.96 微缩（已接线，§7）**：`ScreenContentLayer` 按 `st.timerOpen` 驱动。
4. **真机图 / 帧率 / 触觉实测**：本机无 KVM、adb 无设备，出不了；`gfxinfo` / 帧序列留 CI 实测。
5. 对方在途：`core/`（State / org.json / 前台服务）本轮未改；本快照 `PersistenceTest` 4 + `MigrationPersistenceTest` 13 全绿，未复现 WIP 失败。

---

## 7. 复审补做回执（四项缺口 + spec_lint 清理）

### 7.1 速度阈值：取值 API 与判定表达式

不再用 `detectHorizontal/VerticalDragGestures`（其 `onDragEnd` 无速度形参），改用 foundation `draggable`：
`Modifier.draggable(state = rememberDraggableState { delta -> … }, orientation = Orientation.XXX, onDragStopped = { velocityPx -> … })`。
`onDragStopped` 的 `velocity: Float` 单位为 **px/s**；换算 dp/s：

```
val velocityDp = velocityPx / density.density   // density.density = px/dp
// B1 关闭：velocityDp > UiMotion.closeVelocityDp（800dp/s）
// B3 关闭：velocityDp > UiMotion.sheetCloseVelocityDp（1200dp/s）
```

关闭判定（位移 / 速度或逻辑，任一命中即关）：
- B1 左缘返回（`ui/shell/AppShell.kt` `ScreenContentLayer` 左缘手势盒）：`far = dragX.value > widthPx * UiMotion.closeWidthFraction`；`fast = velocityDp > UiMotion.closeVelocityDp`；`if (far || fast) st.pop() else spring 回弹`。
- B3 Sheet（`ui/common/Interactions.kt` `BottomSheetHost`；`ui/shell/TimerSheet.kt` 面板拖拽）：`farEnough = offsetY.value > panelHeightPx * UiMotion.sheetCloseHeightFraction`；`fastEnough = velocityDp > UiMotion.sheetCloseVelocityDp`；`if (farEnough || fastEnough) onClose()/closeTimer() else spring 回弹`。

### 7.2 旧页 0.08 暗幕：接线位置

- 文件：`ui/shell/AppShell.kt`，`AnimatedContent` 内容 lambda 内每个槽位层。
- 判定：`val isOutgoing = current != st.route`（本槽位状态 ≠ 当前路由 / 转场目标态）。
- 透明度：`animateFloatAsState(targetValue = if (isOutgoing) 0.08f else 0f, spring(0.92f, 360f), label="oldPageScrim")`。
- 遮罩：旧页内容 Box 之上再铺 `Box(Modifier.fillMaxSize().background(ScrimDark.copy(alpha = scrimAlpha)))`；挂在旧页槽位层，**不挂全局**，新页层不压暗。基底色 `ScrimDark = Color(0xFF000000)` 集中在 `ui/common/Atoms.kt`。

### 7.3 TimerSheet 下层 0.96 微缩：接线位置

- 文件：`ui/shell/AppShell.kt` `AppShell()` 根 Box。
- `val backdropScale by animateFloatAsState(targetValue = if (st.timerOpen) UiMotion.backdropScaleClosed else 1f, spring(…), label="contentBackdropScale")`。
- `ScreenContentLayer` 外包一层 `Box(Modifier.graphicsLayer { scaleX = backdropScale; scaleY = backdropScale })`；纯视觉层，未改架构。浮层（底栏 / FAB / 计时面板本体）不在该缩放盒内。

### 7.4 WeekStrip 死控件：改为可点选

- 文件：`ui/screens/ActivityParts.kt` `WeekStrip`（`:85` 起）。
- 结构：七格 `Column(Modifier.weight(1f).clickable { selectedMs = dayMs; haptics.tick() })`；点击挂 **CLOCK_TICK 触觉**（`haptics.tick()` → TextHandleMove，既有映射未改）。
- 选中视觉：`isSelected = dayMs == selectedMs`；选中格背景 `palette.accent` 实心圆、文字 `palette.onAccent`；蓝色实心圆跟随选中日，不再固定在今天。
- 未来日期：不禁用、可点；过去日 `Tok.faint`、未来日 `Tok.muted` 配色沿用既有约定。
- **状态边界（如实注明）**：选中日期尚未进 `AppState`；`selectedMs` 为局部 `remember { mutableStateOf(base.ms) }` 内存态，切换只在当前屏生效，**跨屏 / 重启不保持**，也尚未联动到当日明细汇总。
- 结构说明（无真机出图，本机无 adb/KVM）：横向 `Row` + 7 等分 `weight(1f)`；每格上行星期缩写、下行 38dp 圆形容器；选中态由 `selectedMs` 等值比较驱动高亮。

### 7.5 spec_lint 清理结果

基线 **53 FAIL → 本轮 50 FAIL**（退出码仍 1，闸门未清零）。

**已处理 / 已豁免**：
- 颜色集中定义点误判：`ui/common/Atoms.kt`（`HairShadow` 及新增 `ScrimDark/BubbleScrim/SheetShadow/NavInactive`）加入 `spec_lint.py` `COLOR_ALLOWED`；该文件即 §3.2 集中定义点，未把定义搬走。
- `Interactions.kt` 两处 scrim `Color(0x29121418)` 改用集中常量 `BubbleScrim`。

**Remaining 50 FAIL 逐条归类与理由**：

| 规则 | 数量 | 条目 | 处理 / 理由 |
| --- | --- | --- | --- |
| 【3 写死颜色】 | 8 | SettingsScreen.kt:336/337；TaskSheets.kt:98/99、168/169；BottomCluster.kt:381/412 | 待把 `0xFF0A0E16` 阴影色、`0xFF6B7280` 导航灰迁到 Atoms 集中常量 `SheetShadow/NavInactive`；本轮预算未覆盖，属待办。168/169 应改用既有 `hair(0.1f)`。 |
| 【5 写死动效】 | 11 | Glass.kt:275/284；Interactions.kt:132(KDoc 注释误匹配)；AddActivity.kt:320/320/321；AppShell.kt:94/96/98/100 | Glass.kt 属冻结参数边界不动；Interactions.kt:132 为 KDoc 注释文字被正则误匹配（需在规则内豁免注释行）；AppShell 四个 CubicBezierEasing 为 Shell 基线常量，core/Motion 禁改无法上收；AddActivity 放弃胶囊 tween 时长待并 Motion 令牌。 |
| 【15 中文泄漏】 | 20 | core/ActivityRepository.kt:72；core/CrashLog.kt:59/60/61/65；core/Json.kt:85/113/130/133/151/172/184/193/217/219；core/TaskRepository.kt:80/117；TaskDetail.kt:246；TaskSheets.kt:398 | core/ 属 C 线在途，本轮禁碰；ui 侧两处待移字符串资源。 |
| 【16 文案字面量直出】 | 2 | core/CrashLog.kt:63；ActivityExtras.kt:122 | core 不可碰；ActivityExtras.kt:122 待移 res。 |
| 【20 letterSpacing 收口】 | 11 | ActivityExtras.kt:584；Dashboard.kt:116/169/175/266/304；TaskDetail.kt:120；TasksOverview.kt:77/202；AppShell.kt:461；BottomCluster.kt:236 | Text 上直接传 `letterSpacing=`，待删参数或改走 `Type.letterSpacing(st.lang)`；本轮预算未覆盖。 |

**门禁回归**：`assembleDebug` BUILD SUCCESSFUL；`testDebugUnitTest` 全绿；`path_lint` 57/0；`icon_gate` 41/41；`color_gate` 11 PASS。

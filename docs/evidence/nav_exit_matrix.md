# R17 滑动退出审计与补齐（fix/r17-nav-exit）

分支：`fix/r17-nav-exit`（基线 main `15b3275`）。范围：`ui/shell/**`、`ui/common/Interactions.kt`、
`ui/screens/**`、`app/src/test/**`、`docs/evidence/*`；未碰 `Hint.kt`、`ActivityScreen.kt` 分段控件、
`BottomCluster.kt`、`Onboarding.kt`、`res/mipmap*`、`AndroidManifest.xml`。

## 1. 路由 × 4 退出方式矩阵（现状 → 修后）

图例：✅ 有且正常；⚠️ 坏（说明）；➖ 不适用（整页非 sheet，无遮罩 / 下滑语义）。

### 1.1 整页路由

| 路由 | 返回键（现状） | 左缘拖拽（现状） | 下滑 | 点遮罩 | 修后返回键 | 修后左缘 |
| --- | --- | --- | --- | --- | --- | --- |
| Onboarding | 无拦截（根页，放行系统退出，正确） | 无（`canGoBack=false` 门控） | ➖ | ➖ | 不变（根页放行） | 不变 |
| Dashboard / Tasks / Activity（tab 根） | 无拦截（正确） | 无（门控） | ➖ | ➖ | 不变 | 不变 |
| TaskList(kind) | ✅ `AppShell.kt` BackHandler → `st.pop()` | ✅ 左缘 24dp 起手跟手 → 阈值提交 | ➖ | ➖ | ✅ 不变（浮层优先链见下） | ✅ 判定改用纯函数 |
| Detail(id, isNew) | ✅ `st.pop()` | ✅ 同上 | ➖ | ➖ | ✅ | ✅ |
| Settings | ✅ `st.pop()` | ✅ | ➖ | ➖ | ✅ | ✅ |
| Search | ✅ `st.pop()` | ✅ | ➖ | ➖ | ✅ | ✅ |
| YearOverview | ✅ `st.pop()` | ✅ | ➖ | ➖ | ✅ | ✅ |
| ActivityAdd | ⚠️ 脏稿时返回键直接弹栈，绕过「放弃更改」确认（与页内 X 钮行为不一致） | ✅ | ➖ | ➖ | ✅ 脏稿先弹丢弃确认，干净才弹栈 | ✅ |
| ActivityShare（route 分支） | ✅ `st.pop()` | ✅ | ➖ | ➖ | ✅ | ✅ |

### 1.2 浮层 / sheet / 气泡

| 浮层 | 返回键（现状） | 下滑关闭（现状） | 点遮罩（现状） | 左缘 | 修后返回键 |
| --- | --- | --- | --- | --- | --- |
| TimerSheet（计时全屏） | ✅ BackHandler `timerOpen` 分支 → `closeTimer()` | ✅ 竖直跟手 + fling/位移阈值，`TimerSheet.kt` | ✅ 遮罩 `detectTapGestures { closeTimer() }` | ➖ | ✅ 不变 |
| ActivityAddSheet（`ActSheet.ADD`） | ✅ BackHandler `actSheet` 分支 → `closeActSheet()` | ✅ `BottomSheetHost` 跟手 + fling | ✅ Host 遮罩点按 | ➖ | ✅ 不变 |
| ActivityShareSheet（`ActSheet.SHARE`） | ✅ 同上 | ✅ 同上 | ✅ 同上 | ➖ | ✅ 不变 |
| Detail 到期日 / 时段 / 时长 sheet（`DueSheet`/`AllocSheet`/`DurSheet`） | ⚠️ 坏：BackHandler 直接弹页面，sheet 未先关；残留态靠 `bridge.reset()` 路由切换时清 | ✅ `BottomSheetHost` | ✅ Host 遮罩 | ➖ | ✅ 先收 `detailSub` 再弹栈 |
| Settings 时段 / 主题 sheet（`SessionSheet`/`ThemeSheet`） | ⚠️ 坏：同上，直接弹页面 | ✅ `BottomSheetHost` | ✅ Host 遮罩 | ➖ | ✅ 先收 `setSheet` 再弹栈 |
| TaskList 排序气泡 | ⚠️ 坏：直接弹页面，气泡未先关 | ➖ 气泡（顶部锚点） | ✅ `BubbleOverlay` 遮罩 | ➖ | ✅ 先收 `showSort` |
| TaskList 清空回收站确认气泡 | ⚠️ 坏：同上 | ➖ | ✅ | ➖ | ✅ 先收 `showDeleteConfirm` |
| TaskList 恢复 / 彻底删除气泡 | ⚠️ 坏：同上 | ➖ | ✅ | ➖ | ✅ 先收 `actionFor` |
| AddActivity 类型菜单气泡 | ⚠️ 坏：直接弹页面 | ➖ | ✅ | ➖ | ✅ 先收 `addOverlay` |
| AddActivity 起止时间滚轮气泡 | ⚠️ 坏：同上 | ➖ | ✅ | ➖ | ✅ 先收 `addOverlay` |
| AddActivity 放弃更改胶囊 | ⚠️ 坏：直接弹页面，胶囊未先收；无遮罩（顶部滑下胶囊设计） | ➖ | ➖ | ➖ | ✅ 先收 `discardAsked` |

## 2. 吞手势元凶排查结论

全仓扫描 `pointerInput` / `detectTapGestures` / `detectHorizontalDragGestures` / `matchParentSize` / `fillMaxSize`：

- `ui/common/Interactions.kt` `BubbleOverlay`：上一轮已把遮罩改为 `if (visible)` 条件挂载
  （`Interactions.kt:149-158`），关闭态既不绘灰罩也不挂触点拦截；本轮复查无回归。
- `Interactions.kt` `BottomSheetHost` 遮罩（243-250）随宿主一起挂 / 卸，宿主仅在浮层打开时组合，不常驻。
- `TimerSheet.kt:114-119` 遮罩随 `timerOpen` 挂载。
- `Hint.kt` `HintBar`：外层 Box 无 `pointerInput` / `clickable`，不吞触点。
- `Glass.kt:458` 基底 `matchParentSize` 仅绘制背景，无触点拦截。
- 未发现第二个「遮罩常驻 / 无条件 `matchParentSize()` + `pointerInput`」组件。

本轮真正的层级缺陷不是吞手势，而是 **BackHandler 只分 timer / actSheet / pop 三层**：桥接浮层
（气泡 / sheet / 滚轮 / 胶囊）打开时直接弹栈，没有先收最上层浮层。

## 3. 补齐内容

### 3.1 返回键层级链（`AppShell.kt`）

`BackHandler(enabled = st.canGoBack())` 收浮层优先于弹栈：

1. `timerOpen` → `closeTimer()`
2. `actSheet != NONE` → `closeActSheet()`
3. `bridge.dismissTopmost()` 命中 → 收最上层桥接浮层
4. 当前为 `ActivityAdd` 且草稿脏 → 弹「放弃更改」确认（与页内 X 钮一致）
5. 否则 → `st.pop()`

### 3.2 桥接浮层逐层收起（`UiBridge.dismissTopmost()`，纯状态、可单测）

顺序：丢弃确认胶囊 → 类型菜单 / 时间滚轮 → 详情 sheet → 设置 sheet → 排序气泡 →
清空确认气泡 → 恢复 / 彻底删除气泡；全关返回 `false`，由调用方回退弹栈。

### 3.3 退出决策抽纯函数（`Interactions.kt` `ExitDecision`）

- `commitHorizontal(dragPx, widthPx, closeFraction, velocityDp, closeVelocityDp)`：边缘拖拽提交判定。
- `commitSheet(offsetY, panelHeightPx, closeFraction, velocityDp, closeVelocityDp)`：sheet 下滑提交判定。

`AppShell` 边缘拖拽、`BottomSheetHost`、`TimerSheet` 三处共用同一套阈值判定；未达条件由调用方 spring 回弹。

## 4. 单测

`app/src/test/java/com/focus/app/ui/shell/RouteExitMatrixTest.kt`（纯 JVM，不依赖设备 / Compose 运行时）：

| 用例 | 覆盖退出方式 / 路由 |
| --- | --- |
| `backKey_taskChain_popsToTasksTab` | 返回键：Tasks → TaskList → Detail 逐层回退 |
| `backKey_dashboardChain_popsToDashboard` | 返回键：Dashboard → Settings → Search 逐层回退 |
| `backKey_activityChain_popsToActivityTab` | 返回键：Activity → ActivityAdd → YearOverview → ActivityShare 逐层回退 |
| `timerSheet_allExitWays_closeTimer` | 计时面板：返回键 / 遮罩点按 / 下滑提交三路径归位 |
| `actSheets_allExitWays_closeActSheet` | ADD / SHARE sheet：遮罩 / 下滑回调归位 |
| `bridgeOverlays_dismissTopmost_layeredOrder` | 七类桥接浮层逐层收起顺序锁定 |
| `bubbleMaskDismiss_clearsBridgeState` | 气泡遮罩 `onDismiss` 真接状态清理 |
| `detailAndSettingsSheets_exitWays_clearState` | 详情 / 设置 sheet 遮罩归位 + 下滑阈值边界（回弹 / 远距 / 快滑） |
| `edgeDrag_commitHorizontal_thresholds` | 左缘拖拽阈值边界（回弹 / 远距 / 快滑） |

结果：`testDebugUnitTest` **111 用例，0 失败**（基线 102 + 新增 9）。日志见 `nav_exit_test.log`。

## 5. 构建 / 闸门结果

- `./gradlew :app:assembleDebug --offline --no-daemon`：BUILD SUCCESSFUL。
- `./gradlew :app:testDebugUnitTest --offline --no-daemon`：111 tests，0 failed。
- 五道闸门退出码均为 0：
  - `spec_lint.py`：FAIL 0 项（WARN 为既有基线）
  - `icon_gate.py`：全部通过 ✔
  - `color_gate.py`：全部通过 ✔
  - `path_lint.py`：checked=57 bad=0
  - `check_launcher_assets.py`：全部桌面图标资源断言通过
  - 日志见 `nav_exit_gates.log`。

## 6. 仅真机 / 出图验证项（本机无 adb、无 /dev/kvm）

以下只在代码 + 单测层验证，未真机触摸确认：

- 左缘 24dp 起手区的跟手位移手感、touch slop、回弹弹簧曲线；
- MIUI / 系统侧滑返回最终走系统 BACK 的真实派发链路（代码侧已保证 `BackHandler` 通，不只靠自绘手势）；
- sheet 下拉 fling 速度与回弹的真实手感；
- 遮罩点击命中区、浮层与下层列表 / 滚轮的手势竞争；
- 边缘拖拽与内容横向滑动（时间线草稿条）的手势归属边界。

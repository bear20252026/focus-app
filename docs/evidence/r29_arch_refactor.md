# R29-E 架构升级 + 代码治理整改清单（r29/arch-core）

- 基线：`r29/integrate` `8f2fb6c`（已含 `docs/evidence/r28_audit.md`、`audit/A_arch_quality.md`、`audit/B_function_data.md`）。
- 范围：仅在 worktree `wt-r29-arch-core`、分支 `r29/arch-core` 工作；不合入 `r29/integrate` / `main`，不 force push。
- 纪律：不改 `build.gradle.kts` / `.github/workflows` / `tools/shots.sh`；不改可见 UI 行为与文案；core 保持纯 JVM（不新增 Android 依赖进 core）；对外 API、行为、派生值语义与既有 344 个 `@Test` 完全兼容。

## 1. 现状盘点（读码结论）

### 1.1 `core/State.kt`（372 行 god facade）职责揉杂

| 职责域 | 当前落点（State.kt 行号） |
|---|---|
| 组装仓库 / 控制器 | `AppViewModel`（32-38）：settings / tasks / activities / timer |
| 时钟派生 | `now / today / weekdayIndex / nowDate / monthStart`（103-125） |
| 设置域转发 | 短/长休、主题、语言、目标、周起始、提醒、图标、Dashboard/活动卡编排（127-186） |
| 任务会话转发 | 任务 / 回收站只读包装 + 增改完成删恢复（192-217） |
| 活动会话 / 统计转发 | 记录、月度、柱图、区间、时间线、概要（220-243） |
| 计时会话转发 | 相位 / 剩余 / 开关 / 切段 / 延长 / 任务绑定（246-270） |
| 导航 | `_route / _prev / backStack` + `push/setTab/pop/canGoBack`（279-327） |
| 浮层桥 | `overlayBridge` + `_actSheetFallback` 双轨（291, 347-357） |
| 会话 UI 态 | `_sort / _onboardStep / _hint`（330-371） |

### 1.2 已核实的兼容性约束（拆分前先锁死）

- 既有测试**直接调用**短别名 `st.complete / uncomplete / toggleDone / softDelete / restore / purge`（见 `TimerControllerTest`、`R21RepoLogicTest` 等）；A-02 审计建议删除的零调用短别名，**测试仍有引用，保留不删**（审计前提「确认无测试引用」不成立）。
- 测试构造入口保留：`AppState(clock, initial?)`、`AppState(store, clock, initial?, codec?)`、`AppState(context, clock?)`、`AppState.empty(store, clock)`。
- 测试经 `st.overlayBridge = bridge` 注入 / 读 `assertNull(st.overlayBridge)`（`RouteExitMatrixTest`），属性 API 必须保留。
- `actSheet` 未注册兜底路径在 `actSheet_bridgeUnregistered_fallbackDoesNotCrash` 中被锁定：未注册时 `openActSheet/closeActSheet/canGoBack` 不崩且状态一致。
- `setCustomDuration` 被 `TimerControllerTest.setCustomDurationWhileRunningDoesNotStall`、`TimerEngineTest.addMinutesExtendsAndCustomDurationResets` 作为控制器回归锁调用；UI 无入口。

## 2. 架构拆分方案（目标结构）

`AppState` 退化为**组合门面**：内部按职责持有以下内部 facade，对外方法/属性全部保留为委托转发，UI 与测试调用点零改动。

```
core/
├── State.kt              # AppState 组合门面：构造器 + 委托转发（对外 API 不变）
├── AppViewModel.kt       # 仓库/控制器组装（从 State.kt 迁出，保持既有对象关系）
├── Navigator.kt          # 导航域：route / prev / backStack / push / setTab / pop / canGoBack(extra)
├── OverlayFacade.kt      # 浮层域：LocalOverlayBridge 兜底 + overlayBridge 注入 + actSheet 读写
├── SessionUiState.kt      # 会话 UI 态：sort / onboardStep / hint
├── SettingsFacade.kt     # 设置域：短/长休、主题、语言、目标、周起始、提醒、图标、编排开关
├── TaskSession.kt        # 任务会话：任务/回收站增改完成删恢复 + 计数过滤排序
├── ActivitySession.kt    # 活动会话：记录落库 + 统计派生（柱图/区间/时间线/概要）
└── TimerSession.kt        # 计时会话：相位/剩余/开关/切段/延长/任务绑定 + 脉冲驱动
```

分层红线：
- core 不反向依赖 `com.focus.app.ui`；浮层钩子仍走 `OverlayBridge` 接口。
- 新内部 facade 不引入 `android.*` 依赖；Compose runtime 状态对象沿用 core 既有口径。
- 时钟派生（DayInfo / nowDate）留在门面，作为屏幕取数只读入口。

### 2.1 门面委托映射（兼容性）

| AppState 对外成员 | 委托到 |
|---|---|
| `route / prevRoute / backStackList / push / setTab / pop` | `Navigator` |
| `canGoBack()` | `Navigator.canGoBack(overlay.hasOverlay())` |
| `overlayBridge / actSheet / openActSheet / closeActSheet` | `OverlayFacade` |
| `sortFor / setSort / onboardStep / setOnboardStep / markOnboarded / hint / showHint / clearHint` | `SessionUiState`（`markOnboarded` 仍经 store 落盘） |
| 设置域 getter/setter、Dashboard/活动编排 | `SettingsFacade` |
| 任务/回收站成员 | `TaskSession` |
| 活动记录/统计成员 | `ActivitySession` |
| 计时成员 + `tick/pulse/TimerDriver` | `TimerSession` |

## 3. P2 治理项清单与处置

| 编号 | 事项 | 处置 | 落点 |
|---|---|---|---|
| A-03 | core 自持 `_actSheetFallback` 双轨 | 删除 `MutableState` 兜底字段；兜底态收进 `LocalOverlayBridge`（内部桥实现），core 只经 `OverlayBridge` 接口读写 | `OverlayFacade.kt` |
| A-04 | `overlayBridge` 可变共享引用、组合期赋值 | 保留属性（测试注入兼容）；classpath 未声明 `androidx.annotation`，不引入 `@MainThread` 注解，改以 KDoc 明确「主线程读写、attach 阶段一次性注入、唯一写入点归属外壳」；组合期之外不回写业务容器字段 | `OverlayFacade.kt` / `AppShell.kt` |
| A-05 | `actCardLabelText` 两文件重复 | 上提一份 `internal` 公共件（`ui/screens` 公共件），两处复用 | 新增公共件 + 两屏改引用 |
| A-06 | `ACT_CARD_KEYS` 死常量 | 删除 `UiBridge.ACT_CARD_KEYS`，统一引用 `core.Data.ACT_DEFAULT_CARD_KEYS` | `UiBridge.kt` |
| A-07 | 死代码 `SquareBtn`、`Atoms.NavInactive` | 确认无引用后删除；未选中灰只取 `Tok.navInactive` | `Atoms.kt` |
| A-08 / B-16 | `setCustomDuration` 死 API | 决策：UI 无入口且不改动可见 UI；保留控制器方法（既有 R18 回归锁测试在用），删除门面冗余转发口径的重复表述，单一延长口径仍为 `addMinutes`；在报告中注明无 UI 入口 | `TimerController.kt` / `State.kt` |
| A-15 | `LauncherIcon.ioScope` 进程级从不取消 | 明确注释为进程级作用域（applicationContext、不持 Context/View）；改为每次任务一次性 IO 作用域（不再常驻 SupervisorJob），或补充取消入口；优先一次性 IO | `LauncherIcon.kt` |
| A-16 | `CaptureProbe` 调试探针留主代码 | 无 debug sourceSet（不改 gradle）；收敛为局部测量回调参数（默认 no-op），移除静态 `@Volatile` 探针对象 | `AppShell.kt` |
| A-17 | 星期资源映射多处重复 | 抽公共 `WeekdayFamily` + `weekdayRes(family, index)` 与周日→周六顺序常量，各屏按族复用 | 新增 `ui/common/Weekdays.kt` |
| B-12 | 语言双来源 / `recreate()` 失效分支 | 单一来源：`LocaleHelper.readSavedLang` 以文件快照 `filesDir/focus/lang` 优先、旧 prefs 仅作迁移回退（`MainActivity.attachBaseContext` 既有调用点口径不变）；删除 Compose 树内失效的 `(ctx as? Activity)?.recreate()` 分支及对应 Activity 导入 | `LocaleHelper.kt` / `SettingsScreen.kt` |
| B-13 | `isoDate(ms)` 取 systemDefault | 新增 `isoDate(ms, zone)` 重载；旧重载改传 `clock.zone()` 口径，移除 `systemDefault()` 直取 | `LocaleHelper.kt` / 调用点 |
| B-26 | `actSelectedMs` 路由切换不复位 | `UiBridge.reset()` 补 `actSelectedMs.value = null`，补复位单测 | `UiBridge.kt` / `UiBridgeResetTest.kt` |
| A-11 | spec 登记表与源码文件漂移 | `tools/spec_lint.py` §8.1 登记表回灌对齐 94 个实际主源码文件（按目录归属 owner），未登记源码 WARN 清零；spec_lint 无 FAIL（剩余 WARN 为既有行数 / 资源键等类别） | `tools/spec_lint.py` |

## 4. 质量门槛

- 本地（禁跑 gradle）：`python3 tools/spec_lint.py`、`theme_lint.py`、`path_lint.py`、`color_gate.py`、`check_launcher_assets.py` 无 FAIL。
- 拆分后的导航 / 浮层 / 会话态核心行为补必要 JVM 单测（兜底桥、路由栈、复位、语言时区口径）。
- 提交并推送 `origin r29/arch-core`；`gh workflow run build.yml --ref r29/arch-core` 触发 CI，确认 344+ 单测全绿、`assembleDebug` 成功；失败读日志修到绿。

## 5. 不在本轮范围（其它线负责）

- A-01 / B-01 / B-02 / B-03 等 P1 功能链路；A-09~A-14、A-18、B-04~B-11、B-14、B-15、B-17~B-25、B-27、B-28 数据/UI 语义项。
- 尺寸令牌多源、parts 包名、长文件进一步拆分（A-12/A-13/A-14）。

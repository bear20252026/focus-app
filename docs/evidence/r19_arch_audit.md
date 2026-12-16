# R19 全面架构审计报告（Focus App）

- 审计基线：`main = e02b79f`（R18 合并后）；审计方式：**只读静态分析**（Read 源码、grep/wc/git/du 统计、纯静态闸门、现有 CI 日志），**本机未运行任何 gradle / 编译 / 单测**。
- 审计主体：4 条并行审计线（A 分层与状态、B 持久化与计时、C 渲染/导航/资源、D 工程/测试/安全/规范），原始分册 4 份（见文末附录，原样收录）。
- 结论口径：不确定项标「待验证」；未为凑数虚报。P0 = 会导致崩溃/数据丢失/核心功能不可用；P1 = 明确的正确性/性能/架构缺陷或高价值缺口；P2 = 可维护性、一致性、卫生类。

## 一、问题计数总览

| 优先级 | 分册合计 | 去重后 | 说明 |
|---|---|---|---|
| P0 | 0 | **0** | 未发现崩溃/数据不可恢复丢失/不可用级缺陷 |
| P1 | 24 | **23** | TimerSheet 计时态未下沉被 B/C 两线独立发现，合并计 1 条；其余无重复 |
| P2 | 55 | 约 53 | A/D 各记一次「State 门面双别名」、C/D 对零引用/残留 import 有交叉，合并计一次 |
| 合计 | 79 | — | 每条均带 file:line、证据、影响、建议、工作量（见附录） |

> 说明：上游专家 R18 两条评论（05:32/05:42）的 6 条均已落地并有 CI 单测（137 例 0 失败），本轮无新增专家评论；R19 为独立全面审计。

## 二、架构总览（目录 / 依赖方向）

```
app/src/main/java/com/focus/app/
├─ MainActivity.kt / AppStateViewModel.kt / TimerService.kt / AppHolder  (入口 + 前台服务)
│        │ 只创建一份 AppState(→ FileStore) ；Service 只读引用（无第二实例，已核实）
├─ core/    (23.8% 行数)  AppState 门面 · State · TimerController · Data/Repo · Store/FileStore · Nav/Route · Tok/Type · Json
│        ▲  规则核对：core -> ui 反向依赖 = 0 条 ✔ ；ui 绕仓库直读 prefs = 0 条 ✔
├─ ui/common/ (15.7%)  Glass.kt(549) · Atoms · Interactions · Icons/Glyphs · Hint
├─ ui/screens/ (37.2%) Dashboard · TaskListScreens · TaskDetail · TaskSheets · SettingsScreen · ActivityScreen(±Extras/Parts) · AddActivity · Onboarding · Search · NewTask · TasksOverview
└─ ui/shell/  (13.1%)  AppShell(598) · BottomCluster · TimerSheet · UiBridge
        说明：screens <-> shell 互相 import（P2）；core 内嵌 @Composable TimerDriver（P2）
```

- 全仓主源码 48 个 `.kt` / 11,453 行：core 23.8%、ui/screens 37.2%、ui/shell 13.1%、ui/common 15.7%（其余为入口/服务）。
- 最大文件 Top：AppShell 598、Glass 549、TaskSheets 528、ActivityExtras 523、BottomCluster 475、Atoms 449、Onboarding 413、Dashboard 378、AddActivity 377（明细见附录 A）。

## 三、分层健康度评分表（1–10，10 为最好）

| # | 维度 | 评分 | 一句话结论 |
|---|---|---|---|
| 1 | 分层与依赖方向 | 7.5 | 两条硬规则全达标；缺陷在 ui/common 越界写持久层、排序/日期逻辑残留在 UI、门面透传可变集合 |
| 2 | 状态管理与数据流 | 6.5 | 单一 AppState+仓库清晰；弹层状态分 core/shell 两轨、门面 120 成员偏胖、派生时钟不订阅、局部 remember 无 key |
| 3 | 持久化与数据完整性 | 6.5 | 无 Store 双实例（已核实）；但恢复不封顶可写超长记录、快照不一致组合无兜底、写盘失败静默、损坏兜底成空数据 |
| 4 | 计时器与服务生命周期 | 7.0 | R18 节流/落库/死锁已修；残留 TimerSheet 整面板重组、长间隔恢复超长记录、toggleMode 旧入口、通知不补发 |
| 5 | 渲染 / 玻璃图层 | 7.0 | 可达路径白罩清零；三屏嵌套 layerBackdrop 一帧最多 4 层录制、TimerSheet 重组热点 |
| 6 | 导航与弹层 | 7.5 | Route/backStack/dismissTopmost/ExitDecision 完整；矩阵只锁 TaskList(TODAY)，canGoBack 未计 bridge 浮层 |
| 7 | 资源与 UI 一致性 | 8.0 | 中英 key 1:1、45 图标全映射；50 个孤儿 string、9 处私有色/448 处 dp 字面量散落 |
| 8 | 构建与 CI 工程 | 5.5 | 单测已固化 build.yml 且绿；三 workflow 重复编译、单测无 PR 触发、无 wrapper、出图脚本有效率 0.52 为最大短板 |
| 9 | 测试质量 | 6.5 | 137 例集中在 core 纯逻辑（101）；缺 TimerService/通知/LocaleHelper/GlassConfig 解析等 |
| 10 | 安全与隐私 | 7.5 | 无 INTERNET、Service exported=false、权限面极小；分享 Intent 缺读权限+图片不清理、allowBackup、日志泄漏原行 |
| 11 | 死代码 / 重复 / 命名 | 7.0 | TODO/FIXME 为 0；8 个零引用定义、10 个 ≥100 行函数、三层转发 helper |
| 12 | 与规范对照 | 5.0 | DEV_SPEC/README/VISUAL_SPEC 多处与现状冲突（§8.2 仍写「不做」、Paparazzi/docs/shots、旧色值、41 图标、17 文件） |

## 四、去重后的 P1 问题清单（23 条，按建议优先级排序）

> 每条完整证据/影响/建议/工作量见文末附录对应分册（编号 A/B/C/D 为分册前缀）。

|序|ID|问题（file:line）|建议|工作量|
|---|---|---|---|---|
|1|B-P1|杀进程长间隔恢复不封顶：`TimerController.kt:289-290, 236-245` 可能写入数小时记录|记录时长 `min(elapsedSec, totalSec)`；恢复时按墙钟对账|0.5d|
|2|B-P1|快照 `running=true && runningSinceMs=null` 假卡死：`TimerController.kt:95, 289-290, 303`|restore 归一化并互斥字段|0.5d|
|3|B-P1|FileStore 写盘失败静默 + 损坏回退整包丢：`Store.kt:56-63`、`ActivityRepository.kt:63-73`、`TaskRepository.kt:73-81`|写入结果返回/告警；逐行容错迁移|1d|
|4|C/B-P1|TimerSheet 根作用域直读计时态，每秒整面板重组：`TimerSheet.kt:99-104, 217, 243, 265`|同 BottomCluster 做叶子下沉|0.5d|
|5|C-P1|三屏嵌套 `LayerBackdrop`，一帧最多 4 层离屏录制：`AppShell.kt:193-197`、`ActivityScreen.kt:92-100` 等|抽 `rememberSafeBackdrop()` 或并入浮层|1d|
|6|C-P1|返回矩阵缺口：4 个 TaskKind、Detail(null,true)、bridge.draft 未锁：`RouteExitMatrixTest.kt`|补齐参数化矩阵|0.5d|
|7|C-P1|`canGoBack()` 未计 bridge 浮层：`State.kt:228`|并入 dismissTopmost 判定|0.5d|
|8|A-P1|ui/common 直接 `FileStore` 写 panic 熔断标志：`Glass.kt:263`|抽 core 熔断仓库|0.5d|
|9|A-P1|业务排序/日期归并残留在 UI：`TaskListScreens.kt:101`、`ActivityExtras.kt:326`|仓库暴露 `sortedFor/recordDate`|0.5d|
|10|A-P1|门面透传内部可变集合：`State.kt`|对外只读 List/快照|1d|
|11|A-P1|弹层状态双轨 `actSheet` vs `UiBridge`，返回链两条|统一浮层归属|1.5d|
|12|B-P1|服务重建窗口期状态一致（共享实例，已核实无覆盖）|明确重建窗口同步策略|0.5d|
|13|D-P1|三 workflow 各跑一次 `assembleDebug`；单测无 PR 触发|复用 build + 加 pull_request 触发|0.5d|
|14|D-P1|CI 绕过 wrapper 直装 Gradle 9.9.3|改用 `./gradlew`；版本一处维护|0.5d|
|15|D-P1|出图脚本有效率 0.52（15/30），级联漂移 + Dots 无 desc|回退锚点 + desc/needle 双保险 + 断言收紧|1.5d|
|16|D-P1|TimerService 生命周期/通知渠道/PendingIntent/FGS 拒绝无 JVM 测试|抽纯函数 + 用例|1d|
|17|D-P1|LocaleHelper 日期/时长格式化零单测；设置隐藏/排序缺用例|补用例|0.5d|
|18|D-P1|分享 Intent 未授读 URI 权限；分享图落盘后不清理|加 `FLAG_GRANT_READ_URI_PERMISSION` + 清理策略|0.5d|
|19|D-P1|DEV_SPEC §8.2 / README §4 仍写详情/搜索/sheet 等「不做」|更新规范|0.5d|
|20|D-P1|DEV_SPEC §8.1「17 个 kt 文件」与现状 48 不符|更新规范|0.5d|
|21|D-P1|VISUAL §6 仍写 Paparazzi / tools/shot.sh / docs/shots|更新为 emulator shots 现状|0.5d|
|22|D-P1|DEV_SPEC §3.1 主题色旧值 vs Tokens 实测值|统一取 Tokens/VISUAL §3c.1|0.5d|
|23|D-P1|（合并项）弹层/返回/状态交叉项见附录 C §6.2、A §二|以附录为准|—|

## 五、P2 问题索引（按维度，详见附录）

- **A 分层与状态**：门面 120 成员与 7 组短别名零调用；派生时钟不订阅；Dashboard 本地镜像 `remember` 无 key；部件内 `Calendar.getInstance()`；导航三态 `_route/_prev/backStack`；screens↔shell 环形 import；`UiBridge.dashEditing` 归属；`onboarded` 未归设置仓库；TimerController 职责偏重；core 内嵌 @Composable TimerDriver。
- **B 持久化与计时**：原子写缺目录 fsync；主线程全量文件 IO；Glass 第二份 FileStore；`weekStart` 偏好空转；`weekBars` 口径混杂；跨午夜/重叠无校验；双轨 JSON 边界差异；`daysInMonth` 默认时区；`prev/setPhase` 不落记录；`toggleMode` 绕过 applyPhase；通知相位不补发；Android 12+/targetSdk 36 specialUse 待验证；双驱动 200ms/5s 节奏；状态无线程约束；`finishEarly` UI 未接线。
- **C 渲染/导航/资源**：外壳录制层未并入 panicDisabled；条件分支内 `rememberLayerBackdrop` 待验证；Glass.kt 549 行 6 类关注点；`ActivityShare` 死路由；路由不持久化/无深链；`UiBridge.reset` 未清 dashEditing；50 个孤儿 string；9 处私有色；448 dp/98 sp 字面量；残留未用 import。
- **D 工程/测试/安全/规范**：依赖版本未版本目录化；.git 51M 含 4 字体各 10.58M；artifact 无保留期；Glass 档位解析未单测；AddActivity 边界薄；allowBackup=true；日志泄漏原始行；FileProvider 边界；权限与导出面低风险；8 个零引用定义；2 helper 仅测试可见；双层别名；10 个 ≥100 行函数；三层转发 helper；TODO/FIXME=0；DEV_SPEC 中性色/图标数 41→45/Fixtures.kt/字符串表/README §7.1 等过时条款。

## 六、建议的 R20 修复顺序

1. **先数据正确性（B-P1 #1/#2/#3）**：恢复封顶 + 快照归一化 + 写盘失败可见化；这三条涉及数据污染，优先并补 4–6 个 TimerController/Store 单测。
2. **再性能热点（#4 TimerSheet 下沉）**：与 R18 BottomCluster 同法，低风险高收益。
3. **再导航/图层收口（#5/#6/#7 + A 弹层双轨）**：抽 `rememberSafeBackdrop()`、补全退出矩阵与 `canGoBack`。
4. **再工程效率（#13/#14/#15）**：CI 去重＋wrapper＋出图脚本回退锚点与 Dots contentDescription——否则后续每轮出图仍只有 ~52% 有效。
5. **再规范与安全卫生（#18–#22 + DEV_SPEC/VISUAL_SPEC 更新）**：纯文档/低风险改动可一次 PR 完成。
6. **选做低风险顺手修（本轮未改代码，保持只读）**：R18 残留未用 import、50 个孤儿 string 中确认无引用者、`UiBridge.reset` 清 dashEditing——可打包进 R20 第一个 PR，但须过 CI 137 例。

## 七、待验证项（未下结论）

- 条件分支内 `rememberLayerBackdrop()` Compose 槽位规则是否触发运行时问题（C 附录）。
- targetSdk 36 `specialUse` FGS 在真机 Android 14+/15/16 的合规行为（B 附录）。
- 目标环私有橙与 Tok 琥珀系取色原型口径（C 附录）。
- `Route.ActivityShare` 是否为产品有意保留的死路由（C 附录）。

---

# 附录：四份审计分册原文

## 附录 A · 维度 1–2 分层与状态管理（part_a_layer_state.md）

# 架构审计分册 A — 维度1 分层与依赖方向 / 维度2 状态管理与数据流

- 工程：`FocusApp`（Kotlin + Jetpack Compose），根目录 `/home/user/Doubao/chats/38460199372331266/FocusApp`
- 基线：`HEAD = e02b79fecdd8d64e0eeb761f5b99dcb7aae1fc56`（R18 已合）；只读审计，未改源码、未跑 gradle/编译/单测。
- 统计口径：`git ls-files '*.kt'`，排除 `test/Test` 与 `build/`；行数 `wc -l`；import 用 `grep -nE '^import com.focus.app'`。
- 范围：`core / ui/screens / ui/shell / ui/common / service(TimerService) / MainActivity`。

## 本维度结论摘要（5 行内）

1. 两条硬性规则均达标：`core -> ui` 反向依赖 **0** 条；`ui` 绕仓库直读 `SharedPreferences/prefs` **0** 条。
2. 主要偏差集中在 ui/common 的 `Glass.kt` 直接 `new FileStore` 写持久层，以及排序/日期归并等业务计算残留在 UI 组合内。
3. 状态侧 `AppState` 门面偏胖（**120** 个公开成员/转发），存在 7 组新旧方法别名，短别名在 UI 侧**零调用**。
4. 弹层状态双轨：core `State.actSheet` 与 shell `UiBridge.addOverlay/addDirty/...` 并存，返回键收口分两条链。
5. 派生时钟值 `now/today/nowDate` 直读 `clock.nowMs()`、不订阅任何可观察状态，跨天不自动刷新；另发现 UI 内原始 `Calendar.getInstance()` 绕过注入时钟。

## 一、分层文件清单与行数占比

| 层 | 文件数 | 行数 | 占比 |
|---|---:|---:|---:|
| core | 17 | 2724 | 23.8% |
| ui/screens | 13 | 4257 | 37.2% |
| ui/screens/parts | 4 | 785 | 6.9% |
| ui/shell | 4 | 1500 | 13.1% |
| ui/common | 6 | 1793 | 15.7% |
| service（TimerService） | 1 | 235 | 2.1% |
| root（MainActivity/AppHolder/AppStateViewModel） | 3 | 159 | 1.4% |
| **合计** | **48** | **11453** | **100%** |

### 最大文件 Top 15（行数）

| # | 行数 | 文件 |
|---:|---:|---|
| 1 | 598 | `ui/shell/AppShell.kt` |
| 2 | 549 | `ui/common/Glass.kt` |
| 3 | 528 | `ui/screens/TaskSheets.kt` |
| 4 | 523 | `ui/screens/ActivityExtras.kt` |
| 5 | 475 | `ui/shell/BottomCluster.kt` |
| 6 | 449 | `ui/common/Atoms.kt` |
| 7 | 413 | `ui/screens/Onboarding.kt` |
| 8 | 378 | `ui/screens/Dashboard.kt` |
| 9 | 377 | `ui/screens/AddActivity.kt` |
| 10 | 335 | `core/Data.kt` |
| 11 | 322 | `ui/common/Interactions.kt` |
| 12 | 320 | `ui/screens/TaskListScreens.kt` |
| 13 | 314 | `ui/shell/TimerSheet.kt` |
| 14 | 311 | `ui/screens/ActivityParts.kt` |
| 15 | 308 | `core/TimerController.kt` |

### 既有规则核对（grep 实测）

| 规则 | 期望 | 实测 | 判定 |
|---|---|---:|---|
| `core/*.kt` import `com.focus.app.ui.*` | 0 | 0（`grep -nE '^import com.focus.app.ui' app/src/main/java/com/focus/app/core/*.kt` 无命中） | ✅ 达标 |
| `ui/**` 直接 import/读 `prefs`/`SharedPreferences`/`getSharedPreferences` | 0 | 0（无命中；唯一持久层引用为 `Glass.kt` 的 `FileStore`，见 P1-1） | ✅ 达标 |
| `ui/**` import core 仓库类 `TaskRepository/ActivityRepository/SettingsRepository/Store` | 0 | 0（无 import；`Repo` 为 core 静态帮助对象，非仓库实例） | ✅ 达标 |
| UI 组合夹带业务排序/过滤/日期归并 | 应归 core | 3 处命中（见 P1-2） | ⚠️ 偏差 |

### 依赖方向实测（import 汇总）

- `core -> ui`：0 条。
- `ui/shell -> ui/screens`：19 条（`AppShell.kt:79-95` 17 条 + `UiBridge.kt:7-8` 2 条）。
- `ui/screens -> ui/shell`：5 条（`TaskDetail.kt:39`、`AddActivity.kt:61`、`SettingsScreen.kt:56-57`、`TaskListScreens.kt:54`），方向向上，模块间存在环形引用风险（见 P2-6）。
- `MainActivity -> core`（`CrashLog/FocusTheme/LauncherIcon/LocaleHelper`）+ `ui/shell.AppShell`、`ui/common.GlassConfig`；`TimerService -> core`（`AppState/Repo/ServiceDecision/ServiceDecisionKind/WarnLog`）。
- `ui` 未直接持有 `vm.settings/vm.tasks/vm.activities/vm.timer` 子仓库实例（grep `vm\.(settings|tasks|activities|timer)` 无命中），全部经 `AppState` 门面转发。

---

## 二、问题条目

### [P1-1] ui/common 绕过仓库直接构造 FileStore 写持久层（panic 熔断标志）

- **位置**：`ui/common/Glass.kt:35`（`import com.focus.app.core.FileStore`）；`ui/common/Glass.kt:263`（`val store = FileStore(ctx)`）；读写 `PANIC_KEY/PANIC_VERSION` 见 `:265-291`。
- **证据**：`Glass.kt:255` 注释自称「持久化走 core 的 FileStore（文件存储，core 所有），ui 层不直接碰平台偏好设置」，但实现上 ui/common 在组合外直接 `FileStore(ctx)` 构造并 `putBoolean/putInt`，未经过任何仓库门面；`checkPanic(ctx)` 被 `MainActivity.kt:55` 在 `setContent` 前调用。
- **影响**：持久化键名（`glass_panic_disabled/glass_panic_version`）散落在 ui 层，core 仓库无法统一收口；若后续切换存储实现或做多进程/迁移，ui/common 会成为漏改点；违反「ui 不直接碰持久层」的分层意图。注意：此处落的是文件存储而非 prefs，故不计入「直读 prefs=0」的硬性违规，但属同一类越界。
- **建议**：在 `core` 增一个 `GlassPanicRepository`（或并入 `SettingsRepository`），暴露 `isPanicDisabled()/engagePanic()/clearPanic()`；`Glass.kt` 只调门面，`FileStore` 构造留在 core。
- **工作量**：S（约 0.5 天，含 1 个仓库方法 + 接线 + 现有测试不改语义）。

### [P1-2] 业务排序 / 日期归并残留在 UI 组合内，跨层越界

- **位置**：`ui/screens/TaskListScreens.kt:101`（`Repo.sort(st.filter(kind), st.sortFor(kind))`）；`ui/screens/ActivityExtras.kt:326`（`Repo.recordDate(r, zone)`）；import 见 `TaskListScreens.kt:41`、`ActivityExtras.kt:76`。
- **证据**：`Repo.sort`（core/Data.kt）与 `Repo.recordDate`（core/Data.kt:158）属纯业务归并/排序逻辑，却由屏幕组合直接调用；UI 侧同时持有「当前过滤集 + 排序模式」的组合语义。对照 `TaskListScreens.kt:100` 注释「分组一律由 core 按当前时钟重算，屏幕不写 due 比较」，排序这一步并未下沉。
- **影响**：排序规则与展示层耦合，后续改默认排序/加分组会同时动 core 静态方法与屏幕；难以在 core 单测里完整覆盖「过滤→排序」链路；UI 组合直接依赖 core `Repo` 静态对象，层间边界比依赖仓库实例更松散。
- **建议**：在对应仓库（`TaskRepository`）增 `fun sortedFor(kind: TaskKind): List<Task>`，内部完成 `filter + sortFor + Repo.sort`；屏幕只调 `st.sortedFor(kind)`。`recordDate` 归并已在 `ActivityRepository` 汇总方法内复用，UI 侧这一处改为读仓库已聚合字段，不再直接调 `Repo.recordDate`。
- **工作量**：M（约 1 天，含仓库方法 + 两处屏幕接线 + 排序相关单测补断言）。

### [P1-3] 门面把内部可变集合直接透传给 UI，类型边界泄露

- **位置**：`core/State.kt:131-133`（`val tasks/records/deleted = vm.tasks.tasks / vm.activities.records / vm.tasks.deleted`）；集合源为 `TaskRepository.kt:20-21`、`ActivityRepository.kt:20` 的 `mutableStateListOf`。UI 读取点 6 处：`ActivityScreen.kt:287`、`NewTask.kt:130`、`SearchScreen.kt:58`、`ActivityExtras.kt:324`、`TaskListScreens.kt:88,93`。
- **证据**：`AppState` 对外暴露的是 `MutableList`（可变）类型，而非只读 `List`；当前 UI 只遍历/过滤、未直接 `add/remove/clear`（grep `st.(tasks|records|deleted).(add|remove|clear|removeAt|addAll)` 无命中），但类型上保留了绕过仓库方法直接改集合的口子。
- **影响**：后续维护者可在屏幕侧直接增删集合元素，绕过仓库的持久化/校验/分段计数逻辑；门面转发（`State.kt:131-133`）把仓库内部可观察集合形态原样透出，封装不完整。
- **建议**：门面改为暴露只读视图：`val tasks: List<Task> get() = vm.tasks.tasks`（同理 records/deleted）；写操作只走仓库方法。若需保可观察性，可返回 `SnapshotStateList` 的只读代理。
- **工作量**：S（约 0.5 天，类型收窄 + 编译期排查误写点）。

### [P1-4] 弹层状态双轨：core `actSheet` 与 shell `UiBridge` 并存，返回链分两条

- **位置**：core 轨 `core/State.kt:269-272`（`_actSheet/openActSheet/closeActSheet`）；shell 轨 `ui/shell/UiBridge.kt:35-41,46,49,54,57,60,63,66,69,74`（`showSort/showDeleteConfirm/actionFor/detailSub/draft/addOverlay/discardAsked/addKind/addDirty/addStartMs/addEndMs/setSheet`）；收口链 `ui/shell/AppShell.kt:132-141`。
- **证据**：
  - 活动页弹层（添加/分享）记在 core `AppState.actSheet`；同一「添加活动」流程的二级浮层（类型菜单/起止滚轮/脏标记/所选类型/起止时间）却记在 shell `UiBridge.addOverlay/addDirty/addKind/addStartMs/addEndMs`（`AddActivity.kt:103,109,113,120,143,176,200,202,274,281,304,330`）。
  - 返回键收口：`AppShell.kt:134-135` 先 `closeTimer` 再 `closeActSheet`（core 轨），`:136` 才 `bridge.dismissTopmost()`（shell 轨）；`UiBridge.dismissTopmost()`（`UiBridge.kt:84-93`）只收 shell 轨，`actSheet` 不在其列。
- **影响**：同一交互域的弹层拆成两套归属，新增弹层要同时判断挂 core 还是 shell；收口顺序/层级容易漏（例如 shell 浮层未关而 core sheet 已被关闭）；`canGoBack()`（`State.kt:228`）只感知 core `actSheet`，shell 浮层打开时系统返回判定靠 `AppShell` 侧兜底，两处需同步维护。
- **建议**：统一弹层状态归属——要么全部下沉到 `AppState`（core 持有 sheet/overlay 枚举），要么全部上收到 `UiBridge`（core 不再持有 `actSheet`）；优先后者，因为这些都是纯界面态。收口链收敛为单一 `dismissTopmost()`，`canGoBack()` 改为读统一浮层集合。
- **工作量**：M（约 1.5–2 天，含状态迁移、`AppShell`/`ActivityExtras`/`ActivityScreen` 接线、返回键与 `canGoBack` 单测）。

### [P2-1] AppState 门面过胖，7 组新旧方法别名冗余且短别名零调用

- **位置**：`core/State.kt:130-155`（任务/回收站转发）；别名对 `State.kt:138-147`，对应仓库别名 `TaskRepository.kt:186,189,192,209,212,222,225,231`。
- **证据**：`State.kt` 公开成员/转发共 **120** 个（`grep -cE '^\s*(fun|val) '`），分组为：时钟派生(72)、设置转发(97)、Dashboard 编辑态(123)、任务列表/回收站(130)、活动记录/统计(156)、计时(175)、导航(208)、其它屏幕态(250)、活动页弹层(268)、业务态提示(274)。冗余别名：`toggleTaskDone/toggleDone`、`softDeleteTask/softDelete`、`restoreTask/restore`、`purgeTask/purge`、`complete/uncomplete` 等。UI 侧实测长别名调用 3 处（`toggleTaskDone/restoreTask/purgeTask`），短别名（`toggleDone/softDelete/restore/purge/complete/uncomplete`）**0 调用**（grep 无命中）。
- **影响**：门面承担了「仓库方法全量再转发」的搬运层，新增/改名一个仓库方法要同步改两处；别名增加阅读噪声；120 成员集中在单文件，职责（设置/任务/活动/计时/导航/弹层/提示/Composable 驱动）混杂。
- **建议**：
  1. 删除零调用的短别名（仓库 + 门面同步删）。
  2. 按领域把门面拆成 `SettingsFacade / TasksFacade / ActivityFacade / TimerFacade / NavFacade`，`AppState` 只聚合它们；屏幕经 `st.tasks.xxx` 或保留门面薄转发。
  3. 持久化直读的 `onboarded`（见 P2-8）归并进设置域。
- **工作量**：L（约 2–3 天，拆分需动所有屏幕调用点 + 回归测试；可先做删别名 S 步，再逐步拆门面）。

### [P2-2] 派生时钟值直读 clock.nowMs()，不订阅可观察状态，跨天不自动刷新

- **位置**：`core/State.kt:73`（`val now: Long get() = clock.nowMs()`）、`:78`（`today`）、`:82-92`（`nowDate`）；时钟源 `core/Clock.kt:13,21,27`。
- **证据**：`now/today/nowDate` 都是纯 getter，每次读取现算，内部不持有任何 `mutableStateOf`；组合内读取（`ActivityScreen.kt:197`、`Dashboard.kt:252,309`、`ActivityParts.kt:95,133,161`、`TaskSheets.kt:272`、`ActivityExtras.kt:148,165,218,264,344,348` 等）不会建立对时钟的状态订阅。计时侧另有 `_tick` 脉冲（`TimerController.kt:37,66-70`）只在计时运行/整秒变化时推进；计时暂停或未启动时，没有时钟脉冲驱动重组。
- **影响**：屏幕长时间停留在跨零点/跨天边界时，`today/nowDate` 可能仍显示前一天，直到其它状态变化触发重组；属边界正确性问题，日常使用概率低，但日报/周报「今日」口径可能短暂错位。
- **建议**：在 core 维护一个可观察的「日期游标」状态（跨天自增的 `dayToken`），`nowDate/today` 读取时先订阅该游标；或由前台/前台服务脉冲在跨天点推进。至少在长时间驻留的 Dashboard/Activity 屏加一个日期订阅。
- **工作量**：M（约 1 天，含日期游标状态 + 跨天推进点 + 驻留屏验证）。

### [P2-3] Dashboard 本地镜像 dashOrder/dashHidden 用 remember 无 key，外部变更不回灌

- **位置**：`ui/screens/Dashboard.kt:86-87`（`val order = remember { mutableStateListOf(*st.dashOrder...) }`、`val hidden = remember { mutableStateSetOf(*st.dashHidden...) }`）。
- **证据**：两个本地可变集合只在首次组合时从 `st.dashOrder/st.dashHidden` 拷贝；`remember {}` 无任何 key，后续仓库侧（如其它入口、未来同步）变更不会重新拷贝。当前编辑只在本屏内进行并即时回写 `st.setDashOrder/st.toggleDashHidden`（`Dashboard.kt:110-121`），暂未暴露实际错乱。
- **影响**：一旦有第二处修改 Dashboard 编排（设置页/重置/恢复），本地镜像会与持久化态短暂不一致；无 key 的 remember 也是 Compose 常见失效缓存隐患。
- **建议**：要么去掉本地镜像、直接在 `st.dashOrder/dashHidden` 的可观察集合上编辑；要么给 remember 加 key（`remember(st.dashOrder, st.dashHidden) { ... }`），保证外部变化可回灌。
- **工作量**：S（约 0.25 天）。

### [P2-4] UI 部件内原始 Calendar.getInstance()，绕过注入时钟

- **位置**：`ui/screens/parts/AddActivityParts.kt:152`（`val cal = Calendar.getInstance().apply { timeInMillis = current }`）、`:248`（`val c = Calendar.getInstance()`，`clockText`）。
- **证据**：计时/日期换算本应走注入的 `Clock`（`core/Clock.kt`），但滚轮与时间文本部件直接取系统 `Calendar`；同屏其它位置已用 `st.nowDate/isoToMs`（`TaskDetail.kt:88`、`ActivityScreen.kt:198`）。grep 全 UI 仅此两处 `Calendar.getInstance()`，无 `System.currentTimeMillis()`/`SimpleDateFormat`。
- **影响**：测试注入 `FixedClock` 时，滚轮时间解析/格式化仍读真实系统时钟，单测不可控；时区/设备时间被手动改时存在口径偏差。
- **建议**：把「ms -> 时/分」「ms -> HH:mm」换算下沉到 core 时钟/日期工具，部件传入 `clock.zone()` 与毫秒值；删除部件内 `Calendar.getInstance()`。
- **工作量**：S（约 0.5 天）。

### [P2-5] 导航三态并存：_route / _prev / backStack，prevRoute 仅服务动画

- **位置**：`core/State.kt:209-219`（`_route/_prev/backStack`）；`push/setTab/pop` 见 `:221-248`；`prevRoute` 唯一消费者 `AppShell.kt:240`。
- **证据**：当前路由、上一屏提示、真后退栈三份状态并存；注释明确 `_prev`「仅作转场动画读的上一屏提示，不参与回退目标计算」（`State.kt:212`）。`backStackList`（`:219`）对外暴露但 UI 未使用（grep 仅定义处）。
- **影响**：导航真相分散在三个字段，`push/setTab/pop` 要同步维护三处；`prevRoute` 与 `backStack.lastOrNull()` 理论上可能不一致（pop 兜底分支 `:239-246` 只更新 `_prev`）；`backStackList` 属未使用的公开 API。
- **建议**：明确 `_prev` 仅派生（可由 `backStack`/转场状态算出），避免手写第二份；删除未用的 `backStackList`，或在需要时再开放。
- **工作量**：S（约 0.5 天，含导航栈单测核对 prev/backStack 一致性）。

### [P2-6] 模块级向上依赖：screens -> shell，与 shell -> screens 形成环形引用

- **位置**：`ui/screens -> ui/shell` 5 处：`TaskDetail.kt:39`、`AddActivity.kt:61`、`SettingsScreen.kt:56-57`、`TaskListScreens.kt:54`；反向 `ui/shell -> ui/screens` 19 处（`AppShell.kt:79-95`、`UiBridge.kt:7-8`）。
- **证据**：屏幕组合直接 import shell 层的 `UiBridge/SetSheet`；而 shell 外壳又 import 各屏 Composable。按分层惯例，`screens` 不应依赖 `shell`（shell 是屏幕之上的装配层）。
- **影响**：模块/包图呈环，后续若拆分独立模块（如 screen 模块 vs shell 模块）会被环依赖阻塞；编译/打包顺序与可见性约束变弱。
- **建议**：把 `UiBridge`/`SetSheet` 这类纯界面态契约下沉到 `ui/common`（或 `ui/contract`），screens 与 shell 都依赖 common；shell 继续依赖 screens 做装配，消除反向边。
- **工作量**：M（约 1 天，移动类 + 改 5 处 import + 编译回归）。

### [P2-7] UiBridge.dashEditing 是 Dashboard 局部编辑态，却挂在 shell 桥接层

- **位置**：`ui/shell/UiBridge.kt:29-30`（`val dashEditing: MutableState<Boolean>`）；读写点 `Dashboard.kt:85`、`AppShell.kt:434-438`。
- **证据**：`dashEditing` 只服务 Dashboard 编排面板的「编辑/完成」切换，作用域严格限于 Dashboard 屏；但与跨屏共享的 `showSort/actionFor/detailSub/addOverlay` 同列在 shell `UiBridge`。R18 将顶栏圆钮提升到浮层后，该标志由外壳浮层按钮与屏幕面板共享。
- **影响**：屏幕局部状态与跨屏桥接态混在一个对象，`UiBridge` 职责随新屏膨胀；判断哪些态属于本屏、哪些跨屏需要靠注释。
- **建议**：把纯单屏态（如 `dashEditing`）留在屏幕本地 `remember`；仅真正需要「内容层触发控件 + 浮层渲染」同读的态放 `UiBridge`。若保留桥接，按域分组注释清楚。
- **工作量**：S（约 0.25 天）。

### [P2-8] onboarded 标志由 AppState 直读直写 store，未归设置仓库

- **位置**：`core/State.kt:210`（`store.getBoolean("onboarded", false)`）、`State.kt:266`（`markOnboarded()` 内 `store.putBoolean("onboarded", true)`）。
- **证据**：`SettingsRepository` 持有其余所有标量偏好（休息时长/主题/语言/目标/周起始/提醒/图标 + Dashboard 编排），但引导完成标志绕过仓库，由 `AppState` 直接读写 `store`；`AppViewModel`（`State.kt:32-34`）已组装该仓库。
- **影响**：持久化键与读写分散在两处，设置域不完整；新增「重置偏好/迁移版本」时容易漏这个键。
- **建议**：把 `onboarded` 迁入 `SettingsRepository`（`isOnboarded/markOnboarded()`），`AppState` 转发；`State.kt:210` 的首启判定改读仓库初始态。
- **工作量**：S（约 0.5 天）。

### [P2-9] TimerController 同时承担计时引擎、快照持久化、相位结算落库，职责偏重

- **位置**：`core/TimerController.kt`：引擎状态 `:24-30`；节流脉冲 `:37,43,208-219`；暂停/继续/切段 `:125-161`；快照持久化 `:261-293`；相位结算落库 `:235-258`。
- **证据**：控制器同时依赖 `clock/settings/activities/tasks/store/codec`（`:15-21`），内部既算剩余时长，又写 `store("timer")` 快照、又向 `activities.addRecord` 落库、又 `tasks.bumpSegments`。R18 已整秒节流（`:40-43,208-219`）、`closeTimer` 不落库（`:106-109`）、`finishEarly` 显式结算（`:112-122`），职责进一步叠加。
- **影响**：计时正确性、持久化迁移、结算记账三条逻辑耦合在一类，改动其一易牵动其余；单测要同时打时间/存储/仓库三类桩。
- **建议**：抽出 `TimerSnapshotStore`（restore/persist/legacy decode）与 `PhaseRecorder`（结算落库 + 分段计数），`TimerController` 只保留相位/剩余/脉冲引擎；当前可先保留，作为后续重构项。
- **工作量**：L（约 2–3 天，建议随计时稳定性迭代渐进拆分，先抽快照持久化）。

### [P2-10] core 层内嵌 @Composable 计时驱动（TimerDriver），分层不纯

- **位置**：`core/State.kt:202-206`（`@Composable fun TimerDriver() { LaunchedEffect(Unit) { while(true){ delay(200); tick() } } }`）；挂载点 `MainActivity.kt:78`。
- **证据**：core 业务状态容器里定义了一个 Compose 副作用驱动，引入 `androidx.compose.runtime.LaunchedEffect` 与 `kotlinx.coroutines.delay`（`State.kt:5,9`）；core 其他类（仓库/控制器）为纯模型。
- **影响**：core 层感知 Compose 组合协程机制，分层边界被穿透；纯 JVM/单测环境引入 Compose runtime 依赖；驱动循环与状态容器混在同一类。
- **建议**：把 `TimerDriver` 移到 `ui/shell`（或 common），core 只暴露 `fun pulse()/tick()`；驱动循环由外壳组合挂载。当前 `AppState.pulse()`（`State.kt:200`）已可被服务侧调用，迁移成本低。
- **工作量**：S（约 0.5 天，移动函数 + 改 `MainActivity` 挂载点）。

---

## 三、补充核对（无独立缺陷，记录备查）

- **UI 未直读 AppState 私有字段**：grep `st.(_route|_prev|backStack|_sort|_actSheet|_hint|_onboardStep|vm.)` 在 ui 下无命中；私有封装未被屏幕侧穿透。
- **remember 无 key 统计**：全仓 `remember` 共 85 处 `remember {}` 形态；其中绝大多数持有 `MutableInteractionSource/Animatable` 等无需 key 的实例；带可变业务镜像的仅 P2-3 等少数几处，未发现 `remember(nowDate, records.size)` 类以集合大小为 key 的失效缓存模式。
- **`lang` 缓存双读**：`SettingsRepository._lang`（`SettingsRepository.kt:46-51`）与 `LocaleHelper.readSavedLang`（`LocaleHelper.kt:26`）在 `MainActivity.attachBaseContext`（`MainActivity.kt:42`）与仓库初始化各读一次；属启动期一次性读取，非运行时重复状态，暂不立项，仅备查。
- **TimerService 只读门面**：`TimerService.kt:51,101,116,130` 经 `AppHolder.state` 读 `AppState`，调 `st.pulse()`（`:102`），未直接持有仓库/存储；服务侧依赖方向合规。


## 附录 B · 维度 3–4 持久化与计时器/服务（part_b_data_timer.md）

# 架构审计分册 · 维度3 持久化与数据完整性 / 维度4 计时器与服务生命周期

- 基线：`main = e02b79f`（R18 已合），只读审计，未改源码、未跑 gradle/编译/单测。
- 审计范围：`app/src/main/java/com/focus/app/` 下 core 持久化层、TimerController、TimerService、MainActivity 及其 UI 调用链。
- 口径：每条问题含 **位置**(file:line)、**证据**、**影响**、**建议**、**工作量**；不确定项标注「待验证」。

## 本维度结论摘要（5 行内）

1. **Store 实例唯一性：已核实无「同文件两 Store 实例互相覆盖」风险**——UI 与 TimerService 共享同一 `AppState` / 同一 `FileStore`（AppHolder 单镜桥接），仅 Glass 熔断持第二份 `FileStore` 且键不相交。
2. 持久化走「临时文件 + fsync + rename」原子写，但失败被 `runCatching` 静默吞掉、损坏文件兜底成「空数据」，解码失败回退 legacy 文本时半截 JSON 会整包丢失。
3. 计时快照冷恢复**不与墙钟对账**：`running=true` 恢复后按旧时间戳现算，长时间被杀后首次脉冲可能落出「数小时」的超长记录；`running=true && runningSinceMs=null` 的不一致组合无归一化，倒计时假卡死。
4. 服务生命周期基本闭环（ServiceDecision 纯判定 + Main dispatcher 单刷新 job + START_STICKY），但服务重建窗口期 `state=null` 直接 STOP_SELF，错过相位不补发通知；Android 15/16 specialUse 后台拉起合规性待真机验证。
5. 底栏计时状态已 R18 下沉叶子；**全屏 TimerSheet 仍在根作用域直读 timer 状态**，每秒整秒跳变会重组整面板，是本维度残留热点。

---

## 维度3 · 持久化与数据完整性

### [P1] 杀进程后长间隔恢复：运行段未做时长封顶，可能落出超长记录污染统计

- **位置**：`app/src/main/java/com/focus/app/core/TimerController.kt:94-98`（`elapsedMs`）、`TimerController.kt:235-258`（`recordCurrentPhase`）、`TimerController.kt:273-293`（`restoreTimer`）。
- **证据**：
  - 恢复时直接照搬快照，不与墙钟对账：`TimerController.kt:289-290`
    ```kotlin
    _runningSinceMs = snap.runningSinceMs
    _running = snap.running
    ```
  - 运行中已流逝时长按旧时间戳现算：`TimerController.kt:95-97`
    ```kotlin
    val since = _runningSinceMs ?: return _elapsedBeforePauseMs
    val extra = (clock.nowMs() - since).coerceAtLeast(0L)
    return _elapsedBeforePauseMs + extra
    ```
  - 落库时长未封顶到相位总时长：`TimerController.kt:236-245`
    ```kotlin
    val elapsedSec = (elapsedMs() / 1000).toInt()
    if (elapsedSec < 1) return
    ...
    val start = end - elapsedSec * 1000L
    ```
  - 场景：计时在跑 → 进程被系统回收 / 过夜未开 App → 冷启动恢复 `running=true`、`runningSinceMs` 为旧时间戳。首次 `pulse()`/`tick()` 判定 `elapsedMs() >= totalSec*1000`（`TimerController.kt:210`）→ `onFinish()` → `recordCurrentPhase()` 写入 `sec = 数小时` 的记录，并对 focus 段 `bumpSegments`（`TimerController.kt:255-257`）。
  - 现有单测只覆盖「被杀 10 分钟内恢复」（`TimerResumeTest.kt:94-112`、`MigrationPersistenceTest.kt:117-128`），未覆盖长间隔 / 跨夜恢复。
- **影响**：专注分钟、时段数、柱图、年度月度统计被虚高污染；休息段也可能被记成超长；任务 segments 被误累加。
- **建议**：恢复时若 `running=true`，对可计入时长按 `_totalSec` 封顶；或恢复后先结算到相位边界，超出部分不计入记录；`recordCurrentPhase` 写入前 `elapsedSec.coerceAtMost(_totalSec)`。补「跨夜恢复」单测。
- **工作量**：约 0.5 天（含恢复路径与封顶单测）。

### [P1] 快照状态组合不一致兜底缺失：`running=true` 但 `runningSinceMs=null` 时倒计时假卡死

- **位置**：`TimerController.kt:289-290`（restore 赋值）、`TimerController.kt:94-98`（`elapsedMs`）、`TimerController.kt:296-307`（`decodeLegacyTimer`）。
- **证据**：
  - restore 不做一致性归一：`_running` 与 `_runningSinceMs` 分别照搬快照（见上）。
  - `since=null` 时 `elapsedMs()` 直接返回累计暂停值，不再随墙钟走：`TimerController.kt:95`
    ```kotlin
    val since = _runningSinceMs ?: return _elapsedBeforePauseMs
    ```
  - 旧格式 `runningSinceMs=0` 被转成 null：`TimerController.kt:303`
    ```kotlin
    runningSinceMs = f[3].toLongOrNull()?.takeIf { it != 0L },
    ```
  - 一旦出现 `running=true && since=null`（快照损坏 / 旧格式缺字段 / 未来版本写入异常），`elapsedMs` 冻结在 `_elapsedBeforePauseMs`，剩余时间不再随墙钟减少；UI 仍按 `_running=true` 显示暂停图标（`TimerController.kt:81`），状态与实际不符。
- **影响**：边界数据下计时「假活」——图标像在跑、时间不动；用户只能再次点暂停/继续才能解除。
- **建议**：restore 归一化：`running=true && runningSinceMs==null` 时降级为 `running=false`（时间戳锚点缺失，无法继续按时间戳模型跑）；或补 `since=clock.nowMs()`。补不一致组合单测。
- **工作量**：约 0.25 天 + 单测。

### [P1] FileStore 写盘失败被静默吞掉；损坏 / 截断文件兜底为「空数据」，半截 JSON 可致整包丢失

- **位置**：`core/Store.kt:46-64`（`getString` / `putString`）、`core/ActivityRepository.kt:61-76`、`core/TaskRepository.kt:71-84`、`core/TaskRepository.kt:109-120`。
- **证据**：
  - 写入全流程包在 `runCatching`，失败不重试、不告警、临时文件可能残留：`Store.kt:56-63`
    ```kotlin
    runCatching {
        FileOutputStream(tmp).use { os -> os.write(value.toByteArray()); os.fd.sync() }
        tmp.renameTo(target)
    }
    ```
  - 读文件失败 `getOrNull()` → `null`，仓库把 `null` 当「无数据」：`Store.kt:47-48`；`ActivityRepository.kt:62` `val raw = store.getString("records") ?: return`，`TaskRepository.kt:72` 同理。
  - JSON 解码失败后回退 legacy `|` 逐行解析：`ActivityRepository.kt:63-73`、`TaskRepository.kt:73-81`。若文件是**半截 JSON**（含 `{`/`}`/换行），按 `\n` 切行后再按 `|` 切字段，坏行全被跳过并 `WarnLog`，**好数据一并丢失**；回退解析成功后才 `persistRecords()` 重写（`ActivityRepository.kt:74`）。
- **影响**：满盘 / IO 错误 / 写中断时无感知；单次解码损坏可导致任务、记录整包静默消失，且无损坏备份可救。
- **建议**：① 写失败落 `WarnLog` 并清理/保留 tmp 供排查；② 读回区分「文件不存在」与「文件损坏」；③ 解码失败先把损坏文件备份为 `*.corrupt` 再回退 legacy，避免半截 JSON 被当文本整包跳过；④ 关键集合（tasks/records）加载失败可考虑从备份键恢复。
- **工作量**：约 1 天。

### [P2] 原子写缺目录项 fsync：rename 后掉电 durability 缺口

- **位置**：`core/Store.kt:53-64`。
- **证据**：仅 `os.fd.sync()` 刷文件内容（`Store.kt:59`），`renameTo(target)`（`Store.kt:62`）之后未对父目录做 fsync；POSIX 异常掉电 / 断电时目录项可能未落盘，上次写入回退。
- **影响**：极端掉电场景下最近一次持久化可能丢失（日常崩溃不触发）。
- **建议**：rename 后打开目录 fd 执行 `fsync`（minSdk 24 可用 `Os`/`FileDescriptor`）。
- **工作量**：约 0.25 天。

### [P2] 主线程全量文件 IO：每条记录 / 每次改动整包序列化落盘，无调度无合并

- **位置**：`core/ActivityRepository.kt:56-57,108-111`、`core/TaskRepository.kt:66-69,160-163`、`core/TimerController.kt:261-271`、`core/Store.kt:41`（每键一文件）。
- **证据**：所有 `persist*` 直接在调用线程写盘；`addRecord` 每次 `encodeArray(records 全量)` 重写整个 records 文件（`ActivityRepository.kt:57,109-110`）；任务增删改、segments bump 同样整包重写（`TaskRepository.kt:67,162,206,218,227,235,242,250,260,268`）。当前调用线程为 Main（UI 点击 / Service `Dispatchers.Main`，见 `TimerService.kt:36`），无 IO 调度、无防抖合并。
- **影响**：记录 / 任务增多后，暂停、切段、勾选完成等操作在主线程做文件序列化与写盘，低端机有卡顿 / ANR 风险。
- **建议**：持久化挪到 `Dispatchers.IO` 队列 + 防抖合并（内存态即时更新，IO 侧批量落盘）；或先写内存、协程节流刷盘。注意状态回提交回 Main。
- **工作量**：约 1–2 天。

### [P2] Glass 熔断持第二份 `FileStore` 实例：与主实例同目录、当前键不相交，但无隔离约束

- **位置**：`ui/common/Glass.kt:263`、`core/State.kt:58`、`core/Store.kt:40-75`。
- **证据**：
  - `checkPanic` 自建 `FileStore(ctx)`：`Glass.kt:263`，写 `glass_panic_disabled` / `glass_panic_version`（`Glass.kt:245-246,277-291`）。
  - 主 `AppState` 构造另一份 `FileStore`：`State.kt:57-58`。
  - 全仓 `FileStore(` 生产路径仅两处（`State.kt:58`、`Glass.kt:263`），其余为测试。两份实例共享 `filesDir/focus/` 目录；当前键名不相交，**实测无互相覆盖**，但代码层没有键隔离约束，未来键名碰撞即互相覆盖。
- **影响**：低概率隐患；当前不构成数据损坏。
- **建议**：熔断键改放独立子目录，或由主 `AppState` 注入同一 Store 单例（启动早期可先建一个轻量单例）。
- **工作量**：约 0.25 天。

### [P2] `weekStart` 设置项持久化并可选，但 WEEK 区间 / 柱图从未读取，偏好空转

- **位置**：`core/SettingsRepository.kt:67-72`、`core/State.kt:114-115`、`core/Data.kt:189-198,243-247,277`、`ui/screens/parts/SettingsParts.kt:124`。
- **证据**：
  - 设置页可选周起始并落库：`SettingsParts.kt:124` `val selected = st.weekStart == i`；`SettingsRepository.kt:69-71` 落 `weekStart`。
  - 但 `Repo.inRange` 的 WEEK 固定「今天往回 6 天」：`Data.kt:193` `DateRange.WEEK -> d >= shiftDay(today, -6, zone)`；`weekBars`（`Data.kt:243-247`）、`dailyBuckets` WEEK（`Data.kt:277`）同样按今天回溯，全程不读 `weekStart`。
- **影响**：用户改「周起始日」无任何效果，预期落空。
- **建议**：周区间按 `weekStart` 对齐本周起点；若产品不打算支持，移除该设置项。
- **工作量**：约 0.5 天。

### [P2] `weekBars` 统计全部 kind，与 `sessions/minutes/rangeStats` 仅 focus 的口径不一致

- **位置**：`core/Data.kt:243-247`（`weekBars`）、`core/Data.kt:201-214`（`focusRecords` 仅 focus）。
- **证据**：`weekBars` 计数不过滤 kind：`Data.kt:246` `records.count { recordDate(it, zone) == day }`；而 `minutes`/`sessions`/`rangeStats` 都走 `focusRecords` 只统计 `KIND_FOCUS`（`Data.kt:201-206,209-214,223-225`）。
- **影响**：近 7 天柱图「时段数」混入休息 / 读书条目，与汇总口径不一致。
- **建议**：明确柱图口径，与 `Summary`/`sessions` 对齐（仅 focus 或全量需统一）。
- **工作量**：约 0.25 天。

### [P2] 记录跨午夜 / 重叠无校验；时间轴按 `startMs` 归日，跨天段几何可倒挂

- **位置**：`core/Data.kt:158-159`（`recordDate`）、`core/Data.kt:299-311`（`timelineToday`）、`core/ActivityRepository.kt:140-152`（`addManualRecord`）。
- **证据**：
  - 记录归日只看 `startMs`：`Data.kt:158-159`；跨午夜段（23:50→00:10）归起始当天，`endMs` 的 `minuteOfDay` 可能小于 `startMin`：`Data.kt:301-305`。
  - 手动记录仅钳制起止倒挂，不检测与既有记录的重叠：`ActivityRepository.kt:141-142` `val clampedEnd = maxOf(startMs, endMs)`。
- **影响**：今日时间轴胶囊在跨天 / 重叠场景下几何可倒挂、互相覆盖；统计时长可能重复计入。
- **建议**：跨天记录在轴上截断到当日或标注跨天；可选做重叠区间检测。
- **工作量**：约 0.5 天。

### [P2] 双轨 JSON 编解码（OrgJson 生产 / KotlinJson 测试）边界行为有差异，手写 parser 转义与数字归一不完整

- **位置**：`core/Json.kt:26-225`（`KotlinJsonCodec`）、`core/OrgJson.kt:10-54`（`OrgJsonCodec`）、`core/State.kt:54-62`。
- **证据**：
  - 生产 `AppState(context)` 注入 `OrgJsonCodec`（`State.kt:57-58`），纯 JVM / 测试注入 `KotlinJsonCodec`（`State.kt:61-62`）。
  - `KotlinJsonCodec.readString` 对 `\uXXXX` 不解析代理对、不校验非法码点：`Json.kt:212-216`；数字解析 `readNumber` 按 `Long`/`Double` 归一（`Json.kt:187-194`），与 `org.json` 的整型 / 浮点归一化路径不同。
  - 生产落盘文本经 `OrgJsonCodec`，若将来 MemoryStore / 测试侧混用 Kotlin 解码器回读，数字类型（Int/Long/Double）可能错位。
- **影响**：编解码双轨本身是为可测性设计，但两套实现的边缘兼容性缺对照测试；长期有类型错位隐患。
- **建议**：解码后统一归一化数字（按需转 Int/Long）；补一套双 codec 同模型 round-trip 对照测试。
- **工作量**：约 0.5 天。

### [P2] `daysInMonth` 用默认时区日历，未走时钟时区；DST / 时区切换日边界待验证

- **位置**：`core/Data.kt:250-255`。
- **证据**：`daysInMonth(today)` 内部 `Calendar.getInstance()`（默认时区，`Data.kt:251`），未使用 `clock.zone()`；`isoToMs`/`calendarOf` 则按时钟时区（`Clock.kt:32-59`）。月份桶只取年月日，时区影响小；但默认时区与 App 时区不一致时月末天数可能偏差。
- **影响**：低概率边缘月份统计桶天数偏差。
- **建议**：`daysInMonth` 接收 `ZoneId`，与其它日历函数统一时区。
- **工作量**：约 0.1 天。

---

## 维度4 · 计时器与服务生命周期

### [P1] 已核实：TimerService 与 AppState / Store 共享同一实例，无双实例写覆盖风险；但服务重建窗口期 `state=null` 决策 STOP_SELF

- **位置**：`AppHolder.kt:18-32`、`MainActivity.kt:63-64`、`AppStateViewModel.kt:23-27`、`TimerService.kt:51-55,101`、`core/ServiceDecision.kt:25-31`。
- **证据**：
  - 唯一 `AppState` 由 `AppStateViewModel` 构造：`AppStateViewModel.kt:26` `state = AppState(getApplication())`。
  - MainActivity 取**同一实例**并发布到只读镜像：`MainActivity.kt:63-64` `val st = vm.state; AppHolder.publish(st)`；`AppHolder.kt:29-31` `internal fun publish(s)` 为唯一写入入口。
  - TimerService 只读 `AppHolder.state`，**不新建 AppState / Store**：`TimerService.kt:51` `val st = AppHolder.state`、`TimerService.kt:101` `AppHolder.state ?: run { stopSelf(); return }`。
  - 全仓 `FileStore(` 生产仅 `State.kt:58` 与 `Glass.kt:263`（见 P2 隔离项）。**结论：TimerService 与 UI 读写同一 Store，不存在「同一文件两个 Store 实例互相覆盖」；当前所有状态读写均在 Main 线程（`TimerService.kt:36` scope = `Dispatchers.Main`），无线程间竞态。**
  - 残留窗口：START_STICKY 在 Activity 重建 / 重新 publish 之前先拉起服务时，`AppHolder.state==null` → `ServiceDecision.decide` 输出 `STOP_SELF`（`ServiceDecision.kt:26-30`、`TimerService.kt:52-55,75-77`），服务自停；随后 `MainActivity.onCreate` 再 `TimerService.start`（`MainActivity.kt:75,79-82`）。系统若在 onCreate 前反复拉起，会出现服务空转启停，窗口期常驻通知不显示。
- **影响**：正常路径无写覆盖；冷恢复 / 重建窗口期服务可能短暂自停、通知缺席，依赖 Activity 二次拉起。
- **建议**：服务侧 `state==null` 时可直接读 `FileStore` 的 `timer` 快照做决策（是否在跑），或在 `AppHolder.publish` 后由服务补一次 `start`；缩短空转窗口。
- **工作量**：约 0.5–1 天。

### [P1] TimerSheet 根作用域直读 timer 状态，整面板随每秒脉冲重组（残留热点，未做底栏式叶子下沉）

- **位置**：`ui/shell/TimerSheet.kt:99-104,217,243,265`；对照已下沉叶子 `ui/shell/BottomCluster.kt:288-329`。
- **证据**：
  - TimerSheet 根作用域直接订阅计时状态：`TimerSheet.kt:99-104`
    ```kotlin
    val total = st.timerTotalSec.coerceAtLeast(1)
    val progress = minOf(1f, (total - st.timerLeftSec).toFloat() / total)
    val nextKind = st.phaseKind((st.timerPhase + 1) % PHASE_COUNT)
    val currentLabel = stringResource(phaseRes(st.phaseKind(st.timerPhase)))
    val sub = if (st.timerRunning) currentLabel else ...
    ```
  - 剩余时间文字（`TimerSheet.kt:217`）、相位点（`TimerSheet.kt:243` `if (i == st.timerPhase)`）、播放 / 暂停图标（`TimerSheet.kt:265`）都在根级 `Column` 子树内，随根作用域状态订阅一起重组。
  - 底栏 R18 已把同类状态下沉到独立叶子：`CapsuleClockText`（`BottomCluster.kt:289-301`，只读 `timerLeftSec`）、`CapsuleTitle`（`304-315`，读 `timerMode/timerTaskId`）、`CapsulePlayIcon`（`318-321`，只读 `timerRunning`）、`CapsuleRing`（`324-329`，读 `timerTotalSec/timerLeftSec/timerMode`）。**TimerSheet 未做同样拆分。**
  - 计时运行中整秒跳变每秒推进一次 `_tick`（`TimerController.kt:214-218`），TimerSheet 打开时每秒重组整棵 316dp 面板 + 玻璃子树。
- **影响**：面板打开期间每秒重组整棵子树，动画 / 玻璃 / 圆环绘制开销上升；与底栏 R18 优化目标不一致。
- **建议**：把剩余时间文字、进度环、相位点、播放图标拆成叶子组件，仅叶子分别订阅 `timerLeftSec`/`timerPhase`/`timerRunning`；根作用域只保留布局与操作回调。
- **工作量**：约 0.5 天。

### [P2] `prev` / `setPhase` 切段不落当前段记录；`next` 落记录、回退不落，语义不对称

- **位置**：`core/TimerController.kt:139-145`、`TimerController.kt:147-161`（`movePhase`/`applyPhase`）。
- **证据**：
  - `next()` 先落库再切段：`TimerController.kt:139` `fun next() { recordCurrentPhase(); movePhase(_phaseIndex + 1) }`。
  - `prev()` 直接切段：`TimerController.kt:142` `fun prev() = movePhase(_phaseIndex - 1)`；`setPhase(i)` 同样直接 `movePhase`：`TimerController.kt:145`。当前段已流逝秒数被丢弃、不记账。
  - UI 入口：`TimerSheet.kt:256`（prev）、`TimerSheet.kt:269`（next）、`TimerSheet.kt:256` 回退钮。
- **影响**：用户回退 / 跳段时当前专注时长丢失；与「切段按实际已过秒数落库」的既定语义不一致。
- **建议**：`prev`/`setPhase` 也先 `recordCurrentPhase()`；若产品语义就是「放弃本段」，需在代码注释与文案上明确。
- **工作量**：约 0.25 天。

### [P2] `toggleMode` 旧入口绕过 `movePhase`/`applyPhase` 手工拼装字段，且仍被底栏圆环内钮调用

- **位置**：`core/TimerController.kt:189-202`；调用点 `ui/shell/BottomCluster.kt:361`；对照 `applyPhase` `TimerController.kt:153-161`。
- **证据**：
  - `toggleMode` 直接手工赋值 `_phaseIndex`/`_totalSec`/`_elapsedBeforePauseMs`/`_runningSinceMs`/`_running`，未走 `movePhase` 取模、未复用 `applyPhase`：`TimerController.kt:193-199`。
  - 该旧入口仍在线上 UI：`BottomCluster.kt:359-361` 圆环白圆 `clickable { st.toggleMode() }`。
  - 相位顺序为 break/focus/short/long（`TimerController.kt:50-55`），`toggleMode` focus→break 落到 phase 0、break→focus 落到 phase 1；与 `phases()` 定义耦合，后续改相位定义易漏改此分支。
- **影响**：新旧两条切段路径状态拼装重复，维护风险；旧入口与 `next/prev` 语义可能漂移。
- **建议**：把 `toggleMode` 合并到 `applyPhase` / 专用切换函数；确认产品是否保留 focus↔break 直切，必要时统一入口。
- **工作量**：约 0.25 天。

### [P2] 服务通知相位跳变检测依赖 `lastPhase`，服务死亡期间跨过的相位不补发完成通知

- **位置**：`TimerService.kt:38,64,103-106`、`MainActivity.kt:75,79-82`。
- **证据**：
  - `lastPhase` 在 `onStartCommand` 初始化为当前相位：`TimerService.kt:64` `lastPhase = st.timerPhase`；刷新循环仅比较与 `lastPhase` 之差：`TimerService.kt:103-105`。
  - 服务被回收 / 重启期间已经跨过的相位，重启后 `lastPhase` 即新相位，不会补发 `postFinishNotification`（`TimerService.kt:130-143`）。
- **影响**：后台漏跑 / 服务重建场景下，用户收不到阶段完成提醒；已落库的记录仍在，但提醒缺失。
- **建议**：启动时对比持久化快照 / 最近记录的相位；对错过的相位补一条汇总通知；补服务恢复路径单测。
- **工作量**：约 0.5 天。

### [P2] Android 12+/14+ 前台服务限制：声明齐全，但后台拉起失败仅记日志；targetSdk 36 下 specialUse 合规性待真机验证

- **位置**：`TimerService.kt:205-225`、`TimerService.kt:81-88`、`AndroidManifest.xml`（service `specialUse` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`）、`app/build.gradle.kts:17`（`targetSdk = 36`）。
- **证据**：
  - 权限已声明：`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`；服务 `exported="false"`；API 34+ `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`（`TimerService.kt:82-87`），manifest 带 `pomodoro-timer` 子类型属性。
  - `startForegroundService` 失败 `runCatching` 后仅 `WarnLog`：`TimerService.kt:207-213,216-225`；API 31+ 后台拦截异常分类隔离在 `isFgsStartNotAllowed`（`TimerService.kt:227-229`）。
  - targetSdk 36（Android 16）下 specialUse 后台启动 / 展示限制可能进一步收紧；当前无真机 / 系统版本实测记录，**合规性待验证**。
- **影响**：特定后台拉起场景服务起不来，计时静默退化为仅前台可见；失败对用户不可见。
- **建议**：补后台拉起（屏幕关闭 / 通知栏 / 回收重建）场景真机测试；拉起失败给用户可见提示而非仅日志；核对 Android 15/16 specialUse 白名单要求。
- **工作量**：约 0.5 天（含待验证项）。

### [P2] 双驱动链节奏不同步：UI 200ms `TimerDriver` / 服务 5s `refresh`，后台精度粗，需明确分工

- **位置**：`core/State.kt:203-206`、`MainActivity.kt:78`、`TimerService.kt:67-72,100-112`、`TimerController.kt:208-219`。
- **证据**：
  - UI 驱动：`State.kt:205` `LaunchedEffect(Unit) { while (true) { delay(200); tick() } }`，挂载于 `MainActivity.kt:78`。
  - 服务驱动：`TimerService.kt:67-72` `delay(REFRESH_INTERVAL_MS)`（5s，`TimerService.kt:201`）→ `refresh()` → `st.pulse()`（`TimerService.kt:102`）。
  - 两条链都进 `TimerController.tick()`；暂停态直接返回不写状态（`TimerController.kt:209`）。前台由 200ms 链驱动，后台由 5s 链驱动；后台通知剩余时间最多 5s 误差，相位结算在两条链上都可能触发（当前均 Main 线程串行，无重入）。
- **影响**：后台计时 / 通知精度偏粗；前后台切换时驱动链交接边界需关注（如 Activity 重启后服务重复 start）。
- **建议**：明确前后台分工与精度口径；后台 5s 刷新可接受，相位结算逻辑补服务侧单测；确认重复 `start` 时旧 job 取消（`TimerService.kt:66`）行为稳定。
- **工作量**：约 0.25 天。

### [P2] Compose 可变状态无线程安全约束；当前全 Main 访问，一旦持久化 / 驱动挪线程即竞态

- **位置**：`core/State.kt:215,251`、`core/ActivityRepository.kt:20`、`core/TaskRepository.kt:20-21`、`TimerService.kt:36`。
- **证据**：仓库列表为 `mutableStateListOf`（`ActivityRepository.kt:20`、`TaskRepository.kt:20-21`），状态为 `mutableStateOf`；当前 TimerService scope=`Dispatchers.Main`（`TimerService.kt:36`），所有读写在 Main，无竞态。但 P2 持久化项若把落盘挪到 IO 线程，状态共享需同步约束；`mutableStateListOf` 非线程安全。
- **影响**：当前无问题；属架构约束缺口，后续改线程模型时易引入竞态。
- **建议**：在 core 层注释 / 规范上明确「业务状态只在 Main 读写，持久化结果回 Main 提交」；落盘与状态变更解耦。
- **工作量**：约 0.25 天（规范 + 注释）。

### [P2] `finishEarly()` 已在 State 暴露，但 UI 无调用点；旧 / 新计时入口接线待确认

- **位置**：`core/State.kt:188`、`core/TimerController.kt:112-122`；UI 调用点 grep 结果。
- **证据**：`finishEarly()` 落库 + 归零 + 暂停（`TimerController.kt:112-122`），经 `State.kt:188` 暴露；全仓 UI 侧无 `finishEarly` 调用（grep 仅 State/TimerController 定义与转发）。`setCustomDuration`、`setTimerTaskId` 同样仅在 core 暴露，UI 未见直接调用。
- **影响**：R18 新增的「提前结束」能力未接线到界面；若属规划中入口则为待办，若遗漏则功能不可达。
- **建议**：确认产品意图：补 UI 入口（如面板提前结束钮）或标注为内部 API；清理未使用的转发方法。
- **工作量**：约 0.25 天。

---

## 附：关键事实核查清单（已验证）

| 核查项 | 结论 | 证据 |
| --- | --- | --- |
| TimerService 是否自建 AppState/Store | 否，只读 `AppHolder.state` 镜像 | `TimerService.kt:51,101`；`AppHolder.kt:29-31` |
| UI 与 Service 是否同一 Store 实例 | 是，同一 `AppState` → 同一 `FileStore` | `AppStateViewModel.kt:26`；`MainActivity.kt:63-64`；`State.kt:58` |
| 生产 / 测试编解码双轨 | 生产 `OrgJsonCodec`，测试 `KotlinJsonCodec` | `State.kt:57-62`；`OrgJson.kt`；`Json.kt` |
| 原子写 | tmp + `fd.sync` + `renameTo`；缺目录 fsync、失败静默 | `Store.kt:55-63` |
| v1/v2/v3 迁移 | v3 JSON 对象；v1/v2 `|` 文本逐行回退，坏行跳过；记录迁移后回写 v3 | `ActivityRepository.kt:61-76`；`TaskRepository.kt:71-84`；`TimerController.kt:296-307` |
| 服务线程模型 | 单 `SupervisorJob + Dispatchers.Main`，单刷新 job | `TimerService.kt:36,66-72` |
| 通知渠道 | status（LOW，无声无振）/ finish（HIGH，振动+灯） | `TimerService.kt:163-183` |
| 状态驱动链 | UI `TimerDriver` 200ms；Service `refresh` 5s；均走 `tick()` | `State.kt:203-206`；`TimerService.kt:69-70,102` |


## 附录 C · 维度 5–7 渲染玻璃 / 导航弹层 / 资源一致性（part_c_render_nav_res.md）

# R19 架构审计 · 分册 C（维度 5 渲染/玻璃图层 · 维度 6 导航与弹层 · 维度 7 资源与 UI 一致性）

- 基线：`main = e02b79f`（R18 已合）；只读静态审计，未跑 gradle / 编译 / 单测。
- 静态闸门：`tools/color_gate.py`、`tools/icon_gate.py` 均 `[gate] 全部通过 ✔`。
- 审计范围：`app/src/main/java/**`、`app/src/main/res/**`；测试对照 `app/src/test/java/**`。

## 本维度结论摘要（5 行内）

1. R18 已把 5 屏顶栏圆钮提升到 `GlassOverlayLayer`，**可达内容层的白罩点已清除**；残留白罩仅存在于不可达死路由 `Route.ActivityShare` 与三屏自建的嵌套录制层。
2. 外壳录制层之内又嵌套 3 个屏内 `LayerBackdrop`（Activity / AddActivity / TasksOverview），一帧最多 4 层离屏录制，存在 overdraw 与拓扑分叉。
3. `TimerSheet` 未做 R18 式计时态下沉，整面板在主体作用域直读 `timerLeftSec/timerRunning/timerPhase`，随每秒 tick 整组重组。
4. 导航矩阵覆盖不全：仅 `TaskList(TODAY)` 入矩阵，其余 4 个 `TaskKind`、新建草稿 `Detail(null,true)`、`bridge.draft` 退出链未锁定；`canGoBack()` 未计入 bridge 浮层。
5. 资源侧：中英 string key **1:1 无差集**，但有 **50 个孤儿 key**；drawable 与注册表 45 图标全映射无孤儿；9 处私有 `Color(0x)`、448 处 `dp`、98 处 `sp` 字面量散落屏幕层。

---

# 维度 5 · 渲染 / 玻璃图层架构

## 5.1 外壳双层拓扑（AppShell.kt）

| 层 / 节点 | 位置 | 说明 |
| --- | --- | --- |
| `ScreenContentLayer` | AppShell.kt:209-346 | 内容层：路由分发 + AnimatedContent 转场 + 左缘跟手返回；滚动状态按路由注册（:119-120） |
| 录制层 `layerBackdrop(backdrop)` | AppShell.kt:193-197 | 包住被缩放的 `contentBox`，录进采样层的是缩放后最终画面 |
| `GlassOverlayLayer` | AppShell.kt:350-410 | 浮层：`TopActionsOverlay`(:361)、`StickyTopBar`(:364)、`BottomCluster`(:367)、`FocusFab`(:380)、`TimerSheet`(:388)、ActSheet(:391-395)、各 Popups(:399-405)、`HintBar`(:408) |
| `LocalBackdrop` 供给 | AppShell.kt:200 | 采样源**只下发给浮层兄弟子树**；内容子树不回读同一录制层（切断自引用边） |
| `backdropScale` | AppShell.kt:162-169 | `timerOpen` 时内容层 1.0 → `UiMotion.backdropScaleClosed`(0.96, Interactions.kt:73)，spring 回弹 |
| `backdropDisabled` 摘除通道 | AppShell.kt:174-175, 153-158 | Intent extra `glass_backdrop=off` / 系统属性 `focus.glass.backdrop=off`；置位后不建录制层、`LocalBackdrop` 传 null、不挂 `layerBackdrop` |

### 5.1.1 拓扑证据摘录

```kotlin
// AppShell.kt:185-202
val contentBox: @Composable () -> Unit = {
    Box(Modifier.graphicsLayer { scaleX = backdropScale; scaleY = backdropScale }) {
        ScreenContentLayer(st, scroll, captureMode, startScroll, bridge)
    }
}
if (backdrop != null) { Box(Modifier.layerBackdrop(backdrop)) { contentBox() } }
else { contentBox() }
CompositionLocalProvider(LocalBackdrop provides backdrop) {
    GlassOverlayLayer(st, scroll, captureMode, hideCluster, bridge)
}
```

### 5.1.2 三屏自建嵌套录制层（外壳录制层之内的第二层）

| 屏幕 | 创建点 | 录制包裹点 | Provider 点 |
| --- | --- | --- | --- |
| ActivityScreen | ActivityScreen.kt:92-93 | :100 | :120 `CompositionLocalProvider(LocalBackdrop provides screenBackdrop)` |
| AddActivity | AddActivity.kt:147-148 | :155 | :242 |
| TasksOverview | TasksOverview.kt:62-63 | :70 | :141 |

> 三屏判定条件一致：`!GlassConfig.backdropDisabled && !GlassConfig.panicDisabled`。

## 5.2 全仓 GlassSurface 调用点清单（24 处 + 5 个共享原子内点位）

> 分层判定：**浮层** = `GlassOverlayLayer` 子树（AppShell:391-405 各 Popups / TimerSheet / BottomCluster / StickyTopBar）；**内容层** = `ScreenContentLayer` 子树。内容层内若挂了屏内 `screenBackdrop` Provider，则采样可用；未挂则走 `source==null` 兜底白罩（Glass.kt:432,448-450,481）。

| # | 位置 | role / 用途 | 所在子树 | 采样源 | 白罩风险 |
| --- | --- | --- | --- | --- | --- |
| 1 | Atoms.kt:137（`CircleBtn` 内） | SmallButton，所有圆钮 | 随调用点：浮层 / 内容层 | 浮层=app backdrop；内容=屏内 screenBackdrop | 内容层已挂 Provider，无残留 |
| 2 | Atoms.kt:164（`SquareBtn` 内） | SmallButton，方钮 | 仅 AppShell:435（Dashboard 编辑方钮） | app backdrop | 无 |
| 3 | Atoms.kt:341（`PillBtn` 内） | Capsule，主按钮 | ActivityExtras.kt:128（`ActivityAddSheet` 浮层） | app backdrop | 无 |
| 4 | Atoms.kt:371（`SheetIconBtn` 内） | SmallButton，Sheet 头钮 | TaskSheets.kt:120,127（详情浮层）；ActivityExtras.kt:481（Sheet 浮层） | app backdrop | 无 |
| 5 | Atoms.kt:440（`FocusFab` 内） | SmallButton，实心 FAB | AppShell.kt:380（浮层） | app backdrop | 无 |
| 6 | Glass.kt:538（`GlassTabIndicator` 内） | TabIndicator，底栏选中片 | BottomCluster.kt:195（浮层） | app backdrop | 无 |
| 7 | ActivityScreen.kt:153 | Bar，活动页顶栏工具胶囊背板 | 内容层（ActivityTopBar） | 屏内 screenBackdrop（:120） | 无（已挂 Provider） |
| 8 | AddActivity.kt:308 | Capsule，类型菜单底板 | `AddActivityPopups`（浮层，AppShell:402） | app backdrop | 无 |
| 9 | AddActivity.kt:354 | Capsule，放弃更改胶囊底板 | `AddActivityPopups`（浮层） | app backdrop | 无 |
| 10 | TaskSheets.kt:94 | Capsule，详情 Sheet 底板 | `DetailPopups`（浮层，AppShell:401） | app backdrop | 无 |
| 11 | AddActivityParts.kt:157（`TimeWheel`） | SmallButton，滚轮件 | `AddActivityPopups`（浮层，AddActivity.kt:333） | app backdrop | 无 |
| 12 | AddActivityParts.kt:224（`SaveCheckBtn`） | SmallButton，保存钮 | 内容层（AddActivity.kt:257） | 屏内 screenBackdrop（:242） | 无（已挂 Provider） |
| 13 | SettingsParts.kt:64（`SettingsSheet`） | Capsule，设置偏好 Sheet 底板 | `SettingsPopups`（浮层，AppShell:403） | app backdrop | 无 |
| 14 | ActivityExtras.kt:455（`SheetScaffold`） | Capsule，Sheet 面板本体 | 浮层 Sheet（:109/:152）；另死路由 `Route.ActivityShare` 内容层复用 | 浮层=app backdrop；死路由=source null | **死路由内残留兜底白罩**（不可达） |
| 15 | ActivityExtras.kt:464（`SheetScaffold` 把手） | SmallButton，顶部把手条 | 同上 | 同上 | 同上 |
| 16 | TaskListScreens.kt:200（`PopOverlay`） | Capsule，任务气泡底板 | `TaskListPopups`（浮层，AppShell:400） | app backdrop | 无 |
| 17 | TimerSheet.kt:146 | Capsule，计时面板本体 | 浮层（AppShell:388） | app backdrop | 无 |
| 18 | TimerSheet.kt:159 | SmallButton，计时面板把手 | 浮层 | app backdrop | 无 |
| 19 | BottomCluster.kt:171 | Bar，合并态圆钮背板 | 浮层 | app backdrop | 无 |
| 20 | BottomCluster.kt:189 | Bar，导航 pill 外壳 | 浮层 | app backdrop | 无 |
| 21 | BottomCluster.kt:236 | Capsule，计时胶囊背板 | 浮层 | app backdrop | 无 |
| 22 | BottomCluster.kt:364 | SmallButton，胶囊内模式钮 | 浮层 | app backdrop | 无 |
| 23 | BottomCluster.kt:398（`NavCircleBtn`） | SmallButton，搜索圆钮 | 浮层 | app backdrop | 无 |
| 24 | AppShell.kt:534（`StickyTopBar` 背板） | Bar，吸顶栏 88dp 羽化背板 | 浮层 | app backdrop | 无 |

**R18 之后残留白罩点结论**：可达路径上无残留；唯一兜底白罩位于不可达死路由 `Route.ActivityShare → ActivityShareSheet → SheetScaffold`（ActivityExtras.kt:455/464）。详见 6.2 P2-1。

## 5.3 熔断 / 安全收口 / GlassConfig 现状

| 机制 | 位置 | 现状 |
| --- | --- | --- |
| `toBackdropSafe()` | Glass.kt:358-364 | 全站唯一形状安全转换点；`CircleShape` 与百分比角 → `RoundedCornerShape(999.dp)`；仅在 `GlassSurface:434` 调用一处 |
| `panicDisabled` 熔断 | Glass.kt:242-298 | 启动早于 `setContent`（MainActivity.kt:55 `checkPanic`）；按崩溃签名（`Corner size in Px` / `drawBackdrop` / `GlassSurface` / `Glass.kt`）置位；按 `versionCode` 持久化，升级自动解除；`GlassSurface:448` `backdropLive = source != null && !panicDisabled` |
| `backdropDisabled` 摘除 | Glass.kt:149-162, 207-229 | Intent extra `glass_backdrop=off`、系统属性 `focus.glass.backdrop=off` 双通道；未带值保持现状；`on` 显式恢复 |
| 强制档位 `forceTier` | Glass.kt:131-138, 169-194 | Intent `glass_tier=agsl/blur/static` + JVM 属性 `focus.glass.tier`；`rememberGlassTier:368` 按 SDK 33+/31+/其余自选 AGSL/BLUR/STATIC |
| 兜底基底 `glassFallbackBase` | Glass.kt:394-401 | 深色 base 亮度 <0.5 → 低 alpha 白罩 `FALLBACK_VEIL_ALPHA=0.18`；浅色 base alpha 压到 ≤0.22；纯函数可单测（`GlassFallbackTest`） |

**不一致点**：外壳录制层创建（AppShell.kt:175）只判 `backdropDisabled`，**未并入 `panicDisabled`**；三屏本地录制层判了双条件。熔断态下外壳仍会多建一个录制层（`GlassSurface` 另有 `backdropLive` 兜底，不会崩，仅资源浪费）。

## 5.4 Glass.kt 结构与可维护性（549 行）

### 5.4.1 声明 / 函数清单与行数

| 声明 | 行区间 | 行数 | 职责 |
| --- | --- | --- | --- |
| `enum GlassTier` | 65-74 | 10 | AGSL / BLUR / STATIC 三档 |
| `enum GlassState` | 77-85 | 9 | Idle / Pressed / Selected / Dragging |
| `enum GlassRole` | 98-118 | 21 | SmallButton / Bar / Capsule / TabIndicator 规格档 |
| `enum GlassIntensity` | 124-128 | 5 | **遗留强度别名** → role 映射 |
| `object GlassConfig` | 131-299 | 169 | forceTier / 档位解析 / 熔断 / 持久化 |
| `LocalBackdrop` | 307 | 1 | staticCompositionLocal |
| `enum GlassOp` + `glassOps()` | 312-324 | 13 | 效果序列纯函数 |
| `Outline.minCornerRadiusPx()` | 327-338 | 12 | 最小圆角提取 |
| `toBackdropSafe()` | 358-364 | 7 | 形状安全收口 |
| `rememberGlassTier()` | 367-376 | 10 | 档位解析 Composable |
| `colorLuminance()` / `glassFallbackBase()` | 379-401 | 23 | 亮度 + 兜底基底纯函数 |
| `GlassSurface` | 418-492 | 75 | 玻璃表面主体 |
| `GlassTabIndicator` | 507-549 | 43 | 底栏液态选中片 |

### 5.4.2 重复绘制 / 过度重组点（file:line）

| 位置 | 现象 | 判定 |
| --- | --- | --- |
| BottomCluster.kt:102 | 顶层 `val compact = scroll.value > ...` 在 `BottomCluster` 主体作用域直读滚动量；滚动每像素增量都使该作用域失效，重算 14 个几何 `animateDpAsState`（:130-138） | 滚动驱动的整簇重组；timer 态已下沉叶子（:141-142 注释），滚动态未下沉 |
| AppShell.kt:423 | `TopActionsOverlay` 顶层 `scroll.value > thresholdPx`；滚动像素级失效整个浮层钮行 | 同上 |
| AppShell.kt:502 | `StickyTopBar` 顶层 `scroll.value > thresholdPx`；另有 `animateFloatAsState`(:505-509) | 同上 |
| TimerSheet.kt:99-104, 217, 243, 265 | 主体作用域直读 `timerTotalSec / timerLeftSec / timerPhase / timerRunning`；每秒 tick 整面板重组（分段圆点 :243、播放图标 :265 随主体一起重算） | **未做 R18 式叶子下沉**，详见 P1-2 |
| Glass.kt:467-472 | 每帧 `createOutline` + `minCornerRadiusPx` 在 effects lambda 内为 lens 计算轮廓；尺寸有限性已守卫（:467） | 库内既定路径，未见冗余分支；可在 profile 后评估缓存轮廓 |
| Glass.kt:487-489 | 非透明 base 时再叠一层 `matchParentSize().clip().background()` 基底 Box；与 `glassMod` 双层绘制 | 设计如此（玻璃层 + 实心基底分离），非缺陷 |

## 5.5 渲染图层问题清单

### [P1] 三屏在外壳录制层内嵌套自建 `LayerBackdrop`，一帧最多 4 层离屏录制

- **位置**：ActivityScreen.kt:92-100, 120；AddActivity.kt:147-155, 242；TasksOverview.kt:62-70, 141；外壳 AppShell.kt:193-197
- **证据**：三屏各自 `rememberLayerBackdrop()` + `Modifier.layerBackdrop(screenBackdrop)`；外壳 AppShell:194 又在外层包 `layerBackdrop(backdrop)`。即外壳录制子树之内再叠 3 个屏内录制层；三屏复制同一段创建 / 熔断判定代码。
- **影响**：每屏离屏缓冲叠加，GPU 内存与 overdraw 上升；拓扑与注释所述「内容侧不再回读录制层」的单录制层模型分叉；后续维护者需同时理解两层采样源。
- **建议**：优先把三屏顶栏钮并入 `TopActionsOverlay`（R18 已对 5 屏完成同款提升），删除屏内 `screenBackdrop`；若暂不迁，抽出共用 `rememberSafeBackdrop()` helper 收口创建与双条件判定。
- **工作量**：3-5 人日（并入浮层）/ 1 人日（抽 helper 收口）。

### [P1] `TimerSheet` 未做 R18 式计时态下沉，整面板随每秒 tick 重组

- **位置**：TimerSheet.kt:99-104, 217, 243, 265
- **证据**：主体作用域直读 `st.timerTotalSec`、`st.timerLeftSec`、`st.timerPhase`、`st.timerRunning`；R18 仅把 `BottomCluster` 计时态下沉到叶子（BottomCluster.kt:141-142 注释、:288-329 叶子拆分），`TimerSheet` 未做同样隔离。`timerLeftSec` 每秒变化即失效整个计时面板（含分段圆点 :243、播放/暂停图标 :265 分支）。
- **影响**：每秒 tick 整面板重组，未隔离到时间文字 / 圆环等最小叶子；中低端机上计时面板滚动 / 切换相位时有多余重组开销。
- **建议**：把剩余秒数、进度、运行态下沉到独立叶子 Composable（对照 BottomCluster.kt:288-329 的 CapsuleClockText / PlayIcon / Ring 拆法），主体只读 `timerPhase` / `timerMode` 等低频态。
- **工作量**：1-2 人日。

### [P2] 外壳录制层创建未并入 `panicDisabled` 判定，与三屏条件不一致

- **位置**：AppShell.kt:174-175；对照 ActivityScreen.kt:92, AddActivity.kt:147, TasksOverview.kt:62
- **证据**：外壳仅判 `!GlassConfig.backdropDisabled`；三屏本地录制层判 `!backdropDisabled && !panicDisabled`。`GlassSurface:448` 另有 `backdropLive` 兜底，熔断态不会崩，但外壳录制层仍被创建。
- **影响**：熔断（panic）态下外壳多建一个录制层，轻微资源浪费；两处判定规则分叉，后续易漂移。
- **建议**：外壳条件对齐三屏（`!backdropDisabled && !panicDisabled`），或并入 5.5 条 P1 的共用 helper。
- **工作量**：0.5 人日。

### [P2] 条件分支内调用 `rememberLayerBackdrop()`，Compose 槽位规则待验证

- **位置**：AppShell.kt:175
- **证据**：`val backdrop = if (!backdropDisabled) rememberLayerBackdrop() else null`；`remember` 调用处于条件分支。生产开关冷启动一次性读取不翻转（AppShell:153-158），当前不触发槽位错位；库为外部 AAR，仓内无法核实 `rememberLayerBackdrop` 内部是否包 `remember`。
- **影响**：若运行时开关可翻转，remember 槽位可能错位；**待验证**。
- **建议**：改为外层 `remember { if (条件) rememberLayerBackdrop() else null }` 固定槽位；先核实库实现。
- **工作量**：0.25 人日。

### [P2] `Glass.kt` 549 行混合 6 类关注点，`GlassIntensity` 为遗留强度别名

- **位置**：Glass.kt:65-549；`GlassIntensity` :124-128
- **证据**：同文件含 tier/state/role/intensity 枚举、169 行 `GlassConfig`、`LocalBackdrop`、纯函数 ops / 安全形状 / 兜底基底、`GlassSurface`(75 行)、`GlassTabIndicator`(43 行)。`GlassIntensity` 为旧强度命名 → role 映射别名，新代码应直接传 `GlassRole`。
- **影响**：单文件偏大，档位配置与表面组件耦合；别名沿用强度命名，新增调用点易误用。
- **建议**：拆 `GlassConfig.kt` / `GlassSurface.kt` / `GlassRole.kt`；评估移除或 `@Deprecated` 标注 `GlassIntensity` 别名。
- **工作量**：1 人日（纯搬迁，不改行为）。

---

# 维度 6 · 导航与弹层

## 6.1 路由 / 栈 / 弹层模型

### 6.1.1 Route 模型（core/Nav.kt）

| 路由 | 性质 | 入栈方式 | 矩阵覆盖 |
| --- | --- | --- | --- |
| `Onboarding` | 初始根页（`onboarded=false`） | 初始态 State.kt:209-211 | ✗ 未入矩阵 |
| `Dashboard` | tab 根 | `setTab` | ✓ 链路回退（RouteExitMatrixTest:63-72） |
| `Tasks` | tab 根 | `setTab` | ✓（:46-59） |
| `Activity` | tab 根 | `setTab` | ✓（:76-91） |
| `TaskList(kind)` | 子页 ×5 kind | `push` | 仅 `TODAY` ✓；`ALL/DUE/DONE/DELETED` ✗ |
| `Settings` | 子页 | `push` | ✓（:65） |
| `Search` | 子页 | `push`（BottomCluster.kt:214；SearchScreen.kt:104） | ✓（:66） |
| `Detail(taskId,isNew)` | 子页 | `push` | 存量 `Detail(id,false)` ✓；**草稿 `Detail(null,true)` ✗**（AppShell:381 FAB） |
| `ActivityAdd` | 全屏子页 | `push`（ActivityScreen.kt:166） | ✓（:80） |
| `ActivityShare` | 全屏子页 | **无任何 push 调用点** | ✗ 死路由 |
| `YearOverview` | 子页 | `push`（ActivityParts.kt:283） | ✓（:81） |

### 6.1.2 栈操作（State.kt）

| 操作 | 位置 | 行为 |
| --- | --- | --- |
| `push(r)` | State.kt:221 | 压当前页入 `backStack`；记 `_prev`；切换路由 |
| `setTab(r)` | State.kt:222 | **清空 `backStack`**、清 `_prev`；子页内切 tab 不留脏栈（NavigationStackTest:107-121 锁定） |
| `pop()` | State.kt:234-248 | 栈末位出栈；栈空按 `fallbackRoute` 收束（仅 `TaskList → Tasks`，Nav.kt:49-52）；tab 页栈空不动 |
| `canGoBack()` | State.kt:228 | `backStack.isNotEmpty() || timerOpen || actSheet != NONE`；**未含 bridge 浮层态** |
| 转场 `_prev` | State.kt:213, 218 | 仅动画提示，不参与回退目标计算 |

### 6.1.3 返回拦截链（AppShell.kt:132-141）

顺序：`timerOpen → closeTimer` → `actSheet != NONE → closeActSheet` → `bridge.dismissTopmost()` → `ActivityAdd 草稿脏确认 discardAsked` → `st.pop()`。

### 6.1.4 `UiBridge.dismissTopmost()` 层级（UiBridge.kt:84-93）

层级顺序（自上而下收起）：`discardAsked` → `addOverlay` → `detailSub` → `setSheet` → `showSort` → `showDeleteConfirm` → `actionFor`。

| bridge 字段 | 含义 | 在 dismissTopmost 链 | 在 reset() |
| --- | --- | --- | --- |
| `dashEditing` | Dashboard 编辑态 | ✗（非浮层） | ✗ |
| `showSort` | 排序气泡 | ✓ | ✓ |
| `showDeleteConfirm` | 清空回收站确认 | ✓ | ✓ |
| `actionFor` | 恢复/彻底删除目标 | ✓ | ✓ |
| `detailSub` | 详情底部弹层（due/alloc/dur） | ✓ | ✓ |
| `draft` | 详情草稿 | ✗ **未入链** | ✓ |
| `addOverlay` | 类型菜单/滚轮 | ✓ | ✓ |
| `discardAsked` | 放弃更改确认 | ✓ | ✓ |
| `addKind/addDirty/addStartMs/addEndMs` | 添加活动草稿态 | — | ✓ |
| `setSheet` | 偏好 Sheet | ✓ | ✓ |

### 6.1.5 退出手势判定（Interactions.kt）

| 判定 | 位置 | 规则 | 单测 |
| --- | --- | --- | --- |
| `commitHorizontal` | Interactions.kt:139-145 | 位移 > 屏宽 30% **或** 速度 > 800 dp/s | RouteExitMatrixTest:267-293 |
| `commitSheet` | Interactions.kt:151-157 | 下拉 > 面板高 40% **或** 速度 > 1200 dp/s | RouteExitMatrixTest:222-260 |

### 6.1.6 弹层枚举（当前 route × ActSheet × popup 状态，逐一对账）

| 触发位置 | 弹层 | 宿主 | 矩阵覆盖 |
| --- | --- | --- | --- |
| TimerSheet（AppShell:388） | 计时面板 | 浮层 `BottomSheetHost` | ✓ timerSheet_allExitWays_closeTimer |
| ActSheet.ADD（AppShell:392） | `ActivityAddSheet` | 浮层 | ✓ actSheets_allExitWays_closeActSheet |
| ActSheet.SHARE（AppShell:393） | `ActivityShareSheet` | 浮层 | ✓ 同上 |
| TaskListPopups（AppShell:400） | 排序气泡 / 清空确认 / 恢复删除 | `PopOverlay`/`BubbleOverlay` | ✓ 排序、确认、actionFor 逐项 |
| DetailPopups（AppShell:401） | due / alloc / dur Sheet | `BottomSheetHost` | ✓ detailSub；**draft ✗** |
| AddActivityPopups（AppShell:402） | 类型菜单 / 双滚轮 / 放弃胶囊 | `BubbleOverlay`/`AnimatedVisibility` | ✓ addOverlay、discardAsked |
| SettingsPopups（AppShell:403） | Session / Theme Sheet | `BottomSheetHost` | ✓ setSheet |

### 6.1.7 深链 / 初始路由

- 初始路由：仅由持久化 `onboarded` 布尔决定（State.kt:209-211），**无 Intent route extra 解析**；Manifest 仅 `MAIN/LAUNCHER`（AndroidManifest.xml:41-44 等），**无 scheme/host 深链**。
- `backStack` / 当前路由均为内存态（State.kt:215, 217），`Data.kt` 无 route 持久化字段；进程重建后回到 Dashboard / Onboarding，返回栈丢失。

## 6.2 导航问题清单

### [P1] 矩阵覆盖缺口：4 个 TaskKind、新建草稿 Detail、bridge.draft 退出链未锁定

- **位置**：RouteExitMatrixTest.kt 全文；State.kt:215-248；UiBridge.kt:46-49, 84-93；AppShell.kt:381
- **证据**：
  - 矩阵仅 `push(Route.TaskList(TaskKind.TODAY))`（:50）；`ALL/DUE/DONE/DELETED` 无入栈用例。
  - FAB 草稿路由 `Route.Detail(null, true)`（AppShell:381）无回退用例。
  - `dismissTopmost()` 链（UiBridge:85-91）不含 `draft`；`detailSub` 关闭后 `draft` 仍残留于 bridge。
- **影响**：回收站 / 已完成子页返回路径、草稿回填退出回归无测试锁定；旧草稿可能被下次详情 Sheet 误回填。
- **建议**：矩阵补 5 种 kind 参数化用例；补 `Detail(null,true)` 链；`draft` 与 `detailSub` 同生命周期复位，或在 `dismissTopmost` 末位清 `draft`。
- **工作量**：1 人日。

### [P1] `canGoBack()` 未计入 bridge 浮层，根页弹层返回将直通退出

- **位置**：State.kt:228；AppShell.kt:132-141
- **证据**：判定式 `backStack.isNotEmpty() || timerOpen || actSheet != ActSheet.NONE`，不含 `showSort / showDeleteConfirm / actionFor / detailSub / setSheet / addOverlay / discardAsked`。当前 bridge 浮层均挂在被 push 的路由上（栈非空），暂不触发；属潜在缺口。
- **影响**：未来若在 tab 根页打开 bridge 浮层，系统返回不先收浮层而直接退出应用；拦截条件单点分散，新增浮层易漏挂。
- **建议**：`canGoBack()` 纳入 bridge 任一浮层打开态（或在 AppShell 侧把 bridge 态并入 `BackHandler(enabled=...)` 条件）；补「根页弹层打开 → 返回先收浮层」用例。
- **工作量**：0.5 人日。

### [P2] `Route.ActivityShare` 为不可达死路由

- **位置**：Nav.kt:20；AppShell.kt:296；全仓无 `push(Route.ActivityShare)`
- **证据**：grep 全仓无分享路由 push 调用；分享入口走 `openActSheet(ActSheet.SHARE)`（ActivityScreen.kt:167 附近）。死路由仍参与 `when` 分发（AppShell:296）与转场，其内容层 `SheetScaffold` 是当前唯一兜底白罩路径（见 5.2 #14/#15）。
- **影响**：死代码增加分发与测试维护面；误导后续维护者以为存在全屏分享路由。
- **建议**：确认产品意图后删除 `Route.ActivityShare` 及其 `ScreenContentLayer` 分支；或补入口并给它挂屏内 Provider。
- **工作量**：0.25 人日。

### [P2] 路由 / 返回栈不持久化，无深链与 Intent 初始路由

- **位置**：State.kt:209-219；MainActivity.kt:76-85；AndroidManifest.xml；AppShell.kt:153-158
- **证据**：路由与栈仅内存 `mutableStateOf`；`Data.kt` 无 route 字段；Manifest 无 `intent-filter` scheme/host；Intent extras 仅解析 `glass_tier` / `glass_backdrop`。
- **影响**：进程重建后回到 Dashboard/Onboarding，返回栈丢失；无法深链到详情 / 子页。
- **建议**：若产品需要，持久化当前路由 + 栈顶若干层并在重建后恢复；当前记为已知限制。
- **工作量**：2-3 人日（持久化 + 恢复 + 用例）。

### [P2] `UiBridge.reset()` 未清 `dashEditing`，测试种子未覆盖该字段

- **位置**：UiBridge.kt:30, 99-112；UiBridgeResetTest.kt:23-36
- **证据**：`reset()` 字段清单不含 `dashEditing`；测试 `seedOpen` 也未置位。测试注释称「reset() 必须清掉全部弹层字段」，与实现口径存在偏差。
- **影响**：若设计要求每次进 Dashboard 复位编辑态，则为残留缺陷；否则注释口径需更正。
- **建议**：明确 `dashEditing` 是否跨路由保留；保留则补注释，否则并入 `reset()` 与测试种子。
- **工作量**：0.25 人日。

---

# 维度 7 · 资源与 UI 一致性

## 7.1 主题色 / 调色板供给链

| 检查项 | 位置 | 结论 |
| --- | --- | --- |
| 12 主题色表 | Tokens.kt:31-35 `HEXES` | 12 项：蓝/紫/品红/红/珊瑚/橙/琥珀/绿/黑/浅蓝/靛/粉；`Palette.of` 推导 accentDark/Mid/Ring/Light/onAccent/Shadow |
| `LocalPalette` 供给唯一性 | Tokens.kt:59, 269；全仓 grep | **唯一 provider**：`FocusTheme` 内 `CompositionLocalProvider(LocalPalette provides palette)`；无第二处 provides |
| `Palette` 派生约束 | Tokens.kt:38-53 | 界面不得自行算色；亮度阈值 0.62 选 onAccent 黑白 |

## 7.2 字体 / 字号

| 项 | 位置 | 现状 |
| --- | --- | --- |
| 字体族 | Tokens.kt:65-70；`res/font/` 四档 ttf | Noto Sans SC Regular/Medium/Bold/Black 齐备；引语卡例外 `QuoteFamily=Serif`（:73） |
| Typography 角色映射 | Tokens.kt:275-291 | 15 个 Material 角色全部绑 NotoSc；字号/字重/字距取自 Tok |
| 屏幕直写字号 | 98 处 `.sp` 字面量（screens/parts/shell） | 部分对应 `bodyLarge/titleMedium/bodySmall` 角色；仍有 13.sp/15.sp/17.sp 等直写绕过 Tok 字号表 |

## 7.3 strings 中英 key 对账（脚本比对）

脚本：解析 `values/strings*.xml` 与 `values-en/strings*.xml` 的 `<string name>` key 集合做差集。

| 检查 | 结果 |
| --- | --- |
| 中英 key 差集 | **无差集**：only-zh = []，only-en = [] |
| 英文空串 | 无（`empty en: []`） |
| 总 key / 代码引用 | 269 key / 219 引用 |
| 孤儿 key（定义但代码无 `R.string.` 引用） | **50 个**，见下表 |

### 7.3.1 孤儿 key 清单

| 分组 | 孤儿 key |
| --- | --- |
| `strings_set.xml`（18） | `set_about` `set_accessibility` `set_account` `set_focus_label` `set_icloud` `set_learn` `set_learn_sub` `set_live_activity` `set_new_app_group` `set_privacy` `set_promo_action` `set_promo_desc` `set_promo_title` `set_rate` `set_smart_reminder` `set_sound` `set_subscription` `set_sync_group` |
| `strings_common.xml` common 组（17） | `common_activity` `common_add` `common_back` `common_dashboard` `common_delete` `common_deleted` `common_done` `common_due_soon` `common_duration` `common_empty` `common_search` `common_segment` `common_settings` `common_share` `common_sort` `common_task` `common_today` |
| `strings_common.xml` timer 组（9） | `timer_break` `timer_close` `timer_custom` `timer_expand` `timer_more` `timer_next` `timer_pause` `timer_play` `timer_prev` |
| `strings_tasks.xml`（1） | `search_mic_desc` |
| `strings_act.xml`（5） | `act_share_copied` `act_share_copy` `act_share_tagline` `act_year_months` `act_year_total` |

> 注：以上为静态扫描结果；`WeekdayRes` 等以 `R.string` id 数组传参的引用已计入引用集。待落地文案建议在 XML 内加注释标记，避免误删。

## 7.4 drawable 与代码注册表一致性（脚本核对）

| 检查 | 结果 |
| --- | --- |
| drawable 文件数 | 50（47 `ic_*.xml` + `ic_bg_gradient`/`ic_bg_white`/`toast_bg`） |
| `GlyphRes.map` 注册表 | 45 key，全部有对应 `ic_*.xml`（registry 无缺失文件） |
| `Ico` 方法 ↔ `GlyphRes` | 一一对应，无未暴露图标 |
| 背景图消费 | `ic_bg_gradient`/`ic_bg_white` 被 mipmap alias 引用；`toast_bg` 被 Onboarding.kt:125 消费；**无孤儿 drawable** |

## 7.5 硬编码色值 / 尺寸散落统计（grep，screens/parts/shell）

| 类别 | 数量 | Top 文件（dp 字面量数） |
| --- | --- | --- |
| `Color(0x...)` 私有色 | 9 | TaskSheets.kt:66-67；ActivityParts.kt:73-75；Dashboard.kt:66-67；SettingsScreen.kt:60；BottomCluster.kt:75 |
| `[0-9]+.dp` 字面量 | 448 | TaskSheets.kt 37 · ActivityExtras.kt 33 · BottomCluster.kt 32 · AddActivityParts.kt 30 · ActivityExtrasParts.kt 30 · Onboarding.kt 29 · ActivityParts.kt 29 · Dashboard.kt 27 |
| `[0-9]+.sp` 字面量 | 98 | TaskSheets.kt 11 · ActivityParts.kt 10 · ActivityExtrasParts.kt 9 · ActivityScreen.kt 8 · ActivityExtras.kt 8 · NewTask.kt 7 · Dashboard.kt 7 |

### 7.5.1 私有硬编码色 vs Tok 收口对账

| 私有色 | 位置 | 值 | Tok 对应 / 状态 |
| --- | --- | --- | --- |
| `GoalArcColor` | ActivityParts.kt:73 | `0xFFE8823C` | Tok.goalRing=`0xFFF5A83C`（**不一致**，待验证原型口径） |
| `GoalFillColor` | ActivityParts.kt:74 | `0xFFFBEADB` | Tok.goalTrack=`0xFFFBE7CE`（**不一致**） |
| `GoalNumColor` | ActivityParts.kt:75 | `0xFFE8823C` | 同 goalRing 组 |
| `SheetHandleColor` | TaskSheets.kt:66 | `0xFFDDE1E7` | 未入 Tok |
| `SheetScrim` | TaskSheets.kt:67 | `0xFF121418` | Atoms.BubbleScrim=`0x29121418`（同族派生） |
| `BrandRed` | SettingsScreen.kt:60 | `0xFFE8474C` | 一次性品牌色，注释注明不进 Tok |
| `NavInactiveTint` | BottomCluster.kt:75 | `0xFF6B7280` | **与 Atoms.NavInactive=`0xFF6B7280` 重复**（Atoms.kt:59） |
| `QuoteMarkColor` | Dashboard.kt:66 | `0xFF9AA0A6` | 未入 Tok |
| `QuoteTextColor` | Dashboard.kt:67 | `0xFF54585E` | 未入 Tok |

### 7.5.2 未被引用的 Tok 色板（grep 计数 0）

`cardToday` `cardDue` `cardAll` `cardDone`（旧单色，已被 *Top/*Bottom 渐变端点取代）、`goalRing`、`goalInner`、`navCircle`、`panel`。

## 7.6 资源问题清单

### [P1] 50 个孤儿 string key（中英成对但无消费），原型残留

- **位置**：`app/src/main/res/values/strings_*.xml`、`values-en/strings_*.xml`（清单见 7.3.1）
- **证据**：脚本扫描 269 key / 219 引用；50 key 在 main 代码无 `R.string.` 引用；英文侧无空串。
- **影响**：双份翻译维护死文案；评审与扫描噪声；误检索可能把死 key 当可用文案。
- **建议**：逐屏确认后成对删除；待落地条目在 XML 内加 `<!-- TODO: 未落地 -->` 注释标记。
- **工作量**：0.5 人日。

### [P2] 9 处私有 `Color(0x)` 与 Tok 色板重复 / 死色并存

- **位置**：7.5.1 表；Tokens.kt:110-113, 103-105, 86, 92
- **证据**：`NavInactiveTint` 与 `Atoms.NavInactive` 同值重复；目标环私有橙与 Tok 琥珀系取值不一致；4 个旧单色卡色 + `goalRing/goalInner/navCircle/panel` 零引用。
- **影响**：同一语义色两处取值，主题 / 多屏调整易漏改；死色板增加理解成本。
- **建议**：私有色并入 Tok 或删除死 Tok；核对目标环配色与原型一致后收口。
- **工作量**：0.5 人日。

### [P2] 间距 / 字号字面量散落，高频值未收口 Tok

- **位置**：448 dp / 98 sp 字面量（7.5 表）
- **证据**：Top 文件重复出现 12/14/16 dp 与 12/13/15 sp 等重复值；部分 Text 直写 `fontSize = 17.sp` 等绕过 Typography 角色。
- **影响**：间距 / 字号长期收敛成本高；多屏适配调整易漏改。
- **建议**：高频重复值补 Tok 常量；Text 优先取 MaterialTheme 排版角色；逐文件清理一次性字面量。
- **工作量**：2-3 人日。

### [P2] drawable ↔ 注册表一致性良好（记录项，无缺陷）

- **位置**：Glyphs.kt:81-127；Icons.kt:10-101；`res/drawable/`
- **证据**：45 个 `GlyphRes` key 全部映射到存在的 `ic_*.xml`；`Ico` 方法与注册表一一对应；3 个背景 drawable 均被 launcher alias / Onboarding 消费。
- **影响**：无。
- **建议**：保持；后续新增图标走 `Ico → GlyphRes → ic_*.xml` 三段注册，图标闸门 `tools/icon_gate.py` 已锁定几何差异。
- **工作量**：0。

### [P2] R18 残留未用 import（CircleBtn / SquareBtn）

- **位置**：Dashboard.kt:53,56；TaskDetail.kt:36；SettingsScreen.kt:50
- **证据**：`CircleBtn`/`SquareBtn` 在这三文件仅 import 行出现 1 次，无调用（内容层钮已提升浮层 / 留 Spacer 占位）。
- **影响**：编译告警级噪声；易误导维护者以为内容层仍有按钮。
- **建议**：删除未用 import。
- **工作量**：0.1 人日。

---

## 附：审计未决项（待验证）

1. AppShell.kt:175 条件分支内 `rememberLayerBackdrop()` 的 Compose 槽位安全性：生产开关冷启动一次性读取不翻转；库实现（外部 AAR）未在仓内，**待验证**条件 remember 在配置变更 / 重建下是否错位。
2. ActivityParts.kt 目标环橙 `0xFFE8823C` 与 Tok.goalRing `0xFFF5A83C` 哪个对齐原型，**待验证**设计稿口径后再收口。
3. `Route.ActivityShare` 死路由是否为未来全屏分享入口预留，**待验证**产品意图。


## 附录 D · 维度 8–12 构建 CI / 测试质量 / 安全隐私 / 死代码 / 规范对照（part_d_eng_tests_sec_spec.md）

# R19 架构审计 · 分册 D：构建与 CI 工程 / 测试质量 / 安全与隐私 / 死代码·重复·命名 / 规范对照

> 基线：`main = e02b79f`（R18 已合）。只读审计：未改源码、未跑 gradle/编译/单测；证据来自源码读取、grep/wc/git/du 静态统计、`gh run view --log-failed`（run 49731413326）。
> 不确定项标注「待验证」。

## 本维度结论摘要（5 行内）

1. CI 三 workflow 各自重复 `assembleDebug`，单测只固化在 `build.yml`，且 `build.yml` 无 `pull_request` 触发；CI 走 `setup-gradle` 装的 Gradle 9.9.3，仓库 wrapper 存在但从未被 CI 调用，无版本目录（`libs.versions.toml` 缺失）。
2. 单测 137 例 / 25 文件：core 101、ui 33（common 16 / screens 3 / shell 14）、root 3；导航矩阵、玻璃、计时联动、迁移、Service 决策已有覆盖；Service 生命周期、Locale 格式化、Glass 档位解析、设置隐藏/排序开关为主要缺口。
3. 安全面：无 `INTERNET` 权限、离线；但 `allowBackup=true`、分享 Intent 未授读 URI 权限、原始记录行/标题仍进 logcat，分享图落盘后从不清理。
4. 死代码：8 个确认零引用定义 + 2 个仅测试消费的可见性 helper；源码主包 0 个 TODO/FIXME/HACK；10 个超长 Composable（粗扫，含内嵌私有函数，需人工复核）。
5. 规范对照：DEV_SPEC §8.1/§8.2、VISUAL §6 与现状严重脱节（详情/搜索/sheet/年度概览已接线但规范仍标「不做」；Paparazzi 闸门已废弃仍写在规范里）；主题色/中性色/图标数（41→45）条款过时。

## 测试分布表（137 例，与 R18 CI `UNIT_TEST_SUMMARY files=24 tests=137 failures=0` 对齐；第 25 个文件 `TestTimes.kt` 无 `@Test`）

| 包 | 测试文件 | @Test 数 |
|---|---|---:|
| root | AppStateOwnershipTest.kt | 3 |
| core | ActivityExtrasTest.kt | 5 |
| core | ActivityRangeBarsTest.kt | 7 |
| core | AddActivityTest.kt | 4 |
| core | CoreV2Test.kt | 8 |
| core | InteractionLoopTest.kt | 8 |
| core | LauncherIconTest.kt | 7 |
| core | MigrationPersistenceTest.kt | 13 |
| core | NavigationStackTest.kt | 6 |
| core | PersistenceTest.kt | 4 |
| core | ServiceDecisionTest.kt | 5 |
| core | StatsSyncTest.kt | 5 |
| core | TimerControllerTest.kt | 4 |
| core | TimerEngineTest.kt | 9 |
| core | TimerLinkageTest.kt | 4 |
| core | TimerResumeTest.kt | 6 |
| core | TimeTransitionTest.kt | 6 |
| core | TestTimes.kt | 0 |
| ui/common | GlassEffectsPlanTest.kt | 5 |
| ui/common | GlassFallbackTest.kt | 5 |
| ui/common | GlassShapeSafeTest.kt | 6 |
| ui/screens | OnboardingIconStepTest.kt | 3 |
| ui/shell | BottomClusterMutexTest.kt | 3 |
| ui/shell | RouteExitMatrixTest.kt | 9 |
| ui/shell | UiBridgeResetTest.kt | 2 |
| **合计** | **25 文件** | **137** |

包汇总：core 101、ui 33（common 16 / screens 3 / shell 14）、root 3。

---

# 维度 8 · 构建与 CI 工程

### [P1] 三个 workflow 各跑一次 `assembleDebug`，编译重复三次；单测闸门未挂 PR

**位置**：`.github/workflows/build.yml:47-48`、`.github/workflows/crash-check.yml:42-43`、`.github/workflows/shots.yml:60-61`；触发条件见 `build.yml:3-6`、`crash-check.yml:7-11`、`shots.yml:10-14`。

**证据**：
- `build.yml`：`on.push.branches=[main, 'r18/**']` + `workflow_dispatch`，步骤 `:app:testDebugUnitTest`（20-21）后 `:app:assembleDebug`（48）。
- `crash-check.yml`：`on.push.branches=[main]` + `pull_request` + `workflow_dispatch`，matrix API 34/30，`assembleDebug`（43）后模拟器冷启（52-75）。
- `shots.yml`：`on.push.branches=[main, emulator-shots]` + `pull_request` + `workflow_dispatch`，matrix glass-tier auto/static，`assembleDebug`（61）后模拟器出图（79-104）。
- 三份都执行 `gradle :app:assembleDebug --no-daemon --stacktrace`，即同一次 push 最多 3 次完整打包。
- `build.yml` **没有** `pull_request` 触发器；PR 只进 `crash-check` / `shots`，而这两个 workflow 都**不含**单测步骤。即 PR 合并前单测闸门不生效。

**影响**：CI 时长与资源浪费；PR 上跑绿不能代表单测通过，回归可能直接合入 main。

**建议**：
1. `build.yml` 的 `on` 增加 `pull_request: branches: [main]`（或把单测步骤抽到被三个 workflow 复用的可调用 workflow）；
2. 考虑只在 `build.yml` 打包，crash-check/shots 通过 `actions/download-artifact` 取 APK，避免三次 `assembleDebug`；
3. 保留 crash-check/shots 各自的模拟器前置依赖安装（JDK/Python/Pillow）。

**工作量**：0.5 人日（触发器调整 + 验证 PR 链路）；拆 APK 复用约 1 人日。

### [P1] CI 用 `setup-gradle` 装 Gradle 9.9.3，仓库 wrapper 存在但从未被 CI 调用；三份 yml 手工保持版本一致

**位置**：`build.yml:17-19`、`crash-check.yml:31-35`、`shots.yml:51-54`；wrapper `gradle/wrapper/gradle-wrapper.properties:7`（`gradle-9.9.3-bin.zip`）、`gradle/wrapper/gradle-wrapper.jar`（49154 字节）存在。

**证据**：
- 三份 workflow 均为 `gradle/actions/setup-gradle@v3` + `gradle-version: '9.9.3'`，随后命令行直接调 `gradle`（不是 `./gradlew`）。
- `crash-check.yml:34` 注释、`shots.yml:49-50` 注释均写明「必须锁 9.9.3：AGP 9.5.3 不支持 8.x；仓库没有 wrapper 脚本，禁止调 ./gradlew」——但仓库实际**有** wrapper jar/properties，注释与现状不符。
- 版本号 9.9.3 在三份 yml 各写一遍，无单一来源；wrapper 与 CI 版本若漂移不会被发现。

**影响**：本地 `./gradlew` 与 CI `gradle` 是两套入口，wrapper 形同虚设；手工三处同步容易漏改。

**建议**：
1. 统一为 `./gradlew`（commit wrapper，CI 不再 `setup-gradle` 指版本，让 wrapper 锁定 9.9.3）；或反过来删除 wrapper、规范「CI 是唯一构建入口」并修正注释。
2. 若保留 setup-gradle，把 9.9.3 收敛到一处（如共享 composite 或顶部 env），三份 yml 引用。
3. 修正 `crash-check.yml:34` / `shots.yml:50`「仓库没有 wrapper 脚本」的过时注释。

**工作量**：0.5 人日。

### [P1] 出图流水线（shots.sh）有效率 0.52，manifest 13/30 命中；级联漂移 + Dots 定位脆弱

**位置**：`tools/shots.sh`（1143 行；hint 估 889 行，实测 1143）；CI run `49731413326`（emulator-shots，failure）；manifest 汇总 `shots.sh:1060-1079`，有效率闸门 0.90（`1069`）。

**证据**（`gh run view 49731413326 --log-failed`）：
- 汇总行：`有效图 15 / 期望 29`（注：脚本内 `shot` 28 次 + `shot_zoom` 2 次 = 30 步；manifest 序号至 29），`有效率 0.52`，`FATAL: 有效率低于 90%`。
- 13 项 FATAL 命中：
  - `顶栏 更多`（mismatch，节点 0 次期望 1）
  - `activity-bottom`（未命中「时间线 Timeline」，md5 `207815f8…`）
  - `share-progress`（未命中「准备开始今天的专注之旅 / Ready to start today's focus journey」）
  - `add-kind-menu`（未命中「Focus 时段 Focus session」，md5 `3edfc319…`）
  - `add-short`（「短暂休息/Short break」未定位）
  - `add-wheel-start` / `add-wheel-end`（滚轮未展开，两位数字节点 < 4；md5 同 `3edfc319…`）
  - `add-discard`（拖拽打脏后「放弃更改/Discard changes」未出现）
  - `timer-sheet`（未定位到计时胶囊更多圆点：时钟右侧无 clickable 节点）
  - `settings-top` / `settings-bottom`（未命中「设置/Settings」「隐私/Privacy/关于/About」；`settings-top` 实际停在「添加」页 = 级联漂移，md5 `f937a244…` 与 `settings-mid`/`settings-bottom` 同图）
  - `year-overview`（未命中「专注时间/Focus time/活跃/Active…」）
- 重复帧判定（`1033-1051`）：`share-progress==share-month`、`add-default==add-kind-menu==add-wheel-start==add-wheel-end`、`settings-top==settings-mid==settings-bottom` 全部 DUPLICATE。

**根因分析（待验证项已标注）**：
1. **线性状态机，单步失败不回退已知入口**：`main()` 按固定顺序导航（`shots.sh:763-1005`）；某步 tap 落空后，后续步骤在错误页面上继续找节点，错误逐层累积（add 系列整组 md5 相同 = 类型菜单根本没展开；settings 三帧同图 = 设置页根本没进入）。脚本仅有 `assert_fg`（前台包名校验）容错，没有「回到活动/仪表板已知根页再重进」的恢复。
2. **timer-sheet 找不到 Dots 的 needle 问题**：
   - 定位函数 `_py_dots_after_clock`（`303-333`）：找 HH:MM 时钟节点右侧、同一条带（±40px 纵向）内第一个 `clickable=true` 节点。
   - Dots 实现在 `BottomCluster.kt:262-266`：`Box(width 34 height 40).clickable { st.openTimer() }` 包 `Ico.Dots`，**仅在 `!compact`（展开态）时渲染**；活动页滚动收起为 compact 态时 Dots 整节点不出现 → needle 必然落空。
   - 该 Box **未传 contentDescription**（`Ico.Dots(desc=null)` 默认）；uiautomator 对「无 desc 的纯图标可点节点」在部分 dump 中可能被折叠/省略。脚本 needle 只依赖 `clickable` 属性 + 坐标、不依赖 desc，故缺 desc 不是首因，但既是可访问性缺口，也会降低 dump 命中率。
   - 时钟文本 `LocaleHelper.clock` = `mm:ss`（`Data.kt:328-331`，如 `05:00`），正则 `\d{1,2}:\d{2}` 可匹配，needle 的时钟锚点本身没问题。
3. **滚轮/菜单节点定位依赖文本命中**：`add-kind-menu` 走 `tap_node2 "Focus"`（`908`），`add-short` 走 `"短暂休息"`（`911`）；文案/节点层级与预期不符时落空，且滚轮展开判据 `_wheel_present`（`457-468`）要求 ≥4 个两位数字节点，遮罩/滚动未到位即 mismatch。
4. **级联漂移的直接证据**：`26-settings-top.png` md5 `f937a244…` 与 `27-settings-mid`、`28-settings-bottom` 同图，而 `27` manifest 标 hit=1（`通用/General` 等子串误命中）——说明脚本在未进入设置页时用宽松子串断言，掩盖了漂移。

**影响**：出图闸门长期红，无法作为回归保护；截图产物不可信，人工比对成本高。

**建议（可落地，按优先级）**：
1. **分步回退锚点**：每个大节（任务/活动/分享/添加/计时/设置/年度）开始前强制 `go_home` + 进对应 tab，把状态重置到已知入口；tap 落空后本节其余步标 SKIP 而非在错页继续点。
2. **timer-sheet 定位双保险**：(a) 给 Dots Box 补 `contentDescription`（走资源键，如「更多选项」）；(b) needle 增加「compact 态先回滚到展开态（滚动回顶部）再找 Dots」的前置；(c) 除坐标外允许按 desc 命中。
3. **断言收紧**：`settings-mid` 这类子串命中应改为页面专属 token；重复帧检测前置到断言阶段，避免错页图被判 hit。
4. **菜单/滚轮容错**：类型菜单展开后先 dump 断言菜单项存在再 tap；滚轮判据放宽到 ≥3 数字节点或校验滚轮列头，并在遮罩未到位时重试一次。
5. 补一份「已知失败项清单」随 manifest 输出，区分「真 UI 缺陷」与「脚本定位缺陷」。

**工作量**：回退锚点 + 断言收紧约 1.5 人日；Dots 定位/可访问性约 0.5 人日；菜单/滚轮容错约 1 人日；全量联调约 0.5 人日。

### [P2] 依赖版本未锁定到版本目录，坐标/版本硬编码在 build 脚本

**位置**：`app/build.gradle.kts:40-49`、根 `build.gradle.kts:3-6`；`gradle/libs.versions.toml` **不存在**（`ls` 零命中）。

**证据**：
- `dependencies` 硬编码：`androidx.core:core-ktx:1.19.1`、`androidx.activity:activity-compose:1.13.0`、`androidx.compose:compose-bom:2026.12.00`、`io.github.kyant0:backdrop:2.0.2`、`junit:junit:4.13.2`；compose ui/foundation/material3/tooling-preview 不带版本（随 BOM）。
- 根 `build.gradle.kts`：AGP `9.5.3`、Kotlin compose plugin `2.5.0` 写死。
- 无 `libs.versions.toml`，无法集中审计/升级依赖，也无 lockfile（Gradle 不产依赖 lock）。

**影响**：版本升级需逐文件改；白名单（DEV_SPEC §1.1）与实际坐标无机器对照；传递依赖（backdrop 的 shapes/annotations/compose）未在本仓声明锁定。

**建议**：引入 `gradle/libs.versions.toml` 版本目录，把 AGP/Kotlin/核心依赖/BOM/junit 版本上提；至少在 `settings.gradle.kts` 开启依赖校验或记录锁定清单。

**工作量**：0.5 人日（迁移目录）；传递依赖梳理约 0.5 人日。

### [P2] 仓库体积：.git 51M、4 个字体各 10.58M 入库；.gitignore 漏管 docs/evidence 的 .txt 诊断

**位置**：`.gitignore`、`app/src/main/res/font/`、`docs/evidence/`；`git count-objects -vH`、`du -sh`。

**证据**：
- `git count-objects -vH`：count 1600、size 48.81 MiB、in-pack 0、size-pack 0（松散对象未打包）；`du -sh .git` = 51M。
- 字体：`noto_sans_sc_{regular,medium,bold,black}.ttf` 各 10.57–10.60M（`ls -la`），4 个合计约 42.4M，被 git 跟踪。
- `.gitignore` 现状：忽略 `.gradle/ build/ captures/ .chk/ .scratch/ .tmp-vec/ docs/shots/ *.pyc`，R18 追加 `.kotlin/`、`docs/evidence/*.log`、`docs/evidence/**/*.log`；**没有** `**/*.log` 全局规则（与 hint 所述不一致，待复核 R18 提交），也未忽略 `docs/evidence/**/*.txt`。
- 仍被跟踪的诊断文件 60+：`docs/evidence/backdrop-diag/*/{FATAL,device,dump-texts-last,duplicates,gfxinfo,start,glass-diag,intent}.txt`、`nav-r1/auto-crash-buffer.txt`、`nav-r2/static-crash-buffer.txt`、`shots-runs/r3-49576229611/errors.txt`（1.6M）等；`git ls-files docs/evidence` 共 475 个文件，`du -sh docs/evidence` = 35M。
- 未跟踪大目录：`.scratch` 188M、`.chk` 18M、`.tmp-vec` 144K、`.gradle` 6.5M、`build` 332K（已被 ignore）。

**影响**：克隆/CI 检出体积偏大；历史提交曾含 213M 证据（R18 瘦身到 37M 工作区），但 `.git` 松散对象仍 51M，历史膨胀未通过 gc 回收；诊断 txt 反复入库污染差异。

**建议**：
1. `.gitignore` 追加 `docs/evidence/**/*.txt`、`docs/evidence/**/*.log`、`**/crash-buffer.txt`、`**/errors.txt`，并 `git rm --cached` 已跟踪的诊断文件；
2. 字体评估：是否可改用 Google Fonts 下载/子集化（仅保留中文字形常用子集），或确认 42.4M 字体为发布必需；
3. 择机 `git gc --aggressive` 回收历史松散对象；把 `.scratch/.chk` 明确列入 ignore 并确认不入库。

**工作量**：gitignore 修正 + 清缓存 0.5 人日；字体子集化评估 1 人日；历史 gc 0.5 人日。

### [P2] Artifact 未声明保留期，动作版本只锁主版本号

**位置**：`build.yml:40-55`、`crash-check.yml:76-82`、`shots.yml:106-112`。

**证据**：
- Artifact 名：`unit-test-results`（build）、`focus-app-debug`（build）、`crash-evidence-api${{ matrix.api-level }}`（crash-check）、`emulator-shots-${{ matrix.glass-tier }}`（shots）。
- 均未写 `retention-days`；`upload-artifact@v4` 默认保留 90 天。
- 动作：`actions/checkout@v4`、`actions/setup-java@v4`、`gradle/actions/setup-gradle@v3`、`actions/setup-python@v5`、`reactivecircus/android-emulator-runner@v2`、`upload-artifact@v4`，只锁主版本，未钉 SHA。

**影响**：旧证据 APK 保留 90 天后自动清理，长周期回溯无 artifact；动作主版本升级可能引入未预期变更。

**建议**：按需要给证据 artifact 显式 `retention-days`（如调试产物 30 天、release APK 永久/固定天数）；安全敏感仓库考虑把第三方动作钉到 SHA。

**工作量**：0.25 人日。

---

# 维度 9 · 测试质量

### [P1] TimerService 前台服务生命周期 / 通知渠道 / PendingIntent / FGS 拒绝回退无 JVM 测试

**位置**：`app/src/main/java/com/focus/app/TimerService.kt`（235 行）；已抽取的纯决策 `core/ServiceDecision.kt`；测试 `core/ServiceDecisionTest.kt`（5 例）。

**证据**：
- `TimerService` 内未测方法：`onCreate`（40）、`onStartCommand`（45）、`startForegroundCompat`（81）、`buildPlaceholderNotification`（91）、`refresh`（100）、`buildStatusNotification`（116）、`postFinishNotification`（130）、`openAppPendingIntent`（145）、`createChannels`（163）、`onDestroy`（185）、`reportStartFailure`（216）、`isFgsStartNotAllowed`（228）、`start/stop`（205/231）。
- 纯决策已被 `ServiceDecisionTest` 四组合覆盖（`decide(statePresent, timerRunning)` → TICK/STOP_SELF + `shouldReplaceJob`），含重复 start 不叠加第二 job 的语义。
- 测试源码中**没有**任何 `TimerService` / `Service()` / `NotificationManager` / `PendingIntent` 引用（grep 零命中）；`app/src/test` 下无 Robolectric，`app/src/androidTest` 目录不存在。

**影响**：前台化时机、通知渠道、PendingIntent 可变性、FGS 启动被拒回退等路径只能靠模拟器冷启（crash-check）冒烟，边界缺陷无回归保护。

**建议**：
1. 把可纯逻辑化的部分再抽一层：通知文案/渠道选择、`isFgsStartNotAllowed` 的异常分类、placeholder vs 状态通知的选择规则，抽到无 Android 依赖的纯函数并补单测；
2. 若引入 Robolectric（需评估白名单与体积），可对 `onStartCommand` 决策分发、`createChannels`、PendingIntent flags 做仪器化/本地测试；
3. 现状边界：Service 绑定系统框架，JVM 单测只能覆盖决策，生命周期/通知渲染只能真机或模拟器部分验证。

**建议新增用例（纯函数层）**：
- `onStartCommandDecision_statePresentAndRunning_returnsTickAndReplaceJob`：断言 TICK + replaceJob=true。
- `onStartCommandDecision_missingStateOrNotRunning_returnsStopSelfNoJob`：断言 STOP_SELF + replaceJob=false。
- `fgsDenialClassifier_deniedException_marksStartBlocked`：断言 `isFgsStartNotAllowed` 对 FGS 拒绝异常分类正确、普通异常不误判。
- `notificationChoice_timerIdle_buildsPlaceholder_notTimerStatus`：断言空闲态不挂状态通知。

**工作量**：纯函数抽取 + 4 例约 1 人日；Robolectric 接入评估另计（待验证是否允许新增测试依赖）。

### [P1] LocaleHelper 日期/星期/时长格式化零单测；设置隐藏/排序开关缺直接用例

**位置**：`core/LocaleHelper.kt`（104 行）；`core/SettingsRepository.kt`（140 行）；测试目录无 `LocaleHelper` 引用。

**证据**：
- `LocaleHelper` 公共函数：`toLocale`（19）、`readSavedLang`（26）、`configFor`（34）、`wrap`（46）、`dayName` 双重载（59/62）、`monthDay` 双重载（65/70）、`yearMonthDay` 三重载（73/78/81）、`durationMin`（87）、`clock`（91）、`hourLabel`（94）、`isoDate` 双重载（98/103）。
- grep `LocaleHelper` 在 `app/src/test` 零命中；现有时间/日期断言散在 `TimeTransitionTest`、`TimerResumeTest`、`MigrationPersistenceTest`（走 `AppState`/`Repo`，未直接验格式化输出）。
- `SettingsRepository`：`readDashOrder`（100）、`readDashHidden`（110）、`setDashOrder`（117）、`setDashHidden`（125）、`toggleDashHidden`（131）、`readSavedLang`（53）；`MigrationPersistenceTest` 覆盖了 dashOrder 隐藏持久化（`dashOrderHiddenPersistAcrossReboot`、`unknownDashKeysAreFilteredOnRead`），但 `setDashHidden/toggleDashHidden/readDashHidden` 的开关翻转、未知键过滤的隐藏态未单列用例。

**影响**：中英日期格式、星期短称、时长文案、 dashboard 顺序/隐藏开关是用户可见行为，当前无直接断言；回归只能靠模拟器出图人工看。

**建议**：
1. 对不依赖 `Context` 的格式化（`yearMonthDay(lang, ms)`、`durationMin`、`hourLabel`、`isoDate`、`toLocale`）补纯 JVM 用例；依赖 `Context` 的 `dayName/monthDay/wrap` 用假 Context 或推迟到仪器化测试。
2. 补设置仓库直接用例：顺序持久化、隐藏翻转、未知键过滤。

**建议新增用例**：
- `yearMonthDay_zhFormat_padsMonthAndDay`：断言中文 `M月d日` 补零规则。
- `yearMonthDay_enFormat_abbreviatesMonth`：断言英文 `MMM d` 缩写。
- `durationMin_zeroAndOverflow_clampsAndRounds`：断言 0 与超时长换算边界。
- `dashOrder_roundTrip_keepsKnownKeysDropsUnknown`：断言回读顺序保留已知键、丢弃未知键。
- `dashHiddenToggle_roundTrip_flipsFlag`：断言 `toggleDashHidden` 两次回到原值、`setDashHidden` 落盘。

**工作量**：1 人日（纯格式化 4 例 + 设置仓库 2 例）。

### [P2] Glass 档位 Intent / 系统属性解析未单测；AddActivity 边界用例偏薄

**位置**：`ui/common/Glass.kt:169-231`；`ui/screens/parts/AddActivityParts.kt`；测试 `core/AddActivityTest.kt`（4 例）、`ui/common/GlassFallbackTest/GlassShapeSafeTest/GlassEffectsPlanTest`（共 16 例）。

**证据**：
- Glass 已测：暗色/浅色降级（`GlassFallbackTest`）、圆角/轮廓安全（`GlassShapeSafeTest`）、档位滤镜顺序（`GlassEffectsPlanTest`）。
- 未测的解析入口：`applyTierFromSystemProperty`（169）、`applyTierFromIntent`（185）、`applyBackdropFromSystemProperty`（207）、`applyBackdropFromIntent`（222）、`readSystemProperty`（197）、`resetShaderCount`（231，另见维度 11 死代码）。
- `AddActivityTest` 4 例覆盖有限；`AddActivityParts.kt` 内滚轮 `TimeWheel`（152）、时长/自定义时长钳制、脏态与丢弃确认边界无直接断言。

**影响**：档位 extra 解析错误（非法值、缺键、大小写）只能模拟器验；添加活动页的时长钳制/脏态边界无回归保护。

**建议**：把档位/backdrop 解析从 `Context`/Intent 抽出纯字符串解析函数（输入 extra map / 属性串，输出档位枚举），补单测；添加活动的自定义时长钳制、超时/越界输入补纯函数用例。

**建议新增用例**：
- `tierParser_unknownValue_fallsBackToAuto`：断言非法/空串回落 auto。
- `backdropParser_intentExtraOverridesSystemProperty`：断言 extra 优先于系统属性。
- `customDuration_clampsToAllowedRange_whenRunning`：断言运行态改时长不越界、不卡顿（与 `TimerControllerTest.setCustomDurationWhileRunningDoesNotStall` 互补）。

**工作量**：0.5–1 人日。

### [P2] 纯逻辑可 JVM 测 vs 只能真机/模拟器验的边界

**证据**：
- **可 JVM 单测（现状已覆盖）**：状态机/导航栈/返回矩阵、仓库 CRUD 与统计派生、迁移编解码、计时相位/剩余/暂停继续/整秒节流、玻璃降级与形状安全、Service 决策、选项卡/互斥可见性。
- **只能模拟器/真机部分验证（现状无 androidTest）**：Compose 渲染与布局截断、动效曲线/动画时序、前台服务通知与渠道、PendingIntent 拉起、弹窗/滚轮交互、locale 运行时切换、手势滑动退出、玻璃 AGSL/Blur 实际渲染、权限弹窗（POST_NOTIFICATIONS）。
- 仓库无 `app/src/androidTest`；无 Compose UI 测试依赖（`ui-tooling` 仅 debugImplementation）。

**影响**：UI 层（`SearchScreen/TaskDetail/TaskSheets/AddActivity/BottomCluster/TimerSheet/AppShell`）行为缺陷目前只能靠 crash-check 冒烟 + emulator-shots 出图发现。

**建议**：优先把核心交互（任务勾选/删除恢复、计时启停/相位切换、添加活动落库）沉淀为少量 Compose UI 测试；其余渲染/动效保持模拟器出图门禁。明确「单测不覆盖渲染与动画」的验收边界，避免把 UI 缺陷误记为单测缺口。

**工作量**：UI 测试栈评估 1 人日；首批 5–8 例核心链路约 2–3 人日（待验证 CI 资源是否跑得动仪器化测试）。

---

# 维度 10 · 安全与隐私

### [P1] 分享 Intent 未授读 URI 权限；分享图落盘 Pictures/FocusApp 后从不清理

**位置**：`ui/screens/ActivityExtras.kt:242-257`（`launchShare`）、`299-313`（`persistShareImage`）；Manifest 无 FileProvider 声明。

**证据**：
- `launchShare` 组装 `Intent(ACTION_SEND)` + `type=image/png` + `EXTRA_STREAM=Uri.parse(imageUri)` + `EXTRA_TEXT`，**未添加** `Intent.FLAG_GRANT_READ_URI_PERMISSION`（244-248）；`Intent.createChooser` 包装后拉起（252）。
- 图片由 `persistShareImage` 写入 `MediaStore.Images.Media.EXTERNAL_CONTENT_URI`，`RELATIVE_PATH=Pictures/FocusApp`（306），文件名 `focus-share-$nowMs.png`（304）；写入后**无删除/回收逻辑**（grep 无 delete/remove/grant 清理）。
- Manifest 未声明 `<provider>` FileProvider（见下条）；分享走 MediaStore content URI，未用 `file://`。

**影响**：
- 接收方应用可能因无读权限拿到空图/读不到流（跨应用 URI 权限未授予）；MediaStore 插入的 URI 读取授权行为在不同 ROM 上不一致。
- 每次分享在相册目录留一张 PNG，长期累积占空间；分享图含当日专注统计（时长/时段数），落盘后本应用卸载前一直可被同权限应用读取。

**建议**：
1. 原始 Intent 上 `addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)`（chooser 不转授 flags，必须挂在原始 Intent）；
2. 评估分享图是否必须持久化：可考虑用缓存目录 + FileProvider 临时授予（用完即删），或分享后提示/自动清理旧图；
3. 确认 targetSdk 36 下 scoped storage 写入路径合规（`Pictures/FocusApp` 属媒体集合，不需存储权限）。

**工作量**：flags 修复 0.25 人日；分享图缓存/清理方案 0.5 人日。

### [P2] allowBackup=true：adb backup 可抽取私有目录（任务/设置/计时），无 backup 规则

**位置**：`app/src/main/AndroidManifest.xml` `<application android:allowBackup="true" …>`。

**证据**：
- Manifest 权限仅 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`；无 `INTERNET`。
- `allowBackup="true"`，未提供 `dataExtractionRules` / `fullBackupContent`；私有目录（`filesDir/focus/*`、`filesDir/crash/last.txt`）可通过 `adb backup` 导出。

**影响**：开启 USB 调试的设备上，任务标题/记录/设置/计时快照可能被备份提取；崩溃堆栈副本亦可被导出。

**建议**：无跨设备备份需求时置 `allowBackup="false"`；若需备份，补 `<data-extraction-rules>` 排除 `crash/` 与计时/草稿目录。

**工作量**：0.25 人日。

### [P2] 日志泄漏：原始记录行/任务标题进 logcat；无 debug 守卫

**位置**：`core/TaskRepository.kt:80,117`、`core/ActivityRepository.kt:72`、`ui/screens/ActivityExtras.kt:249`；日志出口 `core/Logger.kt`（`WarnLog`）。

**证据**：
- `TaskRepository.kt:80` `WarnLog.w(TAG, "跳过损坏任务: $line")`；`:117` 回收站损坏条目同样打整行；`ActivityRepository.kt:72` `跳过损坏记录: $line`。`$line` 为原始记录行，可能含任务标题/记录文案。
- `ActivityExtras.kt:249` `Log.i("ActivityShare", "share intent action=… stream=${spec.stream}")`（URI）；`202/255` 分享失败/无接收方 warning。
- `WarnLog`（`Logger.kt:10-12`）用 `runCatching` 吞桩异常，设备上照常打 warning；**无 BuildConfig.DEBUG 守卫**，release 也会打。
- 全仓 `Log.*`/`println` 共 12 处（grep 计数）；`Glass.kt:269/292` 为档位熔断 warning，不含用户数据。

**影响**：旧 Android 上 logcat 可被同设备其他应用读取；现代 Android logcat 已隔离，但 release 仍打原始记录属信息暴露面；崩溃/诊断信息未落盘即不回传，但本地日志含标题文案。

**建议**：损坏记录只打长度/字段数/错误类型，不打原始行；分享日志去掉 stream；统一加 debug 守卫（release 关闭 WarnLog/Log.i）。

**工作量**：0.25 人日。

### [P2] FileProvider 未声明；需确认 MediaStore 写入与崩溃堆栈副本的边界

**位置**：Manifest（无 `<provider>`）；`ActivityExtras.kt:300-312`；`core/CrashLog.kt:16-70`。

**证据**：
- Manifest 无 `androidx.core.content.FileProvider` 提供者；当前分享不直接暴露私有文件，风险面较低。
- `CrashLog` 把完整堆栈写 `filesDir/crash/last.txt`（37-43），对话框可「复制堆栈」到剪贴板（62-65）；无网络外泄路径（无 INTERNET）。
- `TimerService.kt:221/223` 打异常类名/消息到 logcat。

**影响**：崩溃堆栈含类名/方法/路径，进剪贴板后可能被粘贴到第三方输入；与允许备份叠加扩大暴露面。

**建议**：确认剪贴板复制前提示堆栈含调试信息；评估是否精简复制内容（仅异常类型 + 消息）；未来若分享私有文件，必须补 FileProvider 并授临时读权限。

**工作量**：0.25 人日（确认 + 文案）。

### [P2] 权限与导出面核对（结论：低风险）

**位置**：`AndroidManifest.xml` 全文。

**证据**：
- `MainActivity` `exported="true"`（launcher 入口，正常）；3 个 `activity-alias`（Launcher1/2/3）均 `exported="true"`、带 MAIN/LAUNCHER filter（alias 供桌面启动必需）；`TimerService` `exported="false"`。
- 无 `INTERNET`、无蓝牙/定位/相机/联系人等敏感权限；`FOREGROUND_SERVICE_SPECIAL_USE` 带 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE=pomodoro-timer`。
- 无 deep-link `<intent-filter>`（除 LAUNCHER），无外部拉起路由暴露。

**影响**：导出面符合 launcher 应用常规；未发现越权入口。

**建议**：保持 alias 仅 LAUNCHER；后续若加 scheme/host 深链，复核 exported 与权限。

**工作量**：0（核对项）。

---

# 维度 11 · 死代码 / 重复代码 / 命名

### [P2] 8 个确认零引用定义（生产 + 测试均无调用点）

**位置**：静态扫描：解析 `app/src/main` 全部 `fun` 定义，跨 main+test 统计 token 引用数，引用 ≤1 者人工复核。

**证据**（`grep -rn <name> app/src/main app/src/test` 仅命中定义行）：

| 符号 | 位置 | 说明 |
|---|---|---|
| `weekBarHeight` | `core/Data.kt:154` | 柱图高度换算函数，无调用 |
| `formatMinutes` | `core/Data.kt:334` | 秒→分钟向下取整，无调用（`durationMin` 在 LocaleHelper） |
| `Toolbar` | `ui/common/Atoms.kt:254` | 旧工具条组件，无调用 |
| `ToolbarBtn` | `ui/common/Atoms.kt:270` | 旧工具条按钮，无调用 |
| `Chip` | `ui/common/Atoms.kt:287` | 旧胶囊组件，无调用（在用的是 `DraftChip`/`Pill`） |
| `resetShaderCount` | `ui/common/Glass.kt:231` | shader 计数重置，无调用 |
| `dayMsAt` | `ui/screens/ActivityParts.kt:82` | 日期偏移毫秒，无调用 |
| `ToolIconBtn` | `ui/screens/NewTask.kt:177` | 40×36 工具钮，无调用 |

**影响**：死代码增加阅读与维护负担，旧组件残留易被误用；与 DEV_SPEC §6.1「禁止复制组件」红线冲突。

**建议**：逐一删除（先确认无反射/动态引用）；若 `ToolIconBtn`/`Chip` 是预留设计，移入注释或说明用途。删除前跑一次全仓符号引用复核。

**工作量**：0.25 人日（删除 + 编译验证，编译验证待环境）。

### [P2] 2 个可见性 helper 仅被测试引用，生产 UI 未消费

**位置**：`ui/shell/BottomCluster.kt:84` `clusterNavPillVisible(compact)`、`:86` `clusterCompactButtonVisible(compact)`；测试 `ui/shell/BottomClusterMutexTest.kt:17,18,23,24,32`。

**证据**：
- 生产源码（`BottomCluster.kt` 及其他 main 文件）grep 这两个符号零调用；仅 `BottomClusterMutexTest` 断言其互斥语义。
- 即 helper 表达的「pill 与紧凑按钮互斥」规则没有被实际 UI 分支消费，测试验的是脱离实现的纯函数。

**影响**：测试与实现脱节；真实 UI 若改了可见性条件，这组断言不会失效，形成假保护。

**建议**：要么让 `BottomCluster` 实际调用这两个 helper 决定分支；要么把互斥断言改成直接读 UI 状态/节点可见性；补一条生产分支调用，消除「只测 helper」的悬空测试。

**工作量**：0.25 人日。

### [P2] State 门面成对双别名并存，命名冗余

**位置**：`core/State.kt:135-154`（任务转发）、`185-197`（计时转发）。

**证据**：成对转发别名（两侧都有调用点，非死代码）：
- `toggleTaskDone` / `toggleDone`（138/139）
- `complete` / `uncomplete`（140/141）
- `softDeleteTask` / `softDelete`（142/143）
- `restoreTask` / `restore`（144/145）
- `purgeTask` / `purge`（146/147）
- 计时侧 `openTimer/closeTimer/finishEarly/toggleTimer/next/prev/setPhase/addMinutes/setCustomDuration/setTimerTaskId/toggleMode` 一组转发，`tick()`（197）与 `pulse()`（200）都委托 `vm.timer.tick()`。

**影响**：同一语义两套名字，屏幕侧调用点不统一；新成员易在两套别名间复制；门面层变厚。

**建议**：统一为单一命名（仓库侧短名或门面侧带域前缀），删除冗余别名；`tick`/`pulse` 合并为一个对外入口。

**工作量**：0.5 人日（改名 + 调用点同步）。

### [P2] 超长 Composable 粗扫：10 个函数 ≥100 行（含内嵌私有函数，需人工复核）

**位置**：脚本按顶层 `fun` 到下一个顶层声明的行数粗扫 `app/src/main`。

**证据**（行数为跨度，可能含同文件内私有 helper，非纯函数体）：

| 行数 | 位置 | 组件 |
|---:|---|---|
| 222 | `ui/common/Glyphs.kt:65` | `Glyph` |
| 152 | `ui/screens/TaskDetail.kt:49` | `TaskDetail` |
| 181 | `ui/screens/AddActivity.kt:91` | `ActivityAddScreen` |
| 106 | `ui/screens/AddActivity.kt:272` | `AddActivityPopups` |
| 113 | `ui/screens/SearchScreen.kt:48` | `SearchScreen` |
| 109 | `ui/screens/ActivityExtras.kt:338` | `YearOverviewScreen` |
| 205 | `ui/shell/TimerSheet.kt:76` | `TimerSheet` |
| 192 | `ui/shell/BottomCluster.kt:98` | `BottomCluster` |
| 141 | `ui/shell/AppShell.kt:209` | `ScreenContentLayer` |
| 107 | `ui/shell/AppShell.kt:492` | `StickyTopBar` |

**影响**：长组件难测难改；与 DEV_SPEC §2.2「单文件超 600 行给拆分计划」方向一致，但函数级过长尚未约束。

**建议**：优先拆 `TimerSheet/BottomCluster/Glyph/TaskDetail`：按子块抽私有 Composable（底栏叶子、滚轮、卡片区）；复核脚本跨度是否含 helper，避免误拆。

**工作量**：逐文件拆分 0.5–1 人日/个；首批 4 个约 2 人日。

### [P2] 重复格式化与三层转发：日期/时长 helper 重载 + Repo/Data/State 重复

**位置**：`core/LocaleHelper.kt:59-103`；`core/Data.kt`、`core/ActivityRepository.kt`、`core/State.kt` 同名查询；`core/Json.kt`。

**证据**：
- `dayName` / `monthDay` / `yearMonthDay` 各有 `Long` 与 `Date` 重载；`yearMonthDay` 另有 `(Lang, Long)` 重载（73/78/81）。
- 同名统计查询在 `ActivityRepository`、`Data`、`State` 三层出现：`dailyBuckets`、`rangeStats`、`weekBars`、`yearMonths`、`timelineToday`、`rangeSummary`、`summaryOf`、`minutes`、`segmentsToday`、`rangeStartIso`（见 State.kt:163-173 转发表）。
- `Json.kt` 编解码成对（encode/decode Array/Object/Strings/Value），属正常对称实现。

**影响**：格式化入口多套，日期文案易不一致；三层转发若任一层改语义易漂移。

**建议**：日期格式化收敛到单一签名 + 适配重载；统计查询明确 Data=计算、Repository=持久化、State=门面，避免同名重复实现。

**工作量**：0.5 人日（梳理 + 去重）。

### [P2] TODO / FIXME / HACK / XXX 计数：源码主包 0；测试包 0

**位置**：`grep -rn "TODO\|FIXME\|HACK\|XXX" app/src/main`、`app/src/test`。

**证据**：主包与测试包均零命中（grep 退出码 1，无匹配行）。

**影响**：无遗留标记债务；但也意味着历史临时绕过未留痕。

**建议**：保持；后续临时代码补 `TODO(#issue)` 标注。

**工作量**：0。

---

# 维度 12 · 与规范对照

### [P1] DEV_SPEC §8.2 / README §4 仍把详情/搜索/sheet/添加/分享/年度概览列为「不做、不留入口」，现状已全部接线

**位置**：`docs/DEV_SPEC.md:242-247`（§8.2 本轮明确不做）、`docs/README.md:70-81`（§4 本轮明确未实现）；现状路由 `core/Nav.kt:21-44`、容器 `ui/shell/AppShell.kt:292-296`。

**证据**：
- 规范列「不做」：任务详情/编辑页、搜索页、任务编辑/到期/分配/时长四 sheet、添加活动弹层、分享活动弹层、2026 年度概览。
- 现状 `AppShell.kt`：`Route.Search -> SearchScreen`（292）、`Route.Detail -> TaskDetail`（293）、`Route.YearOverview -> YearOverviewScreen`（294）、`Route.ActivityAdd -> ActivityAddScreen`（295）、`Route.ActivityShare -> ActivityShareSheet`（296）；`Nav.kt` 定义 `Detail/Search/ActivityAdd/ActivityShare/YearOverview`。
- 对应源文件均存在：`TaskDetail.kt`、`SearchScreen.kt`、`TaskSheets.kt`、`AddActivity.kt`、`ActivityExtras.kt`（YearOverviewScreen 338）、`parts/AddActivityParts.kt` 等。
- `README.md:74-81` 仍称「以下功能一个入口都没有留」「底栏搜索圆钮、任务页 FAB、任务行…只做视觉按压、不绑跳转」——与现状跳转已接线不符。

**影响**：规范误导后续 owner 以为这些是未实现项；交接/验收清单与真实功能错位。

**建议**：重写 DEV_SPEC §8.2 与 README §4：把已落地条目移入「已实现」，更新「未绑定跳转/占位入口」清单为现状；年度概览/搜索/详情的实际完成度逐条核对后再定性。

**工作量**：0.5 人日（文档核对 + 改写）。

### [P1] DEV_SPEC §8.1「17 个 Kotlin 文件」与现状 48 个 kt 不符；文件所有权表大面积缺项

**位置**：`docs/DEV_SPEC.md:211`（§8.1 标题）、`42-65`（包结构表）、`212-238`（文件归属表）。

**证据**：
- 现状 `find app/src/main/java -name "*.kt"` = 48 个文件（25 个测试文件另计）。
- §2 包结构表（42-65）与 §8.1 归属表（212-238）未登记：`core/TimerController.kt`、`core/TaskRepository.kt`、`core/ActivityRepository.kt`、`core/SettingsRepository.kt`、`core/Json.kt`、`core/OrgJson.kt`、`core/Store.kt`、`core/LocaleHelper.kt`、`core/Clock.kt`、`core/Data.kt`、`core/State.kt`（部分在列）、`core/LauncherIcon.kt`、`core/CrashLog.kt`、`core/Logger.kt`、`core/Nav.kt`、`ui/screens/NewTask.kt`、`ui/screens/TaskSheets.kt`、`ui/screens/SearchScreen.kt`、`ui/screens/TaskDetail.kt`、`ui/screens/ActivityExtras.kt`、`ui/screens/TasksOverview.kt`（部分在列）、`ui/screens/parts/*`（`ActivityExtrasParts/AddActivityParts/SettingsParts/TaskSheetsParts`）、`ui/shell/UiBridge.kt`、`ui/common/Glyphs.kt`、`ui/common/Glass.kt`、`ui/common/Hint.kt`、`ui/common/Icons.kt`、`ui/common/Interactions.kt`、`ui/common/Atoms.kt` 等。

**影响**：所有权一文件一主人（DEV_SPEC §2.1）无法落地；新增/修改文件无表可对照。

**建议**：按现状 48 文件重建 §8.1 归属表（含 owner 职责），补 `parts/` 拆分目录；删除「17 个 Kotlin 文件」旧口径。

**工作量**：0.5 人日。

### [P1] VISUAL §6 出图闸门仍写 Paparazzi / tools/shot.sh / docs/shots 目录，现状已切 emulator shots；Paparazzi 已移除

**位置**：`docs/VISUAL_SPEC.md:211-227`（§6 出图闸门）；`tools/shot.sh`（残留脚本）；`app/build.gradle.kts`（无 paparazzi 依赖）。

**证据**：
- §6 命令：`tools/shot.sh`（215-216）、`compose_compare.py`（217）；产物路径 `docs/shots/impl|proto|diff`（220-222）；尺寸 462×1000（220）；截图清单 19 张（226-227）。
- 现状：`app/build.gradle.kts` 无 paparazzi/Paparazzi 配置（grep 零命中）；DEV_SPEC §1.1 注释（`DEV_SPEC.md:32`）已写明「Paparazzi 1.3.5 仅支持 AGP 8.x，已随升级移除，出图改由 CI emulator 截图链路接手」。
- 实际出图：CI `shots.yml:104` `script: bash tools/shots.sh`，产物 `shots/`（`shots.yml:111`）；`tools/shot.sh` 残留且硬编码 `/home/user/.toolchain/gradle-8.7/bin/gradle`（旧 Gradle 8.7）、JDK 路径，跑的是 `:app:testDebugUnitTest` 而非截图。

**影响**：规范指引的闸门命令/产物路径已失效；新人按 §6 找不到实现；残留 `shot.sh` 还指向旧 Gradle 8.7，与锁定 9.9.3 冲突。

**建议**：重写 §6：命令改为 `tools/shots.sh`（CI 链路）、产物 `shots/`（manifest.tsv + PNG + ui/ xml）、闸门口径（有效率 0.90、重复帧、FATAL 记录）；更新/删除 `tools/shot.sh` 残留；19 张旧清单改为 shots manifest 实际 30 步清单。

**工作量**：0.5 人日（文档 + 残留脚本清理）。

### [P1] DEV_SPEC §3.1 主题色旧 HTML 十六进制，Tokens 实际用 VISUAL §3c.1 实测值；注释交叉引用过时

**位置**：`docs/DEV_SPEC.md:85`（12 主题色旧值）；`app/src/main/java/com/focus/app/core/Tokens.kt:30-34`。

**证据**：
- DEV_SPEC 旧值：`#5AA9F0 #8A12E8 #C21FDC #E0245E #EC6A5E #F08A2C #F0C13C #6FBF5A #0A0A0A #7FB8EF #7C6BF5 #EF5A9C`。
- Tokens.kt:31-34 实测值（对齐 VISUAL §3c.1）：`#55A5F8 #7E17ED #BC36E2 #E0406A #EC6865 #EC8E43 #F2BB4B #78B855 #000000 #7FB5F2 #6B70F6 #E56196`。
- Tokens.kt:30 注释仍写「12 色主题表，顺序固定（DEV_SPEC §3.1）」，指向旧值条款。

**影响**：两份规范颜色口径不一致；代码以 VISUAL §3c.1 为准，但 DEV_SPEC §3.1 未更新，复核时易按旧值判错。

**建议**：DEV_SPEC §3.1 主题色改为引用 VISUAL §3c.1 实测表（或直接同步实测十六进制）；Tokens.kt:30 注释改为指向 VISUAL §3c.1。

**工作量**：0.25 人日。

### [P2] DEV_SPEC §3.1 中性色旧值与 Tokens §3c.2 实测值不一致

**位置**：`docs/DEV_SPEC.md:80-82`；`Tokens.kt:78-95`。

**证据**：

| 令牌 | DEV_SPEC 旧值 | Tokens 实测值（§3c.2） |
|---|---|---|
| bg | `#F6F7F9` | `#F7F7FA`（78） |
| ink | `#111214` | `#000000`（80） |
| sub | `#8A8F98` | `#87878B`（81） |
| line | `#F0F2F4` | `#E7E7E8`（82） |
| chipBg | `#F1F3F6` | `#EBEBEC`（84） |
| danger | `#E5484D` | `#DF433D`（85） |
| up | `#3FBF6A` | `#65C466`（94） |

**影响**：中性色口径双份，复核易混淆；Tokens 已跟实测值，规范旧值应作废。

**建议**：DEV_SPEC §3.1 中性色标注「已被 VISUAL §3c.2 覆盖」，删除旧十六进制。

**工作量**：0.25 人日。

### [P2] 图标数「41 个」过时：Icons.kt 实际 45 个；清单名表缺 4 个

**位置**：`docs/DEV_SPEC.md:36,166`、`docs/VISUAL_SPEC.md:204,208`、`docs/CONTRACT.md:289`；`app/src/main/java/com/focus/app/ui/common/Icons.kt`。

**证据**：
- 规范均写「41 个」；`Icons.kt` 实际 `@Composable fun` = 45 个。
- 规范名表（DEV_SPEC:166）未列：`SkipPrev`、`SkipNext`、`HourglassPlus`、`Mic`（grep 名表核对）。
- Glyphs.kt 仅 3 个 `fun`（path 数据拆分），与 VISUAL §5「41 个 path 抄进 Glyphs.kt」口径不符（待验证：path 现分布在 Icons/Glyphs）。

**影响**：图标清单与实现数量不符，复用/审计缺基准。

**建议**：把规范「41」改为实际 45，补全名表；核对 path 数据归属文件并更新 §5。

**工作量**：0.25 人日。

### [P2] VISUAL §9.3 引用不存在的 `Fixtures.kt`；§9.6 门禁 grep 在 main 仍有 Calendar 命中

**位置**：`docs/VISUAL_SPEC.md:271`（Fixtures.kt）、`282-286`（§9.6 门禁）；`core/Data.kt:251`、`ui/screens/parts/AddActivityParts.kt:152,248`。

**证据**：
- `find app/src -name "Fixtures.kt"` / `*Fixture*` 零命中；§9.3「示例数据只能来自 `app/src/test/.../Fixtures.kt`（截图专用注入）」无对应文件。
- §9.6 门禁：`grep -rn "2026\|Repo.TODAY\|currentTimeMillis()\|Date()" app/src/main/java` 零命中（Clock 内部除外）。现状：
  - `Data.kt:251` `val cal = Calendar.getInstance()`（`daysInMonth` 缺省回退用）；
  - `AddActivityParts.kt:152` `Calendar.getInstance().apply { timeInMillis = current }`（分解入参时间戳）；
  - `AddActivityParts.kt:248` `val c = java.util.Calendar.getInstance()`（待验证用途）。
- `Data.kt:251` 的 Calendar 仅在 today 年月缺失时兜底；`152/248` 用于分解传入时间戳而非读墙钟，是否违规需按 §9.1 口径判定（待验证）。

**影响**：规范引用的测试夹具不存在；门禁口径与代码现状未对齐，验收时无法机械执行。

**建议**：补 Fixtures（或改 §9.3 表述为现有测试注入方式）；把 Calendar 用法收敛到 Clock；更新 §9.6 grep 规则并在 CI 跑一次留痕。

**工作量**：0.5 人日（夹具/文档对齐 + 门禁脚本）。

### [P2] DEV_SPEC §9.2 六对字符串表漏 `strings_hint.xml` 与 `strings.xml`；README §7.1「首次编译修复」已过时

**位置**：`docs/DEV_SPEC.md:269-281`；`docs/README.md:120`；`app/src/main/res/values*/`。

**证据**：
- 现状资源 8 对：`strings.xml`、`strings_common.xml`、`strings_dash.xml`、`strings_hint.xml`、`strings_onb.xml`、`strings_set.xml`、`strings_tasks.xml`、`strings_act.xml`（zh/en 键集合已用脚本核对：7 对业务键 + `strings.xml` 全部 OK，无 zh/en 缺键）。
- §9.2 表只列 6 对（common/onb/dash/tasks/act/set），缺 `strings_hint.xml` 与 `strings.xml`。
- `README.md:120`「下阶段事项 1：首次编译修复：在带 SDK 的环境跑 assembleDebug，处理 Compose 版本/API 细节错误（预计存在，本轮无法预知）」——现状 CI Build APK run 49734316969 success，`:app:testDebugUnitTest` 137/0，编译闸门已跑通，该条过时。

**影响**：资源归属表不全；README 下阶段清单残留已完成项。

**建议**：§9.2 补 `strings_hint`（前缀 `hint_`）与 `strings.xml`（app_name/崩溃对话框/日期占位）；README §7.1 标记已完成或删除。

**工作量**：0.25 人日。

### [P2] 规范内部交叉引用待核对：§2 文件所有权、§5 组件签名与现状命名

**位置**：`docs/DEV_SPEC.md:42-65,155-173`；`docs/VISUAL_SPEC.md:229-243`。

**证据**：
- §5 组件表签名（如 `BottomCluster(st, scroll)`、`TimerSheet(st)`、`TasksOverviewScreen(st, mod)`、`TaskListScreen(st, kind, mod)`）与现状 `BottomCluster.kt:98`、`TimerSheet.kt:76`、`TasksOverview.kt:56`、`TaskListScreens.kt:58` 的参数签名需逐条复核（本次未逐一比对签名一致性，待验证）。
- VISUAL §7 文件所有权表（233-239）未含 `ActivityExtras.kt`、`NewTask.kt`、`TaskSheets.kt`、`parts/*`，与现状不一致。

**影响**：组件签名/所有权基准过时，复用与交接缺对照。

**建议**：下一轮按现状导出组件签名清单与文件所有权表，回填 DEV_SPEC §5/§2 与 VISUAL §7。

**工作量**：0.5 人日。

---

## 附：本次未覆盖 / 待验证项

- 未跑 gradle/编译/单测；所有「编译通过/单测通过」结论引自 R18 CI run 49734316969（Build APK success）与 `UNIT_TEST_SUMMARY files=24 tests=137 failures=0 errors=0 skipped=0`。
- shots 根因中「compact 态隐藏 Dots」「uiautomator 折叠无 desc 节点」为代码 + 脚本静态推断，待真机/模拟器 dump 复核（`_py_dots_after_clock` 命中/落空时的 `STATE_XML` 层级）。
- 超长函数跨度含内嵌私有 helper，实际函数体长度需人工复核。
- 仓库历史膨胀（.git 51M）未做 `git gc` 实测；松散对象占比来自 `git count-objects -vH`。
- 未审查 `.scratch/`（188M）、`.chk/`（18M）内是否有应入库或应忽略的产物。

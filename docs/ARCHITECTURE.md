# Focus App — Architecture

> 单一事实来源的架构说明。设计令牌、玻璃光效与排版规范见 [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md)；
> 完整开发规范（包边界、冻结清单、双语口径、红线）见 [DEV_SPEC.md](DEV_SPEC.md)。

## 1. 分层总览

工程按依赖方向单向分层，下层不感知上层：

```
ui/        Compose 屏幕、外壳、浮层、特性 ViewModel、导航路由、主题令牌
           ↓ 只依赖 domain / data 暴露的接口与不可变状态
domain/    纯 Kotlin：模型、仓库接口、计时协调器、用例；禁止 android.* / androidx.compose.*
data/      Room + DataStore 实现、领域仓库后端、一次性 v3→v4 迁移
core/      平台适配与纯工具（时钟接口、格式化、崩溃现场、玻璃熔断标志、图标 alias、纯聚合函数）；
           不再持有 Compose 状态镜像仓库
```

- **domain 纯度**：`com.focus.app.domain.*` 不得 import `android.*` 或 `androidx.compose.*`；
  状态只以 Kotlin `Flow` / `StateFlow` / 不可变数据类暴露。闸门：
  `grep -rnE "import (android\.|androidx\.compose\.)" app/src/main/java/com/focus/app/domain/` 必须为 0。
- **进程级核心图**：仓库、持久化与 `TimerCoordinator` 由 `FocusApplication` 持有的
  `AppContainer` 拥有，绝不挂在 `MainActivity` 或单个 ViewModel 上；不存在静态镜像
  （`AppHolder`）或 UI 层轮询驱动（`TimerDriver`）。

## 2. 应用容器（AppContainer）

`FocusApplication.onCreate` 在主线程只做装配与崩溃安装，不做同步磁盘读；真正的数据库
打开、DataStore 读取与迁移都惰性 / 后台执行。

`AppContainer(context)` 持有：

- `appScope`：监督作业 + `Dispatchers.Default` 的进程级协程作用域，内部节拍器在此之上运行。
- `clock: Clock`：唯一时间源（`SystemClock`），纯 JVM 单测可替换。
- `database: FocusDatabase`：Room 持有者（构造不打开 SQLite）。
- `settingsDataStore: SettingsDataStore`：设置 / 检查点 / 引导态 DataStore。
- 领域仓库：
  - `settingsRepository`（`DataStoreSettingsRepository`）
  - `taskRepository`（`RoomTaskRepository`，任务 / 回收站）
  - `activityRepository`（`RoomActivityRepository`，活动记录）
- `legacyMigrator: LegacyV3Migrator`：一次性 v3→v4 迁移（Room 写入包在单事务 `withTransaction` 中）。
- `appContext`：应用上下文（供显式用户图标切换等非 UI 副作用使用）。
- `timerCoordinator: TimerCoordinator`：全应用唯一计时协调器，直接依赖上述 `domain.repository`
  接口；Activity / ViewModel / 前台服务共享。已删除 `coreSettings` / `coreTasks` / `coreActivities`
  与 `core/SettingsRepository.kt`、`core/TaskRepository.kt`、`core/ActivityRepository.kt`
  三个 Compose 快照镜像层，UI ViewModel 与计时引擎统一读写领域仓库。

## 3. 持久化：Room + DataStore，v3→v4 无损迁移

- **Room（SQLite）**：任务、回收站、活动记录。实体在 `data/local/`，DAO 暴露 Flow 查询；
  领域模型在 `domain/model/`，后端经 `data/repository/` 适配；开启
  `fallbackToDestructiveMigration(dropAllTables = true)` 防开发版 schema 漂移卡死启动。
- **DataStore Preferences**：设置、计时检查点、引导态、布局顺序 / 隐藏卡片。
- **一次性迁移 `LegacyV3Migrator`**：
  - 读旧 v3 JSON（任务 / 回收站 / 活动记录 / 检查点）与旧 SharedPreferences 设置；
  - 先备份到 `focus_backup_v3` 目录，再幂等写入新栈；DataStore 标记 `migrated_v3` 后
    再次启动直接跳过，不重复导入；
  - 后台 IO 线程执行，失败留待下次启动重试；冷启动构造期不阻塞主线程读盘。
- 手写原子文件存储与双 JSON 编解码已退役，只读遗留解析器仅保留在迁移器内。

## 4. 计时引擎与前台服务

### 4.1 TimerCoordinator（domain/timer）

唯一计时单点，状态为 `StateFlow<TimerSnapshot>`，补完成绩为 `SharedFlow<PhaseCompletion>`。
对外幂等入口：`toggleStartPause / finishEarly / nextPhase / prevPhase / setPhase /
addMinutes / setCustomDuration / setLinkedTask / toggleMode / ensureRestored`。

- 节拍器仅在 `running == true` 时运行；暂停时停止，进程死亡后由检查点恢复剩余时间。
- 时间以开始时间戳 + 总时长重算，不依赖 UI 层 `System.currentTimeMillis()` 自递减。

### 4.2 TimerService（前台服务）

- `onStartCommand` 在 Android 5 秒 FGS 窗口内立即 `startForegroundCompat(...)`。
- `serviceScope` 协程先 `ensureRestored()`；若 `!state.running` 则 `stopSelf()` 返回。
- 运行中收集 `state` 更新常驻通知（依赖原生 `Chronometer` 渲染剩余时长，不做 1 秒轮询刷通知），
  收集 `completions` 发高优先级完成提醒。
- 通知文案经本地化字符串出口；语言随应用内语言即时更新。

## 5. UI 外壳、特性 ViewModel 与浮层

### 5.1 七个特性 ViewModel

`ui/feature/<name>/` 下每屏遵循同一契约：
`<Name>ViewModel(container: AppContainer, savedStateHandle: SavedStateHandle)`，
暴露 `uiState: StateFlow<NameUiState>`（`@Immutable`）与动作入口（`onAction(action)`）。

| 特性 | 包 |
| --- | --- |
| 仪表板 | `ui/feature/dashboard` |
| 任务总览 / 分类 / 详情 | `ui/feature/tasks` |
| 活动记录 / 添加 / 分享 / 年度概览 | `ui/feature/activity` |
| 计时面板 | `ui/feature/timer` |
| 设置（含外观 / 强调色） | `ui/feature/settings` |
| 搜索 | `ui/feature/search` |
| 引导 | `ui/feature/onboarding` |

屏幕 Composable 无状态、可预览、可截图：
`@Composable fun <Name>Screen(state, onAction, onNavigate: (FocusRoute) -> Unit)`。

### 5.2 外壳与浮层控制器

- `AppShell`：唯一屏幕容器。内容层为 Navigation Compose `NavHost`；浮层层为
  `GlassOverlayLayer`，与内容层是兄弟节点，且是唯一接收 `LocalBackdrop` 的子树。
- `OverlayController`：类型化浮层栈（计时面板 / 排序菜单 / 清空确认 / 回收站 Sheet /
  活动更多菜单 / 添加卡片 Sheet / 放弃更改胶囊 / 设置模态）。表单草稿**不得**入栈；
  需要改表单时经回调或所属屏幕 ViewModel 路由。
- `GlassOverlayLayer`：状态栏 / 吸顶顶栏 / 底部簇 / FAB / 气泡菜单 / 计时面板 / 提示行。
- `FocusShell`：外壳导航与瞬态状态持有者（当前路由、返回栈、提示、计时 / 活动弹层开关、
  页内编辑态），纯 Compose 快照状态，供返回优先级与纯 JVM 单测锁定。领域数据不入此持有者。

### 5.3 返回优先级

返回拦截顺序：**计时面板 → 活动弹层 → 控制器栈浮层 → 导航栈 / 系统 Predictive Back**。
仅在有浮层 / Sheet 打开时由 `BackHandler` 拦截；导航栈回退交给 `NavController` 与系统
Predictive Back（API 34+ 原生生效），不再自写边缘拖拽手势罩。

## 6. 导航：类型安全路由（Navigation Compose）

路由定义在 `ui/navigation/FocusRoute.kt`，全部为 `@Serializable`，经 kotlinx-serialization
序列化为 Navigation Compose 路由键：

| 路由 | 说明 |
| --- | --- |
| `Onboarding` | 冷启动未完成引导时的起始目标 |
| `Dashboard` / `Tasks` / `Activity` | 底部根 tab |
| `TaskList(kind: TaskKind)` | 任务分类子页（全部 / 今日 / 到期 / 已完成 / 回收站） |
| `TaskDetail(taskId?, isNew, dueSeed?)` | 任务详情 / 新建草稿 |
| `Settings` / `Appearance` / `Accent` | 设置根页与外观 / 强调色子页 |
| `Search` | 搜索子页 |
| `ActivityAdd` / `ActivityShare` | 添加活动 / 分享活动子页 |
| `YearOverview` | 年度概览整页 |

- 屏幕只经 `onNavigate: (FocusRoute) -> Unit` 表达跳转意图，不在屏幕内持有 `NavController`。
- 扩展助手：`FocusRoute.isTab()`、`FocusRoute.tab()`、`fallbackRoute(route)`。
- 旧 `core/Nav.kt`、`core/Navigator.kt` 与 Compose 状态自管栈已删除；返回栈由 `NavController`
  持有，`FocusShell` 仅镜像当前路由与计时 / 活动面板开关供浮层层与返回链读取（不重复持有页内编辑态）。
- `MainActivity` 在 `settingsLoaded` 与玻璃熔断检查完成前只渲染纯色 `Box` 门禁；`AppShell` 的
  `startDestination` 经 `remember` 固定一次，绝不绑定可变的 `shell.route`；栈顶路由经各具体路由类
  `hasRoute` / 具体类 `toRoute` 显式还原（禁用基类多态 `toRoute`）。
- 桌面 `Launcher` alias 冷启动绝不自动 reconcile；用户显式确认换图标（引导 Finish 或设置点选）
  当下只调挂起 `LauncherIcon.enableAliasNow` **启用目标 alias**（`DONT_KILL_APP`，绝不禁用旧 alias），
  避免禁用当前前台承载 ActivityRecord 的 `.LauncherN` 触发系统连带回收任务把用户踢回桌面。
  旧 alias 在 `MainActivity.onStop`（退后台且 `!isChangingConfigurations`）经
  `LauncherIcon.retireStaleAliases` 退役：内部三重安全门（目标已启用 / 未收敛 / 与启用共用同一
  `Mutex` FIFO）保证绝不留零启用，冷启动也不写 PackageManager。
- 引导页图标随机预览只写 DataStore、不动 alias；`OnboardingSession` 在 Finish 开始时屏蔽后续预览并
  `cancelAndJoin` 预览写入协程，先原子落盘 `appIcon` 与 `onboarded=true`，再执行 `enableAliasNow`，
  最后发 `finishCompleted` 由外壳原地 `navTab(Dashboard)`。
- `TaskKind` 枚举位于 `domain/model/Task.kt`，core / data / ui 共享，无反向依赖。

## 7. 应用内语言（Per-app Locale）

- 语言选择为 `ZH` / `EN` / `SYSTEM`，持久化到设置仓库。
- 落地方式：`AppCompatDelegate.setApplicationLocales(LocaleListCompat)`。
  冷启动由 Manifest `AppLocalesMetadataHolderService`（`autoStoreLocales=true`）+ 系统 LocaleManager
  自动恢复，**不在 `MainActivity.onCreate` 重复写入**（避免首帧 recreate 闪退）；仅在设置页
  `UpdateLang` 持久化后由 `SettingsViewModel` 调用 `setApplicationLocales` 立即刷新 UI、通知与引言。
- **不再使用** `attachBaseContext` 覆写、`createConfigurationContext` 包裹或
  `applyOverrideConfiguration`；Manifest 已移除 `configChanges`。
- `core/LocaleHelper.kt` 仅保留 Lang→Locale / 语言标签映射与日期、星期、时长纯格式化，
  不含 Context 覆写逻辑。
- 引言目录 `QuoteCatalog` 持 ZH / EN 两套文案，随语言切换即时选取。

## 8. 构建、签名与 R8

- `app/build.gradle.kts`：`compileSdk 37`、`minSdk 24`、`targetSdk 36`、JVM 17、核心库脱糖。
- **release**：`isMinifyEnabled = true` 且 `isShrinkResources = true`；keep 规则见
  `app/proguard-rules.pro`（序列化器 / 导航路由 / Room 实体与 DAO / 领域枚举 / 入口组件）。
- **签名红线**：release 绝不引用 `keystore/focus-debug.jks`。release 签名仅在
  `RELEASE_KEYSTORE_FILE / RELEASE_STORE_PASSWORD / RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD`
  四个环境变量齐全时挂 `release` signingConfig；缺失则产出未签名 release 包，不回退 debug 证书。
  debug 构建固定使用入库的 debug keystore。
- 私钥 / keystore 只经 CI Secrets 或 runner 临时文件注入，不入库、不写进日志。

## 9. CI 闸门

| Workflow | 职责 |
| --- | --- |
| `build.yml` | 静态闸门（theme / path / spec / color / icon / launcher）→ 单测 `testDebugUnitTest` → `assembleDebug` → `assembleRelease`（R8 链路 + 体积预算）→ androidTest API 34 |
| `crash-check.yml` | API 34 / 30 / 26 / 24 真模拟器冷启：前台包、crash buffer、FATAL 日志、首帧截图 |
| `shots.yml` | 真模拟器出图：API 34 auto / static + API 30 static，浅 / 深双主题；有效率 ≥ 90% 闸门 |
| `release.yml` | R8 混淆 + 资源裁剪 + 独立临时 / Secrets 签名 + 证书校验（禁用 debug 证书）+ API 34 冷启冒烟 |

本地闭环：`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease`；
Python 闸门：`python3 tools/spec_lint.py`、`tools/path_lint.py` 等退出码 0。

### 验收红线（grep 必须为 0 / 仅 AppShell 命中）

- domain 无 `android.*` / `androidx.compose.*` import；
- 无 `AppHolder / UiBridge / DesignDimens / GlassIntensity / NotoSc / TimerDriver`；
- `rememberLayerBackdrop / layerBackdrop` 的实际调用仅在 `AppShell.kt`；
- `ui/feature/` 无 `Color(0x…)` 硬编码；
- 无遗留 `core/Nav.kt` / `core/Navigator.kt`、无 `configChanges` / `attachBaseContext` 覆写。

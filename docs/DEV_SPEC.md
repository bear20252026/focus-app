# Focus Android 原生版 · 开发规范（唯一事实来源）

> 本文件是 Kotlin + Jetpack Compose 重写工作的**强制约束**。任何子代理开工前必须读完；与本文件冲突的写法一律以本文件为准。
> 视觉与交互基准：`/home/user/Doubao/chats/38460199372331266/focus-app.html`（已验收的 HTML 原型，含全部数值）。

---

## 1. 技术栈与版本（不得改）

| 项 | 值 |
|---|---|
| 语言 | Kotlin 2.5.0（AGP 9 内置 Kotlin，不再使用 `org.jetbrains.kotlin.android` 插件） |
| Compose BOM | 2026.12.00（androidx compose 1.13.x） |
| AGP / Gradle | 9.5.3 / 9.9.3 |
| compileSdk / targetSdk | 37.2（`compileSdk = 37` + `compileSdkMinor = 2`）/ 36 |
| buildTools | 36.0.0 |
| minSdk | 24 |
| JDK | 17 |
| 依赖 | **白名单制**（见下方 §1.1）。基础白名单：`core-ktx`、`activity-compose`、`compose.ui`、`foundation`、`material3`、`ui-tooling-preview`；`debugImplementation("androidx.compose.ui:ui-tooling")` 仅 debug。已登记的产品级依赖见 §1.1 |

### 1.1 依赖白名单（用户已授权解禁，2026-12-14 起生效）

依赖采用**白名单制**：白名单内的坐标可直接使用；白名单外一律禁止，确有需要必须在 §1.1 登记「坐标 + 版本 + 用途 + 体积影响」后再引入，未登记即红线。

| 坐标 | 版本 | 用途 | 体积影响 |
|---|---|---|---|
| `io.github.kyant0:backdrop` | 2.0.2 | **液态玻璃材质**（控件与浮层专用，正文禁用）。用户点名方案，产品需求 | APK +3.7MB（实测 spike 34.9MB → 38.6MB） |
| `io.github.kyant0:shapes`（传递） | 1.2.1 | backdrop 传递依赖，供玻璃几何/圆角路径 | 含在上项 |
| `org.jetbrains:annotations`（传递） | 26.1.0 | backdrop 传递依赖，编译期注解 | ~0 |
| `org.jetbrains.compose.*`（传递） | 1.13.x | backdrop 传递依赖（foundation/ui/ui-graphics） | 含在上项 |

注：backdrop 要求 Compose 1.13+ / compileSdk 37+，本批已随工具链升级落地，坐标已写入 `app/build.gradle.kts`。Paparazzi 1.3.5 仅支持 AGP 8.x，已随升级移除（出图改由 CI emulator 截图链路接手）。

> 持久化编解码（C2）使用 Android 内置 `org.json`（`JSONObject` / `JSONArray`），属 SDK 自带、**零新增依赖**；本地纯 JVM 单测走纯 Kotlin 的 `KotlinJsonCodec` 兜底，不触碰 android.jar 桩。

**禁止**引入 material-icons-extended、navigation-compose、hilt、dagger、accompanist。**所有图标一律用 `ui/common/Icons.kt` 里自绘的 `Ico.*`（§5 全表 45 个），禁止使用 `material-icons` 的 `Icons.*`**——两套图标混用会造成同一图形两种粗细，属于重复实现。

---

## 2. 包结构与文件所有权（一文件一主人）

```
app/src/main/java/com/focus/app/
├── MainActivity.kt                  [Foundation]
├── core/
│   ├── Tokens.kt                    [Foundation] 颜色/尺寸/字体/动效曲线，唯一来源
│   ├── State.kt                     [Foundation] AppState、数据模型、持久化、计时引擎
│   └── Nav.kt                       [Foundation] Route 密封类、导航栈
├── ui/common/
│   ├── Icons.kt                     [Foundation] 图标渲染器 + 图标 API
│   ├── Glyphs.kt                    [Foundation] 图标 path 数据（Icons.kt 放不下时的唯一合法拆分）
│   └── Atoms.kt                     [Foundation] Card/Surface/CircleBtn/Pill/Chevron/SectionHead/Pressable
├── ui/shell/
│   ├── AppShell.kt                  [Shell] 屏幕切换、转场、返回键、滚动状态分发
│   ├── BottomCluster.kt             [Shell] 底部导航 + 计时胶囊 + 合并动效（**唯一实现处**）
│   └── TimerSheet.kt                [Shell] 全屏计时器面板
└── ui/screens/
    ├── Onboarding.kt                [A]
    ├── Dashboard.kt                 [B]
    ├── TasksOverview.kt             [C]
    ├── TaskListScreens.kt           [C]
    ├── ActivityScreen.kt            [D]
    ├── ActivityParts.kt             [D] 活动页内部分块（图表/卡片），仅为压行数而拆
    └── SettingsScreen.kt            [E]
```

规则：

1. **只允许改自己名下的文件**。需要别的文件新增公开 API → 写入交接说明交给对应 owner 或 Foundation，不得自行复制一份。
2. 单文件不再设行数硬红线。按功能模块自然拆分，**禁止为压行数阉割交互**；单文件超 600 行时在提交说明里给出拆分计划，超 900 行必须当轮拆分。新文件须在本表登记。
3. 所有 `@Composable` 命名 `PascalCase`，公开组件必须 `internal` 或 `private`，禁止 `public` 污染。
4. 每个 screen composable 签名固定为：`fun XxxScreen(st: AppState, mod: Modifier = Modifier)`，**不得**自行加状态参数。

---

## 3. 设计令牌（只准引用，不准写死）

### 3.1 颜色
> 色值唯一基准为 `core/Tokens.kt`（`Tok`）与 `VISUAL_SPEC.md §3c.2` 实测值；下表旧 HTML 抄录值已作废。
```
bg        #F7F7FA      card     #FFFFFF      ink     #000000
sub       #87878B      line     #E7E7E8      stroke  #EDEFF2
chipBg    #EBEBEC      danger   #DF433D      navCircle #FFFFFF
```
主题色 12 色（顺序固定，用户可切；实测值对齐 `VISUAL_SPEC.md §3c.1`，与 `Tokens.kt: Palette.HEXES` 一致）：
`#55A5F8 #7E17ED #BC36E2 #E0406A #EC6865 #EC8E43 #F2BB4B #78B855 #000000 #7FB5F2 #6B70F6 #E56196`

由选色推导整套色板（`Palette.of(hex)`）：
- `accent = hex`
- `accentDark = mix(hex, #000000, 0.18)`
- `accentMid = mix(hex, #FFFFFF, 0.72)`
- `accentRing = mix(hex, #FFFFFF, 0.80)`
- `accentLight = mix(hex, #FFFFFF, 0.90)`
- `onAccent = if (lum(hex) > 0.62) #141414 else #FFFFFF`，`lum = (0.299r+0.587g+0.114b)/255`

**任何界面上的强调色必须走 `st.palette`**；`Color(0xFF...)` 只允许出现在 `Tokens.kt` 与 `State.kt` 的 `Palette` 中。

### 3.2 尺寸
```
screenPadTop 58   screenPadH 18   screenPadBottom 196 (hideNav 时 40)
h1 40sp/ExtraBold/ls -1.4   h2 22sp/Bold/ls -0.3   cardTitle 19sp/Bold
body 15sp   sub 14sp   capsuleTime 24sp（收起态 20sp）
cardRadius 26   sheetRadius 30   sqBtn 46 radius 16   circleBtn 46
capsuleExpanded: start 14, end 14, bottom 88, height 72
capsuleCompact:  start 86, end 92, bottom 14, height 64
navBottom 14   navHeight 64   navItemIcon 22   navItemLabel 11sp
taskCard 98 高, gap 8, radius 26, 网格 2×2
```
任务卡配色（固定，不随主题）：今日 `#F0CB70` / 即将到期 `#CC6BE9` / 全部 `#EBAB72` / 已完成 `#ADADAD`。

### 3.2b 数值的合法出口（补：一屏专用值怎么办）
跨屏复用的值必须进 `Tokens.kt`；**只在一屏出现一次**的装饰性数值（如引语大引号的 74sp、时间线的 56dp 行高）允许留在该屏文件里，但必须满足：
1. 以 `private val` 命名常量形式**集中写在文件顶部**（PascalCase + 注释标注原型行号），
2. composable 函数体内**不得**出现裸 `数字.dp` / `数字.sp` 字面量，
3. 一旦第二个文件也需要同一个值，就必须上提到 `Tokens.kt`，不许复制一份常量。

### 3.3 动效（唯一曲线来源 `Motion`）
```
morph      = 420ms  CubicBezierEasing(0.16f, 1f, 0.3f, 1f)   // 胶囊/导航合并
sheetIn    = 480ms  CubicBezierEasing(0.16f, 1.02f, 0.28f, 1f)
tabIn      = 220ms  EaseOut
press      = 0.96f 缩放, 120ms
mergeThreshold = 56.dp 的滚动量（scrollState.value > with(density){56.dp.toPx()}）
```
切换 tab 的入场：`alpha 0.35→1 + translateY 8dp→0`，220ms，不得用淡入淡出替代。

---

## 4. 状态规范

- **唯一状态容器**：`class AppState`（`core/State.kt`）门面，组合 `AppViewModel` 持有的计时控制器 / 任务 / 活动 / 设置仓库。持久化走 `FileStore`（`filesDir/focus/<key>`，先写 `.tmp` 再 rename 原子写）；v3 用内置 `org.json` 编码对象数组，标题可含任意字符；旧 v1/v2 `|` 分隔文本按字段数校验迁移，缺字段补默认、坏单条跳过记日志；文件缺失时一次性回退读旧 `SharedPreferences("focus")`。键：`theme`、`lang`、`goal`、`weekStart`、`reminders`、`appIcon`、`tasks`、`records`、`deleted`、`timer`、`dashOrder`、`dashHidden`、`schema`。
- 屏幕内**不得**再建业务状态（如“我这份任务列表”）；只允许 UI 态（展开、hover、动画 target）。UI 态也只能放在 screen 内的 `remember`。
- 计时引擎单点实现：`AppState` 内 `LaunchedEffect` 循环 `delay(200)`，按“开始时间戳 + 总时长”重算 `left`，**禁止**在组件里 `delay(1000)` 递减，禁止多处同时驱动。
- 数据模型：
```kotlin
data class Task(val id: String, val title: String, val note: String = "", val due: String? = null,
                val segments: Int = 0, val minutes: Int = 25, val done: Boolean = false)
data class Record(val taskId: String, val startMin: Int, val endMin: Int, val sec: Int)
sealed interface Route {
  data object Onboarding: Route
  data object Dashboard: Route
  data object Tasks: Route
  data object Activity: Route
  data class TaskList(val kind: TaskKind): Route   // TODAY / DUE / ALL / DONE / DELETED
  data class Detail(val taskId: String): Route
  data object Settings: Route
}
```

---

## 5. 组件清单（**签名冻结，禁止另写一份**）

开工前先读清单，凡清单有的组件必须复用；发现缺什么，先加清单再实现。

| 组件 | 文件 | 签名 | 说明 |
|---|---|---|---|
| `FocusTheme` | Tokens.kt | `@Composable fun FocusTheme(palette: Palette, content: @Composable () -> Unit)` | 提供 `LocalPalette`、字体、底色 |
| `LocalPalette` | Tokens.kt | `staticCompositionLocalOf<Palette>` | 取色唯一入口 |
| `Card` | Atoms.kt | `@Composable fun Card(mod: Modifier = Modifier, radius: Dp = 26.dp, pad: PaddingValues = PaddingValues(18.dp), content: @Composable ColumnScope.() -> Unit)` | 白底、无阴影或 0.03 阴影 |
| `CircleBtn` | Atoms.kt | `@Composable fun CircleBtn(onClick: () -> Unit, mod: Modifier = Modifier, size: Dp = 46.dp, content: @Composable BoxScope.() -> Unit)` | 白圆、1dp `stroke` 边框、按压 0.96 |
| `SquareBtn` | Atoms.kt | 同 CircleBtn，圆角 16 | |
| `Pill` | Atoms.kt | `@Composable fun Pill(mod: Modifier = Modifier, bg: Color = Color.White, content: @Composable RowScope.() -> Unit)` | 999 圆角 |
| `SectionHead` | Atoms.kt | `@Composable fun SectionHead(icon: (@Composable () -> Unit)? = null, title: String, trailing: (@Composable () -> Unit)? = null)` | 卡片内标题行 + 下划线；`icon` 传 `Ico.Xxx(tint = accent)` 而不是 Painter（全项目无 Painter 图标体系） |
| `Chevron` | Atoms.kt | `@Composable fun Chevron(color: Color = Color(0xFFC3C7CD), size: Dp = 16.dp)` | 右尖角 |
| `PressableRow` | Atoms.kt | `@Composable fun PressableRow(onClick: () -> Unit, mod: Modifier = Modifier, content: @Composable RowScope.() -> Unit)` | 统一按压反馈（1.0→0.98 + 微底色），禁止各屏自己写 clickable 反馈 |
| `Icons.kt` | Icons.kt | `@Composable fun Ico.<Name>(size: Dp = <原型基准>, tint: Color = LocalContentColor.current)`，共 45 个：`User Grid Bars Lamp Coffee Calendar Share Plus Dots Tray CalDots CheckCircle Check Trash TrashFill Prev Next SkipPrev SkipNext Play Pause Search X XCircle Home Tasks Sort Pie Clock Book Hourglass HourglassPlus Bell Speaker Sun Realtime Alarm Lock Access Heart Star Cloud Bulb Inbox Mic` | 全部 Canvas/Path，path 数据取自原型 `const I`；24 基准以外的按原型 svg width 定基准；`tint` 必须可传 |
| `AppShell` | AppShell.kt | `@Composable fun AppShell(st: AppState)` | 唯一的屏幕容器 + BottomCluster 挂载 |
| `BottomCluster` | BottomCluster.kt | `@Composable fun BottomCluster(st: AppState, scroll: ScrollState)` | **合并动效只在这里**，屏幕不得自绘底栏 |
| `TimerSheet` | TimerSheet.kt | `@Composable fun TimerSheet(st: AppState)` | 全屏面板 + 拖拽关闭 |
| `TasksOverviewScreen` | TasksOverview.kt | `fun TasksOverviewScreen(st: AppState, mod: Modifier)` | |
| `TaskListScreen` | TaskListScreens.kt | `fun TaskListScreen(st: AppState, kind: TaskKind, mod: Modifier)` | 5 个子页共用一套骨架 |
| `SortSheet` | TaskListScreens.kt | `fun SortSheet(st: AppState, kind: TaskKind)` | 浮层，勾选色 `ink` |
| `PopOverlay` | TaskListScreens.kt | `fun PopOverlay(onDismiss: () -> Unit, content: @Composable () -> Unit)` | 遮罩 + 居中浮卡（原型 `.popclose/.pops/.popcard`），**排序浮层与删除确认共用这一份**，禁止再写第二个浮层容器 |

`BottomCluster` 的合并规范（比稿实测）：
- 展开：胶囊 `bottom 88 / 左右 14 / 高 72`，导航条 `高 64 / bottom 14`，三格带文字，右侧独立搜索圆钮。
- 收起（`scroll > 56dp`）：胶囊 `bottom 14 / start 86 / end 92 / 高 64`，时间 **20sp** 居中（展开态是 **24sp**，见 §3.2），隐藏 `…` 与副标题，进度圆 52dp/内圈 44dp，播放键 40dp；导航收成左侧 **64dp 白圆**（外层 pill 固定 64×64、圆角 999，视觉上就是圆形），内部只放当前 tab 一项：宽 52dp、透明底、`accent` 色图标、无文字，其余 tab 宽度→0、alpha→0。
- 过渡用 `Motion.morph` 驱动 start/end/bottom/height 四个量，同一条动画；反向滚动必须完全可逆。
- 禁止用 `AnimatedContent`/`AnimatedVisibility` 做整体替换，必须是尺寸动画。

---

## 6. 编码红线

1. ❌ 复制粘贴组件（例如第二个“圆形图标按钮”、第二个“卡片”）。
2. ❌ 写死颜色/圆角/字号/动画时长；必须 `Tokens` / `Motion`。
3. ❌ 各屏幕自建计时器、自建 tab 栏、自建 push 转场。
4. ❌ 用 `Modifier.clickable` 直接做按钮反馈；统一 `CircleBtn/SquareBtn/PressableRow`。
5. ❌ 引入 §1.1 白名单外的新依赖（白名单内需先在 §1.1 登记）、`ExperimentalFoundationApi` 未加 `@OptIn`、`!!` 断言、`GlobalScope`。
6. ❌ 声称“已编译通过 / 已运行”——本机无 Android SDK，除非你实际执行了 `./gradlew assembleDebug` 并贴出输出。
7. ✅ 有图片/图标处必须有 `contentDescription` 或 `null`（装饰性），按钮可点区域 ≥ 44dp。
8. ✅ 底部区域必须消费 `WindowInsets.navigationBars`，防手势条遮挡。

---

## 7. 交接与验收

每个 owner 交付时附：改了哪些文件、公开 API 列表、与原型逐条对照的自检表（视觉/交互/动效各一行）、遗留问题。
验收门槛（organizer 汇总时逐条打勾）：
- [ ] 无重复实现（对照第 5 节清单全表扫描）
- [ ] 无写死视觉值
- [ ] 计时引擎单点、后台恢复用时间戳
- [ ] 合并动效正反向一致
- [ ] 五个 tab 全部可达，返回键 `BackHandler` 正确回退
- [ ] 换主题色后所有强调色/环/按钮联动

---

## 8. 本轮范围冻结（Scope Freeze，由 organizer 维护，subagent 不得自行扩大）

### 8.1 当前实现范围（主源码 52 个 Kotlin 文件 + 8 对字符串资源）

> 本表按现状登记；owner 仅为交接参考，具体所有权以各轮次任务划分说明为准。

| 路由 / 职责 | 文件 | owner |
|---|---|---|
| 入口 + 主题挂载 + attachBaseContext | `MainActivity.kt` | Foundation |
| 令牌 | `core/Tokens.kt` | Foundation |
| 状态门面：`AppState` + `AppViewModel` 组合 | `core/State.kt` | Foundation |
| 计时控制器：相位 / 剩余 / 启停 / 跳过 / 时间戳模型 / 快照 | `core/TimerController.kt` | Foundation |
| 任务仓库：任务列表 + 回收站 + 增删改查 + 迁移 | `core/TaskRepository.kt` | Foundation |
| 活动仓库：记录列表 + 区间聚合查询 + 迁移 | `core/ActivityRepository.kt` | Foundation |
| 设置仓库：休息时长 / 主题 / 语言 / 目标 / 周起始 / 提醒 / 图标 + Dashboard 编辑态 | `core/SettingsRepository.kt` | Foundation |
| 编解码接口 + 纯 Kotlin 兜底实现 | `core/Json.kt` | Foundation |
| 日志出口：JVM 单测吞掉 `android.util.Log` 桩异常，设备上照常打 warning | `core/Logger.kt` | Foundation |
| org.json 生产适配（仅设备运行） | `core/OrgJson.kt` | Foundation |
| 持久化后端：`Store` / `MemoryStore` / `FileStore`（原子写）/ `PrefsStore` | `core/Store.kt` | Foundation |
| 前台计时服务 + 常驻 / 到点通知；进程级状态持有者 | `TimerService.kt`、`AppHolder.kt` | Foundation |
| 路由与导航栈 | `core/Nav.kt` | Foundation |
| 语言包装 + 日期/星期/时长格式化 | `core/LocaleHelper.kt` | Foundation |
| 时钟封装（生产 `SystemClock`，测试 `FixedClock`） | `core/Clock.kt` | Foundation |
| 数据模型 / 区间聚合兜底 | `core/Data.kt` | Foundation |
| 启动图标切换 | `core/LauncherIcon.kt` | Foundation |
| 崩溃堆栈落盘 + 兜底对话框 | `core/CrashLog.kt` | Foundation |
| 服务决策（FGS 拒绝回退） | `core/ServiceDecision.kt` | Foundation |
| 玻璃熔断标志持久化仓库（降级开关读写，键名兼容旧版） | `core/PanicFlags.kt` | Foundation |
| 前台服务生命周期纯判定（FGS 兜底 / 相位通知策略，JVM 可测） | `core/ServicePolicy.kt` | Foundation |
| 通知构造纯模型（结构 / 标志位 / 剩余时间格式化，服务侧映射 NotificationCompat） | `core/NotifyBuilder.kt` | Foundation |
| `AppState` 生命周期所有者（ViewModelStore 托管，配置变更保活） | `AppStateViewModel.kt` | Foundation |
| 自绘图标 | `ui/common/Icons.kt`（必要时 + `ui/common/Glyphs.kt`） | Foundation |
| 原子组件 | `ui/common/Atoms.kt` | Foundation |
| 玻璃材质 / 兜底渲染 | `ui/common/Glass.kt` | Foundation |
| 提示条（业务态 hint） | `ui/common/Hint.kt` | Foundation |
| 按压 / 交互封装 | `ui/common/Interactions.kt` | Foundation |
| 内容层录制层预算收口（`rememberSafeBackdrop` / `innerBackdropBudget`） | `ui/common/SafeBackdrop.kt` | Foundation |
| 屏幕容器 + 转场 + 返回键 | `ui/shell/AppShell.kt` | Shell |
| 底部导航 + 计时胶囊 + 合并动效 | `ui/shell/BottomCluster.kt` | Shell |
| 全屏计时面板 | `ui/shell/TimerSheet.kt` | Shell |
| 外壳 / 状态桥接 | `ui/shell/UiBridge.kt` | Shell |
| 引导页 | `ui/screens/Onboarding.kt` | A |
| 仪表板 | `ui/screens/Dashboard.kt` | B |
| 任务总览 | `ui/screens/TasksOverview.kt` | C |
| 任务列表 5 子页 + SortSheet | `ui/screens/TaskListScreens.kt` | C |
| 任务详情 / 编辑页 | `ui/screens/TaskDetail.kt` | C |
| 任务编辑 / 到期 / 分配 / 时长 sheet | `ui/screens/TaskSheets.kt` | C |
| 搜索页 | `ui/screens/SearchScreen.kt` | C |
| 新建任务草稿 | `ui/screens/NewTask.kt` | C |
| 活动 | `ui/screens/ActivityScreen.kt` + `ui/screens/ActivityParts.kt` | D |
| 添加活动全屏页（类型菜单 / 起止滚轮 / 放弃更改浮层） | `ui/screens/AddActivity.kt` | D |
| 添加活动 / 分享活动 / 年度概览 | `ui/screens/ActivityExtras.kt` + `ui/screens/parts/ActivityExtrasParts.kt` | D |
| 添加活动表单拆分 | `ui/screens/parts/AddActivityParts.kt` | D |
| 设置（含语言三选一） | `ui/screens/SettingsScreen.kt` + `ui/screens/parts/SettingsParts.kt` | E |
| 任务 sheet 拆分 | `ui/screens/parts/TaskSheetsParts.kt` | C |

字符串资源 8 对（`values/` 与 `values-en/` 同名同键，见 §9.2）：`strings.xml`（app_name / 崩溃对话框 / 日期占位）、`strings_common.xml`（Foundation+Shell，前缀 `common_/nav_/timer_`）、`strings_hint.xml`（业务态提示，前缀 `hint_`）、`strings_onb`（A）、`strings_dash`（B）、`strings_tasks`（C）、`strings_act`（D）、`strings_set`（E）。

### 8.2 已接线功能与未绑定项（现状）

R19 审计时核对：原型中下列条目**已在生产接线**，对应路由、容器与源文件如下（与 `core/Nav.kt`、`ui/shell/AppShell.kt` 现状一致）：

| 功能 | 路由 | 容器 / 源文件 |
|---|---|---|
| 任务详情 / 编辑页 | `Route.Detail(taskId, isNew)` | `TaskDetail.kt`；新建草稿走同一路由 |
| 搜索页 | `Route.Search` | `SearchScreen.kt` |
| 任务编辑 / 到期 / 分配 / 时长 sheet | — | `TaskSheets.kt`、`parts/TaskSheetsParts.kt` |
| 添加活动弹层 | `Route.ActivityAdd`（弹层态 `ActSheet.ADD`） | `ActivityExtras.kt`、`parts/AddActivityParts.kt` |
| 分享活动弹层 | `Route.ActivityShare`（弹层态 `ActSheet.SHARE`） | `ActivityExtras.kt`、`parts/ActivityExtrasParts.kt` |
| 2026 年度概览 | `Route.YearOverview` | `ActivityExtras.kt`（`YearOverviewScreen`） |

仍未绑定跳转 / 占位状态：设置页除「语言」与首项目标 / 周起始行之外的分组行（账户、订阅、隐私、无障碍、关于等原型占位项）；其余原型子页（设置各子页）尚未落地，开工前先在本表登记再实现。

处理约定：
- `Route.Detail` 已在 `AppShell` 注册渲染（`TaskDetail`），不再是保留未用路由。
- 上述条目如后续调整完成度，须同步回填本表与 `docs/README.md §4`。

### 8.3 px → dp 换算基准（全项目唯一口径）
原型 `.phone` 视口为 **390 × 844**，所有 CSS `px` 数值按 **1px = 1dp** 直接取值（`390dp` 屏宽基准）。
字体 `px`→`sp` 同值直取。`rem`/百分比一律按 390 宽换算后写进 `Tokens.kt`，屏幕文件里不得出现裸数值。

---

## 9. 国际化（中英双语）· 强制

### 9.1 唯一做法
所有面向用户的文案（含按钮、标题、空态、提示、`contentDescription`、对话框文案）**必须**走 Android 字符串资源，Kotlin 代码里**禁止**出现任何中英文字面量（注释除外）。
> 唯一例外：`core/LocaleHelper.kt` 内的日期时间 pattern（如 `"M月d日"`、`"MMM d"`、`"HH:mm"`）允许以字面量出现，因为它们是格式串而非用户文案，且全项目只此一处。
- `res/values/*.xml` = 中文（默认）
- `res/values-en/*.xml` = 英文
- 取词只用 `stringResource(R.string.xxx)` / `pluralStringResource(...)`，组装句子用带占位符的资源，**不许** `"$count 个"` 这类拼接。

### 9.2 资源文件按 owner 拆分（防并行写冲突）
每人只准编辑自己这一对文件，键名统一前缀，避免同名覆盖：

| owner | 中文文件 | 英文文件 | 键前缀 |
|---|---|---|---|
| Foundation/Shell | `values/strings_common.xml` | `values-en/strings_common.xml` | `common_` `nav_` `timer_` |
| A 引导 | `strings_onb.xml` | `strings_onb.xml` | `onb_` |
| B 仪表板 | `strings_dash.xml` | 同名 | `dash_` |
| C 任务 | `strings_tasks.xml` | 同名 | `tasks_` |
| D 活动 | `strings_act.xml` | 同名 | `act_` |
| E 设置 | `strings_set.xml` | 同名 | `set_` |
| Foundation | `strings.xml` | 同名 | `app_name` / `crash_` / 日期占位 |
| Foundation | `strings_hint.xml` | 同名 | `hint_` |

（`values/` 与 `values-en/` 下文件名必须一一对应；两侧键集合必须完全相同，缺一个视为未完成。）

### 9.3 动态文案
- 数量：`<plurals name="tasks_focus_sessions"><item quantity="other">%1$d 个 Focus 时段</item></plurals>`，英文侧注意单复数；读取用 `pluralStringResource(R.plurals.x, n, n)`。
- 日期/星期/月份：一律 `SimpleDateFormat(pattern, Locale.getDefault())` 或 `DateFormat.getDateInstance()`，**禁止**在代码或资源里硬编码“星期日 / 星期日”“12月13日”这类拼接；中文用 `M月d日`、英文用 `MMM d` 由 pattern 资源或 `Locale` 分支集中在一处工具里（`core/LocaleHelper.kt`），屏幕文件不得自行拼日期。
- 时长：`%1$d 分钟` / `%1$d min` 走资源，不拼字符串。

### 9.4 运行时切换语言
- 状态：`AppState.lang: Lang`（`SYSTEM / ZH / EN`），持久化键 `lang`。
- 落点：`core/LocaleHelper.kt`（本轮新增，归 Foundation，须补进 §8.1 文件表）提供 `fun wrap(base: Context, lang: Lang): Context`，内部用 `Configuration.setLocale` + `createConfigurationContext`。
- 生效：`MainActivity.attachBaseContext(LocaleHelper.wrap(baseContext, lang))`；设置页「语言」行提供 跟随系统 / 中文 / English 三选一，切换后 `activity.recreate()`。
- **禁止**用 `CompositionLocalProvider(LocalConfiguration …)` 之类在 Compose 树里硬改 locale 的偏门写法。

### 9.5 英文排版约束（390dp 基准必须不截断）
- 文案容器一律 `weight(1f)` + `maxLines(2)` + `TextOverflow.Ellipsis`，**不得**给文字固定宽度；图标、胶囊除外。
- 不允许为塞英文而缩小字号；标题、按钮允许换行，最小可点高度仍 ≥44dp。
- 英文字距按 `-0.2sp`，中文 `0`；在 `Tokens.Type` 内按 `Lang` 取两套 letterSpacing，屏幕里不得写 `letterSpacing`。
- 底栏三个 tab 在英文下（Dashboard / Tasks / Activity）必须完整显示，必要时图标与文字间距从 4dp 收到 2dp，**不得**改字号。

### 9.6 验收
- [ ] `grep -rn "[一-龥]" app/src/main/java --include=*.kt` 的结果只出现在注释里
- [ ] `values/` 与 `values-en/` 每个模块文件的键集合一致（可用脚本 diff）
- [ ] 中/英各过一遍：引导、仪表板、任务总览、任务子页、活动、设置、计时面板、底栏收起态，无截断、无中英混排、无空文案
- [ ] 切换语言后立即整体刷新（含底栏、胶囊副标题、日期、星期）

---

## 10. 跨文件职责归属（防重复实现的第二道闸）

下面这些事**只能由一个人做**，其他人调用即可：

| 事项 | 唯一归属 | 其他人怎么做 |
|---|---|---|
| 滚动状态 `ScrollState` | `AppShell` 持有（每个路由一份） | 屏幕根节点只写 `Column(mod = mod)`，**不得**自己 `verticalScroll(...)`；`mod` 里已经带了滚动 |
| 屏幕内边距 | 各屏幕自己 | 有底栏的屏用 `Tok.screenPadTop/H/Bottom`；`Onboarding`、`Settings` 用 `Tok.screenPadBottomNoNav` |
| tab 入场动画 / push 转场 | `AppShell` | 屏幕不得自己写 `AnimatedVisibility` / `animateFloatAsState` 做整屏转场 |
| 底栏、计时胶囊、合并动效、滚动阈值 56 | `BottomCluster` | 任何屏幕不得自绘底栏或读滚动量做底栏动画 |
| 返回键 | `AppShell` 的 `BackHandler` | 屏幕不得各自注册 `BackHandler` |
| 计时驱动 | `AppState.TimerDriver()`（`MainActivity` 挂载一次） | 屏幕/外壳只读 `st.timer*` |
| 日期/星期/时长/时间格式 | `LocaleHelper` | 屏幕只调用，不拼字符串 |
| 文字字距 | `Tokens.Type.letterSpacing(lang)` | 屏幕不写 `letterSpacing` |

补充约定：
1. **不实现原型里的假状态栏**（`.statusbar` 的时间/信号/电量是设计稿示意），Android 用真实系统状态栏；顶部安全区由 `AppShell` 处理，屏幕的 58dp 顶距已经涵盖。
2. **不实现原型里的手机外壳与侧键**（`.phone` 圆角边框、音量键、Home 指示条），那是原型展示容器。
3. 上述两条要写进 `docs/README.md` 的「与原型差异清单」。
4. 屏幕可点区域最小 44dp；装饰性图片/图标 `contentDescription = null`，功能图标必须给 `stringResource` 的文案。
5. 空态、占位标题（如任务无标题）走资源键，不得写字面量。

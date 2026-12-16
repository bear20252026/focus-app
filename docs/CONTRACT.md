# FocusApp 基础层接口契约（Foundation）

> **接口已冻结 v1，屏幕层只准调用、不准改动。**
> 本文件是 Shell 与 5 个屏幕 owner 的唯一接口依据。签名、令牌、键名一旦发布，后续并行任务不得增删参数、改默认值或另造一份实现。
> 基准原型：`focus-app.html`（390×844，1px=1dp，px→sp 同值）。规范：`docs/DEV_SPEC.md`。

---

## 0. 交付文件清单（绝对路径）

| 文件 | 归属 |
|---|---|
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/MainActivity.kt` | Foundation |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/core/Tokens.kt` | Foundation |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/core/State.kt` | Foundation |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/core/Nav.kt` | Foundation |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/core/LocaleHelper.kt` | Foundation |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/common/Icons.kt` | Foundation |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/common/Glyphs.kt` | Foundation（图标数据与渲染器） |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/common/Atoms.kt` | Foundation |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/res/values/strings_common.xml` | Foundation（中文默认） |
| `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/res/values-en/strings_common.xml` | Foundation（英文） |

未登记文件一律不得新建；脚手架（gradle / manifest / res/values 既有文件）只读。

---

## 1. 包与可见性

- 包根：`com.focus.app`。
- 基础层组件除令牌对象外一律 `internal`；屏幕与外壳同模块可调用。
- 屏幕 composable 固定签名：`fun XxxScreen(st: AppState, mod: Modifier = Modifier)`，不得自行加状态参数。
- 依赖清单未新增任何第三方库；图标全部 Canvas 自绘，不使用 material-icons-extended。

## 2. 导航与路由（`core/Nav.kt`）

```kotlin
package com.focus.app.core

enum class TaskKind { ALL, TODAY, DUE, DONE, DELETED }

sealed interface Route {
    data object Onboarding : Route
    data object Dashboard : Route
    data object Tasks : Route
    data object Activity : Route
    data class TaskList(val kind: TaskKind) : Route
    data class Detail(val taskId: String) : Route
    data object Settings : Route
}

enum class Tab { DASHBOARD, TASKS, ACTIVITY }

fun Route.isTab(): Boolean
fun Route.tab(): Tab?
fun backTarget(prev: Route?, current: Route): Route
fun backPrev(target: Route): Route?
```

- `TaskList` 对应原型 `t-all / t-today / t-due / t-done / t-del`。
- `Route.Detail` 保留定义，本轮 **AppShell 不渲染**，不要注册跳转。
- 后退语义对齐原型 `goBack`：目标 = `prevRoute ?: Tasks`；目标为 `TaskList` 时 prev 收束回 `Tasks`。
- 三个 tab：`Dashboard / Tasks / Activity`；`TaskList` 归到 `Tasks` tab。

## 3. 令牌（`core/Tokens.kt`）

### 3.1 Palette

```kotlin
data class Palette(
    val accent: Color,
    val accentDark: Color,
    val accentMid: Color,
    val accentRing: Color,
    val accentLight: Color,
    val onAccent: Color,
    val accentShadow: Color,
) {
    companion object {
        val HEXES: List<String>
        val THEMES: List<Palette>
        fun of(hex: String): Palette
    }
}
```

- 推导算法照原型 `hex2rgb / mixHex / applyTheme`：
  - `accentDark = mix(accent, #000000, 0.18)`
  - `accentMid = mix(accent, #FFFFFF, 0.72)`
  - `accentRing = mix(accent, #FFFFFF, 0.80)`
  - `accentLight = mix(accent, #FFFFFF, 0.90)`
  - `onAccent = lum(accent) > 0.62 ? #141414 : #FFFFFF`，`lum = (0.299r+0.587g+0.114b)/255`
  - `accentShadow = accent @ 0.35 alpha`（FAB / 主按钮投影用）
- **12 色顺序固定**（`Palette.HEXES` / `Palette.THEMES` 下标一致）：

| # | hex | # | hex |
|---|---|---|---|
| 1 | `#5AA9F0` | 7 | `#F0C13C` |
| 2 | `#8A12E8` | 8 | `#6FBF5A` |
| 3 | `#C21FDC` | 9 | `#0A0A0A`（深色，onAccent 自动翻白） |
| 4 | `#E0245E` | 10 | `#7FB8EF` |
| 5 | `#EC6A5E` | 11 | `#7C6BF5` |
| 6 | `#F08A2C` | 12 | `#EF5A9C` |

- 任何强调色必须走 `LocalPalette.current`；屏幕**不得**自行 mix / lum 算色。

### 3.2 取色入口

```kotlin
val LocalPalette: StaticCompositionLocal<Palette>
```

### 3.3 `object Tok` 全部常量

颜色（`Color`）：

| 名 | 值 | 名 | 值 |
|---|---|---|---|
| `bg` | `#F6F7F9` | `chipBg` | `#F1F3F6` |
| `card` | `#FFFFFF` | `danger` | `#E5484D` |
| `ink` | `#111214` | `navCircle` | `#FFFFFF` |
| `sub` | `#8A8F98` | `iconCheck` | `#ADADAD` |
| `line` | `#F0F2F4` | `trashFill` | `#EE7B7B` |
| `stroke` | `#EDEFF2` | `chev` | `#C3C7CD` |
| `cardToday` | `#F0CB70` | `cardDue` | `#CC6BE9` |
| `cardAll` | `#EBAB72` | `cardDone` | `#ADADAD` |
| `faint` | `#B4B9C0` | `faintStrong` | `#A9AEB6` |
| `muted` | `#C4C8CE` | `panel` | `#F3F4F6` |
| `panelDeep` | `#F0F1F4` | `up` | `#3FBF6A` |
| `hair` | `#E6E8EC` | | |

尺寸（`Dp`）：

| 名 | 值(dp) | 名 | 值(dp) |
|---|---|---|---|
| `screenPadTop` | 58 | `capCompactStart` | 86 |
| `screenPadH` | 18 | `capCompactEnd` | 92 |
| `screenPadBottom` | 196 | `capCompactBottom` | 14 |
| `screenPadBottomNoNav` | 40 | `capCompactHeight` | 64 |
| `cardRadius` | 26 | `navBottom` | 14 |
| `sheetRadius` | 30 | `navHeight` | 64 |
| `sqBtnRadius` | 16 | `navItemIcon` | 22 |
| `btnSize` | 46 | `navItemLabel` | 11（sp） |
| `capExpandedStart` | 14 | `navItemGap` | 4 |
| `capExpandedEnd` | 14 | `navItemGapEn` | 2 |
| `capExpandedBottom` | 88 | `taskCardHeight` | 98 |
| `capExpandedHeight` | 72 | `taskGap` | 8 |
| `capCompactStart`/`End` 见上 | — | `taskCardRadius` | 26 |

字号（`TextUnit/sp`）：`h1=40`、`h2=22`、`cardTitle=19`、`body=15`、`sub=14`、`capsuleTime=20`。
字重：`w800 / w700 / w600 / w500 / w400`。

### 3.4 排版辅助 `object Type`

```kotlin
fun Type.letterSpacing(lang: Lang): TextUnit   // EN: -0.2sp；ZH: 0.sp
```

屏幕**禁止**自写 `letterSpacing`；字距一律取 `Type.letterSpacing(st.lang)`。

### 3.5 动效 `object Motion`

| 名 | 值 |
|---|---|
| `morph` | `CubicBezierEasing(0.16f, 1f, 0.3f, 1f)`，`morphMs=420` |
| `sheetIn` | `CubicBezierEasing(0.16f, 1.02f, 0.28f, 1f)`，`sheetInMs=480` |
| `tabIn` | `EaseOut`，`tabInMs=220` |
| `pressScale` | `0.96f`，`pressMs=120` |
| `mergeThreshold` | `56.dp`（滚动量超过后底栏合并） |

tab 入场约定：`alpha 0.35→1 + translateY 8dp→0`，220ms；不得用纯淡入淡出替代。

### 3.6 主题挂载

```kotlin
@Composable
fun FocusTheme(palette: Palette, content: @Composable () -> Unit)
```

提供 `LocalPalette` + MaterialTheme 包装 + 页面底色；`MainActivity` 已挂载一次，屏幕不要再包第二层。

## 4. 状态容器（`core/State.kt`）

### 4.1 数据模型

```kotlin
data class Task(
    val id: String, val title: String, val note: String = "",
    val due: String? = null, val segments: Int = 0,
    val minutes: Int = 25, val done: Boolean = false,
)
data class Record(val taskId: String, val startMin: Int, val endMin: Int, val sec: Int)
data class DeletedTask(val id: String, val title: String, val whenLabel: String)
data class Stats(val sessions: Int, val focusMinutes: Int, val focusSec: Int)
enum class SortMode { MANUAL, EARLIEST, LATEST, NAME }
```

### 4.2 `AppState` 成员一览

构造：`AppState(context: Context)`。屏幕只接收现成实例，不要自行 `remember { AppState(...) }`。

| 成员 | 类型 | 读/写 | 语义 |
|---|---|---|---|
| `themeIndex` | `Int` | 只读 | 当前主题色下标，0..11 |
| `palette` | `Palette` | 只读 | 当前推导色板，取色入口 |
| `setTheme(i: Int)` | 方法 | 写 | 切换主题并持久化（键 `theme`） |
| `lang` | `Lang` | 只读 | 当前语言 |
| `setLang(l: Lang)` | 方法 | 写 | 写语言并持久化（键 `lang`）；**刷新由调用方 `activity.recreate()` 完成** |
| `tasks` | `SnapshotStateList<Task>` | 读写 | 全部任务 |
| `records` | `SnapshotStateList<Record>` | 读写 | 专注记录 |
| `deleted` | `SnapshotStateList<DeletedTask>` | 读写 | 回收站条目 |
| `week` | `SnapshotStateList<Int>` | 读写 | 近 7 天时段数，下标 0=今天 |
| `goal` | `Int` | 只读 | 每日目标，固定 3 |
| `stats` | `Stats` | 只读 | 汇总：sessions / focusMinutes / focusSec |
| `count(kind: TaskKind)` | `Int` | 只读 | 按分类派生计数（ALL/TODAY/DUE/DONE/DELETED） |
| `taskById(id: String)` | `Task?` | 只读 | 按 id 查任务 |
| `addTask(t: Task)` | 方法 | 写 | 头部插入并持久化 |
| `toggleTaskDone(id: String)` | 方法 | 写 | 勾选完成态翻转并持久化 |
| `softDeleteTask(id: String)` | 方法 | 写 | 移入回收站并持久化 |
| `clearDeleted()` | 方法 | 写 | 清空回收站 |
| `timerMode` | `String` | 只读 | `focus` / `break` |
| `timerRunning` | `Boolean` | 只读 | 是否运行中 |
| `timerTotalSec` | `Int` | 只读 | 当前时段总秒数 |
| `timerLeftSec` | `Int` | 只读 | 剩余秒数（时间戳重算） |
| `timerTaskId` | `String` | 只读 | 关联任务 id |
| `timerOpen` | `Boolean` | 只读 | 全屏计时面板是否打开 |
| `timerPhase` | `Int` | 只读 | 当前时段下标 0..3 |
| `phaseKind(index: Int)` | `String` | 只读 | 下标对应 kind（focus/break/short/long） |
| `openTimer()` / `closeTimer()` | 方法 | 写 | 打开 / 关闭计时面板 |
| `toggleTimer()` | 方法 | 写 | 播放 / 暂停；暂停时按时间戳冻结剩余 |
| `toggleMode()` | 方法 | 写 | focus ↔ break 切换，复位剩余，暂停运行 |
| `setPhase(i: Int)` | 方法 | 写 | 切到指定时段并复位（prev/next 用） |
| `addMinutes(min: Int)` | 方法 | 写 | 延长 N 分钟（total 与 left 同步） |
| `TimerDriver()` | `@Composable` | — | **唯一**计时驱动，`MainActivity` 挂载一次；屏幕/外壳不得另建循环 |
| `route` | `Route` | 只读 | 当前路由 |
| `prevRoute` | `Route?` | 只读 | 上一路由 |
| `push(r: Route)` | 方法 | 写 | 压栈导航（记录 prev） |
| `setTab(r: Route)` | 方法 | 写 | tab 切换，清空 prev |
| `pop()` | 方法 | 写 | 后退，语义对齐 `backTarget/backPrev` |
| `sortFor(kind: TaskKind)` | `SortMode` | 只读 | 该分类当前排序方式 |
| `setSort(kind: TaskKind, mode: SortMode)` | 方法 | 写 | 保存排序方式 |
| `onboardStep` | `Int` | 只读 | 引导页步骤 0..2 |
| `setOnboardStep(i: Int)` | 方法 | 写 | 设置引导步骤 |
| `markOnboarded()` | 方法 | 写 | 引导完成后置 true 并持久化（键 `onboarded`）；构造时若已完成则初始路由 `Dashboard`，否则 `Onboarding` |
| `appIcon` | `Int` | 只读 | 所选应用图标下标 |
| `setAppIcon(i: Int)` | 方法 | 写 | 设置应用图标下标 |

### 4.3 计时引擎约束（验收硬指标）

- 全工程仅 **一处** `delay`：`TimerDriver` 内 `delay(200)`；禁止 `delay(1000)` 递减。
- 剩余按「开始时间戳 + 总时长」重算，不得在组件内逐秒自减。
- 单轮结束：focus 记一条 `Record`、`week[0]+1`；随后进入下一阶段，自动暂停。
- 持久化键：`theme` / `tasks` / `timerLeft` / `lang` / `onboarded`；`tasks` 手写分隔符序列化，**禁止 JSON 库**，禁止 `GlobalScope`。

## 5. 语言与格式化（`core/LocaleHelper.kt`）

```kotlin
package com.focus.app.core

enum class Lang { SYSTEM, ZH, EN }

fun Lang.toLocale(): Locale
fun wrap(base: Context, lang: Lang): Context
fun readSavedLang(ctx: Context): Lang

fun dayName(ctx: Context, date: Date): String
fun monthDay(ctx: Context, date: Date): String
fun yearMonthDay(ctx: Context, date: Date): String
fun durationMin(ctx: Context, minutes: Int): String
fun clock(sec: Int): String            // mm:ss，与语言无关
fun hourLabel(hour: Int): String       // HH:00，时间线刻度，与语言无关
fun isoDate(date: Date): String        // yyyy-MM-dd，排序用
```

- 所有 `SimpleDateFormat` / pattern 只出现在本文件；屏幕禁止自拼日期或「分钟」。
- `wrap` 内部 `Configuration.setLocale` + `createConfigurationContext`；不引 appcompat，不在 Compose 树内改 locale。
- `readSavedLang` 独立可读（`attachBaseContext` 时机拿不到 AppState）。
- 切换语言：`setLang(l)` 后由设置页调用 `activity.recreate()`；基础层只保证资源随包装 Context 重新加载。

## 6. 图标（`ui/common/Icons.kt` + `ui/common/Glyphs.kt`）

### 6.1 调用签名

```kotlin
@Composable
internal fun Ico.Xxx(size: Dp = <原型基准dp>, tint: Color = LocalContentColor.current, desc: String? = null)
```

- 45 个图标全部 Canvas 自绘，零第三方依赖；`tint` 必可传；`desc` 为无障碍标签，`null` 表示装饰性图标。
- path 数据存 `Glyphs.parts: Map<String, List<Part>>`；`Part` 两种：
  - `Fill(d: String, alpha: Float = 1f, color: Color? = null)`
  - `Stroke(d: String, w: Float = 2f, alpha: Float = 1f, cap = Round, join = Round, color: Color? = null)`
- 原型 `<rect>/<circle>` 已转等价 path（`rrect/circ` 辅助函数）；`opacity` 映射为 `alpha`；基准尺寸照原型 `<svg width/height>`。

### 6.2 图标清单（Kotlin 名 ← 原型 `const I` 键 ← 基准尺寸）

| Kotlin | 原型键 | dp | Kotlin | 原型键 | dp |
|---|---|---|---|---|---|
| `User` | `user` | 22 | `Clock` | `clock` | 18 |
| `Grid` | `grid` | 22 | `Book` | `book` | 32 |
| `Bars` | `bars` | 18 | `Hourglass` | `hourglass` | 18 |
| `Lamp` | `lamp` | 26 | `Bell` | `bell` | 18 |
| `Coffee` | `coffee` | 24 | `Speaker` | `speaker` | 18 |
| `Calendar` | `calendar` | 22 | `Sun` | `sun` | 18 |
| `Share` | `share` | 22 | `Realtime` | `realtime` | 18 |
| `Plus` | `plus` | 26 | `Alarm` | `alarm` | 18 |
| `Dots` | `dots` | 22 | `Lock` | `lock` | 18 |
| `Tray` | `tray` | 26 | `Access` | `access` | 18 |
| `CalDots` | `caldots` | 26 | `Heart` | `heart` | 18 |
| `CheckCircle` | `checkcircle` | 26 | `Star` | `star` | 18 |
| `Check` | `check` | 24 | `Cloud` | `cloud` | 18 |
| `Trash` | `trash` | 22 | `Bulb` | `bulb` | 18 |
| `TrashFill` | `trashfill` | 24 | `Inbox` | `inbox` | 58 |
| `Prev` | `chevL` | 20 | `Play` | `play` | 22 |
| `Next` | `chev` | 18 | `Pause` | `pause` | 20 |
| `Search` | `search` | 26 | `X` | `x` | 20 |
| `XCircle` | `xcircle` | 20 | `Home` | `home` | 24 |
| `Tasks` | `tasks` | 24 | `Sort` | `sort` | 22 |
| `Pie` | `pie` | 18 | `Mic` | `mic` | 18 |
| `SkipPrev` | `skipPrev` | 20 | `SkipNext` | `skipNext` | 18 |
| `HourglassPlus` | `hourglassPlus` | 20 | | | |

注：装饰性图标须给 `contentDescription = null`。

## 7. 原子组件（`ui/common/Atoms.kt`）

| 组件 | 完整签名 |
|---|---|
| `Card` | `@Composable fun Card(mod: Modifier = Modifier, radius: Dp = Tok.cardRadius, pad: PaddingValues = PaddingValues(18.dp), content: @Composable ColumnScope.() -> Unit)` |
| `CircleBtn` | `@Composable fun CircleBtn(onClick: () -> Unit, mod: Modifier = Modifier, size: Dp = Tok.btnSize, desc: String? = null, content: @Composable BoxScope.() -> Unit)` |
| `SquareBtn` | 同 `CircleBtn`（含 `desc`），圆角 `Tok.sqBtnRadius`(16) |
| `Pill` | `@Composable fun Pill(mod: Modifier = Modifier, bg: Color = Color.White, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit)` |
| `SectionHead` | `@Composable fun SectionHead(icon: (@Composable () -> Unit)? = null, title: String, trailing: (@Composable () -> Unit)? = null)` |
| `Chevron` | `@Composable fun Chevron(color: Color = Tok.chev, size: Dp = 16.dp)` |
| `PressableRow` | `@Composable fun PressableRow(onClick: () -> Unit, mod: Modifier = Modifier, desc: String? = null, content: @Composable RowScope.() -> Unit)` |

- `CircleBtn/SquareBtn`：白底、1dp `stroke` 边框、按压缩放到 `Motion.pressScale`(0.96)；`desc` 经 `semantics.contentDescription` 挂无障碍标签。
- `Pill`：`onClick` 非空时挂统一按压反馈（0.96）；为 null 时纯展示胶囊。
- `PressableRow`：统一按压反馈（1.0→0.98 + `chipBg` 微底色）；`desc` 挂无障碍标签；**禁止**各屏自己写 `clickable` 反馈。
- `SectionHead`：图标槽由调用方传入（如 `icon = { Ico.Bars(tint = LocalPalette.current.accent) }`）+ 19sp/700 标题 + 可选尾部；下边框 1px `line`。
- 按钮可点区域 ≥44dp；`Chevron` 取原型 `chev` 路径。

## 8. 字符串资源（`strings_common.xml`，中英同键）

### 8.1 键表（`values/` 与 `values-en/` 键集合必须完全一致）

| key | 中文 | English |
|---|---|---|
| `nav_dashboard` | 仪表板 | Dashboard |
| `nav_tasks` | 任务 | Tasks |
| `nav_activity` | 活动 | Activity |
| `timer_focus` | 专注 | Focus |
| `timer_break` | 休息 | Break |
| `timer_play` | 播放 | Play |
| `timer_pause` | 暂停 | Pause |
| `timer_expand` | 展开 | Expand |
| `timer_more` | 更多 | More |
| `timer_title` | 计时器 | Timer |
| `timer_sub_next` | 下一时段：%1$s | Next: %1$s |
| `timer_phase_focus` | Focus | Focus |
| `timer_phase_break` | 休息 | Break |
| `timer_phase_short` | 短暂休息 | Short Break |
| `timer_phase_long` | 长时间休息 | Long Break |
| `timer_prev` | 上一时段 | Previous |
| `timer_next` | 下一时段 | Next |
| `timer_extend` | 延长 %1$d 分钟 | Add %1$d min |
| `timer_custom` | 自定义 | Custom |
| `timer_close` | 关闭 | Close |
| `common_minutes` | %1$d 分钟 | %1$d min |
| `common_segment` | 时段 | Segment |
| `common_back` | 返回 | Back |
| `common_close` | 关闭 | Close |
| `common_sort` | 排序 | Sort |
| `common_all` | 全部 | All |
| `common_today` | 今日 | Today |
| `common_due_soon` | 即将到期 | Due soon |
| `common_done` | 已完成 | Done |
| `common_deleted` | 已删除 | Deleted |
| `common_duration` | 时长 | Duration |
| `common_settings` | 设置 | Settings |
| `common_task` | 任务 | Task |
| `common_activity` | 活动 | Activity |
| `common_dashboard` | 仪表板 | Dashboard |
| `common_search` | 搜索 | Search |
| `common_share` | 分享 | Share |
| `common_add` | 添加 | Add |
| `common_delete` | 删除 | Delete |
| `common_empty` | 无任务 | No tasks |

- 取词：`stringResource(R.string.xxx)`；数量用 `pluralStringResource`（本轮 common 无 plurals，其余 owner 自建）。
- 带占位符的句子用资源组装，禁止 `"$count 个"` 式拼接。
- 其余模块键前缀：`onb_ / dash_ / tasks_ / act_ / set_`，各自 owner 维护自己那一对文件。

### 8.2 EN 术语表（统一译法，不得另创）

| 中文 | English | 中文 | English |
|---|---|---|---|
| 专注 | Focus | 活动 | Activity |
| 休息 | Break | 设置 | Settings |
| 任务 | Task | 即将到期 | Due soon |
| 时段 | Segment | 已删除 | Deleted |
| 仪表板 | Dashboard | 时长 | Duration |
| 排序 | Sort | | |

### 8.3 英文排版约定（390dp 不截断）

- 文字容器：`weight(1f)` + `maxLines(2)` + `TextOverflow.Ellipsis`；**禁**固定宽、禁缩字号塞英文。
- 标题/按钮允许换行；最小可点高度仍 ≥44dp。
- 底栏英文（Dashboard / Tasks / Activity）必须完整显示；图标-文字间距英文用 `Tok.navItemGapEn`(2dp)，中文 `navItemGap`(4dp)，不改字号。

## 9. 屏幕层一分钟上手约定

1. **取状态**：screen 入参 `st: AppState`；读 `st.tasks / st.records / st.stats / st.count(kind) / st.week` 等，不要复制一份本地业务状态。
2. **取色**：强调色 `LocalPalette.current.accent` 等；中性色 `Tok.*`；禁止在屏幕里写 `Color(0xFF…)`。
3. **取文案**：一律 `stringResource(R.string.*)`；日期/时长走 `LocaleHelper`；Kotlin 内不得出现面向用户的中英文字面量。
4. **点击反馈**：按钮用 `CircleBtn / SquareBtn / Pill`，行用 `PressableRow`；无障碍标签走各组件的 `desc` 参数；禁止裸 `Modifier.clickable` 自写按压效果。
5. **图标**：只用 `Ico.Xxx(...)`；需要传色就给 `tint`，标签给 `desc`（装饰性图标传 `null`）。
6. **导航**：前进 `st.push(Route…)`，tab `st.setTab(...)`，后退 `st.pop()`；不要自建转场。
7. **计时**：只读 `st.timer*`；播放/暂停/切模式/延长调对应方法；不要另起协程或 `delay` 循环。
8. **禁止事项**：新依赖、`GlobalScope`、`!!`、重复实现已有组件、屏幕内建业务状态、在 Compose 树内硬改 locale。

## 10. 自检对照（基础层 → 原型）

| 类别 | 对照结论 |
|---|---|
| 视觉令牌 | 12 色 `Palette.of` 全量推导；任务卡四色入 `Tok`；页面/胶囊/导航/网格尺寸、字号、字重、字距全部入 `Tokens`；`grep Color(0xFF` 仅命中 `Tokens.kt`。 |
| 状态 | `AppState` 单点；模型与 §4 一致；分类计数/汇总/周数据派生；导航 `push/setTab/pop` 对齐原型 `navigate/goBack`；排序枚举化；持久化键 `theme/tasks/timerLeft/lang/onboarded`。 |
| 动效 | `Motion` 三曲线 + press 缩放/时长；tab 入场 alpha+translateY 220ms；合并阈值 56dp；计时仅一处 `delay(200)` 时间戳重算。 |

## 11. 遗留问题与风险

1. **未编译**：本机无 Android SDK / gradle / kotlinc，以上仅静态自检（签名一致、import 齐全、无未定义引用、跨文件 API 对齐、无 `!!`）；不得视为编译通过。
2. **种子数据**：原型种子任务标题为中文，为遵守「Kotlin 禁字面量」未写入标题；首任务 `due` 为今天。空标题占位文案由 C 在自己的 `strings_tasks.xml` 提供键 `tasks_untitled`，Foundation 不提供该键。
3. **记录时间**：一轮结束的 `startMin/endMin` 取当前时钟推导；原型写死 719/721。
4. **排序文案**：状态层只存 `SortMode` 枚举；选项文案与顺序由 C 屏幕按 `tasks_*` 资源提供。
5. **驱动挂载**：`TimerDriver()` 由 `MainActivity` 挂载；`AppShell`/屏幕不得重复挂载，避免多循环驱动。
6. **下一轮范围**：Detail/搜索/各弹层/年度概览按 §8.2 不实现；`Route.Detail` 仅保留类型定义。
7. **进度环配色（有意偏离原型）**：原型活动页进度环写死暖橙（弧 `#F5A83C` / 轨道 `#FBE7CE` / 内圈 `#FDF8F1`）；为满足「换 12 色主题后环联动」，统一改为弧 `accent`、轨道 `accentLight`、内圈 `Tok.card`，不再保留固定橙。

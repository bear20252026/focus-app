# 可读性拆分证据：4 个超长 Composable 文件机械拆分

日期：2026-12-15　基线提交：4974ad8　范围：`ui/screens/` 下 4 个文件 + 新建 `ui/screens/parts/`。

## 1. 等价性原则（本轮遵守）

- 仅搬迁边界清晰的子 Composable；**没有改动任何函数体逻辑**，未合并 / 重排可组合调用顺序，未改 Modifier 链顺序，未改 `key(...)`，未给搬迁函数新增默认参数。
- 参数一律显式传递；未引入全局变量 / 单例 / CompositionLocal。
- `remember` / `rememberSaveable` / `rememberLazyListState` / `rememberHaptics` / `LaunchedEffect` 的作用域层级保持原样：留在各自原函数体内，既未上提到调用方，也未下移。
- 可见性：搬迁后仍被原文件调用的叶子组件由 `private` 改为 `internal`（同模块可见）；仅在 parts 文件内部互调的保持 `private`。未改为 public。
- parts 文件目录为 `ui/screens/parts/`，但包名仍声明为 `com.focus.app.ui.screens`（与既有 `ActivityParts.kt` 惯例一致），因此其他文件（AppShell / UiBridge / TaskDetail / SearchScreen / 测试）的 import 无需改动。

## 2. 行数与搬迁清单

| 源文件 | 原行数 | 新行数 | 搬走的 @Composable（parts 文件） | remember 作用域 |
|---|---:|---:|---|---|
| `ActivityExtras.kt` | 744 | 518 | `parts/ActivityExtrasParts.kt`（275 行）<br>• internal：`QuoteShareCard`、`LampRingShareCard`、`ProgressShareCard`、`MonthReportCard`、`DoubleUpChevron`<br>• private：`ReportStatRow`、`ShareBlueCard`、`ShareWhiteCard`、`ShareTwoColumns`、`GreenUpCircle` | 搬迁组件内**无 remember**。原文件内 `name`/`minutes`（ActivityAddSheet）、`summary`/`pagerState`/`shareInteraction`（ActivityShareSheet）、`expanded`（YearOverviewScreen）全部原地保留。 |
| `AddActivity.kt` | 551 | 351 | `parts/AddActivityParts.kt`（256 行）<br>• internal：`SectionLabel`、`KindRing`、`DateRow`、`TimelineDraft`、`TimeWheel`、`MenuOption`、`SaveCheckBtn`、`defaultMinutes`、`kindName`<br>• private：`WheelColumn`、`clockText`、`barLabel` | `WheelColumn` 的 `rememberLazyListState`/`rememberHaptics`/两个 `LaunchedEffect` 仍在 `WheelColumn` 体内；`DateRow`/`MenuOption`/`SaveCheckBtn` 内联 `remember { MutableInteractionSource() }` 仍内联在各自函数体内。页面级 `workRows`（mutableStateListOf）与 bridge 桥接状态留在 `ActivityAddScreen`/`AddActivityPopups`。 |
| `TaskSheets.kt` | 550 | 528 | `parts/TaskSheetsParts.kt`（49 行）<br>• internal：`DayCell` | `DayCell` 内联 `remember { MutableInteractionSource() }` 留在 `DayCell` 体内；DueSheet/AllocSheet/DurSheet 的 remember 状态原地保留。 |
| `SettingsScreen.kt` | 508 | 349 | `parts/SettingsParts.kt`（205 行）<br>• internal：`SessionSheet`、`ThemeSheet`<br>• private：`SettingsSheet`、`WeekStartRow`、`StepperRow`、`StepButton`、`ThemeSwatch` | `WeekStartRow` 的 `rememberScrollState`/内联 interaction/`rememberHaptics`、`StepButton`/`ThemeSwatch` 内联 interaction 均留在各自函数体内。 |

`git diff -M --stat`（源文件侧，未跟踪的 parts 新文件不计入该 stat）：

```
ActivityExtras.kt  | 228 +--------------------
AddActivity.kt     | 206 +------------------
SettingsScreen.kt   | 159 --------------
TaskSheets.kt       |  24 +--
```

### 未搬迁项与原因（宁可少拆）

- **弹层 / 整页级入口**：`ActivityAddSheet`、`ActivityShareSheet`、`YearOverviewScreen`、`ActivityAddScreen`、`AddActivityPopups`、`TaskSheet`、`Segmented`、`WheelPicker`、`DueSheet`、`AllocSheet`、`DurSheet`、`SettingsScreen`、`SettingsPopups`——持有页面级 remember 状态或 bridge 接线，保留原地。
- **`DurSheet` 内的局部 `@Composable fun row(...)`**：闭包捕获 remember map `open`，搬出会改变状态作用域，**未拆**。
- **纯派生 / 私有 helper 与颜色常量**：`shareText`、`launchShare`、`renderShareImage`、`persistShareImage`；`daysInMonth`、`firstWeekday`、`shiftMonthState`、`monthLabel`、`EnMonths`；`BrandPurple/Orange/Red`、`PromoGold*`、`langOptions`——保持原文件私有作用域；颜色常量若改为 internal 会触发写死颜色静态检查，故未动。

## 3. 任务 B：图标切换页提示

- 定位结果：桌面图标（appIcon）选择 UI 在 **`ui/screens/Onboarding.kt`** 的 `IconStep`（约 160 行），选中回调 `st.setAppIcon(i)` + `LauncherIcon.apply(context, i)`。
- `Onboarding.kt` **不在本任务文件域**，按要求**只报告位置、未改动**该文件，也未在域内其他文件发现第二个图标选择入口（SettingsScreen 仅有主题外观 `AppearanceSwatch`，非桌面图标）。
- 因此本轮**未新增任何 strings 键**：中文 / 英文资源文件均未改动（`values/strings*.xml`、`values-en/strings*.xml` 键集合保持原样，规则 17 中英对等不受影响）。
- 待域归属允许后，建议成对新增键（如 `onb_icon_restart_hint`），代码用 `stringResource(...)`，样式复用 `Tok.sub` 次要文字；中文「重启应用后清理旧桌面图标」，英文 "Restart the app to refresh old home-screen icons"。

## 4. 闸门结果

| 闸门 | 基线 | 本轮 |
|---|---|---|
| `:app:assembleDebug --offline` | — | **BUILD SUCCESSFUL** |
| `:app:testDebugUnitTest --offline` | 97 用例 0 失败 0 错误 | **100 用例 0 失败 0 错误**（用例数增加来自并行工作区新增的 core/ui-common 测试；本域 `ActivityExtrasTest` 5/5、`AddActivityTest` 4/4 通过） |
| `python3 tools/spec_lint.py` | FAIL 0，退出码 0 | **FAIL 0 / WARN 891 / 退出码 0**；WARN 增量主要为 4 个未登记 parts 新文件（规则 1b，按任务要求可接受） |

说明：构建 / 测试在隔离的工程副本中执行（并行工作区的 Gradle 守护进程持有共享缓存与项目 `.gradle` 锁，无法在原工程目录起构建）；副本源码与主工作区一致，依赖缓存为本地副本。

## 5. 未覆盖项（诚实声明）

- **视觉与交互等价性需真机 / CI 回归确认**：本机无 adb、无 `/dev/kvm`，未安装 APK、未逐屏对照渲染；本轮仅完成编译、JVM 单测与静态闸门。
- 未验证：重组频次、remember 跨重组存活时长、滚轮 / 分页惯性手势、主题色联动、动效往返。
- 并行改动：工作区存在其他 agent 的未提交改动（`ActivityScreen.kt`、`TaskListScreens.kt`、core 测试等），不在本任务域，未触碰；本任务未执行任何 git 写操作。

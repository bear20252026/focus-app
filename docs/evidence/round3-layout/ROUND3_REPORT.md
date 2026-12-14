# 本轮交付报告：四处真机布局 bug 修复 + 死按钮清零

日期：2026-12-14　范围：`ui/screens/AddActivity.kt`、`ui/screens/Onboarding.kt`、`ui/screens/ActivityExtras.kt`（仅分享 sheet 部分）。

## 0. 验收闸门

| 闸门 | 命令 | 退出码 |
| --- | --- | --- |
| `:app:assembleDebug` | `flock -w 900 /tmp/focusapp-build.lock env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 /home/user/.toolchain/gradle-9.9.3/bin/gradle :app:assembleDebug --offline` | **0**（BUILD SUCCESSFUL，`app-debug.apk` 产出） |
| `:app:testDebugUnitTest` | 同上任务名 `:app:testDebugUnitTest --offline` | **0**（BUILD SUCCESSFUL；9 个测试类共 **52** 例，failures 0 / errors 0） |
| `python3 tools/path_lint.py` | 全仓 Part.Fill/Stroke d 串分隔符扫描 | **0** 命中（checked=57 bad=0） |

> 构建串行：4GB 无 swap，flock 防并发；工具链 AGP 9.5.3 / Gradle 9.9.3 / Kotlin 2.5.0。基线 52 例全绿，本轮未增减用例。

> 真机图说明：本环境无模拟器 / 无连接设备（SDK 无 emulator 二进制、无 AVD、无 ci-artifacts），**本轮未出真机图**。前后对照以既有快照 + 代码结构说明为准；既有 `docs/shots/` 快照存在串页陈旧问题，仅作位置参照，不作为视觉验收依据。

---

## 1. 四处修复对照

### 1.1 【P0·死按钮】添加活动页类型行点不开 —— 已接通

**问题**：`AddActivity.kt`「该时段」卡里的类型行（`KindRing` + 类型名 + 右侧下箭头小圆）整行没有任何 `clickable`，真机点「Focus 25 分钟」那一行毫无反应，无法切到「短暂休息 / 长时间休息」。

**修复前**：`docs/shots/emulator2/14-add-default.png`（添加活动页；类型行不可点）。

**修复后（未出真机图）**：代码结构 `ui/screens/AddActivity.kt:165–189`。
- 类型行 `Row` 挂上 `clickable(interactionSource = remember { MutableInteractionSource() }, indication = null)`，点击执行 `bridge.addOverlay.value = AddOverlay.KIND_MENU`，写法与同文件 `DateRow`（374–375 行）既有按压反馈约定一致。
- 下拉菜单 `AddActivityPopups`（`AddActivity.kt:271–292`）早已挂进 overlay 层（`AppShell.kt:258`），三项 `MenuOption` 分别落到 `Record.KIND_FOCUS / KIND_SHORT / KIND_LONG`，本轮无需重复接线。
- 选中后 `pickKind`（`AddActivity.kt:108–113` 内容页 / `247–252` 浮层）重算结束时间：`endMs = startMs + defaultMinutes(next) × 60_000`。

**联动验证（代码路径 + 数值推导）**：
- `defaultMinutes`（`AddActivity.kt:509–513`）：Focus 25；短休取 `st.shortBreakMin`（默认 **5**，`State.kt:49`）；长休取 `st.longBreakMin`（默认 **20**，`State.kt:56`）。
- 以当前时钟起算：选长休 → 结束 = 开始 + **20 分钟**（例：11:56 → 12:16）；选短休 → 结束 = 开始 + **5 分钟**；Focus → +25 分钟。分钟文案随 `defaultMinutes(kind, st)` 联动刷新（类型行第二行 `common_minutes`）。
- 单测覆盖：`AddActivityTest.shortAndLongRecordsNeverCarryTaskId` 断言短休 5×60s、长休 20×60s；时长换算链路由 core `addManualRecord` 保证。

### 1.2 搜索圆钮被导航胶囊挤出屏幕 —— 已在 BottomCluster.kt 修

**问题**：真机出图（`docs/shots/emulator2/02-dashboard.png` 等）里底部导航 pill 与右侧 62dp 搜索圆钮没有并排，圆钮被挤出屏幕右侧；设计基准 `docs/shots/video/t22.png`：导航 pill + 约 8dp 间距 + 62dp 搜索圆钮，三者并排且都在屏内。

**根因（`ui/shell/BottomCluster.kt`）**：
- 导航 pill `Box` 展开态写死 `Modifier.width(277.dp)`（紧凑态 `size(62.dp)`），**不是弹性宽度**；搜索圆钮 `NavCircleBtn` 固定 `size(62.dp)`。
- 宽度账（360dp 屏）：可用宽 = 360 − 22×2 = **316dp**；子项合计 = 277 + 8 + 62 = **347dp**，溢出约 **31dp**，圆钮被裁出屏；390dp 屏可用 346dp 也刚好顶满。Row 子项从左到右排布，溢出部分落在右侧 → 搜索圆钮不可见。

**修复（`BottomCluster.kt:137`，本轮已改）**：
- pill `Box` 展开态由 `Modifier.width(277.dp)` 改为 `Modifier.weight(1f)`（紧凑态仍 `size(62.dp)`），pill 给固定 62dp 圆钮 + 8dp 间隙自动让出剩余宽度；`Row` 左右边距 21.7dp 归整为 22dp。
- 一行结构：`Row { NavPill(weight 1f) ; Spacer(8dp) ; SearchCircle(62dp) }`，三者在 360dp 宽屏内完整可见。
- 同批收口 4 处小数几何值：胶囊 `capStart / capEnd` 22.3→22dp，导航 `start / end` 21.7→22dp（线宽 / 圆角类除外，未动）。
- 未改玻璃（`GlassSurface` 调用 / `GlassIntensity`）与动效（`morphSpec / widthSpec`）。

**调用处核对**：`AppShell.kt:141` 根 `Box(Modifier.fillMaxSize())`，`BottomCluster` 直接挂载，无额外宽度约束；其余屏未对底栏挤压。

### 1.3 引导选色页「下一步」被挤出屏幕 —— 已修；图标页 / 完成页一并检查

**问题**：`Onboarding.kt` 选颜色页，「下一步」胶囊与分页点在真机上被挤出屏幕底部（`docs/shots/emulator2/01-onboarding-color.png`：第四行色板已贴近底边，按钮不可见）。

**修复前**：`docs/shots/emulator2/01-onboarding-color.png`。

**修复后（未出真机图）**：代码结构 `ui/screens/Onboarding.kt`。
- 根 `Box`：由固定 `LocalConfiguration.screenHeightDp` 高度改为 `fillMaxSize()`（60 行），不再被原始屏高裁切。
- 外层 `Column`（62–67 行）：加 `navigationBarsPadding()`，左右 26dp、顶 176dp；内容随系统导航栏 inset 内收。
- `ColorStep`（115–140 行）：标题 + 色板网格放进 `Modifier.weight(1f).verticalScroll(scroll)` 的内容区；分页点 `OnbDots` + 主胶囊 `OnbPill` 固定在 Column 底部，不再被内容顶出屏外。
- `IconStep`（160–189 行）：同构修复——标题 + 图标候选 + 提示语进 `weight(1f)` 滚动区，分页点 + 胶囊钉在底部。
- `DoneStep`（245–274 行）：原本就是 `Box` 居中内容 + `OnbPill` 对齐 `BottomCenter`，外层 Column 已带 `navigationBarsPadding()`，本次保留不动；无挤压问题。

### 1.4 分享 Sheet「共享」按钮过窄过扁 —— 已改通栏

**问题**：`ActivityExtras.kt` 的 `ActivityShareSheet`，「共享」胶囊偏窄偏扁。根因：公共件 `PillBtn`（`Atoms.kt:305–342`）内层 `GlassSurface` 按内容包尺寸，外层 Box 虽 `fillMaxWidth()` 但底色只画在内容尺寸上，视觉上收成小胶囊。

**修复前**：`docs/shots/emulator2/10-share-quote.png`（「共享」为内容尺寸小胶囊，居中偏窄）。

**修复后（未出真机图）**：代码结构 `ui/screens/ActivityExtras.kt:179–203`（仅分享 sheet）。
- **通栏**：`fillMaxWidth()`，左右 `padding(horizontal = 8.dp)`，与上方分享卡片（pager `contentPadding = 8.dp`）等宽同边距；顶部 18dp。
- **高度 54dp**（要求区间 52–56dp），胶囊 `RoundedCornerShape(50)`。
- 底色 `Tok.fabBlue`，白字 18sp w600；按压走 `Motion.pressScale`（0.96）缩放，与 `PillBtn` 按压反馈一致。
- 分享动作保持不变：`runCatching { persistShareImage → renderShareImage → launchShare(buildShareSpec) }`，失败落 `Log.w`。
- **未动年度概览**：同文件 `YearOverviewScreen`（550 行起）本轮未做任何编辑。

> 备注：`PillBtn` 公共件本身未改（归公共件线）；本轮在分享 sheet 内自建等价通栏按钮，避免波及其余调用方。

---

## 2. 类型行打通证据

### 2.1 下拉三项（`AddActivityPopups`，`AddActivity.kt:287–289`）

| 菜单文案（资源） | 落库 kind | 默认时长 | 结束时间联动 |
| --- | --- | --- | --- |
| `act_add_opt_focus`（Focus 时段） | `Record.KIND_FOCUS` | 25 分钟 | 开始 +25min |
| `act_add_opt_short`（短暂休息） | `Record.KIND_SHORT` | 5 分钟（`shortBreakMin`） | 开始 +5min |
| `act_add_opt_long`（长时间休息） | `Record.KIND_LONG` | 20 分钟（`longBreakMin`） | 开始 +20min |

### 2.2 联动前后对比（以时钟 11:56 起算，代码推导）

| 选中类型 | 时长 | 结束时间 |
| --- | --- | --- |
| Focus 25 分钟（默认） | 25:00 | 12:21 |
| 短暂休息 | 5:00 | 12:01 |
| 长时间休息 | 20:00 | **12:16** |

> 菜单浮层挂载点：`AppShell.kt:258` `Route.ActivityAdd -> AddActivityPopups(st, { st.pop() }, bridge)`；类型行点击写入 `bridge.addOverlay.value = AddOverlay.KIND_MENU`，遮罩点按收回（`AddActivity.kt:276`）。
> 真机下拉三项截图与「长休 → 12:16」前后对比图：**未出真机图**（环境无设备 / 模拟器）；联动逻辑见 `pickKind`（108–113 / 247–252）与 `defaultMinutes`（509–513）。

---

## 3. 死按钮全仓扫描清单

### 3.1 扫描口径
- `onClick = {}` / `onClick = { }` 空 lambda；`clickable { }` 空实现；点击体仅注释；可点但无任何状态变化的控件。
- 扫描范围：`app/src/main/**/*.kt`；`tools/*`、`.chk/` 不纳入。

### 3.2 真死按钮（本轮已销项）

| 文件:行 | 控件 | 现状 | 处理 |
| --- | --- | --- | --- |
| `ui/screens/AddActivity.kt:165–189`（类型行 `Row`，原 165–183） | `KindRing` + 类型名 `kindName(kind)` + 下箭头小圆整行 | 整行无 `clickable`，真机点按无反应，类型无法切换 | **已接通**：`clickable { bridge.addOverlay.value = AddOverlay.KIND_MENU }`；三项菜单 + 时长 / 结束时间联动已验证（见 §2） |

### 3.3 提示占位按钮（`showHint`，非空实现，保留；本轮未改）

> 下列控件点击调用 `st.showHint(feature)`，写入 `_hint.value`（`State.kt:709`），由 `HintBar` 弹提示行——**有真实状态变化，不是空实现**。它们是功能占位：业务动作（分享 / 新增 / 更多 / 外部跳转等）尚未接线，提示行为已落地；归后续功能线补动作，本轮按边界未改。多数位于非归属文件。

| 文件:行 | 控件 / 入口 | 占位 feature |
| --- | --- | --- |
| `ui/shell/AppShell.kt:401` | 活动工具胶囊「更多」 | `activity_more` |
| `ui/screens/SettingsScreen.kt:106` | 账户行 | `account` |
| `ui/screens/SettingsScreen.kt:108` | 订阅行 | `subscription` |
| `ui/screens/SettingsScreen.kt:114` | iCloud 同步行 | `icloud` |
| `ui/screens/SettingsScreen.kt:118` | 了解行 | `learn` |
| `ui/screens/SettingsScreen.kt:129` | 声音行 | `sound` |
| `ui/screens/SettingsScreen.kt:135` | 实时活动行 | `live_activity` |
| `ui/screens/SettingsScreen.kt:137` | 智能提醒行 | `smart_reminder` |
| `ui/screens/SettingsScreen.kt:143` | 隐私行 | `privacy` |
| `ui/screens/SettingsScreen.kt:145` | 无障碍行 | `accessibility` |
| `ui/screens/SettingsScreen.kt:274` | 关于行 | `about` |
| `ui/screens/SettingsScreen.kt:289` | 评分行 | `rate` |
| `ui/screens/SettingsScreen.kt:479` | 推广按钮 | `promo` |
| `ui/screens/SearchScreen.kt:150` | 语音搜索钮 | `voice_search` |
| `ui/screens/ActivityParts.kt:264` | 编辑活动 ghost 钮 | `edit_activity` |
| `ui/screens/TaskDetail.kt:129` | 详情分享钮 | `task_share` |
| `ui/screens/TaskDetail.kt:130` | 详情新增钮 | `detail_add` |
| `ui/screens/TaskDetail.kt:131` | 详情更多钮 | `detail_more` |
| `ui/screens/ActivityScreen.kt:143` | 活动页「更多」 | `activity_more` |
| `ui/screens/ActivityScreen.kt:200` | 10 天分段钮 | `range_10d` |
| `ui/screens/ActivityScreen.kt:201` | 月报分段钮 | `range_month` |
| `ui/screens/ActivityScreen.kt:244` | 任务缺失兜底 | `task_missing` |

### 3.4 其余可点控件复核结论
- 其余全部 `onClick` / `clickable` 均接通真实状态变更：路由 `push/pop/setTab`、弹层开关（`bridge.addOverlay / detailSub / setSheet / showSort / showDeleteConfirm / actionFor`）、计时器控制（`toggleTimer / prev / next / addMinutes / toggleMode / openTimer`）、草稿读写（`updateDraft / save / updateTask / addTask`）、任务恢复 / 清空 / 彻底删除、主题 / 语言 / 周起始 / 提醒开关等设置项。
- 未发现第二个「看着能点、点了没反应」的控件；未发现 `onClick = {}`、`clickable {}` 空实现或注释-only lambda（grep 计数 0）。

---

## 4. 改动文件与边界声明

### 4.1 本轮改动（仅授权范围）

| 文件 | 改动 |
| --- | --- |
| `ui/screens/AddActivity.kt` | 类型行补 `clickable`，接通 `KIND_MENU` 浮层（§1.1） |
| `ui/screens/Onboarding.kt` | 根容器 `fillMaxSize` + `navigationBarsPadding`；选色 / 图标页内容区 `weight(1f)` 弹性滚动，胶囊固定底部（§1.3）；清理失效的 `LocalConfiguration / Spacer` 导入 |
| `ui/screens/ActivityExtras.kt` | 仅 `ActivityShareSheet`：共享按钮改通栏 54dp 胶囊（§1.4）；新增 `MutableInteractionSource / collectIsPressedAsState / scale / Motion` 导入 |
| `ui/shell/BottomCluster.kt` | pill 展开态 `weight(1f)` 弹性让位修搜索圆钮出屏（§1.2）；4 处小数几何值归整为整数；玻璃与动效未动 |

### 4.2 明确未触碰

- `ui/shell/AppShell.kt`（线 A：删假状态栏 + insets 化）、`ui/screens/ActivityScreen.kt`（线 C：活动页固定 Header）、`ui/common/StatusBar.kt`（线 A 要删）、`ui/common/Glass.kt`（阶段 2）、`core/State.kt`、`core/Tokens.kt`、构建文件、`tools/*`。
- `ActivityExtras.kt` 内 `YearOverviewScreen`（550 行起，年度概览）本轮**未做任何编辑**。该区域工作树内与 HEAD 的差异（顶部间距调整）属并行线的在途改动，非本轮产出；本轮未对其增删一行。
- 未新增出图测试（Paparazzi 已删）；未改 core 聚合与持久化。

### 4.3 遗留 / 移交

1. **搜索圆钮出屏**：已在 §1.2 修复（pill 改 `weight(1f)`）。玻璃质感 / 液态动效仍归阶段 2 玻璃线收口。
2. **`showHint` 占位按钮**：清单见 §3.3，待各业务线补真实动作；当前提示行反馈可用，不算死按钮。
3. **公共件 `PillBtn`**：底色随内容包尺寸的问题影响其余调用方，归公共件线评估是否让 `GlassSurface` 通栏；本轮未动公共件。

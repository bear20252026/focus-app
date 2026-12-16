# R17 活动页 P0 修复证据：黑胶囊 / 占位假功能 / 底栏双态重叠

- 分支：`feat/r17-activity`（从 main 切出；未 push、未 merge、未 force/reset/stash）。
- 构建环境：`JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2`，`ANDROID_HOME=/home/user/.toolchain/sdk`，`--offline --no-daemon`。
- 配套日志：`r17_build.log`（assembleDebug）、`r17_test.log`（testDebugUnitTest）、`r17_gates.log`（五道闸门）、`r17_grep.txt`（showHint / hint 键现状）。
- 单测：116 用例 0 失败（基线 102 + 新增 14）。

---

## P0-1 巨型黑色胶囊

### 根因（一句话）
`HintBar` 外层 Box `fillMaxSize()`、内层 `Row(Modifier.fillMaxSize())` 把 `GlassSurface` 撑到整屏，再叠 `base = Tok.ink` 实心黑；采样源为 null 时身后无内容可透，整块墨黑盖满整屏。触发链：`ActivityScreen` 旧 `SegBtn(act_range_10d)` → `st.showHint("range_10d")` → `HintBar`。

### 修法（file:line）
- `ui/common/Hint.kt`：
  - HintBar 外层 `Box` 改为 `wrapContentSize(Alignment.TopCenter)` + `statusBarsPadding()` + 顶部 12dp，删除所有 `fillMaxSize`；外层不挂 clickable，不消费整屏触摸。
  - 提示条改为自绘实心小胶囊（`clip(RoundedCornerShape(999.dp)) + background(Tok.ink) + 内边距 18/10`），**不依赖 backdrop 采样**：提示是瞬时反馈，预览 / 单测 / 采样缺失环境都不会再画黑。
  - `HintBarSpec.FILL_SCREEN = false` 布局契约常量，供 JVM 单测锁定。
- `ui/common/Glass.kt`（仅 null / 异常兜底相关）：
  - 抽出纯函数 `colorLuminance(Color): Float`、`FALLBACK_VEIL_ALPHA=0.18f`、`glassFallbackBase(base, tint): Color`。
  - 采样不可用（`source == null` 或 panic 熔断）时：深色基底（亮度 < 0.5）降级为低 alpha 白罩；浅色 / 主题色基底保留但 alpha 压到 ≤0.22；**绝不画黑**。
  - `GlassSurface` 兜底分支用 `effectiveBase` 替换原实心 `base`。

### null-backdrop 审计清单（25 处 GlassSurface，按文件）
无采样源时各调用点的实心基底；兜底已统一收口到 `glassFallbackBase`，下表 “null 兜底后” 一列是修复行为。

| file:line | 基底 | 底色性质 | null 兜底后 |
|---|---|---|---|
| `ui/common/Atoms.kt:140` | `Color.Transparent` | 透 | 白罩 0.18，不画黑 |
| `ui/common/Atoms.kt:167` | `Color.Transparent` | 透 | 白罩 0.18 |
| `ui/common/Atoms.kt:344` | `bg`（panelDeep / accentLight / fabBlue） | 可能深 | 深色→白罩；浅色→≤0.22 |
| `ui/common/Atoms.kt:374` | `Color.Transparent` | 透 | 白罩 0.18 |
| `ui/common/Atoms.kt:443` | `Tok.fabBlue` | 中蓝（亮度 >0.5） | 保留蓝，alpha ≤0.22 |
| `ui/screens/ActivityScreen.kt:157` | `Color.Transparent` | 透 | 白罩 0.18 |
| `ui/screens/TaskSheets.kt:105` | `Tok.bg.copy(0.25)` | 浅 | 浅色 ≤0.22 |
| `ui/screens/parts/AddActivityParts.kt:161` | `Color.Transparent` | 透 | 白罩 0.18 |
| `ui/screens/parts/AddActivityParts.kt:225` | `palette.accent` | 主题色（可能深） | 深色→白罩；否则 ≤0.22 |
| `ui/screens/parts/SettingsParts.kt:71` | `Tok.bg.copy(0.25)` | 浅 | 浅色 ≤0.22 |
| `ui/screens/ActivityExtras.kt:459` | `Tok.bg.copy(0.25)` | 浅 | 浅色 ≤0.22 |
| `ui/screens/ActivityExtras.kt:468` | `Tok.muted`（#C4C8CE） | 浅灰 | 浅色 ≤0.22 |
| `ui/screens/TaskListScreens.kt:220` | `Color.Transparent` | 透 | 白罩 0.18 |
| `ui/shell/TimerSheet.kt:146` | `Tok.bg.copy(0.25)` | 浅 | 浅色 ≤0.22 |
| `ui/shell/TimerSheet.kt:162` | `Tok.line` | 浅 | 浅色 ≤0.22 |
| `ui/shell/BottomCluster.kt:176/194/241/336/372` | `Color.Transparent` | 透 | 白罩 0.18 |
| `ui/shell/AppShell.kt:460` | `Tok.bg.copy(0.25)` | 浅 | 浅色 ≤0.22 |

`Glass.kt` `source == null` 兜底分支（原 450–459 行）：旧逻辑只盖一层低 alpha 白罩，实心 `base` 仍原样画上 → 黑底；已改为 `effectiveBase` 走 `glassFallbackBase`。

### 单测
`ui/common/GlassFallbackTest.kt`（5 例）：
- 黑底（#000000）无采样 → 兜底亮度 >0.8；
- Tok.ink 同色同样降级；
- 浅色基底兜底 alpha ≤0.26（含 8bit 量化余量）、亮度 >0.8；
- 透明基底返回 tint；
- `HintBarSpec.FILL_SCREEN == false`（布局契约；本仓单测基线为纯 JVM，无 Compose 测量运行时，尺寸约束以契约常量锁定）。

### “过去 10 天” 分段项黑块查清
该黑块与分段项本身无关：同一次 `showHint("range_10d")` 触发的就是上面这个整屏 HintBar；分段按钮在修复后不再发 hint，10 天段直接接真实聚合（见 P0-2）。

---

## P0-2 占位假功能接真数据

### 聚合算法（core 纯函数，可单测）
`core/Data.kt`：
- `data class DayBucket(iso: String, count: Int)`。
- `Repo.dailyBuckets(records, range, today, zone): List<DayBucket>`：仅统计 `KIND_FOCUS`，按 `recordDate` 分桶；
  - `WEEK`：7 桶，下标 0 = 今天；
  - `LAST_10`：10 桶，同序，正好 10 根柱；
  - `MONTH`：当前自然月 1 日 → 月末正序，月内天数由 `Calendar.getActualMaximum` 推导（不写死 30/31，覆盖闰年）；非本月记录不入桶；
  - 空数据每桶 count = 0；其余区间返回空列表。
- `Repo.rangeStartIso(range, today, zone)`：区间起始 ISO（WEEK 回退 6 天、LAST_10 回退 9 天、MONTH 回当月 1 日）。
- `ActivityRepository.dailyBuckets / rangeStartIso`、`AppState.dailyBuckets / rangeStartIso` 透传。

### 活动页接线（`ui/screens/ActivityScreen.kt` / `ActivityParts.kt`）
- `RecentCard`：本地 `var range by remember { mutableStateOf(DateRange.WEEK) }`；三段 `SegRow` 选中态真实切换，切换后柱图（`dailyBuckets`）、汇总行（`rangeStats`：N 个 Focus 时段 / N 分钟）、区间文案（`rangeStartIso` → 今天）一起更新。
- 柱图复用周图同款 `BarCol`：纵轴 `AxisCol(goal)`；周 / 10 天段标签为星期短称，本月段标签为日号。
- 汇总数字全部来自 `st.rangeStats(range)`，无写死常量。

### 占位清理清单（20 处；审计表逐条处理）
| # | file:line | hint 键 | 处理 |
|---|---|---|---|
| 1 | `SettingsScreen.kt:111` | account | 删入口（账户行） |
| 2 | `SettingsScreen.kt:113` | subscription | 删入口（订阅行） |
| 3 | `SettingsScreen.kt:119` | icloud | 删入口（iCloud 行） |
| 4 | `SettingsScreen.kt:123` | learn | 删入口（学习行） |
| 5 | `SettingsScreen.kt:134` | sound | 删入口（声音行） |
| 6 | `SettingsScreen.kt:140` | live_activity | 删入口（实时活动行） |
| 7 | `SettingsScreen.kt:142` | smart_reminder | 删入口（智能提醒行） |
| 8 | `SettingsScreen.kt:148` | privacy | 删入口（隐私行） |
| 9 | `SettingsScreen.kt:150` | accessibility | 删入口（无障碍行） |
| 10 | `SettingsScreen.kt:281` | about | 删入口（AboutRow 整组） |
| 11 | `SettingsScreen.kt:296` | rate | 删入口（RateRow 整组） |
| 12 | `SettingsScreen.kt:341` | promo | 删入口（PromoCard 整卡） |
| 13 | `TaskDetail.kt:130` | task_share | 删入口（详情工具条整组三钮） |
| 14 | `TaskDetail.kt:131` | detail_add | 删入口（同上） |
| 15 | `TaskDetail.kt:132` | detail_more | 删入口（同上） |
| 16 | `ActivityScreen.kt:167` | activity_more | 删入口（顶栏更多钮） |
| 17 | `SearchScreen.kt:150` | voice_search | 删入口（语音钮） |
| 18 | `ActivityScreen.kt:224` | range_10d | 接真数据（LAST_10 聚合），删 hint |
| 19 | `ActivityScreen.kt:225` | range_month | 接真数据（MONTH 聚合），删 hint |
| 20 | `ActivityParts.kt:278` | edit_activity | 删入口（幽灵编辑胶囊） |

保留：`ActivityScreen.kt:292` `task_missing`（关联任务已删除，正常业务态）。新增业务态 `share_failed`（分享无接收方 / 失败时可见反馈，见下）。

- `Hint.kt` 映射表只留 `task_missing` / `share_failed`；未知键返回空串，不再回退到已删的 `about`。
- `strings_hint.xml`（zh / en 成对）：除 `hint_task_missing` 外 20 条占位文案全删；新增 `hint_share_failed`。
- `State.kt` 注释同步：提示通道只承载真实业务态。

### 分享失败可见反馈（`ActivityExtras.kt`）
- `launchShare` 返回 `Boolean`（无接收方返回 false）；点击分享的 `runCatching` 失败或无接收方时 `st.showHint("share_failed")`，不再只有 `Log.w`。

### 单测（`core/ActivityRangeBarsTest.kt`，6 例）
- 空数据 → LAST_10 十根柱全 0；
- 10 天窗口正好 10 根柱，下标 0 = 今天，第 9 根 = 9 天前；
- 跨月边界：2026-03-31 当天，2 月 28 日 / 4 月 1 日记录均不计入本月，月汇总 sessions = 1；
- 2026-02 非闰月 28 根柱，首末日 ISO 正确；
- WEEK 7 根柱，今 / 昨各 1；
- 非 focus（短休 / 读书）不计入时段柱与汇总。

### 遗留（未做，列入清单）
- `ActivityExtras.kt:353`（YearOverview 返回钮）仍无本屏自建 `LayerBackdrop`：该屏 Header 在滚动 Column 内，改造成兄弟节点采样源需要重构布局，本轮未动；`ActivityScreen.kt:146`、`AddActivity.kt:249` 已确认在各自 `CompositionLocalProvider(LocalBackdrop provides screenBackdrop)` 内，无需补。
- 本月柱图复用周图 24dp 固定柱宽，28–31 根在窄屏会偏挤；是否改弹性柱宽留待视觉评审。
- `strings_set.xml` 中被删行的标签文案（set_account 等）暂留未删，不引用、不影响构建；如需清残留可下轮处理。

---

## P0-3 底部双态重叠

### 根因（一句话）
同一 `BottomCluster` 内，导航盒在 `compact` 布尔上瞬时切换 `size(62.dp) ↔ weight(1f)`，而 `NavItem` 的 `itemWidth` / `alpha` 各自用独立 `animateDpAsState` / `animateFloatAsState` 插值，展开态三 tab 与合并态单圆钮在过渡帧同时可见；旧代码没有把两套几何按状态互斥成两个子树。

### 修法（`ui/shell/BottomCluster.kt`）
- 抽出纯决策函数 `clusterNavPillVisible(compact)` / `clusterCompactButtonVisible(compact)`，两态互补。
- 导航区按 `compact` 分两个互斥子树：
  - 合并态：62dp 单圆钮（`CompactNavButton`，仅当前 tab 图标）+ 弹性空隙 + 搜索钮；
  - 展开态：weight(1f) 导航 pill（`GlassTabIndicator` + 三个 `NavItem`）+ 搜索钮。
  - 任一帧只组合其中一支，不再让两套几何同帧叠加。
- 删除 `NavItem` 内独立的宽度 / alpha 动画与 `widthSpec`；非当前态的 tab 根本不进组合树。
- 计时胶囊在两态共存，其紧凑件（圆点、副标题）仍按 `!compact` 守卫。

### 单测（`ui/shell/BottomClusterMutexTest.kt`，3 例）
- 展开态：pill 可见、单圆钮不可见；
- 合并态：单圆钮可见、pill 不可见；
- 两种状态下 pill 与圆钮永不同时可见。

---

## 验证结果

- `:app:assembleDebug --offline --no-daemon`：BUILD SUCCESSFUL（`r17_build.log`）。
- `:app:testDebugUnitTest --offline --no-daemon`：116 tests / 0 failures / 0 errors / 0 skipped（`r17_test.log`）。
- 五道闸门（`r17_gates.log`）：`spec_lint.py` 退出 0、FAIL 0；`icon_gate.py` PASS；`color_gate.py` PASS；`path_lint.py` checked=57 bad=0；`check_launcher_assets.py` 全部 PASS。
- 未跑 CI；未碰 `AppShell.kt`、`Onboarding.kt`、`AndroidManifest.xml`、`res/mipmap*`、`tools/`、`.github/`。

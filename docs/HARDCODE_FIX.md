# 写死数据修复清单（HARDCODE FIX）

> 对照 `docs/HARDCODE_AUDIT.md` 的原始清单逐条闭环。本轮只改 `core/` 与测试 fixtures；
> `ui/**` 屏幕仍由各自 owner 后续改成从 `AppState` 取时钟与统计（残留项见文末「待 owner 迁移」）。

## 0. 改动文件

| 文件 | 性质 | 说明 |
|---|---|---|
| `core/Clock.kt` | 新建 | 唯一时间源 `Clock` / `SystemClock` / `FixedClock`，以及 ISO 日期、日偏移、日内分钟等纯函数 |
| `core/Store.kt` | 新建 | 持久化抽象 `Store` + `MemoryStore`（测试）+ `PrefsStore`（SharedPreferences） |
| `core/Data.kt` | 重写 | 模型保留；删除全部生产种子；新增区间枚举、统计纯函数、`Persisted`/`TimerSnapshot`、格式化出口 |
| `core/State.kt` | 重写 | `AppState` 改由时钟驱动；计时引擎按时间戳重算；任务 / 记录 / 回收站 / 设置 / 计时状态全量持久化 |
| `core/LocaleHelper.kt` | 清理 | 去掉写死年份注释；新增毫秒重载；`clock()` 委托 `Repo.formatClock` |
| `app/src/test/java/com/focus/app/shot/Fixtures.kt` | 新建 | 原型示例任务 / 记录 / 回收站条目，仅测试入口可注入 |
| `app/src/test/java/com/focus/app/core/*Test.kt` | 新建 | 35 个纯 JVM 单测，全部通过（200 处断言调用） |

## A. 时间源写死项（已清）

| 审计编号 | 原位置 | 原写死内容 | 现在从哪来 |
|---|---|---|---|
| A1 | `core/Data.kt:41-42` | `const val TODAY = "2026-12-13"`，注释「不跟随系统时钟」 | 常量已删除。`AppState.today`（`State.kt:92`）每次读都走 `clock.nowMs()` → `isoDate(calendarOf(now, clock.zone()))`，不缓存 |
| A2 | `core/Data.kt:50` | 种子任务 `due = TODAY` | 种子移出生产；`Fixtures.persisted(day)` 仅测试注入 |
| A3 | `core/Data.kt:60` | 种子记录 `Record("t1", 719, 721, 105, TODAY)` | 同上，移入 `Fixtures.kt` |
| A4 | `core/State.kt:36` | `val today: String = Repo.TODAY`（构造时求值一次，跨天不刷新） | `today` 改为 getter，按时钟现算；`nowDate / weekdayIndex / monthStart` 同为派生只读值（`State.kt:87-103`） |
| A5 | `core/State.kt:121,124` | `System.currentTimeMillis()` 直调 | 计时器只通过 `clock.nowMs()` 取时间（`State.kt:87`）；生产默认 `SystemClock`，测试注入 `FixedClock` |
| A6 | `core/State.kt:152` | tick 内直调系统时钟 | `tick()`（`State.kt:391`）用 `elapsedMs()` 重算，不做每秒自减 |
| A7 | `core/State.kt:160` | `Date().hours*60 + minutes` | `minuteOfDay(now, clock.zone())`（`Clock.kt`），由时钟毫秒推导 |
| A8 | `ui/screens/Dashboard.kt:59-65` | 把 `Repo.TODAY` 解析成日历 | **待 owner 迁移**：core 已提供 `st.nowDate / st.weekdayIndex / st.monthStart` |
| A9 | `ui/screens/TaskListScreens.kt:101` | `LocaleHelper.isoDate(Date())` | **待 owner 迁移**：改用 `st.today` |
| A10 | `ui/screens/ActivityScreen.kt:57,118-119` | `remember { Date() }` + 近 7 天窗口 | **待 owner 迁移**：core 已提供 `st.rangeStats(DateRange.*)`、`st.weekBars()` |
| A11 | `ui/screens/ActivityParts.kt:65,145` | `Calendar.getInstance()` 按 now 反推 | **待 owner 迁移**：日期由 core 区间函数传入 |

## B. 统计 / 计数写死项（已清）

| 审计编号 | 原位置 | 原写死内容 | 现在从哪来 |
|---|---|---|---|
| B1 | `ui/screens/ActivityParts.kt:122-123` | 短休 / 长休两栏固定 `"0"` | core 统计全部由 `records` 现算：`stats`、`segmentsToday()`、`minutes(range)`、`rangeStats(range)`（`State.kt:216-236`） |
| B2 | `core/Data.kt:68` | `seedWeek() = [1,0,0,0,0,0,0]` 七日柱图写死 | `Repo.weekBars(records, today, zone)` 按真实记录逐日聚合，下标 0 = 今天（`Data.kt:157`）；`st.week` 为其只读投影（`State.kt:227`） |
| B3 | `core/Data.kt:44` | `GOAL = 3` 每日目标写死 | 保留默认值 `Repo.GOAL_DEFAULT = 3`（`Data.kt:86`），但它是**可配置项**：`st.goal` + `st.setGoal(n)`，写入 `Store` 持久化（`State.kt:112-117`），不作为统计结果 |
| B4 | `core/Data.kt:63` | `seedDeleted()` 假回收站条目 | 生产回收站只由真实 `softDeleteTask` 产生；种子移入 fixtures |

### core 提供的统计纯函数（`Repo`，`Data.kt`）

- `count(tasks, kind, deletedCount, today)` — 分类计数
- `minutes(records, range, today, zone)` / `sessions(...)` / `rangeStats(...)` — 区间汇总
- `weekBars(records, today, zone)` — 近 7 天，下标 0 = 今天
- `timelineToday(records, today)` — 今日 `startMin/endMin/sec/top/height` 胶囊
- `yearMonths(records, year)` — 12 个月专注分钟合计
- `inRange(date, range, today, zone)` — 今天 / 本周 / 过去 10 天 / 本月 / 全部 区间判定
- `timelineTop / timelineHeight / weekBarHeight` — 几何比例保留，入参改为真实数据

### 任务分组（`Repo.filter` / `Repo.count`，`Data.kt:96-112`）

- 今天：`!done && due == today`
- 即将到期：`!done && due != null && due > today`
- 已完成：`done`
- 全部：未删除任务；逾期未完成任务不进「今天 / 即将到期」桶（与原型口径一致）

## C. 文案模板

- core 侧格式化出口：`Repo.formatClock(sec)`（`mm:ss`）、`Repo.formatMinutes(sec)`（秒 → 分钟，供 `%1$d` 传参）（`Data.kt:187-196`）。
- 资源文件本轮未改；含数字的文案键保持占位符口径。`act_range_10d`（「过去 10 天 / Past 10 days」）是固定区间名，不是统计计数，保留字面量。

## D. 逻辑缺口（已补）

| 编号 | 原现状 | 现在实现 |
|---|---|---|
| D1 | 暂停 / 继续只改标志，相位切换不重置、不自动 | 完整状态机：`toggleTimer()` 暂停 / 继续；`next() / prev() / setPhase(i)` 切相位并重置该相位时长；`addMinutes(m)` 延长 5/10/15/20；`setCustomDuration(min)` 自定义时长；相位走完 `onFinish()` 自动进下一段，运行态保持继续跑（`State.kt:315-405`） |
| D2 | 剩余时间靠每秒自减 | `elapsedMs() = elapsedBeforePauseMs + (running ? now - runningSince : 0)`；`timerLeftSec = totalSec - elapsed/1000`，后台回来按真实经过时间校准（`State.kt:292-313`） |
| D3 | 进度环比例与胶囊时间各自算 | 统一 `timerProgress = 1 - left/total`，圆环与胶囊共用（`State.kt:300-303`） |
| D4 | 生产首启带示例任务 | 首启 `tasks / records / deleted` 全空；示例数据只从测试入口 `AppState(clock = FixedClock(...), initial = Fixtures.xxx)` 注入 |
| D5 | 冷启动只恢复部分字段 | 持久化覆盖：tasks、records、deleted、themeIndex、lang、appIcon、goal、计时状态（相位 / 总时长 / 暂停前累计 / 运行起点 / 是否运行 / 关联任务）；计时中冷启动按真实流逝时间校准（`State.kt:137-196, 418-446`） |

### 计时器相位（原型 L990–L995）

| 下标 | kind | 时长 |
|---|---|---|
| 0 | break | 5 min |
| 1 | focus | 25 min（可按关联任务 `minutes` 覆盖） |
| 2 | short | 5 min |
| 3 | long | 20 min |

## E. 持久化键（`Store` 实现，生产为 SharedPreferences `focus`）

| 键 | 内容 |
|---|---|
| `tasks` | 任务行（v2，10 列）：`id\|title\|note\|due\|slot\|segments\|minutes\|done\|deleted\|color` |
| `records` | 记录行（v2，7 列）：`id\|kind\|label\|taskId\|startMs\|endMs\|sec`；读到无 `kind` 的 v1 五列旧行（`taskId\|startMin\|endMin\|sec\|date`）一律迁移为 `kind="focus"`，不丢数据 |
| `deleted` | 回收站行：`id\|title\|whenLabel\|snapshotTaskLine`（快照用于恢复） |
| `theme` / `lang` / `appIcon` / `goal` | 设置项 |
| `weekStart` | 周起始日（0 = 周日 … 6 = 周六），默认 0 |
| `reminders` | 提醒开关，默认 false |
| `shortBreakMin` | 短休时长（分钟），默认 5；驱动相位总时长 |
| `longBreakMin` | 长休时长（分钟），默认 20；驱动相位总时长 |
| `schema` | 存储 schema 版本号；当前为 `"2"`。读到旧版本记录先 v1→v2 回填并写版本号 |
| `timer` | `phase\|totalSec\|elapsedBeforePauseMs\|runningSinceMs\|running\|taskId` |
| `onboarded` | 引导完成标记 |

## F. 测试证据

命令（flock 串行，离线优先）：

```bash
flock -w 900 /tmp/focusapp-build.lock \
  env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 \
  /home/user/.toolchain/gradle-8.7/bin/gradle :app:testDebugUnitTest \
  --tests "com.focus.app.core.*" --offline
```

结果：**35 个测试，0 失败 / 0 错误 / 0 跳过；200 处断言调用**。

| 测试类 | 用例 | 覆盖验收点 |
|---|---|---|
| `CoreV2Test` | 8 | 空态工厂 0 任务 0 记录默认设置；短休 / 长休相位结束落库（short / long，按实际秒数）；reading 活动带 label 落库；`summaryOf` / `rangeSummary` 分 kind 汇总；任务 CRUD 全流程（新建 / 完成 / 取消完成 / 改名 / 软删除 / 恢复 / 彻底删除）；今日 / 即将到期 / 全部筛选与排序；设置跨冷启动往返（语言 / 目标 / 周起始日 / 提醒 / 短长休时长）且休息时长驱动相位总时长 |
| `PersistenceTest` | 4 | 3 任务 + 主题 + 语言 + 图标 + 目标 + 计时中状态重建后全在；记录跨重建保留；运行中计时重启后按流逝校准；v1 五列旧记录迁移为 v2（kind=focus），记录不丢、版本号回填、二次冷启动保留 |
| `StatsSyncTest` | 5 | 新建任务计数 +1 且列表出现；勾完成 → 今天 -1 / 完成 +1；删除 → 回收站 +1 且可恢复；彻底清除；统计由真实记录推导（时段 / 分钟 / 秒 / 今日时段） |
| `TimerEngineTest` | 9 | 相位跑完自动切下一段且保持运行；后台 10 分钟按时间戳校准剩余与进度；暂停冻结、继续累计；延长 / 自定义时长；focus 结束写今日记录；`next/prev` 循环；`formatClock` 格式化 |
| `TimeTransitionTest` | 6 | 跨年；跨月不跨年；任务「今天 / 即将到期」分组跟随 today；活动「今天 / 本月」区间跟随 today；近 7 天柱图下标 0 = 今天；年度 12 个月聚合 |
| `ActivityExtrasTest` | 3 | 分享 / 添加活动面板的分 kind 汇总与文案取值由 core 提供 |

## G. 写死残留 grep 结果（验收命令）

```bash
grep -rn "2026\|Repo.TODAY\|currentTimeMillis()\|Date()" app/src/main/java
```

### core/ 结果：除 Clock 实现内部外归零

```text
### currentTimeMillis()
app/src/main/java/com/focus/app/core/Clock.kt:9: * `System.currentTimeMillis()` / `Date()`；测试通过 [FixedClock] 注入固定时间。
app/src/main/java/com/focus/app/core/Clock.kt:21:    override fun nowMs(): Long = System.currentTimeMillis()
### Date()
app/src/main/java/com/focus/app/core/Clock.kt:9: * `System.currentTimeMillis()` / `Date()`；测试通过 [FixedClock] 注入固定时间。
app/src/main/java/com/focus/app/core/Clock.kt:61:/** 一天内的分钟数（0–1439），由毫秒数推导，替代旧实现里的 `Date().hours*60+minutes`。 */
```

`2026`、`Repo.TODAY` 在 core/ 零命中。Clock.kt 内的 `currentTimeMillis()` 是唯一允许的系统时钟封装出口；两条 `Date()` 字样出现在注释里，不是调用。

### 仍在 ui/** 的残留（本轮按约束未改，待屏幕 owner 迁移）

```text
app/src/main/java/com/focus/app/ui/screens/Dashboard.kt:59:/** 解析固定的今天（Repo.TODAY，ISO `yyyy-MM-dd`）为日历实例。 */
app/src/main/java/com/focus/app/ui/screens/ActivityScreen.kt:57:    val now = remember { Date() }
app/src/main/java/com/focus/app/ui/screens/TaskListScreens.kt:101:            val today = LocaleHelper.isoDate(Date())
```

另：`ActivityScreen.kt:118,119`、`ActivityParts.kt:65,145`、`Dashboard.kt:62` 仍用 `Calendar.getInstance()` 取当前时间；core 已备好 `st.nowDate / st.today / st.weekBars() / st.rangeStats(...)` 供替换。

### 附带的最小编译修复（非屏幕重做）

- `ui/shell/BottomCluster.kt:167`：移除 Compose Material3 `Text` 不支持的 `fontFeatureSettings = "tnum"` 参数（该参数属于 `TextStyle`，保留会导致主源码编译失败）。未改动布局与取数逻辑。

## H. 已知边界

- 截图看板：生产不再有种子数据，`tools/shot.sh` 出图会为空，属预期；示例数据由 `Fixtures.state()` 经测试入口注入。
- `java.time` 在 minSdk 24 的兼容：日期计算走 `java.util.Calendar` + 显式 `timeInMillis`，未依赖 desugaring；`ZoneId` 仅出现在 `Clock.zone()` 签名上。
- 逾期未完成任务不进入「今天 / 即将到期」桶（原型口径）；若产品要求逾期单列，后续在 `TaskKind` 与 `Repo.filter` 扩展即可。

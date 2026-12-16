# 计时器真跑 + 全量数据联动 · 证据说明（R17 timer-live）

> 分支：`fix/r17-timer-glass`（基 commit `15b3275`）。
> 本期**不改**计时面板背板 / 透明度 / 模糊 / 采样结构；`GlassSurface`、灰蒙层、`clip`、`draggable` 均未触碰。
> 方法：注入 `FixedClock` + `MemoryStore` 纯 JVM 单测；本机无 adb / 无 KVM，视觉与后台行为由 CI / 真机复验。

## 1. 根因（file:line）

计时面板静止、25:00 / 圆环 / 胶囊时间一秒不动，根因是**运行链路里没有任何可观察状态被写**：

- `core/TimerController.kt:48-49` 旧 `timerLeftSec` 是 getter：剩余量由 `elapsedMs()`（读 `_elapsedBeforePauseMs` / `_runningSinceMs` + `clock.nowMs()`）时间戳现算，运行期间这两个 state 不被刷新。
- `core/TimerController.kt:153` 旧 `tick()`：`if (!_running) return` 后只在走完时 `onFinish()`，平时**不写任何 state**。
- `core/State.kt:201-206` `TimerDriver` 每 200ms 调一次 `tick()`，但无可观察值变化 → Compose 不重组 → 界面静止。

## 2. 改法（可观察脉冲 + 现算联动）

### 2.1 新增可观察脉冲计数（`core/TimerController.kt`）

- 新增 `private var _tick by mutableLongStateOf(0L)`，对外只读 `val timerTick: Long`。
- `tick()` 每脉冲 `_tick += 1`（暂停态也写，保持计数新鲜），再判断走完 `onFinish()`。
- `timerLeftSec` getter 先读一次 `_tick` 建立状态订阅：剩余量虽仍由时间戳现算，但脉冲到达能唤醒订阅了计时值的界面重组。
- `core/State.kt` 门面转发 `val timerTick: Long`。

### 2.2 生命周期逐项（均由既有时间戳 + 脉冲驱动，单测覆盖）

| 场景 | 行为 | 覆盖测试 |
|------|------|----------|
| ▶ 启动 | `toggleTimer()` 置 running，`runningSinceMs=now`，每秒随脉冲递减 | `finishedFocusSessionSyncsRecordsMinutesSegmentsBarsAndYear` |
| 暂停 | 冻结已消耗时长，暂停期间流逝不计入 | `pauseResumeKeepsTotalElapsedCorrect` |
| 继续 | 接着已消耗时长累计，不回满值 | `pauseResumeKeepsTotalElapsedCorrect` |
| 下一段 / 上一段 | `next()` 落库当前相位后切段；`prev()` 直接切段重置 | 既有 `TimerEngineTest` / `TimerResumeTest` |
| 走完自动切段并继续 | `onFinish()` 落库当前 focus，切下一相位，`running` 保持 | `finishedFocusSession…`（断言 `timerPhase=2` 且仍 running） |
| 提前结束 | `closeTimer()` 按实际已过秒数落库（`sec<1` 跳过） | `earlyStopRecordsActualElapsedSeconds`（断言 200s） |
| 杀进程重开 | 快照冷启按时间戳恢复，不倒退不重置 | 既有 `killedProcessRestoresConsistentRunningState` |
| 加时 | `addMinutes(min)` 直接累加 `_totalSec` | 既有引擎测试 |

### 2.3 前台服务 / 通知（既有接线，未改）

- `MainActivity.kt:75/79` 运行中启停 `TimerService`；`TimerService.kt` 脉冲刷新通知倒计时，到点发完成通知。
- 锁屏 / 切后台回来：剩余量按 `runningSinceMs` + 真实时间戳重算（既有 `backgroundJumpRecomputesByTimestampNoSkipNoOvercharge` 覆盖）。

## 3. 数据联动盘点（唯一数据源 `ActivityRepository.records` + `TaskRepository.tasks`）

逐屏排查 `remember { … }` 缓存计算值：

| 计算出口 | 调用点 | 旧缓存问题 | 处理 |
|----------|--------|------------|------|
| `summaryOf / rangeSummary / rangeStats / minutes / sessions / weekBars / timelineToday / yearMonths / segmentsToday` | Dashboard / ActivityScreen / ActivityParts / ActivityExtras / TasksOverview / TaskListScreens / SearchScreen | 均在组合内**直接现算**，读取 `records` / `tasks` 快照列表自动追踪，无失效缓存 | 无需改 |
| 分享文案 `shareText(st, ctx)` | `ActivityExtras.kt:146` | 旧 `remember(st.nowDate, st.records.size)` 按 size 缓存 | 去掉 `remember`，每次组合现算（记录增删 / 秒数变化即刷新） |
| 任务详情草稿段数 / 时长 | `TaskDetail.kt` | 进入详情时一次性播种草稿（可编辑表单） | 不改：列表行与任务总览仍读 live `tasks`；草稿编辑态不回写 live 统计 |

### 3.1 联动矩阵（一条 focus 走完后）

| # | 位置 | 联动来源 | 结论 |
|---|------|----------|------|
| ① | 仪表板今日卡（分钟 / 目标进度环）、活动概要三栏、时间轴、近期活动、顶部日期 | `rangeSummary(TODAY)` / `summaryOf` / `timelineToday` / `nowDate` 直读 records | 联动（组合内现算） |
| ② | 底部计时胶囊时间与暂停 / 播放图标 | `timerLeftSec` / `timerRunning`，经 `_tick` 订阅 | 联动 |
| ③ | 任务总览四张卡数字 | `st.count(TaskKind.*)` 直读 tasks | 联动 |
| ④ | 任务子页列表段数 / 时长 | 列表行读 live `tasks.segments/minutes` | 联动；详情草稿为进入时播种 |
| ⑤ | 活动页 本周 / 过去 10 天 / 本月 时段数·分钟、柱高、任务活动卡、时间线、目标环 | `rangeStats` / `summaryOf` / `weekBars` / `timelineToday` 直读 records | 联动 |
| ⑥ | 年度概览十二月活跃天数 / 柱子 | `yearMonths` + 组合内现算活跃天数，直读 records | 联动 |
| ⑦ | 分享卡四页数字 | 修复后的 `shareText` 现算 | 联动 |
| ⑧ | 设置改目标分钟后仪表板 / 活动页进度 | 进度由 `goal` 设置值 + records 现算 | 联动 |

跨天：`nowDate` / `today` 每次从注入时钟现算，不缓存成常量；注入时钟拨到次日，「今天」页、周条高亮、时间轴随之变（纯逻辑由既有 `TimeTransitionTest` 覆盖）。

### 3.2 单测（`app/src/test/java/com/focus/app/core/TimerLinkageTest.kt`）

基线 **102** 用例；本次新增 **4** 个，全量 **106**，0 失败 / 0 错误：

- `finishedFocusSessionSyncsRecordsMinutesSegmentsBarsAndYear`：25 分钟走完 → 记录 1 条 `sec=1500`、今日分钟 +25、关联任务 segments +1、近 7 天柱当日 +1、年度当月 +25、`stats` 1 时段 / 25 分钟 / 1500 秒、`segmentsToday()=1`、自动切段仍 running。
- `pauseResumeKeepsTotalElapsedCorrect`：暂停 / 继续累计正确。
- `earlyStopRecordsActualElapsedSeconds`：提前结束按实际 200 秒入库。
- `tickIncrementsObservablePulseCount`：脉冲计数可观察自增。

## 4. 计时面板按钮调整（背板未动）

基准（不透明版）：中央钮 ≈80dp、左右钮 ≈46dp，三钮主蓝实心 + 白图标；透明版旧实现三钮共用 64dp，左钮灰底灰图标、右钮 0.9 alpha。

| 项 | 改前（`TimerSheet.kt` 旧行号） | 改后 |
|----|----------------------------------|------|
| 中央播放 / 暂停钮 | 64dp，`palette.accent`，图标 `onAccent` | **80dp**，`palette.accent` 实心，白图标（`Play/Pause` 30dp） |
| 左跳段钮 | 64dp，`Tok.chipBg` 灰底 + `Tok.sub` 灰 `Prev` | **46dp**，`palette.accent` 实心，白 `SkipPrev` 20dp（`|◀`） |
| 右跳段钮 | 64dp，`palette.accent.copy(alpha=0.9f)` + `Next` | **46dp**，`palette.accent` 实心，白 `SkipNext` 20dp（`▶|`） |
| 钮间距 | `Arrangement.Center` 无间距 | `Arrangement.spacedBy(24.dp, CenterHorizontally)` |
| 右上钮 | 蓝色 `Ico.Plus(tint=palette.accent)` | 浅色玻璃圆底 + `Ico.HourglassPlus(tint=Tok.ink)`（沙漏+，新矢量） |

新增矢量（自绘，非图片生成）：`res/drawable/ic_skip_prev.xml`、`ic_skip_next.xml`、`ic_hourglass_plus.xml`；`Glyphs.kt` / `Icons.kt` 注册 `SkipPrev` / `SkipNext` / `HourglassPlus`。

## 5. 构建 / 单测 / 闸门结果

- `:app:assembleDebug --offline --no-daemon`：**BUILD SUCCESSFUL**。
- `:app:testDebugUnitTest --offline`：**106** 用例，failures=0，errors=0。
- 五道闸门：

| 闸门 | 结果 |
|------|------|
| `tools/spec_lint.py` | FAIL 0，退出码 0（WARN 为既有条目） |
| `tools/icon_gate.py` | 41 格全部 PASS，退出码 0 |
| `tools/color_gate.py` | 全部 PASS / N-A，退出码 0 |
| `tools/path_lint.py` | checked=57 bad=0，退出码 0 |
| `tools/check_launcher_assets.py` | 全部 PASS，退出码 0 |

## 6. 只能真机 / CI 复验的项

- 点 ▶ 后界面倒计时是否真的逐秒递减：CI 出图 / dump 两次计时状态，核对剩余量 `X → X-3`（本地无 adb、无 SwiftShader 出图环境）。
- 前台服务通知倒计时、锁屏 / 后台返回剩余量、到点完成通知。
- 按钮实物尺寸 / 白图标对比度、右上沙漏+ 图标视觉与基准图对齐。
- 跨天拨钟后「今天」页 / 周条 / 时间轴的真机表现（纯逻辑已由单测覆盖）。

# 计时器三条关键语义 · 纯 JVM 单测证据

> 范围：Kotlin + Jetpack Compose 原生 App，计时内核 `core/TimerController.kt`、前台服务 `app/TimerService.kt`。
> 方法：注入 `FixedClock` + `MemoryStore`，纯 JVM 单测，不依赖 Android 运行时、不接系统墙钟、无 adb 设备。
> 口径沿用既有 `TimerEngineTest` / `TimeTransitionTest` / `MigrationPersistenceTest`。

## 结论速览

| # | 语义 | 结论 | 对应测试（`TimerResumeTest.kt`） |
|---|------|------|----------------------------------|
| 1 | 暂停 / 继续不重置 | **成立** | `pauseResumeKeepsAccumulatedElapsedWithoutReset` |
| 2 | 后台 / 锁屏恢复按时间戳重算，不跳秒、不多扣 | **成立** | `backgroundJumpRecomputesByTimestampNoSkipNoOvercharge` |
| 3 | 杀进程后恢复一致状态（相位 / 总时长 / 剩余量） | **成立** | `killedProcessRestoresConsistentRunningState`、`killedProcessWhilePausedRestoresAccumulatedElapsed` |

附加证据：`pulse()` 与 `tick()` 行为一致（`pulseAndTickBehaveIdentically`）；时钟不动时剩余量不自减（`repeatedTickWithoutClockMoveDoesNotDecrementLeft`）。

## 环境与复现命令

```bash
export JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2
export ANDROID_HOME=/home/user/.toolchain/sdk
export PATH=$JAVA_HOME/bin:$PATH
./gradlew :app:testDebugUnitTest --offline   # 全量单测
./gradlew :app:assembleDebug --offline       # 构建 debug APK
```

- 基线（新增测试前）：**80** 用例，0 失败 / 0 错误。
- 本次全量：**86** 用例（新增 6），0 失败 / 0 错误；`assembleDebug` 成功，产出 `app/build/outputs/apk/debug/app-debug.apk`。
- 完整命令输出见同目录 `timer_test.log`。

---

## 逐条核验

### 语义 1：暂停 / 继续不重置

**要求**：开始计时 → 推进 600s → 暂停 → 暂停期间推进 300s → 继续；剩余量必须等于总时长 − 600s。暂停的 300s 不计入，且不得回到满值；继续后已消耗时长接着累计。

**实现当前做法**（`app/src/main/java/com/focus/app/core/TimerController.kt`）：

- 暂停分支：`toggleTimer()` 第 83–86 行，先把当前 `elapsedMs()` 落进 `_elapsedBeforePauseMs`，再置空 `_runningSinceMs`、`_running = false`。
- 继续分支：第 87–90 行，只记录新的 `_runningSinceMs = clock.nowMs()`，**不清零** `_elapsedBeforePauseMs`。
- 已消耗时长：`elapsedMs()` 第 63–67 行——无时间戳时直接返回暂停前累计值；有时间戳时返回 `累计值 + (now − since)`。暂停期间 `since == null`，流逝时间不进入累加。
- 剩余量：`timerLeftSec` 第 48–49 行，每次读取由 `总时长 − elapsedMs()/1000` 现算。

**测试断言**（`pauseResumeKeepsAccumulatedElapsedWithoutReset`）：

1. 进入 focus 相位（总时长 1500s），开始计时；
2. 时钟 +600s，暂停 → 断言剩余 = `1500 − 600 = 900`；
3. 暂停期间时钟再 +300s → 断言剩余仍为 `900`（暂停时间不计入）；
4. 继续 → 断言剩余仍为 `900`（未回到满值，未把暂停 300s 算入）；
5. 继续后再 +60s → 断言剩余 = `1500 − 660 = 840`（接着累计）。

**结论**：**成立**。暂停累计值在继续时被保留，暂停期间流逝不进入已消耗时长，无重置行为。

---

### 语义 2：后台 / 锁屏恢复按时间戳重算，不跳秒、不多扣

**要求**：开始计时后，进程被冻结 / 后台约 2 分钟（期间无任何 tick 回调），时钟直接跳到 +125s；回来一次脉冲后，剩余按真实流逝重算，不跳秒、不多扣。

**实现当前做法**（`TimerController.kt`）：

- 剩余量完全由时间戳推导：`elapsedMs()` 第 63–67 行；`timerLeftSec` 第 48–49 行。代码内**不存在**每秒自减计数器（见下方"反自减计数器审计"）。
- 到点判断：`tick()` 第 153–156 行，运行中比较 `elapsedMs() >= 总时长*1000`；不做逐秒递减。
- 服务脉冲入口：`TimerService.refresh()` 第 60–72 行，第 62 行调用 `st.pulse()`；服务通知每 5s 刷新一次（`REFRESH_INTERVAL_MS`，第 160 行），剩余仍走时间戳重算。

**测试断言**（`backgroundJumpRecomputesByTimestampNoSkipNoOvercharge`）：

1. 进入 focus（1500s），开始计时；
2. 时钟直接 +125_000ms（冻结期间无回调），调用一次 `pulse()`；
3. 接受范围写死为 `[total − 125, total − 124]`：
   - 理由：`timerLeftSec` 用 `floor(elapsed/1000)` 截断到整秒；脉冲在任意毫秒偏移触发时，`floor` 取值为 124 或 125。剩余不会小于 `total − 125`（不多扣），也不会大于 `total − 124`（不漏计 / 不跳秒）。
   - 本测试注入整 125000ms，精确值断言为 `total − 125 = 1375`。

**结论**：**成立**。后台冻结期间流逝的时间按墙钟时间戳一次性重算，既不逐秒跳变，也不会多扣。

---

### 语义 3：杀进程后恢复一致状态

**要求**：计时中持久化 → 构造全新的 `AppState` / `TimerController`（同一持久化快照 + 推进后的时钟）→ 断言相位、总时长、剩余量三者与"未杀进程直接推进到同一时刻"一致。

**实现当前做法**（`TimerController.kt`）：

- 落库：`persistTimer()` 第 197–207 行，持久化 `phaseIndex / totalSec / elapsedBeforePauseMs / runningSinceMs / running / taskId`。
- 重建：`restoreTimer()` 第 209–228 行；冷启动从 Store 读快照（含旧 `|` 文本格式迁移，第 231–241 行），还原相位、总时长、暂停累计、运行时间戳、运行态、任务 id。
- 恢复后剩余仍按时间戳现算（同语义 2 的 `elapsedMs()` / `timerLeftSec`）。
- 进程侧接线：`MainActivity.kt` 第 54–55 行重建 `AppState` 并写入 `AppHolder.state`；第 65 行若持久化计时在跑则重启前台服务。

**测试断言**：

- `killedProcessRestoresConsistentRunningState`（运行态被杀）：
  1. 共享 `MemoryStore`，A 在 focus 相位开始计时并绑定任务 `t1`；
  2. A 时钟 +360s 作为"未被杀、一直跑"的对照态；
  3. 用同一 Store + 10:06:00 墙钟构造全新 B（模拟冷启动）；
  4. 逐条断言 `B.timerPhase == A.timerPhase`、`B.timerTotalSec == A.timerTotalSec`、`B.timerLeftSec == A.timerLeftSec`、`B.timerRunning == A.timerRunning`、`B.timerTaskId == A.timerTaskId`，且 `B.timerLeftSec == 总时长 − 360`。
- `killedProcessWhilePausedRestoresAccumulatedElapsed`（暂停态被杀）：暂停累计 200s 后进程被杀，5 分钟后冷启动；断言恢复为非运行态，剩余 = `1500 − 200`，相位 / 总时长与对照态一致；死亡期间不计入。

**结论**：**成立**。运行态与暂停态两种被杀场景下，冷启动重建出的相位、总时长、剩余量均与对照态一致。

---

## 入口一致性：`pulse()` vs `tick()`

- `State.kt` 第 193 行 `internal fun tick() = vm.timer.tick()`；第 196 行 `fun pulse() = vm.timer.tick()`。两者都转发到同一个控制器 `tick()`，实现上无分叉。
- 测试 `pulseAndTickBehaveIdentically`：两个同构状态分别走 `pulse()` / `tick()`，断言相位、总时长、剩余量、运行态完全相等。
- **未发现两者行为不一致的缺陷。**

## 反自减计数器审计

- 代码扫描（`app/src/main/java`）：未发现 `left -= 1`、`--left`、`elapsed -=`、`Handler.postDelayed` 式逐秒递减；计时推进只出现在 `elapsedMs()` 的时间戳推导与 `tick()` 的到点比较里。
- 测试 `repeatedTickWithoutClockMoveDoesNotDecrementLeft`：时钟不动，重复 20 次 `tick()`，剩余量不得变化；若存在 `left -= 1` 式计数器，该用例将失败。
- 原理说明：若用逐秒自减计数器，后台 / 锁屏冻结期间回调不执行，回来计数器已落后真实流逝时间，继续跑会**多扣**；本实现改为"开始时间戳 + 总时长"重算剩余，冻结多久都按墙钟一次性校准，从根上消除该误差。

## 本次是否修改了实现

- **未修改** `TimerController.kt`、`TimerService.kt`，也**未修改** `State.kt`。三条语义在现有实现上即成立，无需为迁就实现调整测试。
- 不需要在 `State.kt` 补充任何转发：`tick()` / `pulse()` 转发链路已完整（`State.kt:193,196`）。
- 测试文件仅新增：`app/src/test/java/com/focus/app/core/TimerResumeTest.kt`。

---

## 单测可证明 vs 仍需真机 / CI 验证

### 纯 JVM 单测已经可复现证明

- 暂停 / 继续保留已消耗时长、暂停期不计入、不回满值；
- 后台 / 锁屏时间戳重算：不跳秒、不多扣（整秒精度内 ±1s 截断边界）；
- 杀进程冷启动：运行态 / 暂停态下相位、总时长、剩余量、任务 id 一致；
- `pulse()` 与 `tick()` 行为一致；时钟不动时剩余量不自减；
- 旧 `|` 文本快照迁移容错（既有 `MigrationPersistenceTest` 覆盖）。

### 仍需真机 / CI 验证（单测无法覆盖，**不得视为已真机验证**）

1. **常驻通知**：通知标题 / 下一段文案 / 剩余时间 `MM:SS` 的实际刷新节奏与展示；通知渠道重要性、震动、提示音是否生效。
2. **锁屏 / 息屏场景**：系统在息屏、Doze、后台限制下对前台服务协程的冻结程度；回到前台后剩余显示是否与重算一致。
3. **系统真实杀进程时机**：内存压力下被回收后，`START_STICKY` 是否重建、重建时机；`MainActivity` 冷启动恢复服务的实际链路。
4. **服务-only 重启缺口（观察项）**：若系统在没有 Activity 的情况下直接重建服务，`AppHolder.state` 为 `null`（`AppHolder.kt:9-12`），`TimerService.onStartCommand` 会停服（`TimerService.kt:45-48`）。该路径是否需要在服务重建时自行重建 `AppState`，需真机 / 后台回收场景确认，本次单测未覆盖。
5. **时区 / 时钟变更**：系统时区切换、DST、墙钟被用户回拨 / 前拨时的剩余表现（代码内对回拨有 `coerceAtLeast(0L)` 兜底，`TimerController.kt:65`，但前拨 / 跨时区未在真机验证）。
6. **相位到点提醒**：跨相位通知的高优先级、震动、铃声与点击跳转行为。

### 边界观察（非失败项，供后续评估）

- 长时间后台后到点落记录时，`recordCurrentPhase()`（`TimerController.kt:171-194`）按 `elapsedMs()` 记秒，**未把超时秒数封顶到相位总时长**；例如后台 1 小时回到一个 25 分钟 focus，落库记录可能超过 1500s。是否需要封顶，属业务策略，本次三条语义不要求。
- `elapsedMs()` 对墙钟回拨用 `coerceAtLeast(0L)` 兜底，避免负流逝。

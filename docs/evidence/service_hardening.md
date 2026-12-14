# 前台计时服务加固证据（TimerService 增量硬化）

> 范围：仅改动任务划定的文件域。`ui/`（含 `Glass.kt`）、`MainActivity.kt`、`AppHolder.kt`、
> `tools/`、`res/` 未触碰；`core/` 下除新建 `ServiceDecision.kt` 外未改既有文件。
> 基线工程 targetSdk 36 / minSdk 24，Java 17，离线构建。

## 1. 改动文件

- `app/src/main/java/com/focus/app/TimerService.kt`（顺序重排 / 类型声明 / 启动兜底 / job 防泄漏）
- `app/src/main/AndroidManifest.xml`（service 类型与 specialUse subtype 属性值；权限核对）
- 新增 `app/src/main/java/com/focus/app/core/ServiceDecision.kt`（纯逻辑决策，不触达 Android 框架）
- 新增 `app/src/test/java/com/focus/app/core/ServiceDecisionTest.kt`（JVM 单测）

## 2. 逐条硬化对照（原代码 → 异常 / API → 改后 → 保证）

### 2.1 先前台化，再判空停止（消除 5 秒超时崩溃）

- **原代码**：`onStartCommand` 先读 `AppHolder.state`，`st == null || !st.timerRunning` 时
  直接 `stopSelf()` 后 `return`；走到正常路径才调用两参 `startForeground(...)`。
  `refresh()` 内也存在 `state ?: run { stopSelf(); return }` 的空态停止路径。
- **会抛什么 / 在哪个 API 崩**：`android.app.ForegroundServiceDidNotStartInTimeException`
  （Android 12+ / API 31+）。经 `startForegroundService` 拉起后，系统要求 5 秒内调用
  `startForeground`；先 `stopSelf` 而未前台化，超时即由系统抛该异常。
- **改后**：`onStartCommand` 一进来先 `startForegroundCompat(...)`——`st` 非空用状态通知，
  `st == null` 用 `buildPlaceholderNotification()` 最小占位通知（不依赖 `AppState`，可显示）；
  前台化完成后，才按 `ServiceDecision` 分支决定 `stopSelf()` 还是进入刷新循环。
- **由什么保证**：代码顺序上 `startForeground` 先于任何 `stopSelf()`；占位通知保证空态也有
  可展示内容；决策与框架调用分离，`ServiceDecision.decide` 可单测。

### 2.2 前台服务类型显式声明（Android 14+ 类型校验）

- **原代码**：`startForeground(NOTIF_ID, buildStatusNotification(st))` 两参重载，未传
  `foregroundServiceType`。
- **会抛什么 / 在哪个 API 崩**：API 34 / Android 14+ 要求前台服务声明并传入匹配的类型；
  未声明类型、或清单类型与运行传入类型不一致时，系统在前台化阶段拒绝服务并抛
  `android.app.ForegroundServiceTypeNotAllowedException`（类型未允许 / 不匹配）。
- **改后**：统一走 `ServiceCompat.startForeground(this, NOTIF_ID, notification, type)`；
  `type` 在 `Build.VERSION.SDK_INT >= UPSIDE_DOWN_CAKE`（API 34）时取
  `ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE`，低版本传 `0`，由 `ServiceCompat`
  按系统版本兼容分发。
- **由什么保证**：运行传入类型与清单 `android:foregroundServiceType="specialUse"` 一致；
  `ServiceCompat` 内部对低版本做类型字段兼容处理，minSdk 24 可调用。

### 2.3 清单权限 / 类型 / specialUse 子类型属性

- **原代码**：`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`
  权限与 service 节点已在清单中；specialUse subtype 属性值原为 `"focus timer"`。
- **会抛什么 / 在哪个 API 崩**：API 34+ 缺 `FOREGROUND_SERVICE_SPECIAL_USE` 权限、缺
  `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 属性，或类型声明缺失，前台服务启动时被系统校验拒绝。
- **改后**：保留并核对三项权限；`<service>` 声明
  `android:exported="false" android:foregroundServiceType="specialUse"`，内部
  `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
  android:value="pomodoro-timer"/>`。`POST_NOTIFICATIONS`（API 33+ 运行期通知权限）仅保留
  权限声明，未改运行时请求流程。
- **由什么保证**：清单声明项与 2.2 的运行类型一一对应；静态 grep 可复核（见 §4）。

### 2.4 启动调用兜底（后台发起 FGS 被限不崩进程）

- **原代码**：`TimerService.start` 内 `ctx.startForegroundService(i)` 直接调用，无 try/catch。
- **会抛什么 / 在哪个 API 崩**：`android.app.ForegroundServiceStartNotAllowedException`
  （Android 12+ / API 31+）：应用处于后台等受限状态时发起前台服务，系统抛该异常，未捕获即崩。
  该异常类在 API 31 之前不存在，若在通用分支直接引用 / `catch`，低版本有
  `NoClassDefFoundError`（类加载期解析失败）风险。
- **改后**：`startForegroundService` 与低版本 `startService` 均用 `runCatching { ... }`
  包裹；失败回调 `reportStartFailure` 只记 `WarnLog.w`，不再次抛出、不崩进程。
  异常类型判定隔离在 `@RequiresApi(Build.VERSION_CODES.S)` 的 `isFgsStartNotAllowed`
  函数内，且外层先有 `SDK_INT >= S` 门控，低版本不触碰该类引用。
- **由什么保证**：受限场景降级为日志记录；异常类引用被版本门控 + 注解双重隔离；
  日志出口 `WarnLog` 本身在 JVM 桩环境用 `runCatching` 兜底。

### 2.5 防协程泄漏（重复 start 不叠加第二个刷新循环）

- **原代码**：`refreshJob = scope.launch { ... }` 赋值前未取消旧 job；重复 `start` 会让上一
  个刷新循环仍在跑，叠加成两个循环（重复刷新 / 重复通知 / job 泄漏）。`onDestroy` 原有
  `refreshJob?.cancel()` 与 `scope.cancel()`。
- **隐患性质**：非直接进程崩溃，但 job 泄漏与重复回调会放大通知与状态读取压力。
- **改后**：进入 TICK 分支先 `refreshJob?.cancel()`，再 `refreshJob = scope.launch { ... }`；
  STOP 分支与 `ACTION_STOP` 分支同样先取消 job；`onDestroy` 保持先终止 job 再 `scope.cancel()`。
- **由什么保证**：任意时刻只存在一个刷新 job；`ServiceDecision.shouldReplaceJob` 在决策层
  表达“需要先替换旧 job”的语义，由单测固定（见 §3）。

### 2.6 可测逻辑抽离

- **新增**：`core/ServiceDecision.kt`——`ServiceDecisionKind { TICK, STOP_SELF }` 与
  `ServiceDecision(kind, shouldReplaceJob)`；`decide(statePresent, timerRunning)` 为纯函数，
  不引用 Android 类型，可在 JVM 单测中直接断言。
- **新增**：`core/ServiceDecisionTest.kt`——覆盖状态存在性 × 运行态四组合，并断言重复
  TICK 决策仍要求替换旧 job（单 job 语义）。

## 3. 单测结果

命令（离线）：

```
export JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2
export ANDROID_HOME=/home/user/.toolchain/sdk
export PATH=$JAVA_HOME/bin:$PATH
./gradlew :app:testDebugUnitTest --offline
```

- 汇总：**97 个用例，0 失败，0 错误，0 跳过**（基线 86 用例 0 失败；本次净新增
  `ServiceDecisionTest` 5 个用例，其余增量来自并行任务）。
- `ServiceDecisionTest`：**5 / 5 通过**，覆盖：
  1. 状态缺失 + 未运行 → `STOP_SELF`，`shouldReplaceJob = false`；
  2. 状态缺失 + 运行态标志为真 → 仍 `STOP_SELF`，不启动 job；
  3. 状态存在 + 未运行 → `STOP_SELF`，不启动 job；
  4. 状态存在 + 运行中 → `TICK`，`shouldReplaceJob = true`；
  5. 连续两次 TICK 决策都要求替换旧 job（重复 start 只保留一个循环）。

## 4. 回归 grep 证据

### 4.1 类型与 ServiceCompat

```
$ grep -n "ServiceCompat.startForeground\|FOREGROUND_SERVICE_TYPE_SPECIAL_USE" \
    app/src/main/java/com/focus/app/TimerService.kt
83:            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
87:        ServiceCompat.startForeground(this, NOTIF_ID, notification, type)
```

### 4.2 清单前台类型

```
$ grep -n "foregroundServiceType" app/src/main/AndroidManifest.xml
26:            android:foregroundServiceType="specialUse">
```

### 4.3 启动调用被 runCatching 包裹

```
$ grep -n "runCatching" app/src/main/java/com/focus/app/TimerService.kt
208:                runCatching { ctx.startForegroundService(i) }
211:                runCatching { ctx.startService(i) }
```

### 4.4 旧 job 先于新赋值取消

```
$ grep -n "refreshJob?.cancel" app/src/main/java/com/focus/app/TimerService.kt
47:            refreshJob?.cancel()
66:            refreshJob?.cancel()
75:        refreshJob?.cancel()
187:        refreshJob?.cancel()
```

其中第 66 行（cancel）位于第 67 行 `refreshJob = scope.launch { ... }` 之前；
47 行属 `ACTION_STOP` 分支，75 行属 STOP_SELF 分支，187 行属 `onDestroy`。

## 5. 构建与闸门

- `./gradlew :app:assembleDebug --offline` → **BUILD SUCCESSFUL**。
- `./gradlew :app:testDebugUnitTest --offline` → **BUILD SUCCESSFUL**，结果见 §3。
- `python3 tools/spec_lint.py` → **FAIL 0 项，退出码 0**（WARN 886 项，均为既有的
  未登记文件 / 文案前缀等提示类项；本次新增 `core/ServiceDecision.kt` 触发 1 条未登记 WARN，
  未新增任何 FAIL，闸门未回退）。

## 6. 未覆盖 / 需真机或 CI 验证的项（诚实声明）

- **本机无 adb、无 `/dev/kvm`，未启动模拟器，也未连接真机**；前台服务在真实
  Android 12+（API 31/32）与 Android 14+（API 34）系统上的运行表现，本次只做到
  编译期静态加固 + JVM 纯逻辑单测，**未在设备上实测**。
- 以下路径需在 CI 真机 / 模拟器上回归确认，本证据**不声称“已验证不崩”**：
  1. `startForegroundService` 拉起后 5 秒内前台化的真实时序（含冷启动、进程重建）；
  2. API 34+ 上 `specialUse` 类型与 subtype 属性被系统接受，前台服务正常常驻；
  3. 后台受限场景发起服务时 `ForegroundServiceStartNotAllowedException` 被兜底为日志，
     进程不崩溃；
  4. 通知渠道、占位通知与状态通知在 API 33+ 通知权限授予 / 未授予两种状态下的展示；
  5. 重复进入计时（连续 start）时刷新循环唯一、无重复通知；
  6. `START_STICKY` 进程回收重建后，状态恢复与服务重启链路。
- 单测只覆盖 `ServiceDecision` 纯判定；`TimerService` 内绑定 Android 框架的调用
  （`ServiceCompat.startForeground` / 通知构造 / 服务生命周期）未在 JVM 单测中执行。

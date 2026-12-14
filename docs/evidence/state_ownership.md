# AppState 所有权迁移证据：全局静态持有 → AndroidViewModel 托管

> 范围：仅改动任务划定的文件域。`ui/`、`TimerService.kt`、`core/` 既有文件、`build.gradle.kts`、
> `tools/`、`res/` 均未触碰；未新增任何第三方依赖（无 Hilt / Koin）。
> 构建环境：JDK 17（`/home/user/.toolchain/jdk-17.0.21.1+2`），Android SDK
> `/home/user/.toolchain/sdk`，`--offline`。

## 1. 改动文件

- `app/src/main/java/com/focus/app/MainActivity.kt`
  - 新增 `private val vm: AppStateViewModel by viewModels()`；
  - 删除本地 `val st = AppState(applicationContext)` 自建路径，改为 `val st = vm.state`；
  - 状态发布改为 `AppHolder.publish(st)`（setContent 之前）。
- `app/src/main/java/com/focus/app/AppHolder.kt`
  - 由 `object { @Volatile var state: AppState? = null }` 改为**只读镜像**：
    对外只有 `val state: AppState? get()`；写入走 `internal fun publish(s)`，唯一写入点为 MainActivity。
- `app/src/main/java/com/focus/app/AppStateViewModel.kt`（新建）
  - `class AppStateViewModel(app: Application) : AndroidViewModel(app)`，
    `val state: AppState` 在 `init` 中以 `AppState(getApplication<Application>())` 构造；
    `onCleared()` 不保留悬挂引用。
- `app/src/test/java/com/focus/app/AppStateOwnershipTest.kt`（新建，JVM 单测）
  - 覆盖镜像初始为 null、发布同引用、重复发布覆盖、服务侧只读读取。

## 2. 改前 / 改后所有权图

### 2.1 改前（静态全局可写）

```
MainActivity.onCreate
  └─ new AppState(applicationContext)          ← Activity 自己创建，随 Activity 销毁/重建
       └─ 写入 AppHolder.state（静态 @Volatile var，任何代码都可改写）
            ├─ TimerService（只读）
            └─ 其他模块 / 后续代码（也可写，无约束）
```

- 创建者：MainActivity；持有者：静态 `object AppHolder`；无明确生命周期所有者；
- 风险：配置变更 / `recreate()` 时 Activity 重建会再 `new` 一个 AppState，旧实例被丢弃，
  内存进度丢失；静态变量可被任意位置改写，服务与界面可能拿到不同实例而错位。

### 2.2 改后（ViewModel 托管 + 只读镜像）

```
MainActivity（ViewModelStore 生命周期）
  └─ by viewModels() → AppStateViewModel（同一 Store 内唯一实例）
        └─ 持有唯一 AppState（创建者 = ViewModel，随 ViewModelStore 存活）
             └─ AppHolder.publish(state)   ← 唯一写入点，MainActivity.onCreate，setContent 之前
                  └─ AppHolder.state（只读 getter）
                       └─ TimerService（只读，无赋值路径）
```

- 创建者：`AppStateViewModel`；持有者：MainActivity 关联的 `ViewModelStore`；
  只读消费者：`AppHolder` 镜像 → `TimerService`；
- `AppHolder` 不再拥有状态，只是进程内只读桥接（保留原因见 §5）。

## 3. 为什么 recreate() / 语言切换后 AppState 不再重建

Android 的 `ViewModelStore` 与 `ViewModel` 生命周期独立于 Activity 实例：

1. 冷启动：`ViewModelProvider` 在当前 `ViewModelStore` 中找不到 key 对应实例，
   才通过 `AndroidViewModelFactory` 构造 `AppStateViewModel`，并在 `init` 里 `new AppState(...)`。
2. 配置变更（屏幕旋转、语言切换走 `activity.recreate()`）：系统销毁旧 Activity 实例，
   但**保留**其关联的 `ViewModelStore`；新 Activity 重建后 `by viewModels()` 从同一个 Store
   取回**同一个** `AppStateViewModel` 实例，`vm.state` 仍是原 AppState，不会再走构造路径。
3. 只有进程退出 / Store 真正销毁（`onCleared`）时，ViewModel 与 AppState 才随之释放。

改前 Activity 自己 `new AppState(applicationContext)`，Activity 一重建就必然再 new 一个，
内存进度（当前相位、计时剩余、未持久化的编辑）随之丢失；改后创建路径只存在于 ViewModel 首次构造。

> 语言切换路径：`SettingsScreen` 改语言后调用 `(ctx as? Activity)?.recreate()`；
> `attachBaseContext` 用 `applyOverrideConfiguration` 重挂语言配置。recreate 重建的是
> Activity 与 Compose 树，ViewModelStore 不销毁，因此 AppState 不重建。

## 4. 冷启动路径逐帧说明

1. `MainActivity.onCreate(savedInstanceState)` → `super.onCreate(...)`；
2. `CrashLog.install(...)` / `showLastIfAny` / `GlassConfig.checkPanic(...)` / `enableEdgeToEdge(...)`；
3. `by viewModels()` 取（必要时创建）`AppStateViewModel`；ViewModel 首次构造时在 `init` 内
   构造唯一 `AppState`；
4. `val st = vm.state` → `AppHolder.publish(st)`：**setContent 之前**尽早发布只读镜像，
   保证此刻起前台服务（含 `START_STICKY` 重建的服务）随时可读，不会静默拿到 null；
5. 通知权限申请、启动图标对账、按持久化 `timerRunning` 决定是否 `TimerService.start`；
6. `setContent { FocusTheme(st.palette) { st.TimerDriver(); AppShell(st) } }`；
7. 服务侧任意时刻通过 `AppHolder.state` 读到的都是 ViewModel 持有的同一实例。

## 5. 取舍：为什么保留 AppHolder 只读镜像，而不是彻底删掉

`TimerService` 是独立 Service 组件，不持有 Activity / ViewModel 引用；且可能在 MainActivity
可见之前由 `START_STICKY` 重建。若去掉静态桥接，服务在恢复路径上没有合法入口拿到当前状态，
会退化为「拿不到状态 → 静默停服」。因此保留 `AppHolder` 作为只读桥接，并把写入收敛到
`internal publish(...)` 唯一入口：对外只有只读 getter，服务侧无任何赋值路径。

## 6. 闸门结果（本机离线执行）

| 闸门 | 命令 | 结果 |
| --- | --- | --- |
| 构建 | `./gradlew :app:assembleDebug --offline` | **BUILD SUCCESSFUL** |
| 单测 | `./gradlew :app:testDebugUnitTest --offline` | **100 用例，0 失败，0 错误**（基线 97 + 新增 3） |
| 规范闸门 | `python3 tools/spec_lint.py` | **FAIL 0，退出码 0**（WARN 891，均为清单登记类提示，无 FAIL） |

留证：`state_ownership_build.log` / `state_ownership_test.log` / `state_ownership_lint.log` /
`state_ownership_grep.txt`。

## 7. 回归 grep（本机执行，详见 `state_ownership_grep.txt`）

### 7.1 `grep -rn "AppHolder.state =" app/src/main/java/`

- 结果：**0 处属性赋值**。属性已改为只读 `val`（`internal publish` 为唯一写入入口）。
- 唯一写入入口：`grep -rn "AppHolder.publish(" app/src/main/java/` → **1 处**，位于
  `MainActivity.onCreate`（setContent 之前，第 64 行）。

### 7.2 `grep -rn "AppHolder" app/src/main/java/com/focus/app/TimerService.kt`

```
51:        val st = AppHolder.state
101:        val st = AppHolder.state ?: run { stopSelf(); return }
```

两处均为**只读 getter**，无任何赋值。

### 7.3 `grep -rn "AppState(" app/src/main/java/com/focus/app/MainActivity.kt`

- 结果：**为空**。MainActivity 不再自建 AppState，构造只发生在 `AppStateViewModel.init`。

## 8. 单测覆盖与边界

JVM 单测 `AppStateOwnershipTest` 覆盖：
- 发布后镜像与源实例同一引用（`assertSame`）；
- 重复发布覆盖旧镜像；
- 服务侧只读路径读到同一实例。

「发布前为 null」只在全新进程成立；AppHolder 是进程级单例，套件内方法顺序不保证先于其它
发布用例，故未在套件内断言初始 null。

**无法在纯 JVM 单测内覆盖**（需仪器化测试 / CI 真机）：
- `AppStateViewModel` 构造依赖 Android `Application`，JVM 环境无法实例化；
- `ViewModelStore` 在配置变更后是否原样保留 ViewModel、AppState 是否不重建；
- 语言切换后服务通知与界面状态是否不错位。

## 9. 本机未覆盖项（需 CI / 真机验证，未在本机验证）

本机环境**无 adb、无 `/dev/kvm`**，以下行为**未在本机实测**，不得视为已验证：
- `recreate()`（屏幕旋转 / 语言切换）后 AppState 实例保持、内存进度不丢；
- 语言切换后通知文案、相位提醒与界面语言一致；
- 进程被系统回收后 `START_STICKY` 重建服务，从镜像读到恢复后的状态。

这些项需要在有设备 / 模拟器的 CI 环境或真机上回归确认。

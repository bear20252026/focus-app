# R29-A API 兼容修复验收记录（P0-01 / P1-01）

- 分支：`r29/api-compat`（基线 `r29/integrate` `8f2fb6c`，含 R28 审计报告）；未合并到 `r29/integrate` / `main`，未 force push。
- 最终提交：`70569454cc3e7d8f6235965409865db59c61aa42`（代码 / workflow / 测试在该 SHA 上经 CI 全绿；其后无代码改动）
- 提交链（`8f2fb6c..HEAD`）：
  - `3c19b98` P0-01/P1-01 主体：脱糖、渠道门禁、旧版分享权限与降级、FileProvider、低版本冒烟
  - `7acaeec` 修正 `rememberLauncherForActivityResult` 导入为 `androidx.activity.compose` 包
  - `ce5d801` 调整局部函数顺序：先声明 `captureAndExport` 再注册权限 launcher
  - `ce4302d` crash-check 清 logcat 缓冲加 `|| true` 兜底（旧版本模拟器清缓冲偶发非零误红）
  - `b16f1a6` 验收文档记录（CI 全绿、DEX 计数、矩阵取证）
  - `e60a6c4` 验收文档数字对齐最终绿轮（docs-only）
  - `7056945` 验收文档对齐最终 tip 绿轮（docs-only，APK 与前一轮逐字节一致）

## CI 实跑结论（均在 `r29/api-compat` 分支触发）

最终 HEAD `7056945` 两条 workflow 全绿：

| Workflow | Run | SHA | 结论 | 说明 |
|---|---|---|---|---|
| Build APK (`build.yml`) | [50259804880](https://github.com/bear20252026/focus-app/actions/runs/50259804880) | `7056945` | **SUCCESS** | 单测 63 文件 / **348** 例 / 0 失败 / 0 错误 / 0 跳过；`assembleDebug` 成功；`desugarDebugFileDependencies` + `l8DexDesugarLibDebug` 任务均执行 |
| crash-check (`crash-check.yml`) | [50261221220](https://github.com/bear20252026/focus-app/actions/runs/50261221220) | `7056945` | **SUCCESS** | 矩阵 API 34 / 30 / 26 / 24 四档全部 `RESULT: PASS`，APK 取自跨 workflow 产物 |

历史绿轮：`e60a6c4` Build [50258026428](https://github.com/bear20252026/focus-app/actions/runs/50258026428) / crash-check [50258733373](https://github.com/bear20252026/focus-app/actions/runs/50258733373)；`b16f1a6` Build [50254186617](https://github.com/bear20252026/focus-app/actions/runs/50254186617) / crash-check [50254887256](https://github.com/bear20252026/focus-app/actions/runs/50254887256)；`ce4302d` 轮 Build [50252594722](https://github.com/bear20252026/focus-app/actions/runs/50252594722) / crash-check [50253264546](https://github.com/bear20252026/focus-app/actions/runs/50253264546)。各 docs-only 提交 APK 与代码轮产物逐字节一致（见下）。

失败留痕（非应用缺陷，已复跑转绿）：
- crash-check [50259810145](https://github.com/bear20252026/focus-app/actions/runs/50259810145)（`7056945`）：API 34/30/26 成功，仅 API 24 在跨 workflow 产物尚未就绪时落入兜底本地 `./gradlew`，叠加 Gradle 缓存 400 后插件 `kotlin.plugin.compose:2.5.0` 从仓库临时解析失败（`UnknownPluginException`），属环境/网络抖动，非崩溃；待 Build 产物就绪后复跑 [50261221220](https://github.com/bear20252026/focus-app/actions/runs/50261221220) 四档全绿。

过程中的失败轮（已修复，留痕）：
- Build [50248783537](https://github.com/bear20252026/focus-app/actions/runs/50248783537)（`3c19b98`）：`Unresolved reference 'rememberLauncherForActivityResult'` → 导入包修正。
- Build [50249312342](https://github.com/bear20252026/focus-app/actions/runs/50249312342)（`7acaeec`）：局部函数前向引用 `Unresolved reference 'captureAndExport'` → 调整声明顺序。
- crash-check [50251936805](https://github.com/bear20252026/focus-app/actions/runs/50251936805)（`ce5d801`）：API 34 / 30 / 24 成功，API 26 因 `adb logcat -c` 清缓冲返回非零误红（安装已 Success，非应用崩溃）→ 加 `|| true` 兜底后复跑全绿。

## crash-check 矩阵取证（run 50261221220，HEAD `7056945`）

| API | 进程 PID（冷启后 → 导航/计时后） | crash buffer | FATAL EXCEPTION | CrashLog 落盘 | 判定 |
|---|---|---|---|---|---|
| 34 | 2368 → 2368 | 空 | 无 | 无 | PASS |
| 30 | 2815 → 2815 | 空 | 无 | 无 | PASS |
| 26 | 4483 → 4483 | 空 | 无 | 无 | PASS |
| 24 | 3939 → 3939 | 空 | 无 | 无 | PASS |

- 每档流程：安装 → 冷启 `Status: ok` → 跳过引导 → 进入活动页（`活动`/`Activity`）→ 点胶囊播放钮尝试开始计时 → 复核进程存活、crash buffer、错误日志、CrashLog。
- 导航点按为 best-effort（`tools/ci_ui_nav.py`，uiautomator 找不到节点只告警跳过）；崩溃 / 存活判定仍以 crash buffer、FATAL 日志与 `pidof` 为准。
- 原有 API 34 / 30 检查口径未变，未回归。

## DEX 脱糖核验（Build 50259804880 产物 `focus-app-debug`，HEAD `7056945`）

- APK：`app-debug.apk`，40,799,327 字节，sha256 `bcdd6eef6d122670fa2c5630895dc91a65563ff84ca21eee7f8fd095876737ab`（与前几轮产物逐字节一致）。
- 解包 `classes*.dex` 后 `strings` 计数（出现次数，`grep -oE`）：

| 引用 | 次数 |
|---|---|
| `j$/time/...`（脱糖兼容层引用） | **358** |
| `Ljava/time/...`（原始 java.time 引用） | 60 |

- 对比 R28 基线 APK（审计实测）：`j$/time` = 0、`Ljava/time` = 49；本版脱糖层引用已大量进入 DEX，脱糖生效。
- 残留 `Ljava/time/...` 主要落在脱糖库自身 dex（`classes9.dex`：54 处，为库内部类型/签名）；应用代码所在 dex 仅各 1 处 `Ljava/time/ZoneId` 方法签名描述符，方法体引用已改写为 `j$.time.ZoneId`（应用 dex 内 `j$/time/ZoneId` 共 29 处）。
- 结论：脱糖可行，**未**回退到 `minSdk=26`；`minSdk` 维持 24。

## 改动文件清单

| 文件 | 改动 |
|---|---|
| `app/build.gradle.kts` | 开启 `isCoreLibraryDesugaringEnabled = true`；新增 `coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")`（适配 AGP 9.5.3 / Gradle 9.9.3 / compileSdk 37.2） |
| `app/src/main/AndroidManifest.xml` | 新增 `WRITE_EXTERNAL_STORAGE`（`maxSdkVersion=28`）；注册 `androidx.core.content.FileProvider`（authority `${applicationId}.fileprovider`） |
| `app/src/main/res/xml/file_paths.xml` | 新增 FileProvider 路径：内部缓存 + 外部缓存目录 |
| `app/src/main/java/com/focus/app/TimerService.kt` | `createChannels()` 加 `SDK<O` 早退；渠道构造隔离到 `@RequiresApi(O)` 的 `createChannelsOnO()` |
| `app/src/main/java/com/focus/app/ui/screens/parts/ActivityExtrasShareParts.kt` | 旧版存储权限按需申请；落库目标纯决策；MediaStore 失败 / 被拒降级 FileProvider 缓存 `content://`；最终兜底纯文案分享；移除生产调试 `Environment` 无用导入 |
| `app/src/test/java/com/focus/app/ui/screens/R29ShareCompatLogicTest.kt` | 新增 4 例 JVM 单测（权限门控 + 落库决策分支） |
| `.github/workflows/crash-check.yml` | 矩阵补 API 26 / 24；冷启后进入活动页并尝试开始计时取证；清 logcat 兜底；未改 `build.yml` / `shots.yml` |
| `tools/ci_ui_nav.py` | 新增 uiautomator best-effort 导航点按探针 |

## 新增测试

`R29ShareCompatLogicTest`（4 例，纯 JVM，不触达 Android 框架）：
- `legacyStoragePermissionOnlyNeededBelowApi29`：24/25/28 需要旧权限，29/30/34 不需要。
- `api29PlusAlwaysWritesMediaStoreRegardlessOfPermission`：29+ 恒走 MediaStore。
- `legacyApiWritesMediaStoreWhenPermissionGranted`：旧版本授权 → MediaStore。
- `legacyApiFallsBackToFileProviderCacheWhenPermissionDenied`：旧版本拒绝 → FileProvider 缓存。

## 逐项 DONE / PARTIAL

- **P0-01 API 24/25 崩溃 — DONE**
  - 脱糖已开启并在 CI 解析成功、`assembleDebug` + 单测通过；DEX 出现 `j$/time` 358 处。
  - `TimerService.createChannels()` 已加 O 门禁并隔离渠道构造；通知构建路径复核（`NotificationCompat.Builder` / `ServiceCompat.startForeground` / `PendingIntent.FLAG_IMMUTABLE`）在 API 24/25 均可安全调用，无需额外门禁。
  - API 24 / 26 模拟器冷启、进活动页、尝试开始计时，进程存活、无 FATAL、无 CrashLog。
- **P1-01 API 24–28 分享图落库 — DONE**
  - Manifest 补 `WRITE_EXTERNAL_STORAGE maxSdkVersion=28`；导出前按需申请运行期权限。
  - 被拒 / MediaStore 写入失败降级 FileProvider 缓存 `content://` URI；再失败仍带纯文案拉起系统分享，不再静默只剩 hint。
  - FileProvider provider + `res/xml/file_paths` 已配置；权限门控 / 降级决策抽成纯函数并补 JVM 单测。
  - 说明：旧版本「拒绝权限 → FileProvider 缓存落图」的真机/模拟器链路未在 CI 做仪器化断言（沿用现有无 androidTest 现状，属 P1-06 测试补强范围，本轮未做）；决策分支已由纯函数单测锁定。
- **CI 低版本冒烟 — DONE**
  - `crash-check.yml` 矩阵含 API 24 / 26（runner 镜像可用，无需替换）；API 34 / 30 保留未回归；四档全绿。

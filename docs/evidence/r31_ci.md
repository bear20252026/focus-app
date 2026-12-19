# R31 CI 闸门 / Gradle 重试 / 截图 / androidTest 证据（issue #11 · Line D）

> 诚实性说明：本文件只记录**已经在 CI 上真实跑出**的结论。未验证 / 未完成项标注 PARTIAL 并附真实 run 链接与日志证据，不虚报。
> 本线不做 R31 最终 main 合并 / 最终验收（由 organizer 收口 versionCode 11 / versionName 2.0）；不改 `app/src/main` 产品代码，不改版本号。

## 1. 分支与基线

- 分支：`r31/ci-docs`
- 基线：`origin/main` `2e72687`（v1.9 / versionCode 10）
- 范围：CI 重试稳健性、androidTest 测试层补口、workflow 硬化核对、文档 / 截图证据归档。
- R31 并行线 A/B/C 仍在改产品代码；本线 androidTest 只补 CI / 测试层缺口，不为未合入基线的新功能（plannedMinutes、日期选择器、WeekStrip、Undo）提前写断言。

## 2. 改动文件清单

### 2.1 CI 重试（新增 wrapper + 接入）

- `tools/gradlew_retry.sh`（新增，可执行）
  - 有限重试的 Gradle 调用 wrapper：最多 **3 次**尝试（含首次），退避 **10s / 30s**（可用 `GRADLE_RETRY_MAX_ATTEMPTS` / `GRADLE_RETRY_BACKOFF_1` / `GRADLE_RETRY_BACKOFF_2` 覆盖）。
  - 仅对「网络 / 仓库解析类」瞬时失败重试，指纹：`Could not resolve`、`Could not GET`、`Could not download`、`Could not transfer`、`Connection reset`、`Connection timed out`、`Read timed out`、`Unknown host`、`Plugin [id:`、`502 Bad Gateway`、`503 Service Unavailable`、`504 Gateway Timeout`、`timed out`。
  - 编译错误、单测 / androidTest 断言失败等确定性失败**立即退出**，不重试、不刷额度；失败日志保留在临时文件供排查。
- 接入点（8 处 `./gradlew` 调用统一改走 wrapper）：
  - `.github/workflows/build.yml`：`:app:testDebugUnitTest`、`:app:assembleDebug`、`:app:assembleRelease`、`:app:connectedDebugAndroidTest`（android-test job runner script）。
  - `.github/workflows/crash-check.yml`：兜底 `:app:assembleDebug`。
  - `.github/workflows/shots.yml`：兜底 `:app:assembleDebug`。
  - `.github/workflows/release.yml`：`:app:assembleRelease`。

### 2.2 androidTest（测试层补口，未改产品代码）

- `app/src/androidTest/java/com/focus/app/ManifestContractInstrumentedTest.kt`（新增，2 例）
  - 分享降级 FileProvider：authority 必须为 `<package>.fileprovider`、非导出、授予 URI 权限（否则 `persistShareImageToCache` 的 content:// URI 无法被接收方读取）。
  - TimerService：已注册、非导出、前台类型 `specialUse`。

### 2.2b CI 判定工具（测试层，未改产品代码）

- `tools/ci_crash_check.py`：crash buffer / errors 判定按 `Process:` 包名过滤，只认 `com.focus.app` 崩溃；系统 PermissionController 等进程的 FATAL 记为 warn 噪声，不再误判本应用崩溃。

### 2.3 文档

- `docs/README.md`：文件数 / 版本基线核对刷新（主源码 96、JVM 单测 91、androidTest 4），注明 R31 收口升 11 / 2.0；补 Manifest 契约与重试 wrapper 说明。
- `docs/evidence/r31_ci.md`（本文件）。
- 回填 `docs/evidence/r30_ci.md` §3.3、`docs/evidence/r30_acceptance.md` §11 的最终 shots 结论。

## 3. CI 实跑记录（基线 `2e72687`，main）

### 3.1 Build APK（build.yml）

- run **50508866149**（main @ 2e72687）：https://github.com/bear20252026/focus-app/actions/runs/50508866149
- 结论：**success**（`build` job 与 `androidTest (emulator API 34)` job 均 success）。
- 单测：`UNIT_TEST_SUMMARY files=89 tests=483 failures=0 errors=0 skipped=0`。
- 静态闸门：`spec_lint` **FAIL 0 项 / WARN 1306 项，退出码 0**；theme / path / color / icon / launcher 资产断言全过；tools 单测 8 例 OK。
- APK 体积：debug **15,737,595 bytes（15.01 MiB）**，预算 52,428,800；release unsigned **2,514,057 bytes（2.40 MiB）**，预算 31,457,280，均在预算内。

### 3.2 crash-check（crash-check.yml）

- run **50508866119**（main @ 2e72687）：https://github.com/bear20252026/focus-app/actions/runs/50508866119
- 结论：**success**，矩阵 API 24 / 26 / 30 / 34 四档 cold-start 全部 success。

### 3.3 emulator-shots（shots.yml）— run 50508866144（rerun-failed-jobs 后 attempt 2）

- run：https://github.com/bear20252026/focus-app/actions/runs/50508866144
- 结构：2 job（`glass=auto` / `glass=static`）× 主题 light / dark；覆盖率闸门任一主题有效率 <90% 失败。
- **首次（attempt 1）**：auto success，**static failure**。初步定位为 Gradle 解析 `org.jetbrains.kotlin.plugin.compose:2.5.0` 插件 / 仓库瞬时失败（非编译 / 测试失败）；attempt 1 的 job 日志 GitHub API 仅保留最新 attempt，已不可回溯下载，根因按初步日志 +「未改任何代码、重跑即绿」佐证为瞬时网络 / 仓库问题。
- 已对失败 job 发起 `rerun-failed-jobs`（只重跑 static，不取消在跑的 auto）；**attempt 2 两个 job 均 success**，run 结论 **success**。

#### 覆盖率明细（闸门口径：排除 `zoom-*` 放大帧与 `-` 序列行；有效 = hit 1 且前台包 com.focus.app）

| 玻璃档位 | 主题 | 有效 / 总数 | 百分比 | 闸门 |
|---|---|---|---|---|
| auto | light | 30 / 30 | 100.0% | PASS |
| auto | dark | 30 / 30 | 100.0% | PASS |
| static | light | 32 / 32 | 100.0% | PASS |
| static | dark | 30 / 30 | 100.0% | PASS |

- Artifact：
  - `emulator-shots-auto`（artifact id **17320116594**，12,335,459 bytes，zip sha256 `cbed75490846775233c88c748dc3dbac72a3790d4865b878672f9cdad550649c`）。
  - `emulator-shots-static`（artifact id **17326888824**，12,029,261 bytes，zip sha256 `e61e5acaf52194b98dfaa8ebedb397124b702ab00cf5de65299c6aa0baa6e734`）。
- 崩溃 / 漂移核查：
  - `crash-buffer.txt` 四档均为空；`errors.txt` 无 `FATAL EXCEPTION` / `AndroidRuntime` 记录（仅 kvm 内核告警等噪声）。
  - `duplicates.txt` 四档均为空；md5 复现帧仅出现在**静态页豁免组**（顶栏复核帧、设置页滚动同态帧，manifest 标注 STATIC-SAME / STATIC-GROUP），非未检出的重复画面。
  - `FATAL.txt` 为探针导航 / 断言未达节点留痕（非 JVM 崩溃）：auto light 4 条、auto dark 4 条、static light 3 条、static dark 4 条；涉及 `dashboard-recent-bars`（近期活动卡滚不到可读区）、`add-kind-menu`（类型菜单未展开）、`add-wheel-*`（滚轮闭环 / 结束滚轮未命中）、`add-discard`（放弃更改胶囊未出现）。这些是探针覆盖盲点，不影响 manifest 闸门判定。

### 3.4 分支 Build（r31/ci-docs）

- run **50533646696**（branch @ `bfd83f07`）：https://github.com/bear20252026/focus-app/actions/runs/50533646696
- 结论：**success**（`build` job 与 `androidTest (emulator API 34)` job 均 success）。
  - 单测：`UNIT_TEST_SUMMARY files=89 tests=483 failures=0 errors=0 skipped=0`；spec_lint FAIL 0。
  - APK 体积：debug 15,737,595 bytes（15.01 MiB）、release unsigned 2,514,057 bytes（2.40 MiB），均在预算内。
  - androidTest：**11 例，0 失败 / 0 错误 / 0 跳过**（既有 9 例 + 新增 Manifest 契约 2 例，见 §4）。
  - 重试 wrapper 实跑：testDebugUnitTest / assembleDebug / assembleRelease 均 attempt 1/3 一次通过（未触发重试）。
- 备注：首推 `e15df2e` 的 Build 50532813373 失败于 androidTest 编译——新测试漏导入 `assertTrue`（编译错误，非运行失败）；`bfd83f07` 补导入后复跑转绿。
- 复跑 run **50534781723**（branch @ `78c9df6`）：https://github.com/bear20252026/focus-app/actions/runs/50534781723 ，**success**（build + androidTest 双 job），androidTest **11 例 0 失败**。

### 3.5 分支 crash-check（r31/ci-docs）

- run **50532813481**（@ `e15df2e`）：API 24 / 26 / 30 / 34 **全部 success**。
- run **50533646692**（@ `bfd83f07`）：**API 34 failure**，API 24 / 26 / 30 success。
  - 根因（job 155925535943 日志）：崩溃块 `Process: com.google.android.permissioncontroller, PID: 834`，`java.lang.NullPointerException` 于系统 PermissionController 的 `SmartUpdateMediatorLiveData` / `UserSensitiveFlagsUtils` 协程；**不是本应用进程崩溃**——本应用 CrashLog 落盘文件为空，无 `com.focus.app` 的 FATAL。
  - 性质：API 34 模拟器系统权限组件噪声污染共享 crash buffer；与本分支重试 wrapper / 产品代码无关（兜底 assembleDebug 未触发，APK 复用 build 产物）。同基线 APK 在 main 50508866119 与分支 50532813481 均四档全绿，佐证为偶发系统噪声。
  - 修复（`78c9df6`，`tools/ci_crash_check.py`，测试层工具）：crash buffer / errors 判定按 `Process:` 包名过滤，只认 `com.focus.app` 崩溃；无 `Process:` 行的旧格式块保守判为本应用，避免漏报。本地用合成 artifacts 验证：纯系统崩溃 → 过滤为 warn/PASS 路径；本应用崩溃 → 仍 FAIL。
  - 修复后复跑：run **50534781756**（@ `78c9df6`）：https://github.com/bear20252026/focus-app/actions/runs/50534781756 ，**API 24 / 26 / 30 / 34 全部 success**；API 34 判定 `crash buffer 为空`、`无本应用 FATAL EXCEPTION`、`无 CrashLog 落盘`，**RESULT: PASS**。

## 4. androidTest 审核结论（基线 2e72687，API 34 模拟器）

- 既有 9 例（main Build 50508866149 android-test job，0 失败 / 0 错误 / 0 跳过）：
  - `TimerServiceInstrumentedTest`（4）：服务 start/stop 生命周期与渠道注册（API 26+ 渠道 LOW / HIGH 重要性；API 24/25 无渠道 API 跳过渠道断言）、Focus→Short Break 完成相位文案、zh/en 相位文案、STOP 动作不走 FGS 兜底。
  - `ShareExportInstrumentedTest`（4）：API 29+ MediaStore 写入并回写 `IS_PENDING=0`、FileProvider 缓存兜底 content:// URI、无图 `text/plain` / 有图 `image/png`、旧版存储权限与分区存储分支决策。
  - `AccessibilityInstrumentedTest`（1）：可点击控件文本 / contentDescription 齐全、触摸目标 ≥48dp（排除系统权限弹层包）。
- 本线新增 `ManifestContractInstrumentedTest`（2）：FileProvider authority / 导出 / URI 权限、TimerService 注册 / 非导出 / specialUse 前台类型。
- 分支 Build 50533646696 实跑：androidTest 合计 **11 例，0 失败 / 0 错误 / 0 跳过**。
- API 档位口径：androidTest job 只在 **API 34** 模拟器跑；**API 24 / 26 / 30 / 34** 冷启矩阵由 crash-check.yml 覆盖（见 §3.2）。
- 说明：R31 新功能（plannedMinutes、日期选择器、WeekStrip、Undo）的 testTag / 无障碍断言由 C 线 `r31/ux-features` 在产品代码侧补；本线不越界改 `app/src/main`。

## 5. workflow 硬化核对

| 核对项 | 结论 |
|---|---|
| 跨 workflow 取 build 产物是否硬编码 numeric `workflow_id` | 已消除：shots / crash-check 均按 workflow 文件名 `build.yml` 动态解析同 commit 最近成功 run；`.github` 内无 numeric workflow id 硬编码（仅历史 run 号出现在注释里）。 |
| release.yml `versionName` 是否动态读取 | 是：默认从 `app/build.gradle.kts` 正则读取，`inputs.versionName` 仅作覆盖；artifact 名 `focus-app-release-<version_name>`。 |
| APK debug / release 体积预算是否生效 | 是：build.yml env `APK_DEBUG_BUDGET_BYTES=52428800`、`APK_RELEASE_BUDGET_BYTES=31457280`（可 repo vars 覆盖），闸门步骤超限即 `::error::` 退出 1。 |
| Gradle 瞬时失败重试 | 已接入 `tools/gradlew_retry.sh`（见 §2.1）。 |

## 6. 校验与本地口径

- `bash -n tools/gradlew_retry.sh` 通过；用 stub `gradlew` 三类分支本地验证：瞬时指纹 → 重试至 3 次后退出 1；确定性编译失败 → 立即退出 1；成功 → 退出 0。
- 本地无 Android SDK，**未在本地执行 gradle**；所有编译 / 单测 / androidTest / 模拟器截图 / Release 均在 GitHub Actions 实跑。
- 本地静态闸门复跑：theme_lint / path_lint / color_gate / icon_gate / check_launcher_assets / tools unittest / spec_lint 全部退出 0（spec_lint FAIL 0）。

## 7. 未完成 / 风险 / PARTIAL

1. **重试 wrapper 的重试路径未经长跑实跑**：`bash -n` + stub 三分支验证通过；分支 Build 50533646696 上各 gradle 任务均 attempt 1/3 一次通过，未触发重试。真实瞬时失败 → 自动退避重试的链路需后续 CI 观察。
2. **crash-check 包名过滤修复已复跑确认**：`78c9df6` 的 `ci_crash_check.py` 过滤逻辑本地合成 artifacts 验证通过；复跑 run 50534781756 四档全绿，API 34 RESULT: PASS。
3. attempt 1 static 失败的原始 job 日志已被 GitHub 最新 attempt 覆盖，API 不可回溯；瞬时根因为初步日志判断 + 重跑即绿佐证，未能逐行复核报错指纹。
4. 探针盲点（`dashboard-recent-bars` / `add-kind-menu` / `add-wheel-*` / `add-discard`）未在本轮修复：属产品交互 / 导航可达性问题，归 R31 功能线或后续轮次处理。
5. Release 真机签名 secrets 仍未配置；本轮未新跑 release.yml（基线 release 结论见 `r30_ci.md` §3.4）。
6. 本线不改版本号；versionCode 11 / versionName 2.0 由 organizer 在 R31 集成收口时统一更新。

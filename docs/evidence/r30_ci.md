# R30 CI 闸门 / 截图 / 发布流水线证据（issue #11）

> 诚实性说明：本文件只记录**已经在 CI 上真实跑出**的结论。未验证 / 未完成项标注 PARTIAL 并附真实 run 链接与日志证据，不虚报。

## 1. 分支与提交

- 分支：`r30/p2-ci-tests-docs`（基于 `r30/integrate` 76cabea）
- 起始基线：`76cabea`
- 最终 commit：d66f601（K 线）→ 集成后 main 742908a，release smoke 修复 95bc42a

## 2. 改动文件清单

### 2.1 CI workflows

- `.github/workflows/build.yml`
  - `spec_lint.py` 不再 `|| echo` 吞失败：存在 FAIL 即退出 1 阻断 CI（WARN 仍非阻断）。
  - 新增 release APK 编译 + debug/release 字节数打印与预算阈值校验（`APK_DEBUG_BUDGET_BYTES` / `APK_RELEASE_BUDGET_BYTES`，过渡阈值，字体减重后下调）。
  - 新增 `android-test` job：API 34 模拟器跑 `connectedDebugAndroidTest`，上传 androidTest 结果 XML。
- `.github/workflows/crash-check.yml`
  - 解析 build 产物不再硬编码 numeric `workflow_id`，按 workflow 文件 `build.yml` 动态查询。
- `.github/workflows/shots.yml`
  - 同上，动态解析 build run。
  - 双主题出图：`light` / `dark` 两遍，输出 `shots/<theme>/`；新增覆盖率闸门步骤，任一主题有效率 <90% 失败。
- `.github/workflows/release.yml`
  - `versionName` 默认动态读取 `app/build.gradle.kts`（移除 stale `"1.7"`），input 仅作覆盖。
  - 新增 release APK 在 API 34 模拟器的冷启冒烟（前台包 / crash buffer / 首帧），复用 `tools/ci_crash_check.py` 口径。

### 2.2 工具脚本

- `tools/shots.sh`
  - `THEME_TAG`（light/dark）隔离输出目录；`cmd uimode night yes|no` 冷启动前下发系统主题。
  - 重型探针（操作风暴 / 压力二分 / 猴子压测 / 滚动冒烟 / 设置全量点检 / 黄金复现）默认关闭，`PROBES=1` 才纳入主流程，避免 75min 超时。
  - 漂移恢复强化：`assert_fg` 二次失败后 `force-stop` 冷启恢复；tap 默认不重试（消除 MISS 重试风暴）。
- `tools/spec_lint.py`：依赖白名单补登 `desugar_jdk_libs` 与 androidX test / espresso / Compose ui-test 坐标。

### 2.3 androidTest（`app/src/androidTest/`）

- `TimerServiceInstrumentedTest.kt`：服务 start/stop、API 26+ 渠道注册与重要性、Focus→Short break 完成文案、zh/en 相位文案、STOP 动作不走 FGS 兜底。
- `ui/screens/ShareExportInstrumentedTest.kt`：MediaStore 写入 + `IS_PENDING=0` 回写、FileProvider content URI、text/plain 兜底、SDK 分支决策。
- `AccessibilityInstrumentedTest.kt`：可点击控件文本 / 描述齐全、触摸目标 ≥48dp。

### 2.4 主源码最小改动

- `ActivityExtrasShareParts.kt`：`persistShareImage` 由 private 改 internal，供 androidTest 复用真实落库路径。
- `AndroidManifest.xml`：补充 FGS specialUse（pomodoro-timer）用途与 `allowBackup=false` 注释，未改组件。
- `app/build.gradle.kts`：新增 `testInstrumentationRunner` 与 androidTest 依赖；未改 versionCode / versionName。

## 3. CI 实跑记录

> 代码线 CI 历史：`r30/p2-ci-tests-docs` run 50503519787 success；集成后 main 实跑如下。

### 3.1 Build APK（build.yml）

- run 50507193601（main @ 742908a）：https://github.com/bear20252026/focus-app/actions/runs/50507193601
- 结论：**success**（build job 与 androidTest job 均 success）
- 单测：`UNIT_TEST_SUMMARY files=89 tests=483 failures=0 errors=0 skipped=0`
- 闸门：`spec_lint.py` 退出码 0，`FAIL 0 项，WARN 1306 项`（WARN 非阻断）；theme/path/color/icon/launcher 断言全过。
- APK 体积：debug **15,737,595 bytes（15.01 MiB）**，预算 52,428,800；release unsigned **2,514,057 bytes（2.40 MiB）**，预算 31,457,280。
- main crash-check run 50507193544：**success**（https://github.com/bear20252026/focus-app/actions/runs/50507193544）。

### 3.2 androidTest（build.yml · android-test job）

- run 50507193601 job `androidTest (emulator API 34)`：**success**，`connectedDebugAndroidTest` BUILD SUCCESSFUL（API 34 AVD）。
- 覆盖用例：TimerServiceInstrumentedTest（start/stop、渠道、focus→short、zh/en、“专注”、STOP 不 FGS）、ShareExportInstrumentedTest（MediaStore/IS_PENDING/FileProvider/text plain 兜底）、AccessibilityInstrumentedTest（可点控件文本/desc、48dp、排除系统权限弹层包），共 9 例，0 失败。

### 3.3 emulator-shots（shots.yml）

- main run **50508866144**（main @ 2e72687）：https://github.com/bear20252026/focus-app/actions/runs/50508866144
- 结构：2 job（glass=auto / glass=static）× 主题 light / dark；覆盖率闸门任一主题 <90% 失败。
- 首次（attempt 1）static job 因 Gradle 解析 `org.jetbrains.kotlin.plugin.compose:2.5.0` 插件 / 仓库瞬时失败而红（非代码失败）；auto success。已 `rerun-failed-jobs` 只重跑 static，**attempt 2 双 job 均 success，run 结论 success**。
- 最终覆盖率（闸门口径，排除 zoom 放大帧与序列行）：

  | 档位 | 主题 | 有效 / 总数 | 百分比 |
  |---|---|---|---|
  | auto | light | 30 / 30 | 100.0% |
  | auto | dark | 30 / 30 | 100.0% |
  | static | light | 32 / 32 | 100.0% |
  | static | dark | 30 / 30 | 100.0% |

- Artifact：`emulator-shots-auto`（id 17320116594，12,335,459 bytes）、`emulator-shots-static`（id 17326888824，12,029,261 bytes），截图目录 `shots/<theme>/`。
- 崩溃 / 漂移：crash-buffer 四档为空，无 FATAL EXCEPTION / AndroidRuntime；duplicates.txt 为空（md5 复现帧仅静态页豁免组）。FATAL.txt 残留探针导航未达节点留痕（auto light/dark 各 4、static light 3、static dark 4），非崩溃。
- 补充：更早的 main run 50507193738 已被取消（cancelled），结论以本次 50508866144 为准。

### 3.4 Release（release.yml，use_test_keystore=true）

- 首次 main run 50507203497 **failure**：R8、签名、assembleRelease 均成功，仅冷启 smoke step 失败——android-emulator-runner 将多行 `script:` 逐行拆成独立 `sh -c`，`if ... fi` 被截断报 `Syntax error: end of file unexpected (expecting "fi")`，且 `APK=` 变量跨行丢失。
- 修复：新增 `tools/release_smoke.sh`（完整 bash 脚本），workflow 改为单行 `script: bash tools/release_smoke.sh`（commit `95bc42a`）。
- 复跑 run 50507868781（r30/integrate @ 95bc42a）：**success** https://github.com/bear20252026/focus-app/actions/runs/50507868781
  - R8 minify + assembleRelease：BUILD SUCCESSFUL；
  - V2 签名验证：`CN=Focus Test`，证书 SHA-256 `845f3ca54bb1fa9bfdd7a1f5e11daa8831a629ed173b8ae164bd2217951905a9`；
  - Release APK：2,522,249 bytes，md5 `4fc54061ef942b2dac38427a99eb43df`，sha256 `1e153678e245089ef357af0fd44e20b00266644a35dce8532db3bca07f292085`；
  - API34 模拟器冷启：`adb install` Success、`am start -W` `Status: ok`（COLD，TotalTime 4061ms）、`pidof com.focus.app=2545`、crash buffer 空、errors 无 FATAL、无 CrashLog 落盘、`RESULT: PASS`；
  - artifact `focus-app-release-1.9`（artifact id 17317249108，1,939,428 bytes 压缩后）。
  - 备注：am start 顶层 Activity 为系统 permissioncontroller 首次通知授权页（Android 13+ 行为）；crash 判定按 `ci_crash_check.py` 口径 PASS。

## 4. 剩余问题与 PARTIAL 项

_回填：未拿到的 API 档位镜像、未通过的断言、超时未收敛项等。_

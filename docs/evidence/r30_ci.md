# R30 CI 闸门 / 截图 / 发布流水线证据（issue #11）

> 诚实性说明：本文件只记录**已经在 CI 上真实跑出**的结论。未验证 / 未完成项标注 PARTIAL 并附真实 run 链接与日志证据，不虚报。

## 1. 分支与提交

- 分支：`r30/p2-ci-tests-docs`（基于 `r30/integrate` 76cabea）
- 起始基线：`76cabea`
- 最终 commit SHA：_push 后回填_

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

### 3.1 Build APK（build.yml）

- run ID / URL：_回填_
- 结论：_回填（success / failure）_
- 单测 / 闸门 / APK 体积：_回填_

### 3.2 androidTest（build.yml · android-test job）

- run ID / URL：_回填_
- 结论：_回填_
- 通过用例 / 失败用例：_回填_

### 3.3 emulator-shots（shots.yml）

- run ID / URL：_回填_
- 双档：auto / static；双主题：light / dark
- 覆盖率（有效数 / 总数 / 百分比）：_回填_
- 漂移 / FATAL / 重复画面：_回填_

### 3.4 Release（release.yml，use_test_keystore=true）

- run ID / URL：_回填_
- R8 / 签名 / 冷启冒烟结论：_回填_

## 4. 剩余问题与 PARTIAL 项

_回填：未拿到的 API 档位镜像、未通过的断言、超时未收敛项等。_

# D 维审计：测试 / CI / 仓库 / 发布 只读报告

- 审计对象：Focus App（原生 Android，Kotlin + Compose，单模块）
- 审计 worktree：`/home/user/Doubao/chats/38460199372331266/wt-r28-audit`，分支 `r28/audit`，HEAD `b4f30b1`（与 `origin/main` 一致）
- 审计时间：2026-12-18；仓库远端：`github.com/bear20252026/focus-app`
- 审计纪律：全程只读，未修改 `app/`、`tools/`、`.github/`、`gradle/` 任何代码或配置，未执行 `commit/push/checkout/reset`；仅写入本报告文件。Gradle 本地构建未实跑（见 §1 环境限制说明），测试数与 CI 结论以 CI 日志 + 源码静态统计交叉核实。

## 1. 范围与方法

### 1.1 覆盖范围
1. 单测盘点：`app/src/test`（63 个 `.kt`）与 `app/src/androidTest`（不存在），核对测试数、覆盖类/路径、脆弱断言；
2. CI 稳定性：`.github/workflows/` 下 3 个 workflow（`build.yml` / `shots.yml` / `crash-check.yml`），并用 `gh api` / 任务日志逐 job 复核 2026-12-17 推送窗口内的失败 run；
3. 兼容性：`minSdk/targetSdk/compileSdk` 与 API 24–28 兼容代码审查（MediaStore/Scoped Storage、通知渠道、前台服务类型、权限、PendingIntent flag、`java.time`、Compose 版本要求）；
4. 仓库卫生：分支、worktree、误提交产物、`docs/evidence` 现状、`.gitignore`、仓库体积与大文件；
5. 发布就绪度：版本/签名/混淆/Release 构建、release workflow、包体与性能红线证据；
6. 本地验证：核对 `docs/evidence` 中 R27/R28 验收声明与实际 CI run、commit sha、APK 校验值是否一致。

### 1.2 方法与命令证据
- 测试统计：`grep -rE '^\s*@Test' app/src/test | wc -l`、`grep -rn '@Ignore|Thread.sleep|Robolectric'`、逐文件 `@Test` 计数；
- CI 复核：`gh api repos/bear20252026/focus-app/actions/runs/<id>`、`/jobs`、`/jobs/<id>/logs`（日志落 `/tmp/audit-logs/`，未写入仓库）；
- 静态校验脚本本地实跑：`python3 tools/{theme_lint,spec_lint,color_gate,icon_gate,check_launcher_assets,path_lint}.py`；
- 仓库：`git branch -a/-r`、`git log --oneline --graph`、`git worktree list`、`git rev-list --count <branch> ^origin/main`、`git ls-files`、`git cat-file --batch-check` 历史大 blob 扫描；
- 声明核对：R27 文档引用的 run 号逐条 `gh api` 复核结论/sha；R27 APK 本地 `md5sum/sha256sum` 复核。

### 1.3 环境限制（如实说明）
- 本机默认 `java` 为 11，工具链 JDK17 位于 `/home/user/.toolchain/jdk-17.0.21.1+2`；本轮未执行 `./gradlew :app:testDebugUnitTest` / `assembleRelease`，避免在未审计环境写入 `app/build/` 并触发依赖下载。本地测试数与 CI 结果一致性以「源码 `@Test` 计数 = CI XML 汇总数」交叉核实（见 D-07 与 §3）。
- API 24/25 兼容结论为静态代码阅读判断，未在真机/低版本模拟器实测；相关条目已在「影响」中标注验证边界。

---

## 2. 发现表（按 P0 > P1 > P2 排序）

### 统计概览
| 级别 | 数量 | 编号 |
|---|---|---|
| P0 | 0 | — |
| P1 | 5 | D-01, D-02, D-03, D-04, D-05 |
| P2 | 7 | D-06, D-07, D-08, D-09, D-10, D-11, D-12 |

> 严重度口径：P0=崩溃/数据丢失/核心流程完全不可用/隐私安全/主分支 CI 或发布被阻断；P1=明显功能缺陷/明确规范违背/关键性能红线或关键路径无有效测试；P2=代码质量、可维护性、轻微视觉/文案/重复实现。本轮未发现可证实的 P0。

---

### D-01 〔P1〕emulator-shots 全量模式在 main 推送连续红牌，导航漂移导致有效率不达标，且无重试/超时兜底

**证据**
- 失败 run（均为 `push` 事件、`main` 分支、双 matrix job 同时失败）：

  | Run ID | head_sha | 结论 | 耗时 | 失败步骤 |
  |---|---|---|---|---|
  | [50079459806](https://github.com/bear20252026/focus-app/actions/runs/50079459806) | 5b4273b | failure | — | step 11 Capture screens |
  | [50080667832](https://github.com/bear20252026/focus-app/actions/runs/50080667832) | 82cfe11 | failure | 2h29m | step 11 Capture screens |
  | [50093448563](https://github.com/bear20252026/focus-app/actions/runs/50093448563) | b4f30b1 | failure | 1h49m1s | step 11 Capture screens（auto `154445551501`、static `154445551740` 均 failure） |

- 50093448563 auto job 步骤结论（`gh api .../jobs/154445551501`）：步骤 1–10 全 success，步骤 11 `Capture screens on emulator` failure（`15:52:40 → 17:37:20`，约 1h44m），步骤 12 Upload screenshots success。
- 失败直接原因（日志 `/tmp/audit-logs/auto_job.log` 节选，17:37:19）：
  ```
  [shots] 有效图 9 / 期望 28
  [shots] 有效率 0.32
  [shots] FATAL: 有效率低于 90%
  ##[error]The process '/usr/bin/sh' failed with exit code 1
  ```
  前一次 82cfe11 run 日志：`有效图 0 / 期望 23`、`有效率 0.00`、`FATAL: 有效率低于 90%`。
- 漂移现场：onboarding 01/02/03、dashboard 04、timer-sheet 23 命中；tasks 子页（07/08/09/10/11/12）、activity（13/14/16/17/18）、share 19、add 20/21/22、settings 24/25/27、year-overview 28 全部 `hit=0`。16:31 任务页指纹 dump 里现存层级为外观弹层内容（`外观 / 主题预览 / 浅色 / 深色 / 经典 / 自动切换深色`），说明点击底栏「任务」后页面未切走，脚本在错页上继续坐标点击并级联漂移。
- 模拟器与 APK 健康：boot 27s 完成（`Boot completed in 26660 ms`），稳定探针 3 次通过；APK 复用 build 产物成功（step 7 Resolve APK success，15:50:30→15:52:38）。**失败不在编译、不在启动崩溃、不在模拟器拉起**，而在 `tools/shots.sh` 的坐标/文本导航与页面指纹复核环节。
- 对照：窗口内唯一 success 的 shots run [50089899881](https://github.com/bear20252026/focus-app/actions/runs/50089899881)（r28/integrate, 6200151）经日志核实为 `workflow_dispatch` 且 **`R27_ONLY: 1`**（定点子集模式，`R27_ONLY 全部断言通过`），**并未跑全量 28 屏序列**；不能作为「全量流水线已绿」的证据。
- 代码回归 vs flake 判定：`git diff --stat 6200151 b4f30b1 -- app/src/main tools/shots.sh` 为空（两提交间应用代码与脚本无差异），但全量模式在 6200151 上未被执行过，因此现有日志**不足以**把失败定性为应用代码回归；更像是导航脚本对页面状态/时序敏感的 flake + 缺少恢复重试放大。需在模拟器上复现全量序列确认。

**影响**
- main 分支每次推送都有一条红 workflow，出图验收闸门事实上长期不可用；每次失败浪费约 1.8–2.5h 模拟器时长与矩阵双份资源；全量视觉回归（R25 滑动黄金、R27 定点、分享四页）在 CI 上得不到持续保护。

**可落地修复建议**
1. 先在本地/模拟器按全量模式复现 `bash tools/shots.sh`，定位首个未命中屏（07-tasks）前的页面状态：是底栏 tab 紧凑态丢标签、弹层未关、还是点击坐标落在错误控件上；
2. `ensure_tab/ensure_page` 指纹不符时增加「回主入口 → 等稳定 → 重试」的有限次重试（当前 `ensure_tab` 仅 2 次 tab 点击，`ensure_page` 仅 1 次 `recover_from_drift`），并把连续 miss 的屏单独记录为可豁免 flake；
3. 给 shots job 补 `timeout-minutes`（当前未设，见 D-07），避免单次漂移拖到近 2h；
4. 在 workflow 层对全量 shots 增加「失败自动重跑 1 次」（或区分 flake/断言失败），并把有效率阈值与已知 miss 屏写入 manifest 供回溯。

**验证方式**
- 复现后全量模式双 matrix job `有效率 ≥ 0.90`、`FATAL.txt` 为空；连续 2–3 次 main 推送 shots 全绿；对比修复前后 manifest 的 `hit` 列。

---

### D-02 〔P1〕minSdk 24 但核心时间计算使用 `java.time`，未开启 coreLibraryDesugaring，API 24/25 存在运行时崩溃风险

**证据**
- `app/build.gradle.kts:16` `minSdk = 24`；依赖块（`:57–66`）仅有 `core-ktx / activity-compose / compose-bom / foundation / material3 / junit`，**未声明 `coreLibraryDesugaring`**，`compileOptions` 也未配 `isCoreLibraryDesugaringEnabled = true`。
- 核心时间源 `app/src/main/java/com/focus/app/core/Clock.kt:3–6`：
  ```kotlin
  import java.time.Instant
  import java.time.LocalDate
  import java.time.ZoneId
  import java.time.ZonedDateTime
  ```
  `:49–58` 直接调用 `LocalDate.ofInstant / LocalDate.parse / atStartOfDay / ZonedDateTime.ofInstant`。
- 同样引用 `java.time` 的主源码：`core/Data.kt`（LocalDate/ZoneId）、`core/ActivityRepository.kt:82`、`core/TasksFab.kt:3`、`core/AppSelectors.kt:3`、`core/ActivityDateTitle.kt:3`、`ui/screens/ActivityParts.kt:101`、`ui/screens/parts/ActivityExtraCards.kt:44`、`core/LocaleHelper.kt:105`。
- `java.time` 是 API 26（Android 8.0）系统类；minSdk 24/25 上无系统实现，未脱糖时首次加载/调用即抛 `NoClassDefFoundError`/`ClassNotFoundError`。

**影响**
- 在 API 24/25 设备上，任何触发日期/时区/记录归属日计算的路径（活动统计、日期标题、周柱、记录落库）都可能崩溃。此为静态阅读结论，未在 API 24/25 真机实测；CI 模拟器仅 API 30/34（见 D-01 环境），覆盖不到该区间。

**可落地修复建议**
1. 二选一：(a) 开启 Java 8+ API 脱糖——`isCoreLibraryDesugaringEnabled = true` 并加 `coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.x")`；或 (b) 若不打算支持 24/25，把 `minSdk` 提到 26；
2. 脱糖后在 CI 矩阵补一台 API 24/25（或 26 边界）冷启 + 进活动页冒烟。

**验证方式**
- `assembleDebug` 脱糖配置生效；API 24/25 模拟器冷启、进任务/活动页不崩；`git grep java.time` 清单逐项确认有兼容路径。

---

### D-03 〔P1〕`TimerService.createChannels()` 未做 API 26 门禁，低版本创建通知渠道有类缺失风险

**证据**
- `app/src/main/java/com/focus/app/TimerService.kt:47–50`：
  ```kotlin
  override fun onCreate() {
      super.onCreate()
      createChannels()
  }
  ```
  `createChannels()`（`:188–208`）无条件构造 `NotificationChannel(...)` 并调用 `notifyManager().createNotificationChannels(...)`。`NotificationChannel` 与 `createNotificationChannels` 均为 API 26+。
- 对照：服务启动侧已有门禁——`:230` `if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService else startService`；`:243` 对 `ForegroundServiceStartNotAllowedException` 做了 S 分支隔离。唯独渠道创建缺 SDK 判空。

**影响**
- API 24/25 上服务 `onCreate` 解析 `NotificationChannel` 类时可能抛类缺失错误，导致计时前台服务起不来。与 D-02 同属低版本兼容盲区，CI 未覆盖 24/25。

**可落地修复建议**
- `createChannels()` 入口加 `if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return`；渠道创建整体隔离到 O+ 分支。

**验证方式**
- API 24/25 模拟器启动计时服务不崩；API 26+ 渠道仍正常创建（通知栏可见两个渠道）。

---

### D-04 〔P1〕关键路径测试覆盖存在缺口：无障碍、Service 生命周期、分享真实导出、若干 core 类无有效测试；且无任何仪器化测试

**证据**
- 目录盘点：`app/src/test` 63 个 `.kt`；`app/src/androidTest` **目录不存在**（`find app/src/androidTest -type f` 为空），即 0 个仪器化测试。
- 无障碍：`grep -rlnE "accessibility|a11y|contentDescription" app/src/test` **0 命中**；无触控目标 ≥44dp、装饰图标 `contentDescription=null`、读屏顺序等断言（`spec_lint` 人工清单第 8 项亦标注未静态覆盖）。
- TimerService 生命周期：测试仅引用纯策略/构造器——`core/R21ServiceTest.kt`（11 例，测 `ServicePolicy.shouldStartForeground/shouldPostFinish/crossedPhases`、`NotifyBuilder` 规格、`PhaseLabels`）、`AppStateOwnershipTest.kt:50`（注释「模拟 TimerService.refresh()/onStartCommand() 的只读路径」，非真实服务）。`onStartCommand` 决策落地、`startForeground` 调用、通知真实下发、`START_STICKY` 重建、`onDestroy` 协程取消均无测试。
- 分享导出：`ui/screens/R28ShareExportLogicTest.kt`（9 例）只覆盖命名 / LIKE selection / 保留 12 张 / API29 门控 / 四页规格纯函数；`ShareImageRenderer` 离屏 Compose 渲染、MediaStore 真实写入与回读、`EXTRA_STREAM` 分享链路由无单测/仪器测试覆盖（`R27ShareCardSpecTest.kt` 同样只测 spec 映射）。
- 0 测试引用的主源码类（`grep -rl` 实测）：`core/CrashLog.kt`、`core/Logger.kt`、`core/OrgJson.kt`（org.json 编解码，注明仅供设备运行）、`core/PanicFlags.kt`、`core/DesignTokens.kt`。
- 已覆盖较好的关键路径（详见 §3）：计时暂停/继续/后台时间戳重算/杀进程恢复/反自减、迁移与 JSON 容错、DST 与周起始、主题令牌成对、活动排序与日期边界。

**影响**
- 服务重建、通知行为、分享导出这些「出问题即核心流程不可用/数据外泄」的路径缺回归网；无障碍在无测试约束下易随改版回退。

**可落地修复建议**
1. 补仪器化测试（androidTest）：TimerService 启停/通知存在性/重建恢复；分享 PNG 真实落 MediaStore 并回读 URI；
2. core 层为 `PanicFlags`（熔断开关读写/版本解除）、`CrashLog`（last.txt 读写）补纯 JVM 单测（注入 Store）；
3. 把无障碍基线（点击目标尺寸、装饰节点无 label、关键控件可读）纳入 `spec_lint` 或仪器断言。

**验证方式**
- 新增 androidTest 在 CI 模拟器通过；`grep` 复查上述类在 test 目录有对应引用；服务/分享路径改动有失败可复现的断言锁。

---

### D-05 〔P1〕发布就绪度不足：release 未签名、未混淆、无 release workflow、无 release 密钥注入通道

**证据**
- `app/build.gradle.kts:38–41`：
  ```kotlin
  release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
  }
  ```
  `release` **未配置 `signingConfig`**；`app/proguard-rules.pro` 为 0 字节空文件。
- 签名目录 `keystore/` 仅 debug 凭据：`focus-debug.jks` + `keystore.properties`（storepass/keypass `focusdebug2026`），`keystore/README.md` 明示「只签 debug 包，禁止用于 release」。`git ls-files` 未发现任何 release 密钥/`.jks`（除 debug 外）。
- CI 仅 3 个 workflow：`Build APK`、`crash-check`、`emulator-shots`（`gh api .../actions/workflows` 核实），**无 release / 打包 / 上架 workflow**；`build.yml` 只 `assembleDebug`（`:57`），无 `assembleRelease`。
- 版本：`versionCode = 8`、`versionName = "1.7"`（`:18–19`），`applicationId = com.focus.app`。

**影响**
- 当前无法产出可上架的签名 Release 包；即便本地 `assembleRelease` 成功，产物为未签名/未混淆调试态，不具备发布条件；缺 ProGuard 规则也意味着混淆开启后有反射/资源被裁风险。

**可落地修复建议**
1. 生成独立 release keystore，经 CI Secrets（`KEYSTORE_FILE/STORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD`）注入，`release.signingConfig` 读取 Secrets，不入库；
2. 开启 `isMinifyEnabled = true`（按需 `shrinkResources`），补齐 `proguard-rules.pro` 保留规则（Compose 枚举/序列化/反射点）；
3. 新增 release workflow：打 release 包 → 签名 → 校验证书指纹 → 归档 APK/AAB；
4. 发版前确认 targetSdk 36 上架合规项（通知权限、FGS 类型声明已具备，见 §3）。

**验证方式**
- CI 产出签名 Release 包，`apksigner verify` 通过；release 包 R8 混淆后启动/主流程冒烟通过；keystore 私钥不进 git 历史。

---

### D-06 〔P2〕三个 workflow 的 push 触发分支 glob 过窄，未覆盖 r23–r28 等新分支命名

**证据**
- `build.yml:10`：`branches: [ main, 'r18/**', 'r20/**', 'r21/**', 'r22/**', 'integrate/**' ]`；
- `shots.yml:16`：`branches: [main, emulator-shots, 'r20/**']`；
- `crash-check.yml:14`：`branches: [ main, 'r20/**' ]`；
- 三者 `pull_request` 均仅 `branches: [ main ]`。
- 现存远程分支：`origin/main`、`origin/r25/c-glass`、`origin/r28/dark-tokens`、`origin/r28/integrate`、`origin/r28/refactor-screens`、`origin/r28/share-export`。推到 `r28/**` 分支时，build/shots/crash-check 的 push 触发均不匹配（仅当开 PR 到 main 才走 build.yml 的 PR 分支）。

**影响**
- 特性分支在合并前拿不到推送级单测/出图/冷启反馈；分支命名一旦变化（如 r29/**），闸门静默失效。

**可落地修复建议**
- 统一 push 分支清单为 `[main, 'r*/**', 'integrate/**']` 或显式补齐 `r23/**…r28/**`；在 build.yml 增加分支触发覆盖的自检（PR 必跑 + 常用特性前缀 push 跑）。

**验证方式**
- 推一个 `r28/**` 测试分支，观察 3 个 workflow 按预期触发；`gh api .../actions/runs` 核对事件与分支。

---

### D-07 〔P2〕CI 缺并发控制、job 超时与产物保留策略配置

**证据**
- 三个 workflow 内 `grep -nE "concurrency|timeout-minutes|retention-days|cancel-in-progress"` **全部无命中**。
- `shots.yml` 矩阵 `glass-tier: [auto, static]`（`:42`）双 job 并行，无 `concurrency` 组；同分支新推送不会取消旧运行，叠加排队。
- 产物：`focus-app-debug`、`unit-test-results`、`emulator-shots-auto/static`、`crash-evidence-api34/30` 均用 `actions/upload-artifact@v4`，未设 `retention-days`（走默认 90 天）。
- 模拟器启动超时 `emulator-boot-timeout: 900`（`shots.yml:136`）已设，但 job 级 `timeout-minutes` 缺失；D-01 单次漂移可拖近 2h49m。

**影响**
- 旧运行堆积占用额度；长时间漂移 job 无硬性熔断；产物保留期不可控。

**可落地修复建议**
- 各 job 加 `timeout-minutes`（shots 建议 150–180，build/crash-check 60）；
- 加 `concurrency: { group: <workflow>-<branch>, cancel-in-progress: true }`；
- 对 debug APK / 截图产物显式 `retention-days`（如 14–30 天），单测 XML 可更短。

**验证方式**
- 再次推送时旧 run 被取消；job 超时后系统硬停；产物在设定天数后清理。

---

### D-08 〔P2〕5 个静态校验脚本未接入 CI；本地实跑结果：theme/asset 闸门通过，spec_lint 有 1240 条 WARN，color/icon 闸门因缺实现图处于休眠

**证据**
- CI 实际调用的静态脚本仅：`path_lint.py`（`shots.yml:68`、`crash-check.yml:47`）、`ci_crash_check.py`（`crash-check.yml:107`）。
- 未接入 CI 的脚本：`theme_lint.py`、`spec_lint.py`、`color_gate.py`、`icon_gate.py`、`check_launcher_assets.py`。本地在 worktree 根目录实跑结果：

  | 脚本 | 退出码 | 实跑结论 |
  |---|---|---|
  | `theme_lint.py` | 0 | `PASS theme audit: no hardcoded theme accent in UI layer` |
  | `spec_lint.py` | 0 | `FAIL 0 项，WARN 1240 项`（Foundation 93 / Shell 129 / A 736 / B 41 / C 139 / D 47 / E 50） |
  | `check_launcher_assets.py` | 0 | 30 个位图 + Manifest/alias 引用全部 PASS |
  | `color_gate.py` | 0 | 全部通过，但 12 色 + 实现图多为「实现图缺失 / N/A」，闸门未真正比对像素 |
  | `icon_gate.py` | 2 | 实现接触表 `docs/shots/impl/icons-impl.png` 缺失，脚本休眠（exit 2 环境/资产错误） |

**影响**
- 主题硬编码、图标资源齐全性、规范前缀等闸门只在本地手动跑，CI 不拦截回归；1240 条 WARN 是历史积压，当前不阻断但需排队清理；color/icon 门禁缺基线图，形同未启用。

**可落地修复建议**
1. 在 `build.yml` 单测后串接 `theme_lint.py`、`spec_lint.py`、`check_launcher_assets.py`（FAIL 即红，WARN 暂不阻断）；
2. 补齐 `docs/shots/impl/` 基线接触表/实现图，唤醒 `icon_gate`、`color_gate`；
3. 建 spec_lint WARN 清理清单，按 owner 分批收敛。

**验证方式**
- 人为引入一处硬编码蓝色/删一个 mipmap，CI 对应闸门变红；`spec_lint` WARN 数随迭代下降。

---

### D-09 〔P2〕部分测试依赖系统默认时区/默认时区解析时间戳，非 UTC 环境存在边界漂移隐患

**证据**
- 共享辅助 `core/TestTimes.kt:8–12`：`epoch(iso)` 用 `SimpleDateFormat` + `TimeZone.getDefault()` 解析固定时间戳；全套测试的固定时刻都经此入口。
- 直接取 `ZoneId.systemDefault()` 的测试：`core/ActivityRangeBarsTest.kt:18,58`、`core/R27CrossPageLinkageTest.kt:11`、`core/R21RepoLogicTest.kt:22`、`core/CoreV2Test.kt:23`、`core/R27TasksFabTest.kt:9`。
- `core/R27ActivityDateTitleTest.kt:25,32` 用 `Asia/Shanghai` 构造 `Calendar`，而被测格式化侧未显式固定时区；跨午夜/跨日断言在系统时区与构造时区不一致时可能偏移一天。
- 已核实无此类问题：0 个 `@Ignore`、0 处 `Thread.sleep`；`Robolectric` 仅出现在 `R23LocaleContextTest.kt:14` 注释中，无依赖引用、无 Android 框架重依赖（纯 JVM 策略）。

**影响**
- CI runner 通常为 UTC，当前 344 例全绿；换到非 UTC（尤其负时区）开发机或本地化构建时，跨日/DST 边界用例可能偶发红，属可维护性/稳定性隐患。

**可落地修复建议**
- 测试时钟与被测时区统一注入固定 `ZoneId`（如 `UTC` 或 `Asia/Shanghai`），`epoch()` 辅助也显式指定时区；日期边界用例在断言里写明时区口径。

**验证方式**
- 以 `TZ=America/Los_Angeles ./gradlew testDebugUnitTest` 复跑全绿；跨日用例不随系统时区翻转。

---

### D-10 〔P2〕仓库卫生：33 个残留 worktree、1 个过时未合并分支、全量 CJK 字体 44MB 入库、`.git` 69MB 含历史大 blob、docs/evidence 仍有旧轮次冗余

**证据**
- worktree（`git worktree list`，共 35 条，含主仓）：除主仓 `/FocusApp` 与本次审计 `wt-r28-audit` 外，`wt-r20-a…e`、`wt-r21-a…d`、`wt-r22`、`wt-r23-*`、`wt-r24-*`、`wt-r25-*`、`wt-r28-dark/integrate/refactor/share` 等 **33 个历史 worktree 目录仍在磁盘**（`EXISTS`）；`/tmp/cc`（crash-check 分支）标记 `prunable`。
- 未合并分支：
  - `origin/r25/c-glass` 领先 main **1 个提交** `f9f1c01`（2026-12-16 23:08「玻璃白罩 0.90–0.94…」）；`git diff --stat origin/main origin/r25/c-glass` 显示 528 文件差异，main 已被 R27/R28 玻璃与令牌工作大幅覆盖，该提交**已过时**，建议确认后删除；
  - 本地 `wip/resume-1214`（`4814741 wip: 中断现场存档…未验收`）、`crash-check`（`f0e804d`，对应 prunable worktree）未并入 main；
  - `origin/r28/dark-tokens|integrate|refactor-screens|share-export` 均 **0 ahead**、已并入 main（`git branch -r --merged` 核实），可安全删除远程分支。
- 大文件：`app/src/main/res/font/` 4 个全量 Noto Sans SC TTF，各约 11MB，合计 **约 44MB**（`du -h` 实测 11M×4），是包体主因；当前跟踪文件总重约 50MB。
- 历史体积：主仓 `.git` 69MB；历史 blob 扫描见已删除的 `backdrop-diag/*/errors.txt`（约 24.9MB）、`crash-buffer.txt`（约 23.5MB）等大对象仍在历史中（工作树已删，`git ls-files` 无残留）。
- `docs/evidence`：121 个文件、6.2MB（36 个 `.md` + 60 个非 md 证据，非 md 约 4.84MB）；旧轮次 `r17…r27 *_acceptance.md`、`r25_icons_before_after.png`（92K）等仍在；`design/` 与 `pairs/` 下分享图同名各一份（md5 不重复，属两组并排图，非同字节冗余）。
- `.gitignore` 已覆盖 `.chk/`、`.scratch/`、`.tmp-vec/`、`build/`、`captures/`、`*.log`、`__pycache__/`、`.kotlin/`；主仓磁盘上 `.chk` 18MB、`.scratch` **900MB**、`.tmp-vec` 144K 均为未跟踪忽略目录，未入库。
- `r28_hygiene.md` 声称「删除 387 个文件约 29MB 过程截图、删除 errors.txt」：工作树层面属实（`backdrop-diag/` 现仅 `REPORT.md`，`git ls-files` 无 `errors.txt`/`.log`）；但 **git 历史仍保留这些大 blob**，本地 `.git` 未瘦身。

**影响**
- 磁盘与克隆体积偏大；残留 worktree/分支增加误操作与混淆成本；全量字体直接抬高 APK 体积（R27 debug 包 39.9MB，见 D-11）。

**可落地修复建议**
1. `git worktree prune` 清理 `/tmp/cc`，确认无引用后删除 33 个历史 `wt-*` worktree 目录与其本地分支；
2. 合并确认后删除 `origin/r25/c-glass` 与 4 个已合并 `r28/*` 远程分支；`wip/resume-1214` 判定废弃后删除；
3. 字体做子集化（仅保留用到的字形）或改用按需字体方案，剔除 44MB 全量 TTF；
4. 若需瘦身仓库，评估 `git filter-repo` 清理历史大 blob（先备份、通知协作者）；
5. 定期归档旧轮次 `docs/evidence` 截图到外部存储，仓库只留结论 md 与当前基线图。

**验证方式**
- `git worktree list` 仅剩主仓与在用 worktree；`git branch -r` 无已合并分支；`du -sh app/src/main/res/font` 显著下降；克隆 `.git` 体积经瘦身策略后回落。

---

### D-11 〔P2〕性能红线缺量化证据：无启动耗时/重组/内存/Jank 测量，无 Baseline Profile，包体仅单份 debug 包记录

**证据**
- 现有「metrics」测试均为布局尺寸锁定，非运行时性能：`R26TimerMetricsTest.kt`（三键 56/80dp、延长卡 216dp 等）、`R27DashboardMetricsTest.kt`、`R27ActivityMetricsTest.kt`、`R27TaskSortMetricsTest.kt`、`R27TasksOverviewMetricsTest.kt`、`TimerSheetPerfTest.kt`、`BackdropBudgetTest.kt`。
- 全仓 `grep` 未发现启动耗时（`baseline-profile`/`Startup`）、重组次数计数、内存快照、Jank/帧耗时度量脚本或测试；`tools/` 下无性能采集脚本（仅 `tests/test_spec_lint.py` + fixtures）。
- 包体证据：仅 `r27_acceptance.md` 记录本地 debug 包 `FocusApp-debug-r27.apk` = 39,930,213 字节（已实测复核一致，见 §3）；CI 不度量 APK 大小、不产 release 包。
- `docs/evidence` 各轮验收未给出可复现的性能阈值（启动 ms、重组上限、内存上限、包体红线）与对应测量脚本。

**影响**
- 性能回退（启动变慢、重组膨胀、包体上涨）在 CI 与单测中都不可见；缺基线导致「红线」无法守护。

**可落地修复建议**
1. 定义量化红线（如冷启 ≤ X ms、首屏重组 ≤ Y 次、debug/release 包体上限 Z MB），写入 `docs/VISUAL_SPEC.md` 或性能专档；
2. 接入 Macrobenchmark / Baseline Profile 采集启动与帧耗时，或在 shots 脚本里埋启动时间戳输出到 manifest；
3. CI 步骤打印 APK 大小并与红线比对；字体子集化后复测包体。

**验证方式**
- CI 报告含启动耗时/包体数值；越红线即红；提供可复现的测量命令与基线数值。

---

### D-12 〔P2〕R28 验收证据归档不完整：无文档记录 b4f30b1 的 CI run、344 单测与两次 shots 失败结论

**证据**
- `docs/evidence/` 下 R28 相关文档仅 `r28_hygiene.md`（仓库卫生清单）；`grep -rln "500934\|b4f30b1\|R28 验收" docs/evidence/*.md` 无命中（344 的命中均为行号巧合）。
- 实际 CI（`gh api` 核实，b4f30b1 同次 push 2026-12-17 15:50:20Z）：
  - Build APK [50093448548](https://github.com/bear20252026/focus-app/actions/runs/50093448548) **success**，`UNIT_TEST_SUMMARY files=62 tests=344 failures=0 errors=0 skipped=0`；
  - crash-check [50093448720](https://github.com/bear20252026/focus-app/actions/runs/50093448720) **success**（API 34 / API 30 双 job）；
  - emulator-shots [50093448563](https://github.com/bear20252026/focus-app/actions/runs/50093448563) **failure**（见 D-01）。
- 对比：R27 有完整 `r27_acceptance.md`（run 号、APK 校验值、四页分享 md5）。

**影响**
- R28 收口状态在证据层不可追溯：后人无法从文档判断本轮单测/构建/出图是否通过、失败是否已知。

**可落地修复建议**
- 补一份 R28 验收文档：记录 commit `b4f30b1`、build/crash-check/shots 三个 run 号与结论、单测 344、已知遗留（shots 全量漂移、低版本兼容、发布缺口）与对应审计条目编号。

**验证方式**
- 文档内 run 号可点开复核结论与 sha；与 `gh api` 实际状态一致。

---

## 3. 已核实无问题清单（带证据）

### 3.1 单测数量与 CI 一致
- 源码统计：`find app/src/test -name '*.kt'` = **63**；`@Test` 计数 = **344**；`@Ignore` = 0；`Thread.sleep` = 0；`androidTest` 目录不存在。
- CI Build 50093448548 汇总：`UNIT_TEST_SUMMARY files=62 tests=344 failures=0 errors=0 skipped=0`。
- 62 XML vs 63 文件：唯一无 `@Test` 的文件是辅助类 `core/TestTimes.kt`（时间戳解析工具函数），不产生测试 XML，故 62 与 63 一致、无遗漏。

### 3.2 同 commit 三 workflow 状态（b4f30b1）
- Build APK 50093448548：success；crash-check 50093448720：API 34 success、API 30 success；emulator-shots 50093448563：failure（详见 D-01）。

### 3.3 权限 / PendingIntent / 通知渠道兼容
- Manifest：`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS` 声明齐全（`AndroidManifest.xml:5–8`）；服务 `foregroundServiceType="specialUse"` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`（`:27–34`）。
- PendingIntent 显式可变标志：`TimerService.kt:174` `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`。
- 通知权限仅 33+ 申请：`MainActivity.kt:119` `if (SDK_INT < TIRAMISU) return`。
- 服务启动 O 分支隔离：`TimerService.kt:230`；FGS 异常 S 分支隔离：`:243–252`；FGS 类型 34+ 取 `SPECIAL_USE`，低版本传 0：`:91–100`。

### 3.4 Scoped Storage 分支隔离
- `ActivityExtrasShareParts.kt:323` `usesScopedMediaStore(sdkInt) = sdkInt >= 29`；`:330–338` 仅 API 29+ 写 `RELATIVE_PATH / IS_PENDING`；插入（`:340`）、写出（`:343–351`）、清理（`:364–385`）全部 `runCatching` 兜底，失败返回 null/不崩。

### 3.5 已覆盖的关键路径（测试证据）
- 计时：暂停/继续不重置、后台时间戳重算不跳秒不多扣、杀进程恢复一致、暂停态恢复累计、反自减（`TimerResumeTest.kt` 6 例；`TimerControllerTest.kt` 4 例；`TimerEngineTest.kt` 9 例；`TimerLinkageTest.kt` 4 例）。
- 服务策略：FGS 前置判定、占位/状态/完成通知规格、相位标签、跨相位计数与多相位跳过（`R21ServiceTest.kt` 11 例；`ServiceDecisionTest.kt` 5 例；`ServicePolicy` 纯函数）。
- 持久化 / 迁移 / JSON：v1/v2 旧 `|` 格式读出、缺字段补默认、坏单条跳过、管道符与转义往返、杀进程恢复、到点落记录（`MigrationPersistenceTest.kt` 13 例；`PersistenceTest.kt` 4；`CoreV2Test.kt` 8；`R20DataCorrectnessTest.kt` 6）。
- 时区 / 边界：America/New_York 春令/夏令切换日归属、闰年平年 2 月、DST 跨日偏移（`R23DstTimezoneTest.kt` 4）；周起始跟随偏好（`R23WeekStartTest.kt` 1）；跨天/跨月/跨年推导（`TimeTransitionTest.kt` 6）。
- 活动排序 / 日期：上下移交换、越界钳制、空表（`ActivityCardOrderTest.kt` 5）；今日/昨天/前天/更早与中英双语（`R27ActivityDateTitleTest.kt` 4）；任务排序度量（`R27TaskSortMetricsTest.kt` 3）。
- 主题令牌：6 对浅/深令牌成对、暗色不发白、LIGHT/DARK/AUTO resolve 取色（`R28ThemeTest.kt` 4；`R27ThemeTest.kt` 3）。
- 分享导出纯逻辑：命名页号/png 后缀、LIKE 前缀、保留最新 12 张、非分享图不计配额、重复行计数、API29 门控、四页规格（`R28ShareExportLogicTest.kt` 9；`R27ShareCardSpecTest.kt` 3）。

### 3.6 R27 验收声明逐条复核（与实际一致）
- Build [50079459820](https://github.com/bear20252026/focus-app/actions/runs/50079459820)：success，sha `5b4273b` ✓；
- shots [50052512112](https://github.com/bear20252026/focus-app/actions/runs/50052512112)：success，sha `da0da5f` ✓；
- golden [50073547151](https://github.com/bear20252026/focus-app/actions/runs/50073547151)：run 级 conclusion=failure，但 `static` job success、`auto` job 失败（文档已如实披露为模拟器镜像下载基础设施错误，非应用问题）✓；
- R27 APK `/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r27.apk`：实测 39,930,213 字节，md5 `8636fb2af8edc3f73387be37f59a4c96`，sha256 `463ea99f24a7ee902d598b3048ee0465714a6ae6035f98e2d4309399ee482215`，与 `r27_acceptance.md` 记载完全一致 ✓。

### 3.7 签名与产物入库边界
- 入库密钥仅 debug 用途 `keystore/focus-debug.jks` + `keystore.properties`，README 明示红线「禁止用于 release」；`git ls-files` 未发现 release 私钥/其它 `.jks`/`.keystore`。
- 工作树无已跟踪构建产物：`git ls-files` 无 `.apk/.zip/errors.txt/.log/.kotlin/`；4 个 TTF 为应用资源而非构建产物。
- 已合并远程分支：`origin/r28/*` 4 个均 0 ahead、已并入 main。

---

## 4. 本维度 P0 / P1 统计

| 级别 | 数量 | 条目 |
|---|---|---|
| P0 | 0 | — |
| P1 | 5 | D-01（shots 全量连续红牌）、D-02（java.time 未脱糖，API24/25 风险）、D-03（通知渠道未做 O 门禁）、D-04（无障碍/服务生命周期/分享导出/若干 core 类测试缺口）、D-05（release 未签名未混淆、无发布流水线） |
| P2 | 7 | D-06 触发 glob 过窄；D-07 无并发/超时/保留策略；D-08 静态闸门未接入 CI；D-09 时区依赖隐患；D-10 仓库卫生（worktree/过时分支/字体/历史大 blob/证据冗余）；D-11 性能红线无量化证据；D-12 R28 验收证据缺失 |

**最需优先处理的三件事**
1. D-01：复现并修复 shots 全量导航漂移，补重试/超时，让 main 出图闸门恢复绿色——这是当前 main 上唯一持续红灯的 CI。
2. D-02 + D-03：补 API 24/25 兼容（脱糖或提 minSdk；渠道创建加 O 门禁），并在 CI 矩阵补低版本冷启冒烟，消除低版本启动崩溃风险。
3. D-05：补齐 release 签名/混淆/发布流水线与 Secrets 注入，使版本可对外发布；同步按 D-11 建立可量化的性能与包体红线。

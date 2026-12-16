# R21 / R22 验收对照（R20 剩余 3 PARTIAL + 4 NOT DONE + P2 DEFERRED + 真机反馈）

- 基线：main = origin/main = `7f61322`（R20 验收文档）。R20 五条线已全部并入 main；`git branch -r --no-merged origin/main` 为空；工作树无未跟踪文件（`.r20_build.log` 已删）。
- 可清理的旧远端分支（均已在 main 历史中）：`origin/crash-check`、`origin/emulator-shots`、`origin/feat/glass-backdrop-diag`、`origin/feat/round-c`、`origin/feat/shell-fix`、`origin/feat/shots-nav`、`origin/fix/shots-env`、`origin/integrate/r16`、`origin/integrate/r20`、`origin/r18/fixes`、`origin/r19/arch-audit`、`origin/r20/a-data`、`origin/r20/b-timer-perf`、`origin/r20/c-nav`、`origin/r20/d-ci-shots`、`origin/r20/e-spec-sec`。R21 各线 `r21/a-data`、`r21/b-svc`、`r21/c-layer`、`r21/d-shots` 与 `r22/icon-sign`、`integrate/r21` 在合并后可一并清理。
- R21 分支：`r21/a-data`（0722f10）、`r21/b-svc`（8faf44c）、`r21/c-layer`（c61158d）、`r21/d-shots`（3dfb35a/ef5a0bf/d253b3e）；R22 分支 `r22/icon-sign`（bc61ae1/130e0ad）；合并分支 `integrate/r21`。
- CI（integrate/r21 最终）：Build APK run **49778635753**（及同 commit 重复触发 49778637543）**success**，`UNIT_TEST_SUMMARY files=30 tests=194 failures=0 errors=0 skipped=0`（R20 基线 152 → 194，+42）；APK artifact 16987934261；证书 SHA-256 `9c189394a4daf37f10ab8e3a809947740c7c0338f63a347cb68aa7cd488b01da`（连续 3 个 run 一致）。静态五闸门 exit 0（spec_lint FAIL 0 / WARN 879；icon_gate/color_gate/path_lint/check_launcher_assets PASS）。
- emulator-shots（integrate/r21，run 49777706625，commit 56d95d9 = A/B/C/D/R22 合并态）：截稿仍在跑未出结果，见 §四。
- main 合并 commit：`0fc649a`（`--no-ff` 合 integrate/r21）；文档 commit `09d22af`（+ 本行修正）。

## 一、R20 遗留 3 条 PARTIAL → 本轮

| # | 项 | 落点 | 验证 | 状态 |
|---|---|---|---|---|
| 5 | 三屏嵌套 LayerBackdrop 层数 | `ui/common/SafeBackdrop.kt` 新增 `innerBackdropBudget(route)`（Activity=1，Tasks/ActivityAdd=0）；`TasksOverview.kt`、`AddActivity.kt` 屏内 `Modifier.layerBackdrop` 删除、固定头/按钮提升到 `AppShell.kt:479-510` `TopActionsOverlay` 浮层分支；`ActivityScreen.kt:92-95` 保留 1 内层并注明原因；`AppShell.kt:197` 外壳层保留为兄弟关系，浮层读外壳 `LocalBackdrop`，无自引用环 | `BackdropBudgetTest`：`liftedScreens_haveZeroInnerBackdrop` / `activityScreen_retainsSingleInnerBackdrop` / `everyRoute_innerBudgetAtMostOne_totalAtMostTwo` | **PARTIAL**：全帧录制层数 **4 → ≤2**（外壳 1 + 屏内 ≤1；Tasks / ActivityAdd 屏内 0，仅 Activity 保留 1 层）。Activity 固定 band 含非玻璃结构件（大标题/星期条/渐变羽化），未在真机回归验证前强拆，避免成环；如实标 PARTIAL |
| 11 | `actSheet` 与 `UiBridge` 双轨 | 唯一 `MutableState`：`ui/shell/UiBridge.kt:75` `val actSheet: MutableState<ActSheet>`；`core/State.kt:55-61` `OverlayBridge` 接口扩展 `actSheet()/openActSheet/closeActSheet`；`State.kt:304-311` 委托（bridge 未注册走 `_actSheetFallback` 兜底）；已纳入 `hasOverlay()` 首位、`dismissTopmost()` 首位、`reset()` 清 | `RouteExitMatrixTest.actSheet_bridgeRegistered_singleSource_hasOverlayAndDismissConsistent`、`actSheet_bridgeUnregistered_fallbackDoesNotCrash`；`UiBridgeResetTest` seed `actSheet=ADD` 后 `reset()` 归 NONE | **DONE** |
| 15 | 出图脚本有效率 0.58 → ≥0.90 | `tools/shots.sh`（+ `AddActivity.kt`/`AddActivityParts.kt` 加 a11y desc、`strings_act.xml` 中英 4 对；`shots.yml` Pillow 双解释器探测；删除旧 `tools/shot.sh`） | r21/d-shots run 49773206119 实测 22/30=0.733；修好分享四页/计时面板/年度/设置 bottom/activity-bottom/zoom；integrate/r21 run 49777706625 卡在 Capture screens 未出结果 | **PARTIAL**：0.58→0.733，未达 0.90。主因 add 簇（add-kind-menu/wheel×2/short/long/discard）点击 Card 内行/胶囊在模拟器不触发 onClick；静态组豁免（d253b3e）未获 CI 复验 |

## 二、R20 遗留 4 条 NOT DONE → 本轮

| # | 项 | 落点 | 验证 | 状态 |
|---|---|---|---|---|
| 9 | 业务排序/日期归并下沉仓库 | `core/TaskRepository.kt:156` `sortedFor(kind, mode)`；`core/ActivityRepository.kt:182` `monthExtras(year)` + `Repo.monthExtras` 纯函数、`MonthExtra` 移入 `core/Data.kt`；`core/State.kt:180,186` 转发 `sortedFor/monthExtras`；`ui/screens/TaskListScreens.kt:101` 改为 `st.sortedFor(kind)`；`ui/screens/ActivityExtras.kt:342` 改为 `st.monthExtras(year)`（本地 forEach 归并已删） | `R21RepoLogicTest` 10 例（`sortedFor_*` 4 例、`monthExtras_countsSessionsAndActiveDays` 等）；CI 194 例 0 失败 | **DONE** |
| 10 | 门面透传内部可变集合 | `TaskRepository`/`ActivityRepository` 内部 `_tasks/_deleted/_records`，对外暴露 `List<T>` 只读视图（静态类型禁止 add/remove/clear）；全仓 main grep 0 处直写；测试直写改走 `addRecord` 等仓库方法 | `R21RepoLogicTest.exposedCollectionsAreReadableViewAndFollowRepositoryWrites` | **PARTIAL**：编译期只读面已收口；未改 `toList()` 快照或不可变包装——`State.kt:146-148` 是 eager 别名绑定 SnapshotStateList 以保留 Compose 订阅，改快照会使列表失订阅变 stale。运行期强转仍可变 |
| 16 | TimerService 生命周期/通知/FGS JVM 单测 | 新增纯 JVM `core/NotifyBuilder.kt`（NotificationSpec/PhaseLabels/placeholder/status/finish）、`core/ServicePolicy.kt`（FGS 前置判定、相位变化、跨相位计数），0 个 `import android.`；`TimerService.kt` 改为调用纯函数；已核 `onStartCommand` 非 STOP 路径先 `startForegroundCompat`（包 runCatching）再分支；渠道在 `onCreate` 建；API34+ `SPECIAL_USE`；`PendingIntent.FLAG_IMMUTABLE` | `R21ServiceTest` 10 例（占位/状态/完成通知 spec、相位文案表、FGS 兜底分支、相位变化/跨相位取模、ServiceDecision 矩阵）；CI `UNIT_TEST_SUMMARY ... 194 0 失败`（期间修一处测试字符串 `%1$s` 未转义编译错误） | **DONE** |
| 17 | LocaleHelper 格式化 + 设置开关单测 | 新增 `R21LocaleSettingsTest.kt` 9 例：`clock/hourLabel/yearMonthDay(lang)/toLocale`；`SettingsRepository` 经 MemoryStore 的 theme/lang/goal/weekStart/reminders/appIcon/休息时长读写往返 + 二次实例读回 + 越界裁剪 | CI 194 例 0 失败 | **PARTIAL**：带 Context 的 `dayName/monthDay/yearMonthDay(ctx)/durationMin` 未做 JVM 直测（spec_lint 规则 19 要求 `SimpleDateFormat(` 仅可出现在 `core/LocaleHelper.kt`，`tools/**` 本轮禁改），签名未变 |

## 三、P2 DEFERRED（§三）逐项处理

| 项 | 落点 / 说明 | 状态 |
|---|---|---|
| 主线程全量文件 IO 调度 | `core/Store.kt` `FileStore` 读写加 `@Synchronized` 防并发交错；内存缓冲 + 单线程顺序 flush 未做（跨 Repository 调用链且无崩溃 durability 测试条件，不冒险） | **PARTIAL / 未做核心部分** |
| `WarnLog`/core 原始行日志脱敏 | `core/Logger.kt` 可注入 `debugEnabled`（默认 false）；关闭时只输出 `[sanitized len=N hash=hex]`；本工程未开启 BuildConfig 生成，故用可注入开关替代 `BuildConfig.DEBUG` | **DONE** |
| 通知不补发语义 | `ServicePolicy.crossedPhases` 暴露跨相位步数，注释「合并为一条、不逐段补发」；产品口径待定 | **PARTIAL**（口径未定） |
| 双驱动节奏 | `TimerService.kt` KDoc 明确 UI 200ms 脉冲 vs 服务 5s 通知刷新互不叠加计时自减 | **DONE（文档口径）** |
| 线程约束 | `FileStore` 同步锁；服务 scope 仍 `Dispatchers.Main` 未改 | **PARTIAL** |
| `weekStart` 偏好接线 | 新增 `Repo.weekAnchorIso` / `Repo.alignedWeekBars` / `ActivityRepository.alignedWeekBars()`（读 Store `weekStart`），单测验证周日/周一锚点首柱不同；滚动 7 天口径 `weekBars/dailyBuckets(WEEK)` 被既有锁定测试钉死，未接 UI 转发 | **PARTIAL** |
| 跨午夜/重叠记录校验 | 统计口径剔除 `sec≤0` 与 `>24h`（`implausibleRecords_areExcludedFromStats`）；重叠区间检测、跨午夜轴上截断未做（需产品口径） | **PARTIAL** |
| DST | 仅在 `recordDate` 注释标注边界；本机无 DST 时区可验证，`daysInMonth` 默认时区遗留 | **NOT DONE**（写明理由） |
| `prev/setPhase` 不落记录 | 未改 | **NOT DONE** |
| `finishEarly` UI 接线 | core `finishEarly()` 已有且单测覆盖；`TimerSheet/BottomCluster` 本轮未接（线 C/D 禁改域） | **NOT DONE** |
| `toggleMode` 旧入口 | `core/TimerController.kt` 抽出 `resetRuntime()`，`applyPhase/toggleMode` 共用同一套复位 | **DONE** |
| targetSdk 36 `specialUse` 核对 | 代码侧已核 API34+ `SPECIAL_USE` + Manifest 声明未坏；真机 Android 14+/15/16 合规行为未验证 | **PARTIAL** |
| 大文件拆分（Glass 549 / AppShell 598 / TaskSheets 528 / ActivityExtras 523 / BottomCluster 475） | 本轮只做了功能改动，未做专门拆分 | **NOT DONE**（优先级低于 A–D，未派 E 线） |
| 50 个孤儿 string 逐条判定 | R20-E 已实测 0 个 100% 可删（spec_lint 要求中英成对）；本轮未新增删除 | **NOT DONE**（沿用 R20 结论） |
| 9 处私有色 / 448 处 dp 字面量收口 Tok | 未做（color_gate 全过） | **NOT DONE** |
| 8 个零引用定义删除 | 未做 | **NOT DONE** |
| 10 个 ≥100 行函数拆分 | 未做 | **NOT DONE** |
| 三层转发 helper 合并 | 未做 | **NOT DONE** |
| DEV_SPEC 中性色以外文档残留 | R20-E 已更新 §8.2/§8.1/VISUAL §6/§3.1 色值；本轮新增 2 个 core 文件产生 2 条 §8.1 清单 WARN 未登记（WARN 881→879 左右波动） | **PARTIAL** |
| 删旧 `tools/shot.sh` | 已删除（全仓 grep 无引用）；`tools/make_icon_contact.py` 报错提示同步更新 | **DONE** |

## 四、R21-D 出图脚本实测（#15 逐项）

R21-D 两轮 CI（r21/d-shots）：
- emulator-shots run 49768306933（3dfb35a）failure，首轮 23/30；
- emulator-shots run 49773206119（ef5a0bf）failure，auto 档实测 **22/30 = 0.733**（r5 命中帧：onboarding-color/icon/done、dashboard、zoom-nav-pill、dashboard-scrolled、tasks、tasks-today、tasks-due、tasks-all、tasks-done、tasks-deleted、activity-top、zoom-act-topbar、activity-bottom、share-quote、share-ring、share-progress、share-month、timer-sheet、settings-bottom、year-overview）。
- 本轮已修好并复测通过：分享 pager 四帧（翻页压卡片中段 85%→15%）、计时面板（结构回退排除最右搜索圆钮，不再漂移）、年度概览入口、设置 bottom、zoom 裁剪（PIL 解释器探测）、activity-bottom、引导落仪表板等待指纹。
- 剩余未命中：15 activity-mid / 16 activity-topbar / 27 settings-top / 28 settings-mid / 22 add-default 同 md5 被去重闸门置 0（d253b3e 已改 STATIC-GROUP 整组豁免，待 integrate/r21 run 复验）；add-kind-menu / add-wheel-start / add-wheel-end / add-short / add-long / add-discard —— 添加页 Card 内 clickable 行/时间胶囊在模拟器上点击未触发 onClick，类型菜单/滚轮浮层未展开（顶栏圆钮、活动页尾钮点击正常，无 Compose 异常，静态排查未定位拦截层，需真机/事件级抓包）。
- tools/shot.sh 已删；shots.yml 安装 Pillow 双解释器。

**integrate/r21 emulator-shots run 49777706625（commit 56d95d9）**：作业 `Capture screens on emulator` 长时间运行（2026-12-16T10:42Z 启动后 >30 分钟未完成，同 R20 有过模拟器卡住先例），截至收尾未出 artifact/命中率；#15 采用 r21/d-shots 实测 0.733 记 PARTIAL。main 合并后新触发的 emulator-shots run 49781087580 亦未在收尾前完成。

## 五、最终 CI 与 APK

| 项 | 值 |
|---|---|
| Build APK run（integrate/r21 最终 commit） | `49778635753`（重复触发 49778637543）**success** |
| 单测 | `files=30 tests=194 failures=0 errors=0 skipped=0`（152 → 194，+42） |
| APK artifact | 16987934261 `focus-app-debug` |
| APK 文件 | `FocusApp-debug-r21.apk`（本地副本 `.scratch_r21/apk2/app-debug.apk`） |
| 字节 | 39,666,605 |
| md5 | `59bc8509902ebe3444174573b9964c75` |
| sha256 | `7c47644ac7ad696a1a48f8fde2695848b173bf3d3d59182772a63e18b2a011e9` |
| versionCode / versionName | 3 / 1.2 |
| 证书 SHA-256 | `9c189394a4daf37f10ab8e3a809947740c7c0338f63a347cb68aa7cd488b01da`（CN=Focus Debug, O=Focus, C=CN；r22 run 49768406895 与 integrate run 一致） |
| GitHub Release 直链 | https://github.com/bear20252026/focus-app/releases/download/v1.2/Focus-v1.2-debug.apk —— tag `v1.2`，asset `Focus-v1.2-debug.apk` 已用 `gh release upload --clobber` 覆盖为最终 integrate 包（39,666,605 B = 上表 md5 `59bc8509…`）；`curl -sIL`：302 → 200，`content-type: application/vnd.android.package-archive`，`content-length: 39666605` |

## 六、R22 真机反馈两项

### P0 切图标后桌面两个图标（`core/LauncherIcon.kt` 系统性重做）
- `effectiveEnabled(settingState, manifestDefault)`：STATE_ENABLED→true；DISABLED/DISABLED_USER/DISABLED_UNTIL_USED→false；STATE_DEFAULT→Manifest `android:enabled`（仅 Launcher1 true）。
- `planSwitch(effective: Set<Int>, target)` 纯函数 + `apply(index)` 序列：幂等检查 → 先 ENABLE target → 立即 DISABLE 其余全部（含 DEFAULT 的 Launcher1）→ 回读确认（不符重试一轮并记录）→ 先落选中键；冷启动 `reconcile()` 每次把所有非 selected 强制 DISABLED（不依赖 KEY_STALE）。
- 单测 `LauncherIconTest` 15 例锁定：DEFAULT(仅0)→2 最终仅2；遗留双启用 {0,1}→2 最终仅2；切回 0 仅 0；同目标幂等；任意输入最终启用数恒 1；任一步前缀启用数 ≥1。CI 160 例（r22 分支）→ 194 例（integrate）0 失败。
- Manifest 已核：MainActivity 无 LAUNCHER；Launcher1 enabled=true，Launcher2/3 false。
- **emulator dump 证据（`cmd package get-component-enabled-setting` 切换前后）NOT DONE**（未改 shots.sh 域，未采集）。

### P1 APK 安装更顺
- 固定 debug keystore：`keystore/focus-debug.jks`（PKCS12，alias `focus-debug`，RSA2048，36500 天）+ `keystore/keystore.properties` + `keystore/README.md`；`app/build.gradle.kts` debug buildType 指向它，release 未配。CI `apksigner verify --print-certs` 打印证书（build.yml 步骤，首版 keytool 读不到 v2/v3 签名已改）。证书 SHA-256 连续 run 一致 `9c189394…01da`。
- `versionCode = 3`、`versionName = "1.2"`（CI aapt2 实测 versionCode='3' versionName='1.2'）。
- GitHub Release：tag `v1.2`，asset `Focus-v1.2-debug.apk`；`curl -sIL`：302 → release-assets → HTTP 200，`content-type: application/vnd.android.package-archive`，`content-length: 39664773`。
- README 下载说明：`docs/README.md`「下载与安装」小节（系统浏览器打开、从下载通知/文件管理点安装、不要微信/QQ 内预览、has no access 用分享→包安装器；v1.1 旧包临时签名首次升级仍需卸载一次）。

### R22 追加：默认图标换用户原图
- 来源：用户 2048×2048 PNG（白底 squircle + 蓝渐变圆 + 白 FOCUS）。由原图缩放/内切圆切分生成 5 密度 × {方形、圆形、自适应前景}，`ic_launcher_1.xml/_round.xml` 背景 `@drawable/ic_bg_white`、前景蓝圆+FOCUS 透明底。
- 全链路排查：TimerService 三处 `setSmallIcon(R.drawable.ic_clock)` 自家单色矢量；无 `android.R.drawable.*`/`sym_def_app_icon`/`largeIcon`；切换 toast 用自家 mipmap；`roundIcon`/`android:icon` 指向自家 mipmap；`mipmap-anydpi-v26` 6 个 adaptive XML 齐全；splash 默认取 launcher 图标；Onboarding 三枚预览改为渲染 launcher mipmap。
- 图标资源校验：`tools/check_launcher_assets.py` PASS、`icon_gate.py` PASS。
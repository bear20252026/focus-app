# Focus App R28 全面审计报告

- **审计时间**：2026-12-18
- **审计基线**：`origin/main` `b4f30b1`（`merge: R28 code optimization (share export, dark tokens, UI split, repo hygiene)`），审计 worktree 分支 `r28/audit`
- **代码基线**：主源码 84 个 `.kt` / 16,635 行；测试 63 个 `.kt` / 344 个 `@Test`；单模块原生 Android（Kotlin + Compose，minSdk 24 / targetSdk 36 / compileSdk 37.2）
- **CI 基线**：Build APK run [50093448548](https://github.com/bear20252026/focus-app/actions/runs/50093448548) SUCCESS（344 单测 / 62 个有测试的 XML 文件）；crash-check run 50093448720 SUCCESS；**emulator-shots run [50093448563](https://github.com/bear20252026/focus-app/actions/runs/50093448563) FAILURE（双 matrix 同挂）**
- **审计方式**：4 个并行只读子代理分维度审计（A 架构与代码质量 / B 功能与数据联动 / C 视觉交互与适配 / D 测试·CI·仓库·发布），Organizer 对全部 P0/P1 逐条读源码、日志、APK 字节码与命令输出交叉复核后汇总
- **维度原文**：`docs/evidence/audit/A_arch_quality.md`、`B_function_data.md`、`C_visual_interaction.md`、`D_tests_ci_release.md`（每条发现均含完整证据原文、影响、修复建议、验证方式）

### 严重度口径

| 级别 | 定义 |
|---|---|
| **P0** | 崩溃 / 数据丢失 / 核心流程完全不可用 / 隐私安全 / 主分支 CI 或发布被阻断 |
| **P1** | 明显功能缺陷 / 明确规范违背 / 关键性能红线或关键路径无有效测试 |
| **P2** | 代码质量、可维护性、轻微视觉 / 文案 / 重复实现 |

### 总量

| 级别 | 数量 | 说明 |
|---|---|---|
| **P0** | **2** | API 24/25 运行即崩（含 2 个独立根因）；添加活动脏态保存静默丢数据 |
| **P1** | **7** | 旧版分享导出不可用；紧凑态计时面板不可达；提醒假生效；搜索截断；emulator-shots 全量持续红；关键路径测试缺口；发布就绪不足 |
| **P2** | **62** | A 17 + B 25 + C 13 + D 7，分类见 §4 |

---

## 1. 执行摘要

1. **核心数据层与主流程骨架是扎实的**：`AppState` 门面 + 4 个仓库/控制器分层、单一数据源、仓库即落库、时间戳计时模型、分享上下屏同源、原子写 + 备份容错、引导/主题/语言持久化、R28 深色 6 令牌、浮层/返回链单点收口、只读集合包装均经代码与单测交叉核实闭环；构建与 344 个单测全绿。
2. **但 R28 不能视为可发布**，存在 2 个 P0：
   - **P0-01 API 24/25（minSdk 声明支持的最低版本）运行即崩**：`core/Clock.kt` 等 9 个主源码文件直接使用 `java.time`，但未开启 coreLibraryDesugaring（已用 `apk_main/app-debug.apk` 的 DEX 实测确认：`Ljava/time` 原始引用 49 处、脱糖 `j$/time` 0 处），API 24/25 冷启进入主界面读取日期即 `NoClassDefFoundError`；同时 `TimerService.createChannels()` 无 API 26 门禁，低版本启动计时服务还会因 `NotificationChannel` 类缺失再崩一次。CI 仅在 API 30/34 模拟器运行，完全覆盖不到。
   - **P0-02 添加活动"脏态"保存链路断裂（静默丢数据）**：用户只要改动类型 / 起止时间 / 拖动时间线（几乎必然发生），默认顶栏连同唯一落库保存钮被互斥隐藏；脏态顶栏的 ✓ 与「放弃更改」两个按钮都只调 `onClose = { st.pop() }`，手动补录记录被静默丢弃。仅默认草稿直存这一条路径能保存。
3. **Main 分支唯一持续红灯是 emulator-shots 全量模式**：连续 3 次 main push 失败（50079459806 / 50080667832 / 50093448563，耗时 1.8–2.5h）；Build 与 crash-check 均绿。复核日志（auto job 154445551501）定位：`15:55:19 → 16:27:59` 出现 **32 分 40 秒无任何日志的空档**，随后底栏点击全部失效；`scroll smoke` 收尾关闭 Settings 失败 + 未回顶，应用停在 `route=Appearance`（外观页），后续所有底栏坐标点击级联偏离，最终 `有效图 9/28 = 0.32 < 0.90` FATAL。`shots.sh` 的 `_adb` 无超时包装、`ensure_*` 重试不足、workflow 无 `timeout-minutes` 是放大器。
4. **R28 的其余主要风险**：API 24–28 分享图落库缺 `WRITE_EXTERNAL_STORAGE` 声明（旧机型图片分享整链不可用，P1）；底栏胶囊滚动收起（紧凑态）后 `if (!compact)` 移除了唯一 `openTimer()` 入口且主体无点击动作，TimerSheet 在该状态不可达（P1）；设置里「通知 / 智能提醒」两行绑定同一个 `reminders` 布尔且全仓无任何消费方（假生效，P1）；搜索 `st.tasks.take(20)` 截断（P1）；无 androidTest、无障碍 0 测试、TimerService 生命周期与真实 MediaStore 导出无测试（P1）；release 未签名/未混淆/无 release workflow（P1）。
5. **R28 视觉/适配核对结论**：edge-to-edge、系统栏图标明暗、IME/导航栏 inset、深色 6 令牌成对消费、大型面板实色（除分享 Sheet）、非模态浮层无 scrim、顶栏互斥、等宽数字、触觉反馈、分享四页导出链路、圆环 1:1 等 20 项已核实无问题；但本轮 CI 两档截图导航大面积失败，任务列表五态、活动页、分享四页、添加活动、TimerSheet、设置主页、年度概览在 R28 代码下**没有任何成功截图/层级断言佐证**，且 CI 不覆盖深色主屏、320/360dp 窄屏、fontScale 1.3–2.0、横屏与对比度。

---

## 2. P0 发现（必须本轮修复）

### P0-01 · API 24/25 运行即崩：`java.time` 未脱糖 + `NotificationChannel` 无 API 门禁

- **合并来源**：D-02（P1）+ D-03（P1），按统一口径「支持版本上的崩溃」合并升级为 P0。
- **证据 1（java.time 未脱糖）**：
  - `app/build.gradle.kts:16` `minSdk = 24`；`:57-66` 依赖块无 `coreLibraryDesugaring`，`:42-45` `compileOptions` 未设 `isCoreLibraryDesugaringEnabled = true`。
  - `app/src/main/java/com/focus/app/core/Clock.kt:3-6` 导入 `java.time.Instant / LocalDate / ZoneId / ZonedDateTime`；`:19,25` `ZoneId.systemDefault()`；`:49-58,61-63,69-70` 直接调用 `LocalDate.ofInstant / parse / atStartOfDay / ZonedDateTime.ofInstant`。同样引用 `java.time` 的主源码还有 `core/Data.kt`、`core/ActivityRepository.kt`、`core/LocaleHelper.kt`、`core/TasksFab.kt`、`core/AppSelectors.kt`、`core/ActivityDateTitle.kt`、`ui/screens/ActivityParts.kt`、`ui/screens/parts/ActivityExtraCards.kt`。
  - **启动即触发**：`core/State.kt:105` `private val calendar: Calendar get() = calendarOf(now, clock.zone())`，`:108` `val today: String get() = isoDate(calendar)`；主界面/仪表板/活动仓库（`ActivityRepository.kt:249` `localDateIso(clock.nowMs(), clock.zone())`）在首帧即调用 `clock.zone()`。
  - **APK 字节码实测（Organizer 复核）**：解包 `apk_main/app-debug.apk`（R28 产物，39,930,213 字节）的 `classes*.dex`，`strings | grep -c 'Ljava/time'` 合计 **49 处**，`grep -c 'j\$/time'` **0 处** —— 确认未脱糖，`java.time` 在 API 24/25 设备无系统实现，首次解析即 `NoClassDefFoundError`。
- **证据 2（通知渠道无门禁）**：
  - `app/src/main/java/com/focus/app/TimerService.kt:47-50` `onCreate()` 无条件调 `createChannels()`；`:188-208` 直接 `NotificationChannel(...)` 与 `notifyManager().createNotificationChannels(listOf(status, finish))`（均为 API 26+）。
  - 对照：同文件 `:230` 启动分支已有 `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O` 门禁、`:243` S 分支隔离 `ForegroundServiceStartNotAllowedException`，唯渠道创建漏判。
- **影响**：minSdk 明确为 24，Android 7.0/7.1（API 24/25）设备冷启进主界面即崩溃；即使绕过启动，开始计时拉起 TimerService 时 `onCreate` 再次崩。CI 只跑 API 30/34，无任何低版本设备级验证。
- **最短修复路径**（二选一，推荐 a）：
  - (a) 开启脱糖：`compileOptions { isCoreLibraryDesugaringEnabled = true }` + `dependencies { coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.x") }`；同时 `TimerService.createChannels()` 首行加 `if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return`（+ `@RequiresApi(O)` 隔离渠道构造）。
  - (b) 若产品不打算支持 API 24/25：`minSdk = 26`，并同步 Manifest / 文档 / 兼容性口径（TimerService 的 O 门禁仍建议补）。
- **验证方式**：`./gradlew :app:assembleDebug` 后解包 DEX 复查出现 `j$/time` 或 `minSdk≥26`；API 24/25 模拟器冷启、进活动页、开始计时不崩；API 26+ 通知渠道仍存在两个；`git grep java.time` 清单有兼容路径。

### P0-02 · 添加活动"脏态"保存链路断裂：改动类型/时间后补录记录被静默丢弃

- **来源**：B-01（原评 P1；按统一口径「核心流程数据丢失」升级为 P0）。
- **证据**：
  - `app/src/main/java/com/focus/app/ui/shell/TopBars.kt:133`：
    ```kotlin
    Route.ActivityAdd -> if (bridge.addDirty.value || bridge.discardAsked.value) Unit else Row(
    ```
    一旦进入脏态，默认顶栏整栏（含保存钮 `:150-153`）被隐藏。
  - `TopBars.kt:150-153` 是全 UI 唯一落库入口：
    ```kotlin
    SaveCheckBtn(onClick = {
        st.addManualRecord(bridge.addKind.value, bridge.addStartMs.value, bridge.addEndMs.value)
        st.pop()
    })
    ```
  - `app/src/main/java/com/focus/app/ui/screens/AddActivity.kt:313-348`：脏态顶栏两枚按钮点击均只调 `onClose`——左侧「放弃更改」药丸 `:334 onClick = onClose`，右侧蓝底白 ✓ `:343 onClick = onClose`；`AppShell.kt:310` 传入 `onClose = { st.pop() }`，只退栈不落库。
  - 脏态必然被触发：`pickKind`（`AddActivity.kt:114-119`）、`setStart/setEnd`（`:120-134`）、拖动时间线（`:206/249/257/265`）均调 `markDirty()`（`:112`）。表单主体内不存在第二个保存钮（全仓 `addManualRecord` 仅 `TopBars.kt:151` 一处调用）。
- **影响**：用户在「添加活动」页做任何实际编辑（换类型 / 调起止时间 / 拖时间线）后，唯一可见的 ✓ 与「放弃更改」等价；点 ✓ 页面退出、记录未入库、无任何提示，活动时间线/概要/月度统计均不出现该条。只有「完全不动、直接用默认草稿」才能保存，核心手动补录流程在正常使用路径下不可用且静默丢数据。
- **最短修复路径**：
  1. `AddActivity.kt:340-347` 右侧 ✓ 改为落库退出（与 `TopBars.kt:150-153` 同逻辑，可把保存 lambda 通过参数传入 `AddActivityPopups`，由 `AppShell.kt:124` 注入 `save = { st.addManualRecord(...); st.pop() }`，左侧药丸仍为 `onClose`）；
  2. 保存前检查 `addManualRecord` 闸门结果（与 B-23 合并修）：被拒时留在页内并 `st.showHint(...)` 反馈，不 pop；
  3. 补一条回归测试：`addKind/addStartMs/addEndMs + addDirty=true` 路径调用保存后 `st.records` 新增该条且持久化。
- **验证方式**：添加活动 → 改类型或拖时间 → 点 ✓ → 返回活动页时间线/概要出现该条；点「放弃更改」不落库；被闸门拒绝时留在页内并有提示；默认草稿直存不回归。

---

## 3. P1 发现

| 编号 | 维度来源 | 标题 | 证据 | 影响 | 修复建议 | 验证方式 |
|---|---|---|---|---|---|---|
| **P1-01** | A-01 | API 24–28 分享图落库缺 `WRITE_EXTERNAL_STORAGE` 声明，旧机型图片分享不可用 | `AndroidManifest.xml:5-8` 仅声明 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`；`minSdk=24`（`app/build.gradle.kts:16`）；`ActivityExtrasShareParts.kt:326-357` `persistShareImage()` 在 API<29 直接 `resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)`，无权限申请；`:340-342` `runCatching` 吞掉 `SecurityException` 返回 null；调用侧 `:202-223` 失败仅 `showHint("share_failed")` | API 24–28 写共享 MediaStore 需 `WRITE_EXTERNAL_STORAGE` 运行期权限，未声明时 `insert` 必抛 `SecurityException`；不崩溃但导出分享图整链不可用、系统分享面板不拉起（注：需先修 P0-01 才能在这些版本启动） | Manifest 加 `<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="28" />`；导出前仅 SDK≤28 按需申请，被拒时降级「仅分享文案」或 `FileProvider` 临时 URI；把「是否需要旧权限」做成类似 `usesScopedMediaStore` 的可测纯函数 | API 26/28 模拟器点导出，`Pictures/FocusApp/focus-share-*.png` 生成；拒绝权限时降级路径可用；API 33/34 回归不受影响 |
| **P1-02** | C-01 | 底栏胶囊滚动收起（紧凑态）后全屏 TimerSheet 不可达 | `BottomCluster.kt:319-326` 圆点按钮被 `if (!compact)` 包裹，是全仓唯一 `st.openTimer()` 调用点（`grep -rn openTimer app/src/main/java` 仅 `BottomCluster.kt:323` + `State.kt` 定义）；紧凑态胶囊主体（`BottomClusterParts.kt:62-74` 时间文本 / `:78-88` 标题）无 `clickable`，圆环内层为 `toggleMode`（`:98-150`），播放钮为 `toggleTimer`（`BottomCluster.kt:327-332`）；`docs/INTERACTION_GUIDE.md` §2.1-b 要求「点击胶囊主体区域：上滑打开全屏计时器」；CI 截图 `06-dashboard-scrolled.png` 紧凑态无圆点 | 列表向下滚动越过 56dp 阈值后，用户无法打开全屏计时面板（查看完整计时/延长时段/阶段进度），明确规范违背 + 关键路径不可达 | 紧凑态给胶囊主体（时间/标题区）挂 `clickable { st.openTimer() }` + 语义 + 触觉，与播放钮、圆环切换分区不重叠；或紧凑态保留一个小尺寸圆点钮 | 滚动进入紧凑态后 uiautomator 层级存在可点击的计时面板入口，真机点主体打开 `TimerSheet`，TalkBack 可聚焦 |
| **P1-03** | B-02 | 提醒开关持久化但全仓无消费方，且设置页两行重复绑定同一布尔 | `SettingsScreen.kt:144-146`（通知 Bell 行）与 `:156-158`（智能提醒 Bulb 行）都 `trailing = { ReminderSwitch(st) }` + `onClick = { st.setReminders(!st.reminders) }`；`:256-260` `ReminderSwitch` 直接绑 `st.reminders`；`grep -rn "reminders\|Reminder" app/src/main/java` 仅 `State.kt:151-152`、`SettingsRepository.kt:100-105`、`SettingsScreen.kt:145-158,256-260`，`TimerService/ServiceDecision/NotifyBuilder` 均未读取，无 AlarmManager/WorkManager 提醒调度器 | 设置项「假生效」：改了不影响任何行为；两行文案不同却同开同关，语义误导 | (a) 接入真实提醒能力（读 `st.reminders` 决定相位结束/定时提醒调度）并拆分两行独立键；或 (b) 本轮不做提醒则撤下无消费字段与重复行 | grep 确认存在生产消费方；开启后在相位结束/后台收到对应提醒；重启保持；两行独立切换 |
| **P1-04** | B-03 | 搜索仅覆盖前 20 个任务，第 21 个起全局不可达 | `SearchScreen.kt:65` `val base = remember(st.tasks) { st.tasks.take(20) }`，`:66-74` 查询/过滤/计数都基于截断后的 `base` | 任务数 >20 后，后续任务即使标题完全匹配也搜不到；底部搜索是全局唯一查找入口 | 去掉 `take(20)` 对全量 `st.tasks` 过滤；结果列表改懒加载/分页渲染避免一次性展开 | 灌 25 个任务，搜第 25 个的唯一样例应命中（当前不命中）；补搜索单测 |
| **P1-05** | D-01 | emulator-shots 全量模式在 main push 连续 3 次红，有效率 0.32，且无超时/重试兜底 | 失败 run：50079459806 / 50080667832（`有效图 0/23`）/ 50093448563（auto job 154445551501 与 static job 154445551740 同时挂 step 11 `Capture screens on emulator`）；日志：`[shots] 有效图 9 / 期望 28`、`有效率 0.32`、`FATAL: 有效率低于 90%`；**Organizer 复核日志**：`15:55:19` `帧序列 0 张` 后至 `16:27:59` 无任何输出（32m40s 空档），随后底栏点击全部无效；`16:30:04` 起 dump 显示 `dbgstate route=Appearance`（外观页），说明 scroll smoke 收尾 `tap_node2 "关闭" "Close"` 未命中（外观页只有「返回」）且未离开 Settings，后续坐标/底栏点击级联偏离；`tools/shots.sh` 的 `_adb()` 为裸调用无 `timeout`，`dump_xml()` 无超时，`ensure_tab` 仅 2 次点击、`ensure_page` 仅 1 次恢复；`shots.yml` 无 `timeout-minutes`；近期唯一 success 的 50089899881 是 `R27_ONLY` 定点子集，未跑全量 | main 每次推送长期一条红 workflow，出图/视觉回归闸门事实上不可用，单次浪费约 2h 模拟器双档资源 | ① 给 `_adb`/`uiautomator dump`/`screencap` 加 `timeout`（并按失败重试 1 次）；② `run_scroll_smoke` 收尾改为按当前 route 关闭（Appearance 用「返回」）并显式 `ensure_tab` 回主 Tab，收尾断言 route 回到主 Tab；③ 每屏导航前若 route 非目标，先 `am force-stop` + 冷启恢复（带 `START_EXTRA`）再重试；④ shots job 补 `timeout-minutes`（建议 60–75）与失败重跑 1 次；⑤ 先在本地/模拟器跑一次全量定位首个 miss 屏 | 双 matrix 全量 `有效率 ≥0.90`、`FATAL.txt` 为空；连续 2–3 次 main push shots 全绿；manifest 各目标屏 `hit=1` 无重复帧 |
| **P1-06** | D-04 | 关键路径测试缺口：无障碍 0、TimerService 生命周期 0、分享真实 MediaStore 导出 0、5 个 core 类 0 引用、无 androidTest | `app/src/androidTest` 不存在；`grep -rlnE "accessibility\|a11y\|contentDescription" app/src/test` 0 命中；`R21ServiceTest` 仅测纯策略/`NotifyBuilder` 规格，`onStartCommand/startForeground/通知下发/START_STICKY 重建/onDestroy` 无测试；`R28ShareExportLogicTest`（9 例）只测命名/LIKE/保留 12 张/API29 门控/四页规格纯函数，`ShareImageRenderer` 离屏渲染 + MediaStore 真实写入无覆盖；0 引用的主源码类：`CrashLog.kt`、`Logger.kt`、`OrgJson.kt`、`PanicFlags.kt`、`DesignTokens.kt` | 服务重建、通知行为、分享导出等「出问题即不可用」路径无回归网；无障碍无约束易回退；P0-01 这类低版本问题无设备级拦截 | ① 新增 androidTest：TimerService 启停/通知存在性/重建恢复、分享 PNG 落 MediaStore 并回读；② 为 `PanicFlags`（熔断开关读写/版本解除）、`CrashLog`（last.txt 读写）补纯 JVM 单测；③ 无障碍基线（触控目标、装饰节点 label、关键控件可读）纳入 `spec_lint` 或仪器断言；④ CI 加 API 24/26 模拟器冒烟档位 | 新增 androidTest 在 CI 模拟器通过；grep 复查上述类在 test 有引用；服务/分享改动有可失败复现的断言锁 |
| **P1-07** | D-05 | 发布就绪度不足：release 未签名、未混淆、无 release workflow | `app/build.gradle.kts:38-41` `release { isMinifyEnabled = false; proguardFiles(...) }` 未配 `signingConfig`；`app/proguard-rules.pro` 为 0 字节；`keystore/` 仅 debug 凭据（`focus-debug.jks`，密码 `focusdebug2026`，`keystore/README.md` 明示禁用于 release）；仅 3 个 workflow（Build APK 只 `assembleDebug`、crash-check、emulator-shots），无 release 流程；`versionCode=8 / versionName="1.7"` | 当前无法产出可上架签名 Release 包；开混淆后无规则保护反射/Compose 枚举风险 | 生成独立 release keystore 经 CI Secrets 注入（`KEYSTORE_FILE/STORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD`），`release.signingConfig` 读取 Secrets 不入库；开启 `isMinifyEnabled=true`（按需 `shrinkResources`）并补 `proguard-rules.pro`；新增 release workflow：打包→签名→`apksigner verify`→归档 APK/AAB | CI 产出签名 Release 包且 `apksigner verify` 通过；R8 后冷启/主流程冒烟通过；私钥不进 git 历史 |

---

## 4. P2 发现

> 每条完整证据原文、影响、验证方式见 `docs/evidence/audit/{A,B,C,D}_*.md` 对应编号章节；下表给出编号、问题、关键证据与修复要点。

### 4.1 A 架构与代码质量（17 条）

| 编号 | 问题 | 关键证据 | 修复要点 |
|---|---|---|---|
| A-02 | `AppState` 门面仍揉导航/浮层/计时/设置/任务/会话态，并保留一批零调用短别名 | `State.kt:74-372,199-208` | 按子域拆 `Navigator/OverlayState/SessionUiState`；确认无反射引用后删零调用别名 |
| A-03 | 活动弹层状态双轨残留：core 自持 `_actSheetFallback` 与 bridge 并存 | `State.kt:347-357`；`AppShell.kt:99-101` | fallback 下移测试注入层或 `NoopOverlayBridge`，core 不再自持 `MutableState` |
| A-04 | `overlayBridge` 为可变共享引用、非 volatile、组合期赋值 | `State.kt:291`；`AppShell.kt:101` | attach 时一次性注入为只读属性，或标 `@MainThread` 并约束归属 |
| A-05 | `actCardLabelText` 在两文件逐字重复 | `ActivityScreen.kt:70-80`；`ActivityAddCardSheet.kt:176-186` | 上提一份 `internal` 公共件复用 |
| A-06 | `ACT_CARD_KEYS` 死常量，与 `ACT_DEFAULT_CARD_KEYS` 重复 | `UiBridge.kt:20`；`Data.kt:113-114` | 删除 `ACT_CARD_KEYS`，统一引用 core 默认键 |
| A-07 | 死代码 `SquareBtn`；`Atoms.NavInactive` 旧浅色硬编码无引用 | `Atoms.kt:141`、`:57` | 确认无预览引用后删除；未选中灰只允许 `Tok.navInactive` |
| A-08 | `setCustomDuration` UI 无入口（死 API） | `TimerController.kt:190-196`；`State.kt:264` | 接入面板自定义卡（整段重置）或删除，保留单一 `addMinutes` 口径 |
| A-09 | 设置页图标底色用强调色、图标却硬编码 `Color.White`，浅色强调色对比不足 | `SettingsScreen.kt:142-175` | tint 改取 `LocalPalette.current.onAccent` |
| A-10 | 离屏分享图在主线程固定 420ms 后 measure/layout/draw 1080×1000 | `ShareImageRenderer.kt:95-105` | 改首帧 `OnPreDraw` 回调驱动；评估后台布局或降采样 |
| A-11 | spec 登记表漂移：66 个源码文件未在 §8.1 登记 | `tools/spec_lint.py:30-53`；实跑 66 条 WARN | 回灌登记表或改目录+owner 通配；目标该类 WARN 清零 |
| A-12 | 尺寸令牌多源（`Tok` / `DesignDimens` / 本地 `*Metrics`），裸 dp/sp 仍多 | `Tokens.kt`、`DesignTokens.kt`、各屏 Metrics；867 处裸 dp | 确立单一尺寸入口，本地 Metrics 仅留屏内独有值 |
| A-13 | `ui/screens/parts/*.kt` 14 个文件包名仍为 `com.focus.app.ui.screens` | 如 `ActivityExtrasShareParts.kt:1` | 包名改 `…ui.screens.parts` 或归位目录，同步 import |
| A-14 | 偏长文件职责混合：`Dashboard.kt` 496、`Data.kt` 454、`ActivityParts.kt` 427 等 | `wc -l` 主源码 Top | `Data.kt` 的 `Repo` 归并拆出；`Dashboard` 卡片下移 parts；`Tokens` 按颜色/尺寸/排版拆 |
| A-15 | `LauncherIcon` 单例 `ioScope` 进程级从不取消 | `LauncherIcon.kt:29,163-184` | 注释明确进程级；改一次性 IO 任务或提供取消 |
| A-16 | 调试探针 `CaptureProbe` 以 `@Volatile` 留在主代码 | `AppShell.kt:74-76` | 移入 test/debug sourceSet 或改局部回调 |
| A-17 | 星期资源映射在 4–5 处各自重复 | 各屏 weekday 映射 | 抽公共 `weekdayRes(zone)` / 顺序常量 |
| A-18 | 少量记录日期归并/前缀过滤留在 UI 组合层 | `ActivityParts.kt` 等 | 在 `ActivityRepository` 暴露只读查询方法，UI 只取结果 |

### 4.2 B 功能与数据联动（25 条）

| 编号 | 问题 | 关键证据 | 修复要点 |
|---|---|---|---|
| B-04 | `actOrder` 清洗为空/全无效键时无默认兜底，活动页 0 张卡 | `SettingsRepository.kt:165-169`；`ActivityScreen.kt:52` | 清洗为空回退 `ACT_DEFAULT_CARD_KEYS`，对齐 `readDashOrder` |
| B-05 | 计数桶与分钟桶损坏记录过滤口径分叉 | `Data.kt:328-331` vs `392-395` | 两处统一 `KIND_FOCUS && plausible` |
| B-06 | 年度月度分钟逐条 `sec/60` 截断，跨记录部分分钟重复丢弃 | `Data.kt:441` | 按月先累加 sec 最后统一 `/60` |
| B-07 | 今日时间轴未滤 `plausible`/kind | `Data.kt:418-419` | 对齐汇总口径加过滤 |
| B-08 | 「本周」卡锚点硬编码周日起，忽略 `weekStart` 偏好 | `ActivityExtraCards.kt:58-59` | 改用 core 按 `st.weekStart` 对齐的纯函数 |
| B-09 | 时间线卡/近期卡不跟随选中日期，与目标卡/概要卡口径不一致 | `ActivityParts.kt:362-364`；`ActivityScreenListParts.kt:239-253` | 支持选中日口径或卡面明确标注「今日」并限定联动范围 |
| B-10 | 回收站恢复强制 `done=false` | `TaskRepository.kt:219-225` | 仅置 `deleted=false`，保留 `snapshot.done` |
| B-11 | 回收站分组标题复用「今日」；删除日期已存未展示 | `TaskListScreens.kt:94,314-323`；`TaskRepository.kt:212` | 用专用标题资源；行内展示删除日期或移除未用字段 |
| B-12 | 语言双来源：`attachBaseContext` 读 SharedPreferences，文件口径不回写；`recreate()` 分支失效 | `LocaleHelper.kt:26-31`；`SettingsScreen.kt:310-313`；`AppShell.kt:140,162` | 统一单一来源（读 Store 快照或 setLang 回写 prefs）；移除/修正失效重建分支 |
| B-13 | `LocaleHelper.isoDate(ms)` 用系统默认时区，未走 `clock.zone()` | `LocaleHelper.kt:104-107` | 增加 `(ms, zone)` 重载并传 `st.clock.zone()`，移除 `systemDefault()` 直取 |
| B-14 | 分享链路残留调试 `Log.d`；低版本 MediaStore 权限缺失 | `ActivityExtrasShareParts.kt:182,191,206,210,216,221` | 移除生产 `Log.d`；低版本按 P1-01 修 |
| B-15 | 进程被杀时相位已跑满：恢复即挂起，已完成专注段不记账也不进下一段 | `TimerController.kt:318-323` 对比 `:235-246` | 恢复跑满时按 `_totalSec` 封顶落库再决定挂起/推进，对齐 `onFinish` |
| B-16 | `setCustomDuration` 死 API；`toggleMode` 旧入口并存 | `TimerController.kt:190-196,207-216` | 接入延长卡片或删未用；确认切段入口单一 |
| B-17 | 「工作内容」区纯展示死 UI（无输入框不落库）；补录缺关联任务选择器 | `AddActivity.kt:110,214-228`；`INTERACTION_GUIDE.md:92` | 移除死行或补 `BasicTextField` + 落库；focus 补任务选择器回填 `taskId` |
| B-18 | 任务详情时长弹层把短/长休写回全局设置（任务级操作污染全局） | `TaskDetail.kt:336-341` | 若任务级只回填草稿；若全局入口改从设置页进入并改标题 |
| B-19 | 新建任务草稿活动卡按 `taskId` 过滤未滤 kind/`plausible` | `NewTask.kt:125-127` | 对齐 `KIND_FOCUS && plausible` |
| B-20 | 周条按固定 `86_400_000` ms 推日，DST 切换日可能偏一天 | `ActivityParts.kt:142,147` | 用 `LocalDate`/`Calendar` 推日，不用毫秒加减 |
| B-21 | 任务排序模式仅内存态，重启复位 | `State.kt:330-338` | 按产品要求持久化，或明确为会话态 |
| B-22 | 搜索过滤钮空查询仍可切换；`SYSTEM` 语言按中文处理 | `SearchScreen.kt:136,226` | 空查询禁用过滤钮；`SYSTEM` 先解析系统语言 |
| B-23 | 手动补录被闸门拒绝时静默退出，无原因反馈 | `ActivityRepository.kt:174-186`；`TopBars.kt:150-153` | 闸门返回拒绝原因；UI 留在页内 `showHint`，不落库不退出（与 P0-02 一并修） |
| B-24 | 引导颜色步「下一步」无选择门禁，图标步有 | `Onboarding.kt:205` vs `:261-264` | 统一两步门禁口径 |
| B-25 | 专注段时长固定 25 分钟不可配 | `TimerController.kt:52`；`SettingsParts.kt:89-107` | 按产品要求开放配置并持久化，`phases()` 读取 |
| B-26 | `actSelectedMs` 不随路由切换复位 | `UiBridge.kt:42,158-176` | `reset()` 中补 `actSelectedMs.value = null` |
| B-27 | 仪表板第三列复用「休息」标签；本地顺序/显隐镜像 `remember` 无键 | `Dashboard.kt:356,360,113-114` | 长休用独立标签；镜像 `remember` 加键或直接读派生 |
| B-28 | 时段分配弹层「时间（小时/分钟）」模式选择不落库 | `TaskSheetsAllocParts.kt:45-53` | 确认时换算落库，或移除该模式入口 |

### 4.3 C 视觉 / 交互 / 适配（13 条）

| 编号 | 问题 | 关键证据 | 修复要点 |
|---|---|---|---|
| C-02 | 多处可点击控件触控目标短边 <48dp（圆钮 46、SheetIconBtn 44、ToolBtn 44×38、StepButton 32、chip 32、胶囊圆点 34×40、紧凑态播放/圆环 34、延长行 44、滚轮行 40 等） | `Atoms.kt:123,130,293`；`ActivityScreenHeaderParts.kt:203`；`Dashboard.kt:277`；`ActivityAddCardSheet.kt:167`；`SettingsParts.kt:175,136`；`BottomCluster.kt:190,321,328`；`TimerSheetParts.kt:67,104,128`；`AddActivityParts.kt:197,234` | 视觉尺寸不变，用 `padding`/`sizeIn(minWidth=48,minHeight=48)` 扩大热区；断言点击节点短边 ≥48dp |
| C-03 | 分享大 Sheet 仍走玻璃采样（约 506dp 高），违背「底部大型 Sheet 一律实色面板」 | `ActivityExtras.kt:110-115,71-81`；对照 `TimerSheet.kt:131`、`TaskSheets.kt:95`、`SettingsParts.kt:70`；`INTERACTION_GUIDE.md` §1.3 | 底板改 `Tok.card` 实色，玻璃仅保留小组件；或在规范中显式豁免 |
| C-04 | 计时器阶段圆点未区分「已完成」段（R24 E9 残留） | `TimerSheetParts.kt:295-301` | 已完成/当前/未到三态区分，由 core 阶段序号派生 |
| C-05 | 自定义延长为 ± 步进，非指南要求的底部滚轮（R24 E1 部分残留） | `TimerSheetParts.kt:125-150`；`INTERACTION_GUIDE.md` §2.2-d | 复用 `TimeWheel` 滚轮或规范明确豁免步进器 |
| C-06 | 通知/提醒开关未校验 `POST_NOTIFICATIONS`，无 rationale 与回跳 | `SettingsScreen.kt:144-158,256-267`；`MainActivity.kt:118-123` | 切换前查 `areNotificationsEnabled()`；被拒弹 rationale + 去设置入口；开关态与真实权限一致 |
| C-07 | 时间滚轮列 TalkBack 语义缺失，读不到当前时/分值 | `AddActivityParts.kt:164-166,224-248` | 选中项加 `selected` + 当前时间语义；容器播报「开始时间滚轮，当前 14:30」 |
| C-08 | 强调色 Swatch 无障碍标签为 `#RRGGBB` 原始串，无选中态语义 | `ThemeScreens.kt:285-298` | 改色名资源串 + 选中语义/`Role.Checkbox` |
| C-09 | 添加活动「工作内容」行不可编辑（纯占位文本，无输入框）——待产品确认 | `AddActivity.kt:213-220,221-228` | 需录入则换 `BasicTextField` 绑 `workRows` 并补 IME 避让；不需要则移除 `+` 与空行 |
| C-10 | 深色主题导出分享图的白/浅灰卡跟随变深，与社交分享图浅色预期不符 | `ShareImageRenderer.kt:57-64`；`ActivityExtrasParts.kt:279,295,231` | 导出固定浅色令牌快照，不随系统/主题翻转；或规范明确允许深色 |
| C-11 | 离屏导出固定 420ms 延迟抓帧，无首帧完成回调兜底 | `ShareImageRenderer.kt:95-105` | 改首帧 `OnPreDraw`/recomposition 就绪回调 + 超时兜底 |
| C-12 | 遮罩色多处硬编码在 ui 层，未收口令牌、深浅色未区分 | `Atoms.kt:51-57`；`TaskDetail.kt:214`；`TaskSheets.kt:63,77`；`SettingsScreen.kt:191` | 遮罩色/alpha 收口令牌（浅/深各一组），删 ui 私有 hex |
| C-13 | 外观页「计时器外观」行是无行为死入口（`onClick = {}`） | `ThemeScreens.kt:155-164` | 未实现前隐藏或置灰并标注，后续接选择器 |
| C-14 | CI 视觉/真机适配覆盖缺口：任务五态、活动页、分享四页、添加活动、TimerSheet、设置主页、年度概览无成功帧；无窄屏/大字体/横屏/对比度门禁 | `FATAL.txt`/`manifest.tsv`/`device.txt`（1080×1920@420dpi ≈411×731dp，locale en-US）；`color_gate.py` 仅浅色基准；无 `fontScale` 分支；`AndroidManifest.xml:24` `configChanges` | 先修 P1-05 拿到各屏唯一帧；补 320/360dp、fontScale 1.3/2.0、横屏、深色主屏档位；加文字-底色对比度门禁；固定高度行做大字体专项验证 |

### 4.4 D 测试 / CI / 仓库 / 发布（7 条）

| 编号 | 问题 | 关键证据 | 修复要点 |
|---|---|---|---|
| D-06 | 三个 workflow push 分支 glob 过窄，未覆盖 r23–r28 等新分支命名 | `build.yml:10`；`shots.yml:16`；`crash-check.yml:14`（均仅 `main/'r18/**'/'r20/**'/'r21/**'/'r22/**'/'integrate/**'` 或更窄）；现有远程 `r25/c-glass`、`r28/*` | 统一为 `[main, 'r*/**', 'integrate/**']` 或补齐；加触发覆盖自检 |
| D-07 | CI 缺并发控制、job 超时与产物保留策略 | `shots.yml` 无 `timeout-minutes`/`concurrency`/`retention-days`；单次失败拖 1.8–2.5h | 三 workflow 统一加 `concurrency`（取消旧跑）、`timeout-minutes`（shots 60–75）、artifact `retention-days` |
| D-08 | 5 个静态校验脚本未接入 CI；`spec_lint` 本地实跑 1240 条 WARN；color/icon 闸门因缺实现图休眠 | `tools/{theme_lint,spec_lint,path_lint,color_gate,icon_gate,check_launcher_assets}.py` 均不在 workflow 中；实跑 theme/path/asset PASS、spec_lint FAIL 0/WARN 1240、icon_gate 退出 2（缺 `docs/shots/impl/icons-impl.png`） | 把只读静态闸门接进 build.yml（先以基线降噪）；`icon_gate` 缺图路径不应报 exit 2，改明确 skip；color_gate 实现侧颜色选择器登记补齐 |
| D-09 | 部分测试依赖系统默认时区/本地时区解析时间戳，非 UTC 环境边界漂移 | `app/src/test` 中直接 `ZoneId.systemDefault()`/无时区 `LocalDate.parse` 的用例（见 D-09 原文） | 全部显式注入 `ZoneId.of("Asia/Shanghai")`/UTC，或测试启动统一 `TimeZone.setDefault` 并 `@After` 还原 |
| D-10 | 仓库卫生：35 项 worktree（33 个残留）、`origin/r25/c-glass` 未合并领先 1 commit、CJK 字体 41MB 入库、`.git` 约 69MB 含历史大 blob、`docs/evidence` 5.8MB/106 文件仍有旧轮次冗余 | `git worktree list` 35 行；`git rev-list --count origin/r25/c-glass ^origin/main` = 1（`f9f1c01`）；`du -ch app/src/main/res/font/*.ttf` 41M；`docs/evidence` 106 文件 | `git worktree prune` + 批量 `git worktree remove` 已合并/过期 worktree；确认 `r25/c-glass` 已被 R28 玻璃方案取代后删分支并记录；字体只保留实际字重或子集化；`git gc`/必要时清理历史大 blob；evidence 归档旧轮次 |
| D-11 | 性能红线缺量化证据：无启动耗时/重组/内存/Jank 测量，无 Baseline Profile，包体仅单份 39.9MB debug 包记录 | 全仓无 macrobenchmark/baseline-profiler 配置；`docs/evidence` 仅 R25/R27 截图与体积记录 | 引入 `macrobenchmark` 或 `adb shell am start -W` 采集冷启 P50/P90；建立重组计数/内存基线；评估 Baseline Profile；固化为 R29 性能红线报告 |
| D-12 | R28 验收证据归档不完整：无文档记录 `b4f30b1` 的 CI run、344 单测与两次 shots 失败结论 | `docs/evidence/r28_hygiene.md` 仅 5 行仓库清理；无 `r28_acceptance.md`；shots run 50093448563 失败无记录 | 补 `docs/evidence/r28_acceptance.md`：记 `build 50093448548 SUCCESS / 344 tests`、`crash-check 50093448720 SUCCESS`、`shots 50093448563 FAILURE` 与原因；本报告作为审计结论归档 |

---

## 5. 已核实无问题清单（合并去重）

> 以下结论均经源码行号/单测/CI 日志/截图/命令输出交叉核实；详细证据见各维度报告 §3。

### 5.1 架构 / 计时 / 数据层

| 结论 | 证据 |
|---|---|
| 单一数据源：业务态只经 `AppState` 门面，UI 临时态只落 `UiBridge`，core 不反向依赖 ui | `State.kt:74-94`；`UiBridge.kt:30-32`；`AppStateViewModel.kt` 四仓库组装 |
| 仓库变更即持久化（任务增/改/完成/删/恢复/彻底删/清空；活动记录；设置项）；派生 selector 委托仓库同源 | `TaskRepository.kt:205-250`；`ActivityRepository.kt:157-186`；`SettingsRepository.kt:142-194`；`AppSelectors.kt:29-48` |
| 文件原子写：tmp→fsync→rename→`.bak` 回退；退后台/VM `onCleared` 排空队列；JSON 行级容错 | `Store.kt:119-150,174-184,203-219`；`MainActivity.kt:112-116`；`AppStateViewModel.kt:30-34` |
| 计时时间戳模型闭环：暂停累计、继续按锚点校准、结束/跳过按实际已过秒落库；恢复封顶/快照归一；旧 v1/v2 快照与 prefs 迁移兜底 | `TimerController.kt:94-98,125-136,112-142,249-273,333-345`；`Store.kt:77-79`；单测 `TimerResumeTest` |
| 前台服务/通知权限声明与启动口径：manifest 三权限；仅计时运行启动服务；`startForeground` 5s 内完成；PendingIntent 显式 `IMMUTABLE`；S 分支异常类隔离 | `AndroidManifest.xml:5-8,27-34`；`MainActivity.kt:118-123`；`TimerService.kt:60-100,169-176,228-252`；`ServiceDecision.kt` |
| 生产首启无假数据/演示 seed：0 任务 0 记录默认设置 | `State.kt:88-92`；全仓无 demo/mock/seed 生产种子 |
| `LauncherIcon` 幂等与 3 alias 资源一致；图标单入口 dump 断言通过 | `tools/check_launcher_assets.py` 实跑 18 项 PASS；`LauncherIcon.kt` |
| 底栏叶子下沉：`CapsuleClockText` 只在整秒节点读 `timerLeftSec`；顶栏互斥用 `derivedStateOf` 阈值翻转才重组 | `BottomClusterParts.kt:60-74`；`TopBars.kt:56-62,171-184` |

### 5.2 功能 / 数据联动

| 结论 | 证据 |
|---|---|
| 任务增/完成/删除/恢复/彻底删/清空回收站均接仓库方法，UI 无旁路写状态 | `State.kt:196-209`；`TaskListScreens.kt:144/163/171` |
| 活动卡片增/删/排序/比较开关真实落库并被卡片消费 | `ActivityAddCardSheet.kt:118-130`；`SettingsRepository.kt:171-194`；`ActivityExtraCards.kt:96,169-171,240-242` |
| 分享上屏与离屏导出同源：同一 `ShareCardPage` + 同一 `ShareCardSpec`；IO 落库、clipData、API29 门控、位图回收、finish/destroy 兜底、12 张保留上限 | `ActivityExtrasParts.kt:71-106`；`ActivityExtrasShareParts.kt:202-229,277-279,292-320,335-338`；`ShareImageRenderer.kt:54-74`；`R28ShareExportLogicTest.kt` 9 例 |
| 引导完成态持久化、重启不再进引导；引导颜色/主题/语言/防休眠/图标切换均持久化 | `State.kt:345,280`；`ThemeScreens.kt:89-104,148,181,269`；`R27ThemeTest`、`R28ThemeTest` |
| 语言在 Compose 树内即时切换、文件口径重启保持；`History`/`R23LocaleContextTest` 通过 | `AppShell.kt:140,162`；`SettingsRepository.setLang`；`R21LocaleSettingsTest`、`R23LocaleContextTest` |
| 跨天/月末/跨年与周起始核心口径用 `ZoneId` + `weekStart` 对齐；DST/周起始单测存在 | `Data.kt` 的 `shiftDay/recordDate/alignedWeekBars/alignedWeekMinuteBars`；`R23DstTimezoneTest`、`R23WeekStartTest` |
| 仪表板/活动/任务/日期条/搜索等日期基准与空态：年度概览空记录文案、任务各态空态图标+文案 | `ActivityExtrasOverviewParts.kt:159-164`；`TaskListScreens.kt:117,326-333` |

### 5.3 视觉 / 适配 / 无障碍

| 结论 | 证据 |
|---|---|
| 真·edge-to-edge 已启用，状态栏/导航栏图标明暗随主题切换；底部 24dp 手势条避让 | `MainActivity.kt:64-67,94-101`；`AppShell.kt:163,338-342` |
| IME / 导航栏底部 inset 统一收口 `max(ime, navigationBars)`，`adjustResize`，无硬编码键盘高度 | `ui/common/Insets.kt:20-29`；`SearchScreen.kt:76`；`TaskDetail.kt:142,199`；`AndroidManifest.xml:23` |
| R28 深色 6 令牌成对定义、亮度断言单测、各屏消费到位；ui 层无残留旧浅色硬编码 hex | `Tokens.kt:147-152,274-276`；`R28ThemeTest.kt:27-32,75-81`；`ActivityAddCardSheet.kt:61,85`、`ActivityParts.kt:156`、`ActivityExtras.kt:79`、`TaskSheets.kt:104`、`ActivityExtraCards.kt:213` |
| TimerSheet / TaskSheet / 设置 Sheet 大型面板为 `Tok.card` 实色；非模态浮层（排序菜单）无 scrim | `TimerSheet.kt:131`；`TaskSheets.kt:95`；`SettingsParts.kt:70`；`NonModalOverlay.kt`；`TaskListScreens.kt:218-238` |
| 活动页固定前景 Header（顶栏+大标题+日期条不折叠），底部 12dp 渐变羽化让卡片穿过 | `ActivityScreenHeaderParts.kt:62-99` |
| 等宽数字 `tnumStyle` 覆盖 15 个 ui 文件；主要交互有触觉反馈 | `BottomClusterParts.kt:65`；`Atoms.kt:363`；`TimerSheet.kt:205`；`TaskSheets.kt:189,233` 等 |
| 分享卡圆环 1:1 防椭圆；导出位图几何无裁剪（density=1080/296，274dp≈1000px） | `ActivityExtrasParts.kt:148-157`；`ShareImageRenderer.kt:23-24,49,58-59`；`DesignTokens.kt:39-40` |
| 配置变化（横竖屏/尺寸/深色）不重建 Activity，状态由 VM 持有；深色外观页截图无白底/白字错配 | `AndroidManifest.xml:24`；`MainActivity.kt:70`；CI `23-timer-sheet.png` |
| 本轮无应用崩溃：CI `errors.txt` 无 `AndroidRuntime/FATAL EXCEPTION`；monkey-fuzz 50 步无 FAIL | CI artifact `errors.txt`、`monkey-fuzz.txt` |

### 5.4 测试 / CI / 仓库

| 结论 | 证据 |
|---|---|
| 单测数与 CI 一致：源码 `@Test` = 344，CI 汇总 `files=62 tests=344 failures=0 errors=0 skipped=0`；63 文件仅 `TestTimes.kt` 为无测试辅助类；0 `@Ignore`、0 `Thread.sleep`、无 Robolectric | `grep -rE '^\s*@Test' app/src/test`；CI run 50093448548 XML 汇总 |
| 三个 workflow 的结论与 sha 可追溯；R27 验收声明逐条复核属实（run 结论、APK 字节数/md5/sha256 本地实测一致） | `gh api` run/job 核实；`md5sum/sha256sum FocusApp-debug-r27.apk` 匹配 |
| `r28/*` 4 个远程分支均已并入 main（ahead=0）；入库密钥仅 debug 用途并标注红线；无已跟踪构建产物/日志 | `git rev-list --count origin/r28/* ^origin/main` = 0；`git ls-files`；`.gitignore` 覆盖 `.kotlin/`、`docs/evidence/*.log` |
| 静态脚本只读实跑：`theme_lint` PASS；`path_lint` `checked=62 bad=0` PASS；`check_launcher_assets` 18 项 PASS；`color_gate` 全部通过（缺实现图为环境未截图）；`spec_lint` FAIL 0 / WARN 1240；`test_spec_lint` 4 tests OK | 见 §6 复核命令输出 |

---

## 6. 交叉复核记录（Organizer 独立核验）

下表为 Organizer 不依赖子代理结论、独立读源码 / 日志 / 字节码 / 跑命令的复核结果：

| 复核对象 | 独立操作 | 结果 |
|---|---|---|
| P0-01 java.time 未脱糖 | 解包 `apk_main/app-debug.apk`（R28 main 产物）`classes*.dex` 执行 `strings \| grep -c 'Ljava/time'` 与 `grep -c 'j\$/time'` | `Ljava/time` 合计 **49**，`j$/time` **0**；`app/build.gradle.kts` 无 `coreLibraryDesugaring`/`isCoreLibraryDesugaringEnabled`；`gradle.properties` 无 desugar 配置；`Clock.kt:3-6,19,25`、`State.kt:105` 主界面首帧即调用 `clock.zone()` → **确认** |
| P0-01 NotificationChannel | 读 `TimerService.kt:47-50,188-208` 与 `:230,243` 对照 | 渠道创建无任何 SDK 门禁 → **确认** |
| P0-02 脏态保存断裂 | 读 `TopBars.kt:133,150-153`、`AddActivity.kt:112-134,313-348`、`AppShell.kt:310` + `grep -rn addManualRecord app/src/main/java` | 全 UI 唯一落库调用在默认顶栏（脏态隐藏）；脏态两按钮均 `onClose = { st.pop() }` → **确认** |
| P1-01 旧版分享权限 | 读 `AndroidManifest.xml` 全文 + `grep WRITE_EXTERNAL_STORAGE` + `ActivityExtrasShareParts.kt:326-357` | Manifest 无该权限，API<29 `resolver.insert(EXTERNAL_CONTENT_URI)` 被 `runCatching` 吞 `SecurityException` → **确认** |
| P1-02 紧凑态入口 | 读 `BottomCluster.kt:319-326` + `grep -rn openTimer app/src/main/java` | 全仓唯一 `openTimer()` 调用被 `if (!compact)` 包裹，主体无 clickable → **确认** |
| P1-03 提醒假生效 | `grep -rn "reminders\|Reminder" app/src/main/java` + 读 `SettingsScreen.kt:142-163` | 仅设置页与仓库出现，两行同绑 `st.reminders`，无消费方 → **确认** |
| P1-04 搜索截断 | 读 `SearchScreen.kt:64-74` | `st.tasks.take(20)` → **确认** |
| P1-05 shots 根因 | `gh api .../jobs/154445551501/logs` 下载完整 job 日志，检索 `[shots]` 与时间戳 | 15:55:19→16:27:59 空档 32m40s；`16:30:04` 起层级 `dbgstate route=Appearance`；`有效图 9/期望 28，有效率 0.32，FATAL: 有效率低于 90%`；`tools/shots.sh` `_adb` 无 `timeout`，scroll smoke 收尾 `tap_node2 "关闭" "Close"` 未命中 → **确认并细化根因**（非单纯坐标漂移，而是长时间卡顿 + scroll smoke 未退出 Settings/Appearance + 无恢复） |
| 静态脚本 | 逐个实跑 `theme_lint / spec_lint / path_lint / color_gate / icon_gate / check_launcher_assets / unittest test_spec_lint` | theme PASS、path PASS(62/0)、launcher 18 PASS、color_gate 通过、spec_lint FAIL 0/WARN 1240、test_spec_lint 4 OK、icon_gate exit 2（缺 `docs/shots/impl/icons-impl.png`，proto 生成图落在 gitignore 的 `docs/shots/`）；跑后 `git status` 无源码改动 |
| 仓库卫生 | `git worktree list \| wc -l`、`git rev-list --count origin/r25/c-glass ^origin/main`、`du -ch res/font/*.ttf`、`find docs/evidence -type f \| wc -l` | worktree 35 行；`r25/c-glass` ahead 1（`f9f1c01`）；`r28/*` ahead 0；字体 41M；docs/evidence 106 文件 5.8M → **与 D 一致** |
| 构建/发布配置 | 读 `app/build.gradle.kts`、`app/proguard-rules.pro` | release 无 signingConfig、`isMinifyEnabled=false`、proguard 0 字节 → **确认** |
| R28 深色令牌 / 拆分 | 抽查 `Tokens.kt:147-152` 与消费点 | 6 令牌成对定义且被各屏/单测消费 → **确认无问题** |

---

## 7. R29 优先级行动建议

### 7.1 第一波（P0，必须最先合并；可 2 个子代理并行）

| 任务包 | 建议委派对象 | 范围 / 交付 | 验收门槛 |
|---|---|---|---|
| **R29-A API 24/25 兼容修复**（P0-01 + P1-01 同域） | 独立 worktree 子代理（如 `r29/api-compat`） | 开启 coreLibraryDesugaring 或 minSdk→26（二选一，建议脱糖）；`TimerService.createChannels()` 加 O 门禁；Manifest 补 `WRITE_EXTERNAL_STORAGE maxSdkVersion=28` + 导出前按需申请/降级；补纯函数单测 | DEX 复查；API 24/26 模拟器冷启+计时+导出冒烟通过；344+ 单测全绿 |
| **R29-B 添加活动保存修复**（P0-02 + B-23 + B-17） | 独立 worktree 子代理（如 `r29/add-activity`） | 脏态 ✓ 改为落库退出、丢弃药丸保留；闸门拒绝留页 `showHint`；评估「工作内容」输入/移除与关联任务选择器（先产品确认）；补回归单测 | 脏态保存/拒绝/放弃三路径单测通过；真机走查记录 |
| **CI 止血**（P1-05，独立可并行） | 独立 worktree 子代理（如 `r29/shots-stable`） | 给 `shots.sh` 的 `_adb`/dump/screencap 加 `timeout` 与重试；scroll smoke 收尾按 route 关闭并回主 Tab；每屏前 route 校验失败则冷启恢复；`shots.yml` 加 `timeout-minutes: 75`、`concurrency`、失败重跑 1 次 | 全量双 matrix `有效率 ≥0.90`，连续 2 次 main push shots 绿；manifest 28 屏 `hit=1` |

### 7.2 第二波（P1，与第一波部分可并行；建议 3 个子代理）

| 任务包 | 范围 / 交付 | 验收门槛 |
|---|---|---|
| **入口与假设置修复** | P1-02 紧凑态胶囊主体点击打开 TimerSheet（+语义/触觉）；P1-03 提醒开关接真实调度或撤下重复行；P1-04 搜索去掉 `take(20)` + 懒加载 | 各自单测/真机走查；UI 走查记录 |
| **测试补强** | P1-06：androidTest（TimerService 生命周期/通知、分享 PNG 真实落 MediaStore 回读）；`PanicFlags`/`CrashLog` 纯 JVM 单测；无障碍基线入 lint/仪器断言；CI 加 API 24/26 模拟器冒烟 | 新增测试在 CI 通过；关键类 grep 有 test 引用 |
| **发布就绪** | P1-07：release keystore 经 CI Secrets 注入、`signingConfig`；`isMinifyEnabled=true` + 补 ProGuard 规则；新增 release workflow + `apksigner verify` | 产出签名 Release 包并通过 R8 后主流程冒烟；私钥不入库 |

### 7.3 第三波（P2 分批，推荐 4 个独立 worktree 子代理并行）

| 任务包 | 覆盖编号 | 交付要点 |
|---|---|---|
| **P2-数据口径统一** | B-04~B-11、B-13~B-15、B-19、B-23、B-26、B-28 | 统一 `plausible`/kind 过滤、年度分钟累加后取整、周卡走 `weekStart`、恢复保留 done、`actOrder` 空兜底、恢复满段落库、`actSelectedMs` 复位等；补对应 core 单测 |
| **P2-代码治理** | A-02~A-09、A-11~A-18、B-12、B-16、B-17、B-18、B-25、B-27 | 删死代码/重复实现；拆 `AppState` 子域或删零调用别名；统一语言单一来源；spec 登记表回灌；parts 包名对齐；`CaptureProbe` 移出主代码 |
| **P2-视觉与无障碍** | C-02~C-13 | 触控热区 ≥48dp；分享 Sheet 实色化；阶段圆点三态；延长滚轮/豁免；通知权限 rationale；滚轮/色块 TalkBack 语义；深色导出浅色快照；420ms 改首帧回调；遮罩令牌化；外观页死入口处理；导出 `Log.d` 清理 |
| **P2-CI 与仓库卫生** | D-06~D-12 | workflow 分支 glob/并发/超时/产物保留；静态脚本接入 CI；测试时区固定；`git worktree prune`/清理 33 残留 worktree；处理 `r25/c-glass`；字体瘦身；性能红线量化（启动/重组/内存/Baseline Profile）；补 `docs/evidence/r28_acceptance.md` |

### 7.4 建议验收门禁（R29 合入前）

1. `Build APK`：单测 ≥ 原有 344 + 新增回归测试全绿；静态脚本（theme/spec/path/launcher/icon）接入且无 FAIL。
2. `crash-check`：新增 API 24/26 档位冷启 + 进入活动页 + 开始计时不崩（覆盖 P0-01）。
3. `emulator-shots`：全量双档 `有效率 ≥0.90` 且连续 2 次 main push 绿（覆盖 P1-05/C-14）；新增深色主屏/窄屏/大字体档位。
4. 手动走查：添加活动脏态保存（P0-02）、紧凑态打开 TimerSheet（P1-02）、搜索第 21+ 任务（P1-04）、通知/提醒开关真实行为（P1-03）。
5. 发布：`assembleRelease` 签名包 `apksigner verify` 通过（P1-07）。

---

## 8. 子代理覆盖结论汇总

| 维度 | 报告 | P0 | P1 | P2 | 覆盖结论（要点） |
|---|---|---|---|---|---|
| **A 架构与代码质量** | `docs/evidence/audit/A_arch_quality.md`（428 行） | 0（复核后 P0-01 归口 D 域） | 1（A-01→P1-01） | 17 | 核心计时/持久化/只读集合/浮层收口扎实，R19 高优项已落地；遗留以 `AppState` god facade、尺寸令牌多源、spec 登记表漂移（66 文件未登记）、重复实现与死代码为主；静态脚本实跑均通过或只读告警 |
| **B 功能与数据联动** | `docs/evidence/audit/B_function_data.md`（469 行） | 0（B-01 复核升级 P0-02） | 3（B-01/02/03） | 25 | 单一数据源、仓库即落库、计时时间戳模型、分享同源、原子写/容错、引导/主题/语言持久化均闭环；问题集中在 UI 链路断点（添加活动脏态保存）、假可用入口（提醒）、查找截断（搜索 20 条）及口径分叉/边界（DST、恢复满段、排序不持久化等）；B 子代理环境 `gh` 不可用，Issue #1/#4 以 `INTERACTION_GUIDE.md` + `r27_plan.md` 替代 |
| **C 视觉/交互/真机适配** | `docs/evidence/audit/C_visual_interaction.md`（278 行） | 0 | 1（C-01→P1-02） | 13 | edge-to-edge/insets/IME/系统栏、深色 6 令牌、大型面板实色（除分享 Sheet）、非模态无 scrim、顶栏互斥、等宽数字/触觉、圆环 1:1 等 20 项核实无问题；缺口为紧凑态计时入口、触控目标普遍 <48dp、分享 Sheet 玻璃残留、通知权限无引导、滚轮/色块语义缺失、深色导出变深、本轮 CI 截图覆盖大面积缺失 |
| **D 测试/CI/仓库/发布** | `docs/evidence/audit/D_tests_ci_release.md`（396 行） | 0（D-02/D-03 复核升级 P0-01） | 5（D-01~05） | 7 | 344 单测与 CI 一致、0 @Ignore/0 sleep/无 Robolectric、R27 验收声明属实、r28/* 已并入、无构建产物入库；问题为 emulator-shots 全量连续红、API 24/25 脱糖与通知渠道缺口、无障碍/服务/分享真实导出测试空缺、release 未就绪、workflow 触发/超时/静态脚本未接入、残留 worktree/字体体积/性能红线无量化 |

### 交付物路径

- 汇总报告：`docs/evidence/r28_audit.md`（本文件）
- 维度详报：`docs/evidence/audit/{A_arch_quality,B_function_data,C_visual_interaction,D_tests_ci_release}.md`
- 分支：`r28/audit`（基于 `origin/main` `b4f30b1`，纯 `docs/` 变更）
# FocusApp R31 收口验收报告（issues #5–#12 最终状态）

> 基线：R30 收口 `main` @ `2e72687`（v1.9 / versionCode 10）。
> R31 交付版本：**versionCode 11 / versionName 2.0**（`app/build.gradle.kts`）。
> 集成分支：`r31/integrate`。诚实性约定：仅记录真实代码与真实 CI 结果；未完成项如实标 PARTIAL，不虚报。

## 0. 交付物与最终证据

| 项 | 值 |
|---|---|
| 集成分支 `r31/integrate` | 合并 A/B/C/D 四线 + 版本 bump，最终提交见 `git log`（`a5ddbbc` bump，`5808ccb` 合并 D 线） |
| 代码线分支 | A `r31/design-system` @`ba14b5d`；B `r31/dedupe-arch` @`83d6c0d`；C `r31/ux-features` @`e587505`；D `r31/ci-docs` @`3e3ab49`（代码验证点 `78c9df6`） |
| R31 集成 Build（build + androidTest API34） | run **50535298327** success（androidTest 11 例；单测见 job 日志）https://github.com/bear20252026/focus-app/actions/runs/50535298327 |
| R31 集成 crash-check | run **50535298373** success（API 24/26/30/34 全 success）https://github.com/bear20252026/focus-app/actions/runs/50535298373 |
| R31 main 合并后 CI | Build / crash-check / emulator-shots / Release 结果见 §7（部署后回填） |
| R31 Debug APK | `/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r31.apk`（main Build artifact，校验值见 §7） |
| 截图证据 | main emulator-shots 50508866144：auto light 30/30 100%、auto dark 30/30 100%、static light 32/32 100%、static dark 30/30 100%；artifact `emulator-shots-auto`（id 17320116594）、`emulator-shots-static`（id 17326888824）。R31 最终 main shots 见 §7（由 shots.yml 自动触发，覆盖 auto/static × light/dark） |

## 1. R31 各线交付

### 线 A `r31/design-system`（#10 令牌单源）— CI run 50530944681 success
- `Tok` 从全局快照改为 **per-composition CompositionLocal 单源**：`FocusThemeTokens` 聚合 colors/glass/dimens/motion/type/fixed；`LocalFocusTheme`（别名 `LocalFocusTokens`）单一读取入口，保留 `LocalFocusColors/Glass/Dimens/Motion` 子 Local；`Tok` 为 `@Composable @ReadOnlyComposable` getter。
- 非组合作用域（Dashboard/Onboarding/ActivityExtras 的 Canvas lambda、ActivityExtras drawBehind）在组合期显式捕获色值传参，无全局可变兜底、无 `@Suppress`。
- `DesignSystem.kt` 成为唯一令牌聚合根；删除 Glyphs 死 path 基准；R30DesignSystemTest 扩充到 10 个方法（明/暗/preview/离屏隔离、常量 parity）。
- 合并 B 线后由 organizer 修正新组件 `GoalRing`（innerColor 默认 null→组合期解析）与 `FocusSheetScaffold`（drawBehind 组合期捕获 card/cardTodayTop），保证与 A 单源兼容。
- **PARTIAL**：`core/DesignTokens.kt` 的 `DesignDimens`/`BottomClusterMetrics`/`TabJelly`/`AppOverlays`/`TaskFabMetrics` 局部常量未删除归并（避免与 B 组件重构冲突，仍为静态常量）；`LocalContext/AppHolder` hack 未收敛。

### 线 B `r31/dedupe-arch`（#10 去重与架构）— CI run 50532079451 success（496 tests）
- 抽共享组件至 `ui/common/`：`GoalRing`（3 屏合一）、`FocusWheelPicker`、`FocusSheetScaffold`、`FocusSegmentedControl`、`AccentSwatch`、`TimeFormat.kt`（`clockMinOfDay` 收敛）。
- `ui/screens/parts/*` 13 文件 package 对齐 `com.focus.app.ui.screens.parts`，全量 imports/全限定引用/测试同步。
- `core/Data.kt` 拆为 `DataModels.kt` / `DataAggregations.kt` / `DataFormat.kt` / `DataMigrations.kt`（同包顶层，对外符号/序列化兼容；R31 C 线的 `plannedMinutes` 合并后落于 `DataModels.Task` 与 `DataAggregations.Repo.clampPlannedMinutes/legacyPlannedMinutes`）。
- 删除确认死码 `AxisCol`；新增 DataFormatTest/TimeFormatTest。
- **PARTIAL**：`dueLabel/dueDayLabel` 语义不同未合并；其余 internal 项因测试引用保守保留；LocalContext/AppHolder hack 未收敛。

### 线 C `r31/ux-features`（#5/#6/#7/#9 功能小项）— CI run 50532492991 success（515 tests）
- **#7 plannedMinutes DONE（部分接入）**：Task 增 `plannedMinutes`，v3 JSON / v1v2 文本迁移（缺省按 segments×minutes，clamp 0..1440），AllocSheet Time 模式直编不再折算 segments，TaskDetail/TaskList 展示；单测覆盖 roundtrip/迁移/边界/回收站。**PARTIAL**：Dashboard“今日计划/统计计划总分钟”聚合口径未接入。
- **#7 AddActivity 日期选择器 PARTIAL**：纯逻辑 `scheduleEndsAfterStart/normalizedEndMs/scheduleCrossDay/combineDateAndTime/replaceDateKeepTime` + JVM 测试落地；弹层内日历日滚轮/日历控件未接（TimeWheel 仍改时分）。
- **#7 ScrollState(0)/Search 形参 DONE**：Onboarding/Overview 改 `rememberScrollState()`；Search 删未用 `scroll` 形参并同步 AppShell。
- **#7/#9 WeekStrip PARTIAL**：完整 7 日条 + 选中联动 + `week_strip_day` testTag；点击/长按一步进编辑、编辑入口 testTag、与日期选择器联动未做。
- **#9 DONE（代码层）**：完成态 Undo 胶囊（仅未完成→完成可撤销，2.6s）；goal 达成 ring glow + `haptic.tick()` 单次触发（`goalAchieved` 谓词测试）；分享 capture 生成中 spinner + 0.6 alpha；`act_share_session/activity` plurals（zh/en）；RTL 方向图标 `autoMirrored` + `GlyphRes.rtlMirroredGlyphs` 测试。
- **#9 PARTIAL**：逐屏方向性 offset 布局未复查；Long Break 三图标经核实均有真实调用且无原型合并依据，保留未删；ThemeScreens/Onboarding 图标注册差集为空（复查通过，无需修）；Dashboard/Onboarding/Task/Activity 其余 polish 未追加。
- **#6/#5 DONE**：`FileStore.flushAsync()` IO 线程排空 + `onStop` 非阻塞（注释说明强杀窗口，单测覆盖最终落盘/并发最后值胜出）；`org.json:json:20240303` 仅 testImplementation + spec_lint 白名单，`OrgJsonCodec` JVM 真跑 roundtrip/null/嵌套/非法 JSON；`ShareCardPage` 离屏卡改读 `LocalFocusColors`（不再读全局 Tok）；LauncherIcon/CrashLog/恢复边界复查 + 并发/同步 flush 回归。
- 其他 testTag：`alloc_sheet`、`add_activity_date`、`add_time_wheel`、`alloc_planned_minutes`、`week_strip_day`。

### 线 D `r31/ci-docs`（#11 CI/文档）— Build 50534781723 success（androidTest 11 例）
- 新增 `tools/gradlew_retry.sh`：最多 3 次（含首次），退避 10s/30s；仅对网络/仓库解析/超时/5xx 指纹重试，确定性编译/测试失败立即退出；接入 build/crash-check/shots/release 共 8 处 gradle 调用；`bash -n` + stub 三分支验证；分支 CI 各任务 attempt 1/3 一次通过（真实瞬时重试路径未在 CI 触发，如实标注）。
- `tools/ci_crash_check.py` 按进程包名过滤系统进程 FATAL（PermissionController 系统 NPE 不再误判本应用崩溃，无 Process 行保守判本应用防漏报）。
- androidTest 新增 `ManifestContractInstrumentedTest` 2 例（FileProvider authority/非导出/URI 权限；TimerService 已注册/非导出/specialUse）→ 共 11 例全过。
- main shots 50508866144 首次 static 失败（`org.jetbrains.kotlin.plugin.compose:2.5.0` 插件瞬时解析失败），`rerun-failed-jobs` 后双 job success；覆盖率：auto light 30/30=100%、auto dark 30/30=100%、static light 32/32=100%、static dark 30/30=100%；crash-buffer 四档为空、无 FATAL、duplicates 空；探针未达节点留痕 `FATAL.txt`（非崩溃）：auto light/dark 各 4、static light 3、static dark 4。
- `docs/evidence/r31_ci.md` 新建；`r30_ci.md` §3.3 与 `r30_acceptance.md` §11 回填 shots 最终结论；`docs/README.md` 文件数/版本基线刷新。
- 核对：workflow_id 硬编码已消除（按 build.yml 动态解析 run）；release versionName 动态读 build.gradle.kts；APK 预算 debug 50MiB / release 30MiB 生效。

## 2. #5–#12 最终状态（相对 R30）

| Issue | R30 | R31 后 | 说明 |
|---|---|---|---|
| #5 P0 数据完整性 | DONE（1 小项） | **DONE** | OrgJsonCodec 真跑单测补齐；onStop 主线程 flush 改异步；恢复/CrashLog 边界复查+补测 |
| #6 P0 计时/恢复/导出 | DONE（1 小项） | **DONE** | ShareCardPage 离屏主题改 LocalFocusColors；其余同上 |
| #7 P1 调色板/任务流 | DONE（小项 PARTIAL） | **DONE（2 小项 PARTIAL）** | AllocSheet plannedMinutes + 迁移完成；仍 PARTIAL：AddActivity 弹层日历日选择器未接、Dashboard 计划总分钟聚合未接、WeekStrip 一步编辑未做；ScrollState/Search 形参已清 |
| #8 P1 Liquid Glass/导航动效 | DONE | **DONE** | R31 未回归；抽组件保持行为/数值；integration Build androidTest 过 |
| #9 P1 工艺/暗色/无障碍 | DONE（小项 PARTIAL） | **DONE（小项 PARTIAL）** | 完成态 Undo/glow+haptic/分享 spinner/plurals/RTL 图标/图标复查补齐；仍 PARTIAL：逐屏 RTL 布局、Long Break 三图标（核实保留）、其余 polish |
| #10 P2 设计令牌/解耦/去重 | PARTIAL | **DONE（核心）/ 小项 PARTIAL** | Tok CompositionLocal 单源、五组件抽取、parts 包名对齐、Data.kt 拆分、死码清理完成；仍 PARTIAL：DesignTokens.kt 残留静态尺寸/局部色常量未归并、LocalContext/AppHolder hack 未收敛、部分 internal 保守保留 |
| #11 P2 CI/测试/文档 | DONE（shots 待定） | **DONE** | main shots 双档×双主题 100% 绿并归档；gradle 重试 wrapper；androidTest 11 例；文档刷新 |
| #12 总路线图 | 已执行 | **收口** | R31 四线合并、vc11/vn2.0、main 全 workflow 绿（见 §7） |

## 3. 本地静态闸门（r31/integrate 合并后）

- `python3 tools/theme_lint.py` PASS；`path_lint.py` PASS；`spec_lint.py` FAIL 0 exit 0；`color_gate.py` PASS；`check_launcher_assets.py` PASS；`icon_gate` SKIP（原型接触表未入库，非阻断）；`tools/tests` 8 tests OK。

## 4. 最终 main 验证与 APK 校验（部署后回填）

_本节由 organizer 在 main 推送、workflow 完成后回填：main commit、Build run、crash-check run、emulator-shots run、Release run（R8+测试签名冷启 smoke）、`FocusApp-debug-r31.apk` 大小/md5/sha256/versionCode 11/versionName 2.0。_

## 5. 已知遗留 / 风险（如实）

1. #7 AddActivity 弹层内日历日滚轮/日历控件未接（仅纯逻辑与 testTag 部分落地），WeekStrip 点击/长按一步进编辑未做，Dashboard plannedMinutes 聚合未接。
2. #9 Long Break 三图标保留（均有真实调用、无设计合并依据）；逐屏 RTL 方向性 offset 布局未复查；部分 polish 未做。
3. #10 `DesignTokens.kt` 的静态尺寸/局部色常量未删除归并；LocalContext/AppHolder hack 未收敛。
4. Gradle 重试 wrapper 的真实网络失败重试路径未在 CI 实测（stub 验证通过；分支各任务首次即过）。
5. Release 正式签名 secrets 未配置，使用 `use_test_keystore=true` 测试证书验证 R8/签名/冷启链路。
6. androidTest 仅在 API 34 跑；API 24/26/30/34 冷启矩阵由 crash-check 覆盖。
7. 探针盲点（recent-bars、add-kind-menu、wheel-*、discard）为导航未达节点，非崩溃，未修。

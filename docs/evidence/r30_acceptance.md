# FocusApp R30 整改验收报告（issues #5–#12）

> 基线：`main` @ `4aa0f37`（v1.8 / versionCode 9）。集成分支：`r30/integrate`。
> 交付版本：**versionCode 10 / versionName 1.9**（`app/build.gradle.kts`）。
> 诚实性约定：仅记录真实落盘代码与真实 CI 结果；未完成 / 部分完成的条目明确标 PARTIAL 并列剩余项。

## 0. 交付物与主链路证据

| 项 | 值 |
|---|---|
| 集成主线提交 | `742908a`（已 fast-forward 推送到 `main`）；其后 `95bc42a` 修 release smoke 脚本（单行 wrapper `tools/release_smoke.sh`） |
| main Build APK（run 50507193601） | **success**（build job + androidTest API34 job 均 success）https://github.com/bear20252026/focus-app/actions/runs/50507193601 |
| main crash-check（run 50507193544） | **success** https://github.com/bear20252026/focus-app/actions/runs/50507193544 |
| Release（`use_test_keystore=true`，run 50507868781 @ `95bc42a`） | **success**：R8 minify + V2 签名 + API34 模拟器冷启 `Status: ok`、crash buffer 空、无 FATAL、RESULT: PASS https://github.com/bear20252026/focus-app/actions/runs/50507868781 |
| Debug APK | 15,737,595 bytes；md5 `ec6a3590fb614bbf589fe626e0f23fc7`；sha256 `180173208965a23ab784cc33ab46b8983bb72533bb4e8bcc5d41bc9967165d14`；二进制 Manifest 解析：package `com.focus.app`，versionCode **10**，versionName **1.9** |
| Release APK（R8，测试签名） | 2,522,249 bytes；sha256 `1e153678e245089ef357af0fd44e20b00266644a35dce8532db3bca07f292085`；artifact `focus-app-release-1.9`（1,939,428 bytes 压缩后） |
| 冷启冒烟备注 | am start `Status: ok` 但 `Activity` 为系统 permissioncontroller 授权页（Android 13+ 首次通知权限由系统弹层接管），随后 `pidof com.focus.app` 非空、crash/errors 无 FATAL |
| 截图证据 | emulator-shots 主分支 run 50508866144 双档双主题全部 100.0%（auto/static × light/dark，详见 §11 与 `r31_ci.md` §3.3）；真机不可用，全部截图为 API34 模拟器实拍 |

> 注：main 上第一次 Release run 50507203497 失败于 smoke step 的多行 `script:` 被 android-emulator-runner 按行拆成多条 `sh -c`（`if ... fi` 被截断报 `end of file unexpected`）。根因修复：将冒烟脚本收进 `tools/release_smoke.sh`，workflow 只写 `script: bash tools/release_smoke.sh`（commit `95bc42a`），在 r30/integrate 复跑 run 50507868781 全绿；该 commit 随后并入 main。

## 1. #5 [P0] 数据完整性 / FileStore / LauncherIcon / CrashLog — **DONE**（含 1 项说明）

- 分支 `r30/p0-data`，commit `93c3748`，CI run 50477994067 success（~405 tests，+32 新单测）。
- 损坏 JSON 不再回退 legacy 清空：解析失败→`*.corrupt.<ts>` quarantine→`.bak` 恢复；FileStore 读写并发/同步异步/pending 去重/原子 bak/UTF-8/rename 失败回退/flush 超时日志；SettingsRepository icon clamp / actOrder 区分；KotlinJson/OrgJson 边界；LauncherIcon Mutex 串行+IO reconcile+单一 appIcon 数据源+失败写独立诊断文件；CrashLog AtomicBoolean/关闭清除/安全转型；GlassBackdrop PackageInfoCompat、panic 收窄；PanicFlags Long 版本。
- **说明/PARTIAL 细项**：`OrgJsonCodec` 无运行时单测（JVM classpath 无 org.json）；`onStop` 主线程 flush 保留仅补日志。

## 2. #6 [P0] 计时完成事件 / 进程死亡恢复 / RecordResult / locale / 分享导出 — **DONE**（含 1 项说明）

- 分支 `r30/p0-timer`，commit `affb1ae`，CI run 50478400367 success（385 tests）。
- `PhaseCompletion` 显式完成事件（Focus→Short break 正确、手动完成不失通知）；TimerService `setSubText`+Chronometer+LocaleHelper；进程死亡恢复按 anchor+remaining 仅补记一次且仅 Accepted bump；`firstStartedMs`/时长统一 clamp、phase0 focus；`RecordResult` 贯穿并 UI 提示；LocaleHelper 默认 Lang.SYSTEM 对齐、ROOT、zone；分享导出去除 `resolveActivity` 门、text/plain fallback、OnPreDraw 帧回调、取消/回收、MediaStore `IS_PENDING`/`RELATIVE_PATH`、历史日期摘要；集成时删除 MainActivity 重复 `TimerService.start`。
- **说明/PARTIAL 细项**：`ShareImageRenderer` 离屏旧卡仍读进程级主题快照（见 #10 离屏隔离）。

## 3. #7 [P1] 调色板索引 / 日期选择器 / 任务删除与逾期 / 虚假趋势箭头 — **DONE**（含小项 PARTIAL）

- C 线 `r30/p1-palette-data` commit `4c80cd3`（run 50481856566 success）；D 线 `r30/p1-task-flows` commit `22c854b`（run 50482360434 success）；merge `76cabea`（integrate run 50483057334 success）。
- C：AccentColors 20 色单一来源、`#EC6865` 恢复、旧黑白→石墨/银、`setTheme(hex/AccentColor)`、Onboarding swatches 按 hex；日历 LocalDate 数学+weekStart+isZh；DurSheet 偏移+手风琴；统计 plausible/先求和再除 60/跨午夜/未来剔除/LAST_10 左→右/趋势真实差值/ReadOnlyList recordsVersion/TaskActivityCard/YearOverview 12 月；+17 单测。
- D：任务行内删除+Undo+Trash 空态/Cancel/Lazy/真实文案；TODAY 含逾期+徽标；TaskDetail 单次落库/越界/isZh/Save contentDescription/删除入口；AddActivity dirty/删行/imePadding/真实时长/拖拽累积/双轮确认/zone；Search 状态保留/contentPadding/×/autofocus/ImeAction；Settings dp 阈值/去嵌套按钮；ThemeScreens 去死行/Auto dark 恢复/真实图标预览/黑白描边；Dashboard 上下箭头/禁用态/去嵌套滚动/休息标签/空态 CTA；ActivityScreen `key(key)`；+10 单测。
- **PARTIAL 细项**：AllocSheet 未拆独立 plannedMinutes（折算 segments 写回）；TaskDetail 单任务休息时长改全局文案语义；AddActivity 无日历日期选择器；Search 保留 scroll 形参（AppShell 未删）；Onboarding/Overview 两处 `ScrollState(0)`。

## 4. #8 [P1] Liquid Glass 光学管线 / BottomCluster / TopBars / 导航动效 — **DONE**（含小项说明）

- E1 `r30/p1-glass` commit `754761b`（run 50497022803 success）：`GlassRole` 光学配方（Light tint α .38–.55、blur 10–16dp、方向 rim、阴影；Dark obsidian `#1C1C1E` α .50–.64 rim .16–.24；删除 95% 实心罩/`glassDemoteBase`；TabIndicator lens+条件色散；PillBtn 去 GlassSurface；MainActivity onCreate 解析 GlassConfig；GlassRecipeTest 10 + GlassConfigParseTest 6）。
- E2 `r30/p1-glass-chrome` commit `a94c64d`（run 50496017804 success）：BottomCluster 等分槽位、指示器对齐、prevIdx 竞态、胶囊可点/圆角/55dp 展开；testTags `tab_dashboard`/`tab_tasks`/`tab_activity`/`fab_search`/`timer_capsule`/`timer_play`/`compact_nav`；TopBars 去双 inset、渐进羽化、crossfade、Sticky、Ico.User 24dp、`top_actions`；+9 单测。
- F `r30/p1-nav-motion` commits `bf9655c`→`b9e4632`→`1758ade`（run 50494193689 success）：typed IntOffset spring + sp 修正、RouteExitMatrixTest/draft-not-overlay 契约对齐。
- 集成后删除 AppShell 重复 GlassConfig remember（`af231f8`）；集成 run 50497656466 success。

## 5. #9 [P1] Apple 级工艺：字体瘦身 / 图标统一 / Adaptive Icon / 暗色 / 无障碍 — **DONE**（含小项 PARTIAL）

- G `r30/p1-craft-base` commit `b549909`（run 50499095060 success）：删 4 个 Noto SC TTF ≈42MB；AppSans=系统 sans+CJK 回退、tnum、字阶映射；42 vector 统一 24 viewport+stroke 2 round、去 baked 色/死资源；Adaptive Icons anydpi-v26 三套 background/foreground/monochrome + `check_launcher_assets.py` 升级；`values-night/themes.xml` + 冷启按保存 themeMode 防白闪；暗色 canvas `#000`/card `#1C1C1E`/tertiary `#2C2C2E`、`Palette.of(hex,dark)`；WCAG 相对亮度 onAccent、sub 加深 `#5C5D61`；4 处 BasicTextField cursorBrush；ThemeScreens 真 launcher 图标预览；+7 WCAG/字体用例。debug APK 减重至 ~14.3–15.0MB。
- H `r30/p1-polish-a11y` 提交链 `45e2027`→…→`ca5afd7`（run 50499873402 success）：Dashboard hero/紧凑引言/空态 CTA；Onboarding 玻璃 Skip/Back/阴影序/预览卡/应用内玻璃 toast 去 `Toast.setView`；TaskRow due/note/segments/strikethrough；TaskDetail 时长值/快捷操作/丢弃确认；Activity 归类 PeriodCardKeys；48dp 热区、Role/stateDescription/contentDescription、dbgstate 去语义树、负 offset 修正、中文“专注”、英文日期 idiom、去 iOS-ism；R30PolishA11yTest 4 例。
- **PARTIAL 细项**：Activity 共享 parts 的 WeekStrip 完整态/一步编辑/goal glow/Undo/share loading 未做；plurals 未全转；RTL chevron 未深入；Long Break 三图标未合并；TimerSheet `lsTsTime` 未改。

## 6. #10 [P2] 设计令牌 CompositionLocal 体系 / 解耦 / 去重清理 — **PARTIAL（核心已落地）**

- I 线 `r30/p2-tokens` commits `0927932`/`1d8514d`/`d38aec0`，run 50503859242 success：新增 `core/DesignSystem.kt` 不可变 `FocusColorTokens/FocusGlassTokens/FocusDimensTokens/FocusMotionTokens/FocusThemeTokens` + `LocalFocusColors/Dimens/Glass/Motion/Theme`；`Tokens.kt` 改只读兼容门面（移除 mutableStateOf/SideEffect/applyTheme）；`FocusTheme` 经 CompositionLocalProvider 提供并按 dark 重建 palette；`Theme.kt` `resolveThemeTokens`/`AccentColor.palette(dark)`；`DesignTokens.kt` 删未引用常量；`Glass.kt` 走 `LocalFocusGlass` 且保留 E1 光学数值；`ShareImageRenderer` 离屏按入参 mode/systemDark 解析自身快照并显式提供 LocalFocus*，不写全局；`AppShell` 背景读 `LocalFocusColors`；`MainActivity` 传 `accentHex`；spec_lint 注册 `core/DesignSystem.kt`；R30DesignSystemTest 7 例。
- J 线 `r30/p2-cleanup` commit `aef89fe`，run 50502307436 success（476 tests）：删 `ActivityCardEdit.kt` 及测试、`Repo.weekBarHeight`；保留并注明 AppSelectors.kt/PrefsStore/formatMinutes/Task.deleted；删重复别名并迁移；`AppViewModel.kt`→`FocusContainer.kt`；`TimerDriver` 移到 `ui/shell/TimerDriver.kt`（AppShell 零改动）；QuoteRotation 实例隔离+惰性+nowDate 单次取时；onCleared 清理；NowDateDerivationTest 2 例。
- **PARTIAL 剩余**：①约 40 个屏幕/parts/shell 文件、约 700 处 `Tok.*` 仍经兼容门面（非组合绘制作用域 Canvas/drawBehind 无法读 CompositionLocal，故 Tok 保留为只读快照持有者）；②重复尺寸/色常量残留：`BottomClusterMetrics.NAV_HEIGHT_DP=62`、`DesignDimens.CARD_RADIUS_DP=22/NAV_HEIGHT_DP=54`、`TabJelly`/`AppOverlays` 局部色；③高重复组件抽取 GoalRing/FocusSegmentedControl/FocusSheetScaffold 未做；④`ShareCardPage` 旧 Tok 读取仍解析进程快照；⑤J 线的 parts 包名对齐 / Data.kt 拆分、LocalContext/AppHolder hack 收敛未做（映射见 `r30-issue10-J-report.md`）。

## 7. #11 [P2] CI / 静态闸门 / androidTest / 文档 — **DONE（CI 流水线 + shots 主分支结论已回填，见 §11）**

- K 线 `r30/p2-ci-tests-docs` 提交链 `50ba653`→…→`d66f601`（branch run 50503519787 success）。
- build.yml：spec_lint FAIL 阻断（白名单补 desugar_jdk_libs / androidx test / espresso / Compose ui-test；本地 spec_lint 现 FAIL 0 exit 0）；打印 APK 体积并设预算（debug 50MB / release 30MB，可 repo vars 覆盖）；新增 API34 `connectedDebugAndroidTest` job。crash-check/shots 动态解析 build.yml run。shots.yml 双主题 light/dark、覆盖率闸门任一主题 <90% 失败（历史基线 light/static 27/30=90.0%）。release.yml 动态读 versionName、R8+签名+API34 冷启 smoke。tools/shots.sh 修复 onboarding 选色/Next、Skip 兜底、PROBES=0、assert_fg 冷启恢复、THEME_TAG、文案 needle、pager fling 220ms。新增 androidTest 9 用例（TimerService / ShareExport / Accessibility）。docs/README.md 刷新。
- 实跑：main Build **success**（build + androidTest 双 job success，9 用例通过）；main crash-check **success**；release smoke 修复后 **success**；main emulator-shots 见 §11。
- **回填**：`r30_ci.md` 骨架已补 main 实测值；emulator-shots 主分支最终结论见 §11（run 50508866144，双档双主题均 100.0%）。

## 8. #12 [Directive] 总路线图 — 波次执行记录

| 波次 | 内容 | 分支/提交 | CI |
|---|---|---|---|
| Wave1 P0 | #5 数据 | `r30/p0-data` 93c3748 | 50477994067 success |
| Wave1 P0 | #6 计时 | `r30/p0-timer` affb1ae | 50478400367 success |
| Wave2 P1 | #7 C 调色板/数据 | `r30/p1-palette-data` 4c80cd3 | 50481856566 success |
| Wave2 P1 | #7 D 任务流 | `r30/p1-task-flows` 22c854b | 50482360434 success |
| Wave2 集成 | merge | 76cabea | 50483057334 success |
| Wave3 P1 | #8 E1 Glass 核心 | `r30/p1-glass` 754761b | 50497022803 success |
| Wave3 P1 | #8 E2 Chrome | `r30/p1-glass-chrome` a94c64d | 50496017804 success |
| Wave3 P1 | #8 F 导航动效 | `r30/p1-nav-motion` 1758ade | 50494193689 success |
| Wave3 集成 | merge + 去重 | af231f8 | 50497656466 success |
| Wave4 P1 | #9 G 工艺基底 | `r30/p1-craft-base` b549909 | 50499095060 success |
| Wave4 P1 | #9 H 打磨/无障碍 | `r30/p1-polish-a11y` ca5afd7 | 50499873402 success |
| Wave4 集成 | merge | 613722d | 50501227163 success |
| Wave5 P2 | #11 K CI/测试/文档 | `r30/p2-ci-tests-docs` d66f601 | 50503519787 success |
| Wave5 P2 | #10 J 清理 | `r30/p2-cleanup` aef89fe | 50502307436 success |
| Wave5 P2 | #10 I 令牌 | `r30/p2-tokens` d38aec0 | 50503859242 success |
| 收口 | 合并 K/I/J + versionCode 10 / 1.9 | cedf009→c3a4dcc | 50504319205 build success / androidTest 1 fail |
| 修复 | androidTest 中文“专注”断言 | 742908a（main） | 50506408268 双 success；main 50507193601 双 success |
| Release 修复 | smoke 单行 wrapper | 95bc42a | 50507868781 success |

## 9. 验证口径与静态闸门（本地）

- `python3 tools/theme_lint.py`、`path_lint.py`、`color_gate.py`、`icon_gate.py`、`check_launcher_assets.py`、`tools` unittest 全 PASS。
- `python3 tools/spec_lint.py`：FAIL 0，exit 0（修复 K 线白名单后）。
- 已取消/被替代的 integrate 旧 runs：50500563728/50501227163 附近重复、50506408288（旧 shots，取消让出 runner）。
- 说明：本地无 Android SDK，未在本地执行 gradle；所有编译/单测/androidTest/模拟器截图/Release 均在 GitHub Actions 实跑。

## 10. 版本与 APK 校验命令

```
$ stat -c %s FocusApp-debug-r30.apk
15737595
$ md5sum FocusApp-debug-r30.apk
ec6a3590fb614bbf589fe626e0f23fc7
$ sha256sum FocusApp-debug-r30.apk
180173208965a23ab784cc33ab46b8983bb72533bb4e8bcc5d41bc9967165d14
```
二进制 `AndroidManifest.xml` 解析结果：`package=com.focus.app`，`versionCode=10`，`versionName=1.9`。
（APK 来自 main Build run 50507193601 的 `focus-app-debug` artifact，落盘 `/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r30.apk`。）

## 11. 已知遗留 / 风险

1. #10 为 PARTIAL：令牌核心 + 兼容门面已落地，但旧屏 ~700 处 Tok 迁移、重复常量收口、组件抽取（GoalRing/SegmentedControl/SheetScaffold）与 parts 包名/Data 拆分未完成，详见 §6。
2. #9 H 线若干 polished 细节（WeekStrip 完整态、一步编辑、goal glow、Undo/share loading、plurals、RTL、Long Break 三图标）未做。
3. #7 小项：AllocSheet 未拆独立 plannedMinutes、AddActivity 无日历日期选择器、两处 ScrollState(0)。
4. #5/#6 小项：OrgJsonCodec 无 JVM 运行时单测、onStop 主线程 flush 仅日志、ShareCardPage 旧 Tok 读取进程快照。
5. Release 真机签名 secrets 未配置，本次以 `use_test_keystore=true` 的测试证书（CN=Focus Test）验证 R8/签名/冷启链路；正式发布需配置 release keystore secrets。
6. emulator-shots 主分支最终结论（run **50508866144**，main @ 2e72687，attempt 2 success）：auto light 30/30=100.0%、auto dark 30/30=100.0%、static light 32/32=100.0%、static dark 30/30=100.0%；crash-buffer 空、无 FATAL EXCEPTION、duplicates.txt 为空。attempt 1 static 为 Gradle 插件 / 仓库瞬时解析失败（非代码问题），rerun-failed-jobs 后转绿。明细与 artifact 见 `r31_ci.md` §3.3 与 `r30_ci.md` §3.3。

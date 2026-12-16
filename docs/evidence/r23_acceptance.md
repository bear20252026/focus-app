# R23 验收对照（R21/R22 剩余项清零 + v1.2 真机闪退热修）

起点 main `702148e`；R23 分支 `r23/a1-layer`(96af93b)、`r23/a2-immutable`(00ce74c)、`r23/a3-locale`(2fc1a2b)、`r23/d-shots`(1f01f81)、`r23/e1-split`(b4669ca)、`r23/e2-split`(803bb50)、`r23/e3-tidy`(c6a6857)、`r23/f-p2`(63f8281)，热修 `hotfix/v1.3-r23`(fc15007)；合并分支 `integrate/r23`（head `10d602c`）→ main `12ebe0d`（`--no-ff`）。

## 〇、v1.2 真机闪退 + 灰机器人 + 图标裁切 热修（最高优先级）

| 问题 | 根因 | 修在哪 | 验证 | 状态 |
|---|---|---|---|---|
| 进引导页闪退 `IllegalArgumentException: Only VectorDrawables and rasterized asset types are supported` | `Onboarding.kt AppIcon` 用 `painterResource(R.mipmap.ic_launcher_N)`，API26+ 解析到 adaptive-icon XML，Compose 不支持 | 新增 `res/drawable-nodpi/ic_onb_1/2/3.png`；`Onboarding.kt` 新增 `onboardingPreviewRes(index)`，`AppIcon`/toast 改纯位图；`tools/spec_lint.py` 新增规则 22：`painterResource(` 同行 `R.mipmap.` → FAIL | `OnboardingPreviewTest`（0/1/2→ic_onb_1/2/3，越界 clamp）；CI build run 49783513580 / 49787774840 单测通过；emulator-shots run 49784627507 `02-onboarding-icon` 两档 hit=1 出图、crash-buffer 0 行、logcat 无该异常 | **DONE** |
| 桌面/应用信息显示灰机器人 | `AndroidManifest.xml` 的 `<application>` 与 `.MainActivity` 无 `android:icon`/`roundIcon` | `<application>` 与 `<activity .MainActivity>` 补 `android:icon="@mipmap/ic_launcher_1"`、`android:roundIcon="@mipmap/ic_launcher_1_round"`；alias 保持各自 icon | aapt2 badging：application-icon 160/240/320/480/640/65535 全部 `res/mipmap-*dpi-v4/ic_launcher_1.png`；`tools/check_launcher_assets.py` 补断言 PASS | **DONE** |
| 桌面图标被自适应裁切（白边被裁光） | `mipmap-anydpi-v26/ic_launcher_*` adaptive XML 覆盖同名 PNG，只显示中央 72/108；`AppIcon` 还有 `.clip(CircleShape)` | 删除 `mipmap-anydpi-v26/` 全部 6 个 XML 与无引用 `*_fg.png`（APK 内 anydpi 条目=0）；用用户 2048 原图 LANCZOS 整图等比重生成 5 密度 `ic_launcher_1{,_round}.png`（48/72/96/144/192，不裁切）；`AppIcon` 去 `.clip(CircleShape)` 用 `ContentScale.Fit` | 解 APK 内 xxxhdpi `ic_launcher_1.png` 192×192，蓝圆 bbox 归一化 0.104/0.104/0.891/0.891（原图 0.107–0.894）；`02-onboarding-icon.png` 目视三枚候选完整显示、无圆裁、无灰机器人 | **DONE** |

- 版本：`versionCode = 4`、`versionName = "1.3"`（aapt2 实测）。`TimerService` 的 `setSmallIcon(R.drawable.ic_clock)` 未变；全仓无 `android.R.drawable.*`/`sym_def_app_icon`/`windowSplashScreenAnimatedIcon`。
- 缺口：shots 产物内 `shots/icon-dump.txt` 未落地（追加的 dumpsys 重定向未进 artifact，原因未定位）；application-icon 证据以本地 aapt2 badging 为准。

## 一、A. 3 条 PARTIAL → DONE

| # | 项 | 落点 | 验证 | 状态 |
|---|---|---|---|---|
| 5 | Activity 屏内层 1→0 | `ActivityScreen.kt:78-133` 删除屏内 `layerBackdrop`/Provider/`rememberSafeBackdrop`，固定 band 抽为 `ActivityHeaderBand` 提升到 `AppShell` 的 `GlassOverlayLayer`（现拆分至 `shell/AppOverlays.kt`，`Route.Activity` 时渲染，读外壳 `LocalBackdrop` 兄弟层不成环），`headerHeight` 回传内容列占位；`SafeBackdrop.kt:29 innerBackdropBudget(route)=0`；`Modifier.layerBackdrop` 代码调用点 2→1（仅 `AppShell` 外壳）；`BackdropBudgetTest.everyRoute_innerBudgetZero_totalAtMostOne`（11 路由） | CI build 221 例 0 失败；emulator-shots 未在截稿前完成复验（见 §四） | **DONE**（代码/单测；出图视觉复核缺失，见§四） |
| 10 | 运行期不可变 | 新增 `core/ReadOnlyList.kt`（`ReadOnlyList<T> : List<T> by source` 不实现 MutableList，读透传保留 Compose 订阅）；`TaskRepository.kt:25-29`/`ActivityRepository.kt:24-26` 暴露 lazy 视图；`State.kt:155-160` 别名绑包装对象 | `R23ReadOnlyViewTest` 8 例（三句柄不可变、视图反映仓库写入、副本不影响、别名绑定、包装稳定） | **DONE** |
| 17 | LocaleHelper 带 Context 入口单测 | `LocaleHelper.kt` 抽 `dayName(lang,ms)`/`monthDay(lang,ms)` 纯重载，Context 入口薄转发；`durationMin` 资源口径由 `Repo.formatMinutes` 覆盖（规则 19 只扫 main，无需改 spec_lint） | `R23LocaleContextTest` 5 例（zh/en 星期/月日/年月日/无补零/duration 边界） | **PARTIAL→DONE（口径：Context 入参本身不 new，纯函数全覆盖；durationMin 的 Context 资源查找仍无 JVM 直测）** |

## 二、B. #15 出图脚本（r23/d-shots 1f01f81）

- 改动：`tools/shots.sh`（add 簇点击改走最内层 clickable 容器落点 + 双击/长按重试；静态组豁免沿用 d253b3e）、`.github/workflows/shots.yml`（+图标 dump 证据步骤）。
- CI：r23/d-shots emulator-shots run 49785131618 截稿仍在跑，无 manifest；integrate/r23 emulator-shots 未获结果；上一轮有效实测仍为 R21-D run 49773206119 的 **22/30=0.733**。
- 状态：**PARTIAL**（未复验，不写 DONE；add 簇点击根因仍未在 CI 证实修复）。

## 三、C. P2 全部剩余项

| 项 | 落点 | 验证 | 状态 |
|---|---|---|---|
| DST/时区 | `Clock.kt:49-69`（`LocalDate.ofInstant`/`ZonedDateTime`）、`Data.kt:171,262,313`（`daysInMonth` 用 `LocalDate.lengthOfMonth`，去默认时区） | `R23DstTimezoneTest`：NY 2024-03-10/11-03 记录归属日与分钟切分、闰年 2 月、shiftDay 跨 DST | **DONE** |
| `prev/setPhase` 落记录语义 | `TimerController.kt:148` prev 不落库直接切；`:154` setPhase 与 next 一致先 `recordCurrentPhase()` 再切；KDoc 写明 | `R23PhaseSemanticsTest` 3 例 | **DONE** |
| `finishEarly` UI 接线 | `ui/shell/TimerSheet.kt:235` 右侧跳过钮由 `st.next()` 改接 `st.finishEarly()`（未新增 UI、未改尺寸/背板） | `R23FinishEarlyWiringTest.timerSheetSkipEntryWiresFinishEarly`（源码断言） | **DONE** |
| `weekStart` 接 UI | `State.kt:196` `alignedWeekBars()` 转发；`ActivityScreen.kt:198` `DateRange.WEEK` 走 `st.alignedWeekBars()`，柱标签按 ISO 日期 `isoWeekdayIndex` | `R23WeekStartTest`（周日起点/切周一起点首日变化） | **DONE** |
| 跨午夜/重叠校验 | `ActivityRepository.kt:114-142` 写入闸门：end<=start / sec∉[1,24h] / 区间>24h 拒绝+WarnLog；重叠拒绝新记录保留先写者，相切放行；`addManualRecord` 同闸门 | `R23RecordGateTest` 4 例；既有夹具重叠已改非重叠 | **DONE**（历史已落库旧数据 restore 不过闸门，注释说明） |
| 通知补发口径 | `ServicePolicy.kt:35 skippedMultiplePhases` + KDoc：跨多相位只合并一条完成通知展示当前相位；`TimerService.kt:112` 注释对齐 | `R21ServiceTest.skippedMultiplePhases_flagsOnlyWhenCrossingMoreThanOne` | **DONE（口径定版；未新增"N 段"文案）** |
| 主线程 IO / 线程约束 | `Store.kt:12-15` 同步语义注释；`TimerService.kt:43` scope 改 `Main.immediate`；文件 IO 下沉未做 | — | **PARTIAL**（内存缓冲/顺序 flush 高风险未硬改） |
| targetSdk specialUse | 代码保留（API34+ SPECIAL_USE），真机未验 | — | **PARTIAL**（真机未验） |
| 大文件拆分 | Glass.kt 543→298（新 GlassBackdrop 185/GlassDraw 82）；AppShell 634→313（新 AppOverlays 94/TopBars 266）；BottomCluster 477→267（新 BottomClusterParts 241）；TaskSheets 528→234（新 parts/TaskSheetsDueParts 174/TaskSheetsAllocParts 185）；ActivityExtras 531→80（新 parts/ActivityExtrasAddParts 102/ActivityExtrasShareParts 248/ActivityExtrasOverviewParts 155） | CI build 221 例 0 失败（含拆分后编译） | **DONE** |
| 孤儿 string | 删 52 键（中英 104 条）：strings_act 5、strings_common 26、strings_onb 1、strings_tasks 2、strings_set 18；保留 `act_months`（array 误报）；孤儿候选 53→1，中英 227/227 成对 | spec_lint FAIL 0；XML 解析通过 | **DONE** |
| 私有色 / dp | `Tokens.kt` 新增 goalArc/goalFill/goalNum/quoteMark/quoteText；`ActivityParts.kt`/`Dashboard.kt` 5 处私有色收口 Tok；dp 字面量 559→551（未批量收口，屏内专用值按 §3.2b 保留） | color_gate PASS | **PARTIAL**（5/9 私有色；4 处保留：2 在禁改文件后已拆分文件、Settings BrandRed 设计决策、Atoms 公共色） |
| 零引用定义 | 删 5 个：Atoms.kt `Toolbar`/`ToolbarBtn`/`Chip`、ActivityParts.kt `dayMsAt`、NewTask.kt `ToolIconBtn` | grep main+test 0 引用；CI 编译通过 | **PARTIAL**（余 3 在他人域：`weekBarHeight`/`formatMinutes`/`resetShaderCount` 未删） |
| ≥100 行函数拆分 | SearchScreen 底部栏抽 `SearchInputBar`；TaskDetail 抽 `DetailHeader`/`DetailChips` | CI 编译通过 | **PARTIAL**（AddActivity 两个暂缓；TimerSheet/ScreenContentLayer/StickyTopBar/monthExtras 属禁改域未拆；`clusterNavPillVisible`/`Glyph` 系脚本误报） |
| 三层转发 helper 合并 | 未改（全部位于禁改 core 文件） | — | **NOT DONE**（理由：本轮域限制） |
| DEV_SPEC §8.1 登记 | `docs/DEV_SPEC.md`：文件总数 48→52，登记 NotifyBuilder/ServicePolicy/PanicFlags/AppStateViewModel/SafeBackdrop/AddActivity；过时色值/数字 grep 无残留 | — | **PARTIAL**（R23 新拆出 13 个文件/R23 新测试未登记，spec_lint 仅 WARN 877） |
| 删旧 tools/shot.sh | R21 已删 | — | **DONE** |

## 四、CI 与 APK

| 项 | 值 |
|---|---|
| integrate/r23 最终 Build APK | run **49787774840**（commit 10d602c）**success**；`UNIT_TEST_SUMMARY files=38 tests=221 failures=0 errors=0 skipped=0`（R21 194 → 221，+27） |
| 期间失败轮次（均已修） | 49785162762/49785158964（ed2342b：ActivityExtras 缺 dp import、BottomClusterParts 缺 size/padding import）；49785658044（526da09 同上）；49786073156（460ef39：e3 误删 ActivityParts/Dashboard getValue/setValue）；49786473455（9c805b5：R23FinishEarlyWiringTest `readText(encoding=)` 编译错误）；49787032193（10d602c：Gradle 插件下载网络抖动，重跑即过） |
| 静态五闸门 | spec_lint exit 0 FAIL 0（WARN 877）、icon_gate PASS、color_gate PASS、path_lint PASS、check_launcher_assets PASS；shots.sh bash -n OK、yml YAML OK |
| 最终 APK | `/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r23.apk` |
| 字节 | **39,530,616** |
| md5 | **`79ae5922efbd2c0a54c708ab362b5be8`** |
| sha256 | **`63146fbd1f9de74562ade477be9c18b2f34126f01917bb4a7b14722f110e3d44`** |
| versionCode / versionName | 4 / 1.3（aapt2 实测） |
| 证书 SHA-256 | `9c189394a4daf37f10ab8e3a809947740c7c0338f63a347cb68aa7cd488b01da`（CN=Focus Debug, O=Focus, C=CN） |
| application-icon | `res/mipmap-xxhdpi-v4/ic_launcher_1.png`（全密度指向 ic_launcher_1.png 位图；APK 内 anydpi 条目 0） |
| 中间包 hotfix（仅热修，v1.3） | 39,536,280 B，md5 `647817e8a95a1058650657cbf5fe0504`（已被最终包覆盖落盘） |
| main 合并 | `12ebe0d`（`--no-ff` 合 integrate/r23），已推 origin/main |
| emulator-shots | R23 全量复验未获结果：r23/d-shots run 49785131618 截稿仍在跑；main/integrate 多个 shots run（49777706625/49781087580/49781233353/49784489949/49784627507）同卡在 Capture screens。唯一有实证的 shots 是热修 run 49784627507：`02-onboarding-icon` 两档 hit=1 出图，其它帧因预存在去重/30-year-overview 未命中致 workflow failure |
| Release | v1.2 tag 上 asset 为 R21 包；v1.3 最终包以本地 `FocusApp-debug-r23.apk` 为准（未覆盖 Release） |

## 五、剩余未修清单（如实）
1. #15 出图脚本 add 簇/去重豁免：修复已提交但 CI 复验未完成，有效率停留在 0.733（PARTIAL）。
2. #5 屏内层归零后 Activity 顶栏浮层的 emulator 视觉复核缺失（编译+单测已过）。
3. D 线追加的 `shots/icon-dump.txt` 未落入 artifact。
4. 主线程文件 IO 下沉未做（高风险）；targetSdk 36 specialUse 真机未验。
5. 私有色 4 处/dp 字面量 551 处未全收口；零引用 3 个在他人域；长函数 AddActivity 2 个暂缓；三层转发 helper 合并未做；§8.1 未登记 R23 新拆文件。
6. emulator-shots 全量复验（含图标单入口 dump）。
# R20 验收对照（R19 架构审计全部问题修复）

基线 `main 48a229d` → 5 条并行线（独立 worktree：`wt-r20-a/b/c/d/e`）→ `integrate/r20` → `--no-ff` 合 main `45a40f7`。
本机只做静态闸门/审阅，未跑任何 gradle；编译、单测、出图均以 GitHub Actions 结果为准。

## 一、CI 结果（原样）

| run | 内容 | 结论 |
|---|---|---|
| 49748094586 | Build APK integrate/r20（首次合并，A/B/C/E） | failure：编译通过、152 测试仅 `TimerSheetPerfTest` 2 例断言失败（`sheetRingProgress` 未 clamp 到 0 / totalSec=0 返回 1f） |
| 49748875886 | Build APK integrate/r20（B 修复 f0062bd 后） | **success**：`UNIT_TEST_SUMMARY files=26 tests=152 failures=0 errors=0 skipped=0` |
| 49763016258 | Build APK integrate/r20（合并 D 后最终） | **success**：`UNIT_TEST_SUMMARY files=26 tests=152 failures=0 errors=0 skipped=0`；APK artifact 16981882220 |
| 49746783802 / 49751213833 / 49756829138 | Build APK r20/d-ci-shots（D 分支三轮，含 wrapper/PR 触发/产物复用改动） | success ×3（137 例 0 失败） |
| 49746783820 / 49751213724 / 49756828992 | crash-check r20/d-ci-shots | success ×3 |
| 49746783850 | emulator-shots r20/d-ci-shots（第 1 轮） | failure（脚本闸门）；manifest 18/31 命中，**24/26-timer-sheet.png 已出图** |
| 49751213834 | emulator-shots（第 2 轮） | cancelled（模拟器卡住，主动取消） |
| 49756830681 | emulator-shots（第 3 轮 bdc7b34） | failure（脚本闸门）；timer-sheet hit=1（`24-timer-sheet.png`），activity-top 恢复命中；add 簇/share pager/settings(三帧同 md5 判重)/activity-bottom/add-discard/year-overview 仍失败 |
| 49731413326（R18） | emulator-shots 基线 | failure，13/30 命中，无 timer-sheet 图 |

**计时面板图验收**（`.scratch/r20d/26-timer-sheet.png`，run 49746783850 制品）：半透明毛玻璃背板未变（背景仪表板透出并模糊）、中央 80dp 主蓝圆钮+白 Play、左右 46dp 主蓝圆+白 SkipPrev/SkipNext、右上玻璃圆底沙漏+、蓝色 05:00 时钟 + 相位四点半透明点 → **DONE**。

## 二、R19 P1 逐条（去重 23 条）

| # | 来源 | 问题 | 修在哪（file:line / commit） | 验证 | 状态 |
|---|---|---|---|---|---|
|1|B|杀进程长间隔恢复落超长记录|`core/TimerController.kt` recordCurrentPhase 秒数 `coerceAtMost(_totalSec)`；restoreTimer 墙钟对账+封顶挂起（64797f5）|CI 49763016258：`R20DataCorrectnessTest.longGapRecovery_recordsSecCappedToTotalSec`、`fullRunStillRecordsFullTotalSec` 通过|DONE|
|2|B|快照 running=true&&since=null 假卡死|`TimerController.restoreTimer` 归一化为暂停；persist 保持互斥|`restoreRunningWithMissingSince_normalizesToPausedWithoutStall`、`restoreAbnormalElapsed_isClampedToTotalSec` 通过|DONE|
|3|B|FileStore 写失败静默/损坏整包丢|`core/Store.kt` putString 失败 WarnLog+清 tmp、写前 `.bak` 备份、损坏回退 .bak；`Data.kt` `decodeLinesLenient` 逐行容错，Activity/Task 仓库 legacy 路径跳坏行留好行|`decodeLinesLenient_skipsBadLinesKeepsGoodOnes`、`_emptyInput_returnsEmpty` 通过；CI 152 例 0 失败|DONE|
|4|C/B|TimerSheet 根作用域直读计时态整面板重组|`ui/shell/TimerSheet.kt`（0c8a9e0 + f0062bd）：拆 `SheetRing/SheetClockText/SheetSubtitle/SheetPhaseDots/SheetPlayIcon/SheetPhaseHaptics` 叶子，根函数 0 处 st.timer* 读取；`sheetRingProgress` 纯函数|`TimerSheetPerfTest` 4 例通过；CI 152 例 0 失败|DONE（背板/透明/80·46dp 按钮未动，CI 图复核）|
|5|C|三屏嵌套 LayerBackdrop 一帧最多 4 层|`ui/common/SafeBackdrop.kt` 新增 `rememberSafeBackdrop()`，ActivityScreen/AddActivity/TasksOverview 三处重复逻辑收口（0c8a9e0）|CI 编译通过 + `TimerSheetPerfTest`（`sheetRingProgress`）；**未改拓扑层数**（并入外壳层会重建成环，见 B 线回报）|PARTIAL（收口 DONE，层数未减）|
|6|C|退出矩阵缺口（4 TaskKind/Detail(null,true)/bridge.draft）|`RouteExitMatrixTest.kt` 新增 5 用例 + 扩展 1 例（7f24113）|CI 49763016258 全部通过|DONE|
|7|C|canGoBack 未计 bridge 浮层|`core/State.kt:47-53,236,250-252` 新增 `OverlayBridge` 接口+`overlayBridge` 钩子，canGoBack 计入 `overlayBridge?.hasOverlay()`；`AppShell.kt:125` 注册、返回链顺序不变|`rootPage_bridgeOverlayOpen_canGoBackTrueAfterDismissFalse` 通过|DONE|
|8|A|ui/common 直接 FileStore 写熔断标志|`core/PanicFlags.kt` 新增，`Glass.kt:263` 段改调 `PanicFlags.fromContext(ctx)`，键名不变|CI 编译通过|DONE|
|9|A|业务排序/日期归并残留在 UI|未改（`TaskListScreens.kt:101`、`ActivityExtras.kt:326` 不在 A 线域）|—|NOT DONE（下轮候选）|
|10|A|门面透传内部可变集合|未改（风险大，State.kt 归 C 线且 C 未做）|—|NOT DONE（下轮候选）|
|11|A|弹层状态双轨 actSheet vs UiBridge|`UiBridge.kt:82-92` `hasOverlay()` 与 `dismissTopmost()` 共用同一字段集合（discardAsked/addOverlay/detailSub/setSheet/showSort/showDeleteConfirm/actionFor/draft），canGoBack 只读 hasOverlay；actSheet 保留 core 单一来源；draft 纳入 dismissTopmost 末位|矩阵 `bridgeDraft_dismissTopmost_clearsDraftAndHasOverlay` 等通过|PARTIAL（未整体迁移 actSheet 入 UiBridge）|
|12|B|服务重建窗口期状态一致|已核实共享实例无覆盖风险，未改代码|R19 报告结论|DONE（核实）|
|13|D|三 workflow 各编一次；单测无 PR 触发|`.github/workflows/build.yml` 加 `pull_request(main)`；crash-check/shots 复用同 commit Build APK artifact（取不到再兜底编译）；三轮 r20/d-ci-shots CI 全绿（bdc7b34）|run 49756829138 / 49756828992 success|DONE|
|14|D|CI 绕过 wrapper 直装 Gradle|三份 yml 改 `./gradlew ... --no-daemon`（仓库 wrapper 9.9.3 齐全），移除手工 gradle-version|同上一轮 CI success|DONE|
|15|D|出图脚本有效率 0.52、级联漂移、Dots 无 desc|`tools/shots.sh` 失败锚点回退+页面指纹+可点击容器+滚轮重试（acb3d5b/bb350a1/bdc7b34）；`BottomCluster.kt` 圆点加 `.a11y(R.string.timer_dots_desc)`；strings_common 中英新增|run 49746783850 命中 18/31（0.58），run 49756830681 timer-sheet hit=1；**有效率仍未达 0.90 闸门**|PARTIAL（timer-sheet 已稳定出图；add/share/settings/year 仍失败）|
|16|D|TimerService 生命周期/通知/FGS 无 JVM 测试|未做（D 线聚焦 CI/脚本）|—|NOT DONE（下轮）|
|17|D|LocaleHelper 格式化/设置开关缺用例|未做|—|NOT DONE（下轮）|
|18|D|分享 Intent 未授读 URI 权限；分享图不清理|`ActivityExtras.kt` 原始 Intent `addFlags(FLAG_GRANT_READ_URI_PERMISSION)`；`persistShareImage` 写入前 cleanupOldShareImages 清理 Pictures/FocusApp 旧图（8e005bd）|CI 编译通过（152 例）|DONE|
|19|D|DEV_SPEC §8.2/README §4「不做」过时|`docs/DEV_SPEC.md`、`docs/README.md` 按现状重写（已接线路由+源文件）（8e005bd）|静态闸门 spec_lint exit 0|DONE|
|20|D|§8.1「17 个 kt 文件」|改 48 个主源码 kt + 重建归属表（8e005bd）|同上|DONE|
|21|D|VISUAL §6 Paparazzi/docs/shots 过时|改为 emulator-shots / tools/shots.sh / shots/ 现状（8e005bd）|同上|DONE|
|22|D|§3.1 主题色旧值|12 色+7 中性色对齐 Tokens.kt 实测值（8e005bd）|color_gate exit 0|DONE|
|23|A/C|（交叉项：弹层/返回/状态）|见 #6 #7 #11|—|见上|

## 三、P2（约 53 条）处理结果

**已修**：目录 fsync（Store.kt rename 后）；`weekBars` 口径统一为仅 focus（Data.kt）；`UiBridge.reset`/draft 清理；`Glass` 第二 FileStore；图标数 41→45、Fixtures.kt 引用、§9.6 Calendar 说明、§9.2 字符串表、README §7.1（E 线）；`timer_dots_desc` 语义（D）；TimerSheet 未用局部变量/导入清理（B）；`allowBackup=false`；ActivityExtras 日志删 URI。
**顺带修**：R18 残留未用导入（B 线清理 TimerSheet）。
**未修 / DEFERRED（写清理由）**：主线程全量文件 IO 调度（性能改造，范围外）；跨午夜/重叠校验与双轨 JSON 边界（需产品口径）；`weekStart` 偏好空转；DST；`prev/setPhase` 不落记录语义；`toggleMode` 旧入口；通知不补发；targetSdk 36 specialUse 待真机；双驱动节奏；线程约束；`finishEarly` UI 接线；`Glass.kt` 549 行拆分/AppShell/TaskSheets/ActivityExtras/BottomCluster 大文件拆分（风险高，未做）；50 个孤儿 string（E 实测 spec_lint 要求中英成对、0 个 100% 可删，未删）；9 处私有色/448 dp 字面量收口；8 个零引用定义；10 个 ≥100 行函数；三层转发 helper；DEV_SPEC 中性色以外的文档残留；core 仓库原始行日志脱敏（WarnLog 无 BuildConfig.DEBUG 守卫，属 core 域未越界改）；旧残留 tools/shot.sh 未删。

## 四、静态闸门（integrate/r20 最终树）

spec_lint exit 0（FAIL 0）/ icon_gate exit 0 / color_gate exit 0 / path_lint exit 0（57/0）/ check_launcher_assets exit 0；`bash -n tools/shots.sh` OK。

## 五、APK（main 45a40f7 / integrate/r20 49763016258 artifact 16981882220）

- 39,422,393 字节；md5 `2ccf32553ee27294549a67e7c80063d1`；sha256 `73d94d16482d9c706da65e7cacb5fa4d177e887908018e2c0c1764b51004c4fd`
- versionCode 2 / versionName 1.1；单测 **152 例 0 失败**（R18 137 + A 6 + B 4 + C 5）

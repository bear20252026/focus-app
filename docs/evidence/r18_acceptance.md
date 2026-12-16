# R18 验收对照（专家 Issue #4 两条评论 2026-12-16 05:32 / 05:42）

分支 `r18/fixes`（commit `f27e9dd`）→ `--no-ff` 合入 `main`。
本机只做静态检查与代码审阅；编译、单测、出图全部由 GitHub Actions 完成。

## 一、CI 结果（原样）

| run | workflow | 结论 | 说明 |
|---|---|---|---|
| 49730608402 | Build APK（branch r18/fixes, commit f27e9dd） | **success** | 新增 `:app:testDebugUnitTest` 步骤：`UNIT_TEST_SUMMARY files=24 tests=137 failures=0 errors=0 skipped=0`；APK artifact `focus-app-debug` 16967797282 |
| 49731413326 | emulator-shots（workflow_dispatch, ref=r18/fixes） | **failure** | 两 job 均红在 `Capture screens on emulator`（脚本「有效率 <90%」闸门 exit 1，非崩溃）；artifact auto 16968842430（5,686,375 B，manifest 命中 13/30）、static 16968643186 |

出图 FATAL（节选）：`顶栏 更多`、`activity-bottom Timeline`、`share-progress`、`add-kind-menu / add-short / add-wheel-start / add-wheel-end / add-discard`、`timer-sheet（未定位到计时胶囊更多圆点：时钟右侧无 clickable 节点）`、`settings-top / settings-bottom / year-overview`。均为 needle 未命中的脚本定位问题（`26-settings-top.png` 实际停在「添加」页 = 前序 add 步骤未退出导致的级联漂移），无崩溃栈。

## 二、专家 6 条逐项对照

| # | 条目 | 根因 | 修在哪 | 静态检查 | CI 结果 | 状态 |
|---|---|---|---|---|---|---|
| 1 | 暂停态每秒 5 次强制重组全底栏+玻璃 | `tick()` 在 `if(!_running) return` 前无条件 `_tick += 1`；`BottomCluster` 顶层读 `timerLeftSec` | `TimerController.kt`：`lastReportedSec` 整秒节流，暂停态 `tick()` 直接 return 不写状态；`syncReported()` 在 toggle/addMinutes/applyPhase/setCustomDuration/onFinish/finishEarly 后刷新；`BottomCluster.kt` 拆 `CapsuleClockText` / `CapsuleTitle` / `CapsulePlayIcon` / `CapsuleRing` 叶子组件，顶层不再读任何 `st.timer*` | 代码审阅 + grep 确认顶层 0 处 `st.timer*` 读取；spec_lint FAIL 0 / WARN 879、icon_gate、color_gate、path_lint(57/0)、launcher 全过 | run 49730608402 success：`TimerControllerTest.pausedTickDoesNotAdvanceTimerTick`、`runningTickThrottlesToWholeSecond` 通过；总 137 例 0 失败 | **DONE（单测锁死）**；重组次数本身的真机 Profiler 未测 |
| 2 | 下拉关闭计时面板重复写专注记录 | `closeTimer()` 调 `recordCurrentPhase()` 但未停表/未清零已过时间 | `TimerController.kt`：`closeTimer()` 仅 `_open = false`；新增 `finishEarly()`（落库 + 归零 + 暂停 + syncReported）；`State.kt` 暴露 `finishEarly()`；旧 `TimerLinkageTest.earlyStop…` 改调 `finishEarly()` | 同上 | run 49730608402 success：`TimerControllerTest.repeatedOpenCloseDoesNotWriteRecords`（3 次 open/close 后 records=0、segments 不变；finishEarly 后 1 条 60s、segments+1）通过 | **DONE（单测锁死）** |
| 3 | 运行中改自定义时长卡死 | `setCustomDuration` 置 `_runningSinceMs=null` 却保留 `_running=true` | `TimerController.kt`：`_runningSinceMs = if (_running) clock.nowMs() else null` | 同上 | run 49730608402 success：`TimerControllerTest.setCustomDurationWhileRunningDoesNotStall`（改 10 分钟后拨 3 秒 → timerLeftSec==597）通过 | **DONE（单测锁死）** |
| 4 | 剩余 7 处白罩玻璃 | 顶栏圆钮留在 `ScreenContentLayer`（`layerBackdrop` 内），无法采样自身 → source==null 白罩 | `AppShell.kt` 新增 `TopActionsOverlay` 挂入 `GlassOverlayLayer`（Dashboard 用户钮 + 编辑方钮；TaskList 返回 + 垃圾桶/排序；TaskDetail 返回；Settings 关闭；YearOverview 关闭 44dp）；`UiBridge.dashEditing` 共享仪表板编辑态；5 屏内容列顶部留 `12dp + Tok.btnSize`（YearOverview 留 44dp 占位） | 代码审阅：5 屏内不再有顶栏 `CircleBtn/SquareBtn`（返回/关闭位为 Spacer 占位），7 处 GlassSurface 消费点全部移出录制层 | run 49730608402 success（编译/单测）；出图 run 49731413326 的 `04-dashboard.png` 目视确认两枚顶栏钮为真实玻璃（可透见背后内容），非白罩；但 tasks/settings/year-overview 因脚本级联漂移未出干净图 | **代码 DONE / 出图 PARTIAL**（仅 Dashboard 目视确认，其余 4 屏靠同层架构推断，未逐屏截图核验） |
| 5 | 「本月」柱图拥挤 | `BarCol` 写死 24dp 柱宽 | `ActivityParts.kt`：`barWidthMode()`（≤7→24dp；≤10→fillMaxWidth+≤16dp；>10→fillMaxWidth(0.72f)+≤8dp）、`barLabelVisible()`（本月首/尾/每 5 天稀疏）；动画延迟上限 240ms；`ActivityScreen.kt` 传 `bucketCount=buckets.size` | 同上 | run 49730608402 success：新增 `ActivityRangeBarsTest.barWidthAndLabelDensityAdaptToBucketCount` 通过（三档模式 + 本月 31 根仅 8 个标签） | **DONE（纯函数单测锁死；本月柱实际渲染未出图核验）** |
| 6 | 仓库瘦身 | `.kotlin/` 入库；`docs/evidence/backdrop-diag` 的 errors.txt / crash-buffer.txt / mp4 约 206MB | `.gitignore` 追加 `.kotlin/`、`docs/evidence/*.log`、`docs/evidence/**/*.log`；`git rm -r --cached .kotlin` 并删除本地缓存；`git rm` 根目录 `docs/evidence/*.log` 9 个 + backdrop-diag 各组的 errors.txt/crash-buffer.txt/mp4 | `du -sh docs/evidence`：213M → **37M**；文件数 519 → 501；`git ls-files .kotlin` = 0 | commit f27e9dd 已推远端（CI checkout 成功） | **DONE（本地瘦身 176MB）**；历史提交里的旧对象仍在 .git 历史中（未 rewrite history） |

## 三、专家建议配套单测（新增 `core/TimerControllerTest.kt`，4 例 + 额外 1 条断言并入）

| 用例 | 断言 | CI |
|---|---|---|
| `pausedTickDoesNotAdvanceTimerTick` | 暂停态连调 10 次 `tick()`，`timerTick` 不变 | run 49730608402 通过 |
| `runningTickThrottlesToWholeSecond` | 运行中同一整秒 5 次 tick → +1；跨 1 秒再 tick → +1 | 同上通过 |
| `repeatedOpenCloseDoesNotWriteRecords` | 运行中 `openTimer→closeTimer` 3 次 → records=0、segments 不变；`finishEarly()` 才落 1 条 60s | 同上通过 |
| `setCustomDurationWhileRunningDoesNotStall` | 运行中 `setCustomDuration(10)` 拨 3 秒 → `timerLeftSec == 597` | 同上通过 |
| （附）`ActivityRangeBarsTest.barWidthAndLabelDensityAdaptToBucketCount` | 柱宽三档 + 本月稀疏标签 ≤9 个 | 同上通过 |

CI 单测总数：**137 tests / 0 failures / 0 errors / 0 skipped**（R17 基线 132 + TimerControllerTest 4 + 柱图 1；`TimerLinkageTest` 旧断言按新语义改写，未增减条数）。

## 四、CI 流程改动

`.github/workflows/build.yml`：push 触发分支加 `r18/**`；新增 `Unit tests (:app:testDebugUnitTest)`、`Unit test summary`（打印 `UNIT_TEST_SUMMARY`）、`Upload test results` artifact；保留 APK artifact。

## 五、APK（CI artifact，commit f27e9dd）

- artifact：`focus-app-debug` id 16967797282（run 49730608402）
- 大小：**39,421,937 字节**；md5 `4fcc1e38e2a68d1c0ee95a14bfab098a`；sha256 `12a1e138e767053a9ef93456e4a7e11c68330649ff1c0b94674258f72c37c43e`
- versionCode **2** / versionName 1.1

## 六、上轮遗留项本轮核对

| 遗留项 | 本轮结论 |
|---|---|
| 计时面板按钮 80/46dp 无截图验证 | **仍未验证**：出图 FATAL 明确 `timer-sheet 未定位到计时胶囊更多圆点（时钟右侧无 clickable 节点）`，artifact 无 timer-sheet 图 |
| 底栏两态静止帧待复核 | 未专门复核（04-dashboard.png 为首屏展开态，未见叠加；compact 态无静止帧） |
| 动效 4 条（M1/M2/M6/V6） | **未验证**（无录屏/帧序列） |
| 7 处白罩 | 代码全部提升；仅 Dashboard 目视确认，其余 4 屏未单独出图（见上表 #4） |

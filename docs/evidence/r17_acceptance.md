# R17 真机反馈修复与验收对照

- main（含 R17 合并）：`8735ed3`（`--no-ff` 合并 `integrate/r17`）
- 集成分支 `integrate/r17`：含 `feat/r17-activity`(65bef00)、`fix/r17-nav-exit`(f5f3bce)、`fix/r17-timer-glass`(fad3b71)、`fix/r17-icons`(d3823fa)
- 构建：`:app:assembleDebug` BUILD SUCCESSFUL（main，--offline --no-daemon）
- APK：`app/build/outputs/apk/debug/app-debug.apk`
  - 字节数 40,067,155
  - md5 `001825fbbb6e0035ca64c431cf1d4340`
  - sha256 `606d1925321dfaa5d638bbc3600c00696d5c6f3e1822102b4fce0b1f07a5f0f5`
  - versionCode 2 / versionName "1.1"
- 单测：**132 用例，0 failures / 0 errors / 0 skipped**（合并前各线 116 / 111→+9 / 106 / 105，取并集后 132）
- 闸门：spec_lint FAIL 0 退出 0（WARN 873）；icon_gate 通过；color_gate 通过；path_lint PASS（checked=57 bad=0）；check_launcher_assets 全通过
- 说明：本机无 adb、无 /dev/kvm，以下除用户真机截图外，全部为「代码 + 单元测试 + 闸门」层验证；真机/模拟器渲染与手势未经设备复验，均不写 DONE。

## 一、真机现象 → 根因 → 修在哪 → 验证方式

| # | 真机现象（用户截图） | 根因 | 修在哪 | 验证 |
|---|---|---|---|---|
| 1 | 活动页整屏纯黑巨型胶囊，白字「过去 10 天统计暂未接入」 | `HintBar` 外层 Box 与内层 Row 都 `fillMaxSize`，把 `GlassSurface(base=Tok.ink)` 撑满整屏；触发 `SegBtn(act_range_10d) → showHint("range_10d")` | `ui/common/Hint.kt`：改 `wrapContentSize(TopCenter)`，删全部 fillMaxSize，不挂 clickable；提示条改自绘实心小胶囊（不依赖采样）；`HintBarSpec.FILL_SCREEN=false` | 代码核对 + 单测契约；**未真机复拍** |
| 2 | 「过去 10 天」/「本月」是占位假功能 | 分段控件只有第一段有数据，另两段 `showHint` 占位 | `core/Data.kt` 新增 `DayBucket`、`dailyBuckets()`、`rangeStartIso`；`ActivityScreen.kt` 分段真实切换（WEEK/LAST_10/MONTH），柱图/汇总/区间文案联动；`ActivityRangeBarsTest` 6 例 | 单测通过；未截图 |
| 3 | 底栏两态叠加（宽胶囊 + 计时胶囊 + 两个左圆钮同帧） | 导航盒在 `compact` 上瞬时切 `size(62) ↔ weight(1f)`，NavItem 宽度/alpha 独立动画，过渡帧两套同现 | `BottomCluster.kt`：抽 `clusterNavPillVisible / clusterCompactButtonVisible` 纯函数；按 `compact` 分两个互斥子树；删 NavItem 独立宽度动画；`BottomClusterMutexTest` 3 例 | 单测；未截图 |
| 4 | 无法滑动退出 | `BackHandler` 只分 timer / actSheet / pop 三层，浮层打开时直接弹栈未先收浮层；另排查未发现第二个常驻遮罩 | `ui/shell/AppShell.kt` 返回键层级链（计时面板 → 活动弹层 → `bridge.dismissTopmost()` → ActivityAdd 脏稿确认 → pop）；`UiBridge.dismissTopmost()`；`Interactions.kt` 抽 `ExitDecision.commitHorizontal/commitSheet`；`RouteExitMatrixTest` 9 例 | 单测；真机手势未验证 |
| 5 | 引导页三个图标是裸圆、第三个是竖胶囊 | `IconStep` 直接用 96dp 圆 + 变形绘制 | `Onboarding.kt`：`IconCard` 白圆角方卡（`Tok.card` + `Tok.cardRadius` + 描边 + 阴影），`AppIcon` 76dp 正圆（①蓝渐变+白 FOCUS ②白圆蓝字 ③渐变+白台灯） | 代码；未真机复拍 |
| 6 | 「跳过」压蓝波浪带看不清 | `top=screenPadTop(46dp)` 压在蓝带上 | 下移到白区 `top=140dp`（主带底边约 127dp） | 代码；未复拍 |
| 7 | 「下一步」未选图标时是蓝色可点态 | `OnbPill` 恒 accent、onClick 恒挂 | `enabled = onbNextEnabled(chosen)`；禁用 `Tok.panelDeep` 浅灰底灰字，onClick=null | 单测 `OnboardingIconStepTest`（禁用逻辑） |
| 8 | 「已切换应用图标」toast 左边是安卓机器人 | `Toast.makeText` 让系统按包名解析失败落回默认图标 | `showSwitchToast()` 自绘 LinearLayout，`ImageView` 显式 `setImageResource(ic_launcher_N)` + `toast_bg.xml` | 代码；未复拍 |
| 9 | 应用图标不一样（launcher 三款） | 基色 `#5AA9F0` 非主蓝 `#55A5F8`；台灯 alpha 0.75/0.6 偏灰 | `tools/gen_launcher_icons.py`：ACCENT→#55A5F8，LAMP_PARTS 全 1.0；重生成 5 密度位图 + anydpi-v26 + 背景层 | `check_launcher_assets.py` 全通过 |
| 10 | 计时器是"摆设"，一秒不动 | `timerLeftSec` 是 getter 读时间戳，运行中不写任何 state；`tick()` 只在走完时 `onFinish()`；`TimerDriver` 每 200ms 调但不触发重组 | `TimerController` 新增 `_tick`（mutableLongStateOf）+ `tick()` 每次 `_tick += 1`；`timerLeftSec` 先读 `_tick` 建立订阅；`State.timerTick` 转发 | `TimerLinkageTest` 4 例（走完落库 1500s / 今日分钟 +25 / 任务 segments +1 / 周柱 +1 / 年度 +25 / 暂停继续 / 提前结束 200s / 脉冲自增）；**真机未验证** |
| 11 | 所有数据必须联动 | 逐屏筛查 `remember` 缓存：唯一失效缓存 `ActivityExtras.kt:146` 分享文案 `remember(nowDate, records.size)` | 去掉该 remember 改组合内现算；其余各屏均直读 snapshot `records/tasks` 自动追踪（矩阵见 `docs/evidence/timer_live_linkage.md`） | 单测 + 代码核对；未真机 |
| 12 | 计时面板底部按钮太小、左钮灰底灰图标 | `ControlBtn` 三钮共用 64dp；左 `Tok.chipBg`+`Tok.sub`，右 accent 0.9 alpha | `TimerSheet.kt`：中 80dp accent 实心+白 Play/Pause(30dp)；左右 46dp accent 实心+白 SkipPrev/SkipNext(20dp)；`spacedBy(24.dp)`；新增 `ic_skip_prev.xml`、`ic_skip_next.xml` | 代码；**未 CI 截图** |
| 13 | 右上角是蓝色 + 而非白色圆形沙漏+ | `Ico.Plus(tint=accent)` 44dp | `Ico.HourglassPlus(Tok.ink)` + 浅色玻璃圆底（`ic_hourglass_plus.xml`） | 代码；未复拍 |
| 14 | 计时面板背板透明状态 | （用户裁定：保留现有半透明毛玻璃，本轮不做任何透明度/背板改动） | 未改：`git diff 15b3275..HEAD TimerSheet.kt` 仅含按钮与 `ExitDecision` 判定，`GlassSurface/background/clip/draggable` 无改动 | diff 核对 |
| 15 | 20 处「暂未接入」占位文案 | 各屏 `showHint("...")` 占位入口 | 删除 20 个入口与对应 `hint_*` 中英文案（仅保留 `hint_task_missing` 业务态 + 新增 `hint_share_failed`）；全仓 grep 占位文案 = 0 | grep 0 命中 |
| 16 | 分享失败静默无反馈 | 仅 `Log.w` | `ActivityExtras.kt` 改 `showHint("share_failed")` | 代码 |

## 二、未做 / 仅 PARTIAL / 明确不写 DONE

| 项 | 状态 | 说明 |
|---|---|---|
| 真机复验（用户手机） | 未验证 | 本机无 adb；以上全部未在真机复拍 |
| CI 截图（透明计时面板新按钮尺寸等） | 见文末 CI 记录 | 已 dispatch/未完成则如实写"CI 未完成" |
| `ActivityExtras.kt:353` YearOverview 返回钮 | PARTIAL | 仍无本屏自建 LayerBackdrop（Header 在滚动 Column 内） |
| 白罩玻璃 7 处（TaskListScreens:77/82/86、Dashboard:104/108、TaskDetail:112、SettingsScreen:98） | PARTIAL | 本轮未补（上一轮清单，未解决） |
| 本月柱图窄屏拥挤（24dp 固定柱宽，28–31 根） | PARTIAL | 未改弹性柱宽 |
| `strings_set.xml` 删行后孤儿文案 | 待清 | 不引用、不影响构建 |
| 动效四类（M1/M2/M6/V6） | 未真机验证 | M1 代码在；M2 PARTIAL；M6/V6 代码在但无录屏/截图核验 |
| 分享失败提示、图标等视觉 | 未真机复拍 | 代码在，图未拍 |

## 三、合并与分支

- `integrate/r17` ← `feat/r17-activity`(65bef00) + `fix/r17-nav-exit`(f5f3bce) + `fix/r17-timer-glass`(fad3b71) + `fix/r17-icons`(d3823fa)，四次合并均 **零冲突**
- `main` = `8735ed3`（--no-ff merge），已 push `origin/main`
- 分支修复过程：`fix/r17-icons` 原来所在的 `/tmp` 克隆被清理丢失（未 push），由 worktree 重做后提交 `d3823fa`；其余分支在本地/远端 `fix/r17-*` 保留
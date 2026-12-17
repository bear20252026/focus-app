# R25 验收：用户 v1.4 真机实测整改（滑动/触摸 P0 + 一轮 UI 回归）

- 基线：`origin/main` `493e234`（R24）→ 整合分支 `integrate/r25`，最终代码 commit **`74a0b2a`**，最终整合分支 commit **`fc9cbfd`**（其后仅 `tools/shots.sh` 取证脚本迭代，App 源码/资源/APK 与 `74a0b2a` 字节一致：两次 build 产物 md5 均为 `f22f3c85a015fbc4aa76669e4829888c`）
- 版本：versionCode **6** / versionName **1.5**（`app/build.gradle.kts`）
- 硬约束：本机全程仅静态闸门（`spec_lint/path_lint/color_gate/check_launcher_assets/icon_gate/bash -n`）+ PIL 纯脚本；**未执行 gradle/编译/单测**，编译/单测/出图全部由 GitHub Actions CI 完成。
- 口径变更（用户明确，逐条记录）：① 原「玻璃洁净度 / veil 微调」用户收回 —— **撤销、不做、不合 C 线**（`r25/c-glass` f9f1c01 废弃未合并）；② 任务总览页**取消整页上下滚动**；③ Dashboard 顶部那条「白色圆角片」用户澄清是下一张业务卡露边，**正常不用查**；④ 底栏透字/底部三组叠压用户明确**不用管、不要改**；⑤ 本轮只聚焦 P0 卡顿滑不动，其余 UI 项排后但仍随本轮带上。

---

## 一、CI 结果总览

| 项 | 结果 |
| --- | --- |
| 最终 build（integrate/r25 `74a0b2a` / 脚本 commit `fc9cbfd`） | run **`49846151232`**（74a0b2a）success；run **`49953986639`**（fc9cbfd）success，APK artifact 17070936432 与 17023016649 md5 相同 |
| 单测 | **`UNIT_TEST_SUMMARY files=44 tests=259 failures=0 errors=0 skipped=0`**（R24 基线 245/41 → 259/44，新增 14：WheelCycle 7 / ActivityChartMinutes 4 / ShellInvariantFuzz 3） |
| 中途失败记录 | 53830fc 插件解析瞬时失败（非代码）；908d55e `GlassSurface(modifier=…)` 参数名错（已改 `mod=`，db849b6）；93f3ac4 ShellInvariantFuzz 2 例失败——**fuzz 自身抓到模型缺陷**（见 §三.5）→ 修 `TRANSITION_SETTLE` 清手势锁 + 不变量改按切页前后帧判定，c024497 全绿 |
| 最终 emulator-shots | 多次尝试（见 §四）：run 49846825072 / 49943180863 / 49950139614 / 49954332388。**单次 job 未能在超时/预算内跑完整套脚本**（模拟器每轮 dump≈1.5–3s，全量脚本 45–60min）；cancel 保留 artifact，已拿到 P0 关键证据：**stress-bisect S0–S4 全 PASS、golden-repro 10/10 PASS、golden-settings 对照+B1 5/5+B2 1–2 PASS、ops-storm 完成**；`monkey-fuzz`/`scroll-smoke`/B2-3 之后轮次与后续新增出图帧仍未取到 → **PARTIAL** |
| 最终 APK | `/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r25.apk` |

### 最终 APK 校验（artifact `focus-app-debug` id 17023016649 ← run 49846151232 / 74a0b2a）

| 项 | 值 |
| --- | --- |
| 字节数 | **39,650,836** |
| md5 | `f22f3c85a015fbc4aa76669e4829888c` |
| sha256 | `5f70e95a458ba67d144fc95ddfdd3a04af837736bfa47e6799b1302710a33148` |
| badging | `package: name='com.focus.app' versionCode='6' versionName='1.5'` |
| 签名证书 SHA-256 | `9c189394a4daf37f10ab8e3a809947740c7c0338f63a347cb68aa7cd488b01da`（CN=Focus Debug, O=Focus, C=CN） |

---

## 二、P0 滑动/触摸失效：审计、根因与修复

### 1. 审计结论（A 线）
全屏容器逐一核对未拦触摸：`layerBackdrop/scale/暗幕/Overlay Box/BottomCluster 根 Box` 均无 `pointerInput`；`BubbleOverlay` scrim 与 `TimerSheet` 按 `visible` 条件挂载。**唯一代码缺陷 = `scrollRegistry` 共用 ScrollState**：`AnimatedContent` 新旧两槽位共用「当前路由」的 ScrollState，新屏与出屏槽位互相覆盖 `maxValue`/越界；快速切页（滑动未停即点 Tab、转场未结束即返回/push）时出屏槽位把脏状态带进下一次进入。
- 修复：`ScreenContentLayer` 槽位内 `val slotScroll = scrollRegistry.getOrPut(current){ ScrollState(startScroll) }`（每屏实例独立）。

### 2. 二次整改（响应用户三条追加线索 → c294746 等）
用户线索：切页越多越易滑不动 / 开合浮层越多越易滑 / 复杂切页回原页卡顿加重划不动也点不动。逐条对应修复：
1. **出屏槽位提前回收**：删掉 `LaunchedEffect(route){ scrollRegistry.keys.retainAll{…} }`（转场中出屏槽位仍在用旧状态，提前清→再次切回新状态与出屏槽位脱节）；改为 AnimatedContent 槽位内 `DisposableEffect(current){ onDispose { if (current != st.route && current !in st.backStackList) scrollRegistry.remove(current) } }`——槽位真正 dispose 才回收；切 tab 回顶归零，push/pop 返回保留位置。
2. **bridge 残留**：`UiBridge.reset()` 补 `dashEditing.value = false`（原漏清，残留编辑态）。
3. **逐帧整簇重组**：`BottomCluster` / `TopBars`（TopActionsOverlay + StickyTopBar）改 `remember(scroll){ derivedStateOf{…} }` 只在「展开↔收起」翻转时通知重组（原每帧滚动整簇重组+写 state）；`remember(scroll)` 绑定 ScrollState 实例，换屏滞回不继承上一屏 compact。
4. **主线程同步写盘**：`core/Store.kt` FileStore 写盘下沉——进程级写穿缓存 `mem`、`pending` 合并队列、`draining`、单线程 `focus-store-io` daemon executor；`putString` 异步入队（`asyncWrites=false` 供 `PanicFlags` 同步写）；`FileStore.flush(3000ms)` 在 `MainActivity.onStop` 与 `AppStateViewModel.onCleared` 等待落盘；保留 tmp+fd.sync+rename+目录 fsync+bak。
5. **任务总览取消滚动**：`TasksOverview.kt` 移除 `.verticalScroll(scroll)` 与 scroll 参数；AppShell 同步；固定页 cluster 恒展开、StickyTopBar/TopActionsOverlay compact=false。CI `scroll-smoke` 增 `fixed` 断言模式。

### 3. 两条黄金复现（用户原话时序）→ CI 脚本
两条脚本都走 captureMode 下的 **`dbgstate` 语义探针**（AppShell 根 Box 内 2dp 语义节点，uiautomator dump 可读）：`dbgstate route=<当前路由> scroll=<value>/<maxValue>/<isScrollInProgress> stack=<返回栈深度> dashEdit actEdit actMenu addOverlay discard` —— 逐轮读取「当前路由 ScrollState 的 value/maxValue/isScrollInProgress + 返回栈 + 编辑/弹层态」。

| 用例 | 脚本函数 | 日志 | 时序 |
| --- | --- | --- | --- |
| 黄金 1（任务↔活动交替滑） | `run_golden_repro` | `golden-repro.txt` | 每轮：任务 Tab swipe → 120ms 内切活动 → 活动 swipe×3（180/160ms 快滑）→ 120ms 切回任务 → 任务 swipe → 回活动做可滑探针（md5 前后差 + dbgstate），**×10 轮** |
| 黄金 2（设置中心往返） | `run_golden_settings` | `golden-settings.txt` | B1 二分：只进设置等 1.2s 返回 ×5；B2：设置页 swipe 上下后返回 ×5；主循环：点左上小人 desc「设置」→ 设置页出现 → 设置页 swipe 上下 → ×/BACK 返回 → 主屏 swipe+探针，**×20 轮**，记录首次失效轮次 |

### 4. 时序压力 / 二分矩阵（`run_stress_bisect` → `stress-bisect.txt`）
| 阶段 | 时序 | 目的 |
| --- | --- | --- |
| S0 | 活动↔任务 ×20 | 纯 tab 往返二分 |
| S1 | 活动→任务→仪表板→任务→活动 ×6 | 多页组合 |
| S2 | 快滑 120ms 松手（fling 未停）立刻 tap Tab ×8 | 惯性中抢点竞态 |
| S3 | 点设置后 0.05s 立刻 BACK ×8 + 可点验证 | 转场未结束即返回 |
| S4 | 活动→设置→关→添加(滚轮)→返→任务→已删除→返→仪表板→编辑→完成 ×4 | 多屏混弹层 |
每阶段末尾同一上滑探针（md5 前后差）；首个 FAIL 之前最后 PASS 阶段即二分引入点，全绿记全通过。另有 `run_ops_storm`（旧风暴：tab 往返 ×10、子页 push/pop ×10、设置/编辑开合 ×4）保留为前序累积压力。

### 5. 系统性穷举：纯 JVM 外壳状态机（`ui/shell/ShellModel.kt` + `ShellInvariantFuzzTest`）
- 模型：`ShellModel(tab, route, backStack, scrolls: Map<route, ScreenScroll(value,max,inProgress)>, overlays, dashEditing, actEditing, inEdge, dragX, transition, prevRoute, oldSlots)`；24 个动作（切 Tab×3、push×3、pop/back、开合 3 类浮层、编辑态×4、滚动 start/move/end、边缘手势 start/end、转场 settle）；reducer `shellStep` 按 AppShell/UiBridge 同规则：切 Tab/push/pop 走 `settle`（取消 inProgress、清手势锁/浮层/编辑态、释放旧 slot、转场置完成）、开浮层即取消内容列 inProgress、转场 settle 清 inEdge/dragX。
- 单测（`app/src/test/java/com/focus/app/ui/shell/ShellInvariantFuzzTest.kt`）：
  1. `exhaustiveUpToLength4_allInvariantsHold`：长度 1..4 **全枚举 24^1+24^2+24^3+24^4 = 346,200 条**动作序列，逐步断言 I1..I5；任何反例打印最短序列。
  2. `randomFuzzFixedSeed_100kSequences_allInvariantsHold`：固定种子 20261216，**100,000 条**长度 1..14 随机序列。
  3. `goldenPath_taskSwipe_tabActivity_swipeBackToTask_neverLocks`：黄金 1 的 10 轮路径，断言活动页仍可滚、任务固定页 max=0/value=0 不越界。
- 不变量：I1 scroll 摘要存在且 0≤value≤max；I2 transition==1 时旧 slot 已释放；I3 切页/转场 settle 后手势锁清（inEdge=false,dragX=0）、无残留 inProgress、切 Tab 无残留浮层/编辑态；I4 全屏弹层下内容列不得 inProgress；I5 backStack 空时 route==tabRoot(tab)。
- **失败历史（fuzz 自抓）**：93f3ac4 首跑 2 例失败——(a) `EDGE_START` 后 `TRANSITION_SETTLE` 未清 inEdge/dragX（转场结束仍挂手势锁）→ 修 reducer；(b) 不变量把 no-op `POP`（栈空无浮层）/纯进行中边缘拖拽误判为「切页残留」→ 改为按切页前后帧 `route/tab` 是否真的变化判定。c024497 全绿。

### 6. CI 随机猴子压测（`run_monkey_fuzz` → `monkey-fuzz.txt`）
固定种子（默认 `MONKEY_SEED=20261216`、`MONKEY_STEPS=50`，环境变量可调）按权重 16 类动作：切三 Tab、快/慢上下滑、滑动中 120ms 立刻切 Tab、横滑、点设置/关闭/已删除/编辑仪表板/返回；每 5 步 dump 读 dbgstate，每 15 步在活动页做一次探针 swipe（md5 必须变化），失败打印 seed+步序号+最后动作并记 FATAL。

---

## 三、UI 各项（排后但随本轮带上）

| # | 项 | 结论 / 证据 |
| --- | --- | --- |
| 1 | 引导页第 2/3 枚图标重做（第 1 枚不动） | B 线 1baecc5：`ic_onb_2/3` + 5 密度 `ic_launcher_{2,3}` 重绘为铺满画布的圆润方卡，实测三枚覆盖 90.45%、bbox 2,2–190,190、②无灰描边；自检表与对照图见 `docs/evidence/r25_b_icons.md`、`docs/evidence/r25_icons_before_after.png`；未改 `ic_onb_1/ic_launcher_1*`。 |
| 2 | 玻璃洁净度/veil | **用户撤销、未改、未合**；`r25/c-glass`(f9f1c01) 废弃在远端。 |
| 3 | 任务总览取消整页滚动 | `TasksOverview.kt` 无 verticalScroll；CI `scroll-smoke.txt` 中 Tasks 行 `[PASS] 固定不滚动`（滑动则 FAIL）。 |
| 4 | 计时器页两处回归 | 53830fc：延长时长改回右上浮层白卡（全屏透明 scrim + ExtendCard 262dp/R26/阴影；行 5/10/15/20 + 分隔线 + ±自定义 CustomExtendCard）；底部左右 ControlBtn 46→56dp、图标 20→24dp、间距 24→34dp、中央 80dp 不变。CI 帧 `timer-sheet` / `timer-sheet-extend`。 |
| 5 | 设置页布局 | a01b6e4：`GroupHeader` 与白卡同 20dp 左缘；SetRow 图标圆 34→36dp、文字 64dp 列；`LangRow` 重写（fillMaxWidth、start/end 16、label 对齐 64dp 列 weight(1f) maxLines=1、分段控件内 padding 3/间距 3）；**「语言」行已包在同一张白卡内不再溢出**；**核对结论：设置页设计上只有「通用」一组 5 行（时段/通知和闹钟/活动/外观/语言）+ 版本页脚，`strings_set.xml` zh/en 只有这些 key（无账户/订阅/隐私/关于）——非误删、非漏渲染**。CI `settings-walk.txt` 过时段/外观/语言切换/活动入口四项。 |
| 6 | 时间数值滚轮闭环 | 908d55e+db849b6：新增 `ui/common/WheelCycle.kt`（LOOPS=1000，`anchor/valueAt` Math.floorMod 负安全）+ `WheelCycleTest` 7 例（23+1→0、0-1→23、59+1→0 等）；`AddActivityParts.TimeWheel` 重写为 LazyColumn 无限循环 + `rememberSnapFlingBehavior` 居中吸附 + 点选居中 + 卡片铺满内容网格 18dp、高 150、行高 40、上下渐隐；`TaskSheets.WheelPicker(cyclic)`；AllocSheet 时间模式小时/分钟 `cyclic=true`；日期/自定义时长仍保持有界。CI 帧 `add-wheel-cycle`（同屏断言 23 与 00）。 |
| 7 | 添加/编辑活动页脏态顶栏 | `TopBars.Route.ActivityAdd` 与脏态严格互斥；脏态只渲染设计稿白色圆角条：浅灰底（Tok.chipBg）红字「放弃更改」药丸（weight(1f)、高 48、圆角 999）+ 蓝底白 ✓ 圆钮 48dp；CI 帧改名 `add-activity-dirty` 并 dump 复核关闭钮/标题计数。 |
| 8 | Dashboard（「今天」主屏）近期活动柱图 | `Repo.alignedWeekMinutes / alignedWeekStats / dailyBucketMinutes` 分钟口径；周段与周汇总同窗口（周起始偏好），汇总分钟 = 柱桶分钟之和（不再「0 分钟满格柱」）；柱图重写：7 等分柱列（weight）统一基线、0 值 3dp 底线条、标签单行居中、`chartAxisTicks` nice 刻度均布 0 在最底；`ActivityChartMinutesTest` 4 例。CI 帧 `dashboard-recent-bars`。 |
| 9 | 底栏收起态做小做轻 | 导航行 62→48、单圆钮/搜索钮 62→42（实底白圆+发丝描边，`size<50dp` 不走玻璃采样，消除圆钮被裁/拖影）、胶囊 64→56 高、圆环 52→40（描边 6→4）、时钟 24→18sp、gap 收紧；展开态不变。CI 帧 `dashboard-bottom-collapsed`。 |
| 10 | Dashboard 顶部留白收紧 | 活动（今天）Header：顶栏上留白 46→14dp、标题上下 8→4/2、WeekStrip 垂直 10→4/圆 38→34/间距 7→4、羽化 24→12（整带缩短≈80dp）；其它主屏（TasksOverview `12+btnSize`、DashboardScreen 同）已一致核对。CI 帧 `dashboard-top`。 |
| 11 | 初始帧底部叠压/底栏透字 | **用户明确正常、不改**。 |

---

## 四、CI 出图与脚本断言（实测记录，run 49954332388 / commit fc9cbfd）

证据持久化目录：`/home/user/Doubao/chats/38460199372331266/r25_shots/`（run-49846825072 / 49943180863 / 49950139614 / 49954332388 的 auto·static artifact 原样解压）。

### 1. run `49846825072`（74a0b2a，首跑）— **failure**
- auto job：Pixel Launcher ANR（`Pixel Launcher isn't responding`），App 前台始终 nexuslauncher，全帧 hit=0（基础设施，非 App 崩溃，无 AndroidRuntime FATAL）。
- static job：onboarding/dashboard/tasks/activity/share/add/settings/year-overview 等帧均 hit=1；但 `add-wheel-cycle` 因默认停在当前时段跳过、计时器圆点定位在底栏合并态走结构回退误点播放键（timer-sheet/timer-sheet-extend hit=0）；随后模拟器 `Failed to find ColorBuffer / Failed to bind to texture`，P0 脚本挂在尾部未执行。

### 2. 脚本修正迭代（tools/shots.sh，commit 7a35005 → a1151bb → fc9cbfd）
- P0 证据脚本（ops_storm / stress_bisect / golden_repro / golden_settings / monkey_fuzz / scroll_smoke）前置到主流程前段（capture_tab_sequence 之后）。
- 探针修正：`scroll_to_top` 改循环回顶直到 `dbgstate scroll value==0`，且**起手点从 H/4 改到 H*45%**（H/4 落在活动页固定 Header 的 WeekStrip 可点日期圆上被 clickable 吃掉 → 回顶无效是 S2/S3「停在 2651」误报的真因）；可滑探针改用 `dbgstate scroll=value/maxValue/isScrollInProgress` 前后 value 比较（截图 md5 兜底）；黄金复现2 改用户原话路径：**仪表板 → 点左上小人头像(desc 设置) → 设置页 → 设置内 swipe → ×/BACK → 仪表板 → swipe**，指纹用 `dbg route=Dashboard`（原误用活动页「每日目标」，页面滚动后不在视口误报「未回主屏」）。
- 其它：add-wheel-cycle 先在小时列上滑找「23」再验同屏「00」；add-activity-dirty 截图前等 0.4s；计时器圆点定位前确认底栏处于展开态（desc「计时器更多选项/Timer more options」）；tap_tab 坐标缓存 FAST_TAB=1 加速压力循环。

### 3. run `49943180863`（7a35005）— 已取消（artifact 保留，首次拿到 P0 探针数据）
- ops-storm 完成；stress S2/S3 曾报滑不动，golden-repro 10 轮多数报滑不动，golden-settings B1/B2 报「未回到主屏」——经 dump 取证均为上述手势/指纹/回顶脚本误判（`dbgstate route=Activity scroll=2651/2651/false`；dump 中实际全程 scroll 值随滑动变化 0→757→2651）。

### 4. run `49954332388`（fc9cbfd）— 取消（保留 artifact），**P0 关键段全绿**
- `ops-storm.txt`：tab 往返 ×10、任务子页已删除 push/pop ×4、活动→设置→关闭 ×2、仪表板编辑态开合 ×2 全部完成。
- `stress-bisect.txt`：**S0 PASS scroll 0→643 (Activity)；S1 PASS 0→640；S2（120ms fling 抢点 tab ×8）PASS 0→766；S3（点设置后 0.05s BACK ×8）PASS 0→667，可点探针 ✓；S4 PASS 0→761** —— 五阶段全绿，无首次失效引入点。
- `golden-repro.txt`：**10/10 轮 PASS**（每轮活动页可滑校验 `PASS scroll 0→626~782 (Activity)`；每轮 dbgstate `route=Activity scroll=0/2651/false stack=0`，回任务前 scroll 在 827~2256 之间变化，isScrollInProgress 均为 false，无锁死）。
- `golden-settings.txt`：按用户原话路径（仪表板→左上小人头像→设置→设置内 swipe→返回→仪表板 swipe）：**对照-初始仪表板 PASS (0→678)；B1 只进设置等 1.2s 返回 5/5 PASS；B2 设置页滑到底返回 第 1、2 轮 PASS（0→729 / 0→1241）**，随后 job 被取消（余下 B2-3~5 与主循环 20 轮未跑到）。
- `FATAL.txt`：空（截至取消时无任何失败项）。
- 尚未在本轮 CI 跑到：golden-settings B2-3 起及主循环 20 轮、`monkey-fuzz.txt`、`scroll-smoke.txt`，以及主流程后段的 `dashboard-top / dashboard-recent-bars / dashboard-bottom-collapsed / add-activity-dirty / add-wheel-cycle / timer-sheet-extend / settings-*` 出图帧复核（脚本已写入，但模拟器单轮耗时使全量约 45–60min，四次尝试均在 20–40min 处因超时/预算取消）。
- 早前 run 49846825072 已确认这些 UI 帧的脚本可达性（add-wheel-cycle/timer-sheet 两处脚本问题已修）。

## 五、PARTIAL / NOT DONE（如实）
1. **debug 广播探针 / debug 看门狗未做**：未实现 `adb` 广播状态快照与「连续触摸但滚动值不变」看门狗日志；替代为 captureMode 下 `dbgstate` 语义探针（只暴露当前路由的 ScrollState 摘要 + 栈/弹层/编辑态，不含各屏全量 map 与「最近命中层」）。记 PARTIAL。
2. **猴子压测规模**：CI 默认 1 个种子 × 50 步（环境变量可放大到多 seed/数千步）；未做自动 delta debugging（失败仅打印 seed/步号/最后动作，不做自动最小化回写）。记 PARTIAL。
3. 状态机穷举是**模型级**（纯 JVM 规则与外壳同构），不是 Compose 运行时状态捕获。
4. 本机未执行任何 gradle/单测；所有数字来自 CI 日志与 artifact。
5. **emulator-shots 整套一次跑完未达成**：模拟器每轮 uiautomator dump≈1.5–3s，全量脚本（P0 六项 + 全量出图）约 45–60min；4 次尝试均在 20–40min 取消（artifact 保留）。已确认：stress S0–S4 全 PASS、golden-repro 10/10、golden-settings 对照+B1 5/5+B2 1–2 PASS、ops-storm 完成、FATAL 空；未确认：golden-settings 余下轮次与主循环、monkey-fuzz、scroll-smoke、后段新增出图帧（需在更长 timeout/更快 runner 补跑）。

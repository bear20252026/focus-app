# R25 验收：用户 v1.4 真机实测整改（滑动/触摸 P0 + 一轮 UI 回归）

- 基线：`origin/main` `493e234`（R24）→ 整合分支 `integrate/r25`，最终 commit **`74a0b2a`**
- 版本：versionCode **6** / versionName **1.5**（`app/build.gradle.kts`）
- 硬约束：本机全程仅静态闸门（`spec_lint/path_lint/color_gate/check_launcher_assets/icon_gate/bash -n`）+ PIL 纯脚本；**未执行 gradle/编译/单测**，编译/单测/出图全部由 GitHub Actions CI 完成。
- 口径变更（用户明确，逐条记录）：① 原「玻璃洁净度 / veil 微调」用户收回 —— **撤销、不做、不合 C 线**（`r25/c-glass` f9f1c01 废弃未合并）；② 任务总览页**取消整页上下滚动**；③ Dashboard 顶部那条「白色圆角片」用户澄清是下一张业务卡露边，**正常不用查**；④ 底栏透字/底部三组叠压用户明确**不用管、不要改**；⑤ 本轮只聚焦 P0 卡顿滑不动，其余 UI 项排后但仍随本轮带上。

---

## 一、CI 结果总览

| 项 | 结果 |
| --- | --- |
| 最终 build（integrate/r25 `74a0b2a`） | run **`49846151232`** success（上一 c024497 = 49844549605 亦 success；74a0b2a 仅把 dbgstate 探针改挂 debuggable） |
| 单测 | **`UNIT_TEST_SUMMARY files=44 tests=259 failures=0 errors=0 skipped=0`**（R24 基线 245/41 → 259/44，新增 14：WheelCycle 7 / ActivityChartMinutes 4 / ShellInvariantFuzz 3） |
| 中途失败记录 | 53830fc 插件解析瞬时失败（非代码）；908d55e `GlassSurface(modifier=…)` 参数名错（已改 `mod=`，db849b6）；93f3ac4 ShellInvariantFuzz 2 例失败——**fuzz 自身抓到模型缺陷**（见 §三.5）→ 修 `TRANSITION_SETTLE` 清手势锁 + 不变量改按切页前后帧判定，c024497 全绿 |
| 最终 emulator-shots（`74a0b2a`） | run **`49846825072`**（dispatch 后运行中，结果见 §四；落笔时状态如实标注） |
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

## 四、CI 出图与脚本断言（run `49846825072`）
- 新增/改动帧：`dashboard-top`、`dashboard-recent-bars`、`dashboard-bottom-collapsed`、`add-activity-dirty`（原 add-discard）、`add-wheel-cycle`、`timer-sheet-extend`、`settings-top/mid/bottom` + `settings-walk.txt`、`ops-storm.txt`、`stress-bisect.txt`、`golden-repro.txt`、`golden-settings.txt`、`monkey-fuzz.txt`、`scroll-smoke.txt`。
- 结果：**见本轮 CI run 49846825072 产物**（落笔时仍在运行；如实记录，不预写 DONE）。

---

## 五、PARTIAL / NOT DONE（如实）
1. **debug 广播探针 / debug 看门狗未做**：未实现 `adb` 广播状态快照与「连续触摸但滚动值不变」看门狗日志；替代为 captureMode 下 `dbgstate` 语义探针（只暴露当前路由的 ScrollState 摘要 + 栈/弹层/编辑态，不含各屏全量 map 与「最近命中层」）。记 PARTIAL。
2. **猴子压测规模**：CI 默认 1 个种子 × 50 步（环境变量可放大到多 seed/数千步）；未做自动 delta debugging（失败仅打印 seed/步号/最后动作，不做自动最小化回写）。记 PARTIAL。
3. 状态机穷举是**模型级**（纯 JVM 规则与外壳同构），不是 Compose 运行时状态捕获。
4. 本机未执行任何 gradle/单测；所有数字来自 CI 日志与 artifact。

# R24 验收：按专家 Issue #4 最新评论全面整改（做减法、治卡顿、去脏污、稳启动）

- 基线：`origin/main` `fd648f1`（docs: INTERACTION_GUIDE）；整合分支 `integrate/r24`
- 专家输入：Issue #4 13:01 整改清单 + 13:04 指向 `docs/INTERACTION_GUIDE.md`
- 本轮口径变更（用户明确）：专家「全屏 TimerSheet 改回干净纯白面板」生效，**不再保留**此前「保留透明玻璃背板」要求；玻璃只留给小型悬浮控件。
- 版本：versionCode **5** / versionName **1.4**（`app/build.gradle.kts:18-19`）
- 硬约束遵守：本机全程未执行 gradle / 编译 / 单测；编译、单测、出图均由 GitHub Actions CI 完成。

---

## 一、CI 结果总览

| 项 | 结果 |
| --- | --- |
| build.yml run（integrate/r24 首次） | `49808148563` failure — `BottomCluster.kt:102` Float→Int 类型错（滞回阈值接线） |
| 修复 commit | `1934384` fix: BottomCluster 滞回阈值 Int 类型修正 |
| build.yml run（integrate/r24 复跑） | `49808561783` success（245 单测 0 失败） |
| build.yml run（main 39f89ab） | `49814527367` success（245 单测 0 失败） |
| build.yml run（main 最终 f8e1f81，含白罩 0.78 + 环几何修复 + shots 修复） | **`49819855586` success** |
| 单测 | **`UNIT_TEST_SUMMARY files=41 tests=245 failures=0 errors=0 skipped=0`**（R23 基线 221 → R24 245，新增 24：LauncherIcon 6 / BottomCluster 滞回 6 / ActivityCardOrder 5 / GlassR24Params 7） |
| crash-check（main f8e1f81） | `49819857183` **success** |
| 静态闸门（本地纯 Python） | `spec_lint.py` exit 0（FAIL 0 / WARN 895，无 FAIL）· `path_lint.py` PASS（checked=57 bad=0）· `color_gate.py` 通过 · `icon_gate.py` 通过 · `check_launcher_assets.py` 通过 · `bash -n tools/shots.sh` 通过 · workflows yaml 可解析 |
| emulator-shots（main 39f89ab） | run `49814527454`：**双档命中 33/34 = 0.971**（R23 基线 23/30 = 0.767），仅 `33-year-overview` not-on-page；`24/26-timer-sheet` 已改为 `29-timer-sheet` 并命中。脚本两轮修复（放弃确认钮定位 + 漂移恢复/计时器 BACK 复核 token）见第六节 |
| emulator-shots（main 最终 f8e1f81，含环几何修复） | run `49819855985`：**本报告落笔时仍 in_progress**（已跑约 19 分钟，与上轮 20 分钟量级相当）——最终一版截图未目验，状态如实记 PARTIAL，见第六节 |
| 最终 APK | 见第七节 |

---

## 二、专家五项整改逐条验收

### 1. 手势与滑动流畅度（最高优先级）— DONE

| 子项 | 根因 | 修在哪 | CI 验证 | 状态 |
| --- | --- | --- | --- | --- |
| 全屏水平手势罩 → 最左缘 24dp 窄条 | `AppShell.kt:300-318` 用 `Modifier.matchParentSize().draggable(Horizontal)` 铺满全屏，只靠起手坐标 `inEdge` 判断，横滑 / 分享翻页 / 微斜滚动事件被抢 | `ui/shell/AppShell.kt:290-320`：罩改为 `Modifier.align(Alignment.CenterStart).fillMaxHeight().width(UiMotion.edgeZone)`（`edgeZone = 24.dp`），`inEdge`/`edgePx`/`dragX` 跟手位移/`commitHorizontal` 30% 宽 / 800dp·s 判定保留 | build `49808561783` 编译 + 245 单测通过；出图见第六节 | **DONE** |
| 其它全屏水平拦截排查 | — | 全仓 grep：无其它全屏水平返回罩；剩余 `draggable` 仅竖向面板下拉（`TimerSheet.kt:116-129`、`Interactions.kt:297-313`）与时长条横拖（`AddActivityParts.kt:121`）、分享 `HorizontalPager` 正常翻页（`ActivityExtrasShareParts.kt:71`） | 静态 grep | **已核符合** |
| 大面积 Sheet 严禁 `drawBackdrop` / `GlassSurface` | 全屏 `TimerSheet`、任务/设置/添加/分享 Sheet 底板均挂 `GlassSurface` 采样（`base=Tok.bg.copy(alpha=0.25f)` 半透） | 四处改纯白面板 + 轻柔外投影：`TimerSheet.kt:113-159`（`Tok.card` + `Tok.sheetShadowElevation=26.dp` + 外投影，去 GlassSurface）、`TaskSheets.kt:77-90`、`SettingsParts.kt:61-70`、`ActivityExtras.kt:50-72`（SheetScaffold，Add/Share 共用）；新增 `core/Tokens.kt:158 sheetShadowElevation` | 编译通过；`04-dashboard`/`13-activity-top`/`24·26-timer-sheet` 出图见第六节 | **DONE** |
| 玻璃仅留小型悬浮控件 | — | 保留清单：`Atoms.kt:134/161/277/307/376`（圆钮/方钮/胶囊/图标钮/FAB）、`Glass.kt:287` GlassTabIndicator、`ActivityScreen.kt:146` 顶栏工具胶囊、`AddActivity.kt:273/319`、`AddActivityParts.kt:159/227`、`TaskListScreens.kt:200` 气泡菜单、`TopBars.kt:202` 吸顶栏背板、`BottomCluster*.kt` 底栏簇 | 静态清单（E 报告 §3.2） | **DONE** |

### 2. 液态玻璃「发灰发脏 + 底字透穿打架」— DONE

完整对照见 `docs/evidence/glass_r24_params.md`。

| 项 | 改前 | 改后 |
| --- | --- | --- |
| `veilAlpha`（白罩） | SmallButton 0.06 / Bar 0.10 / Capsule 0.10 / TabIndicator 0.14；STATIC 0.40；按压封顶 0.20 | 首版 B 线：0.66 / 0.70 / 0.68 / 0.76，STATIC 0.74；**CI 出图 04-dashboard / 13-activity-top 目检底栏胶囊下仍见底层「FOCUS/休息」字样后，全部抬到专家区间上界：SmallButton 0.76 / Bar 0.78 / Capsule 0.78 / TabIndicator 0.78；STATIC 0.78**；按压 +0.04 封顶 0.78（区间 0.65~0.78） |
| 外投影 | `Shadow.Default` 24dp / offset(0,4dp) / 黑@10% | 极轻中性黑：半径 **10dp** / offset(0,1dp) / alpha **0.05** |
| 内阴影 | `InnerShadow.Default` 24dp / offset(0,24dp) / 黑@15% | **摘除**（`innerShadow = null`） |
| 高光描边 | `Highlight.Default` 0.5dp 宽 / 0.25dp 模糊 / alpha 1 | **1dp 宽 / 0.5dp 模糊 / alpha 0.9**（亮白 `Tok.glassRimWhite`）；按压态 1dp / 0.5dp / alpha 1 |

- 改在哪：`ui/common/Glass.kt:27,39,43-67,118-127,199-251`；`ui/common/GlassDraw.kt:69-95`（纯函数 `glassVeilAlpha` + `VEIL_ALPHA_MIN/MAX`）；`core/Tokens.kt:106-114`（`glassRimWhite/glassShadow/glassShadowAlpha/glassRimAlpha`）。
- AGSL/BLUR/STATIC 档位、`forceTier`、`backdropDisabled`、`panicDisabled`、`glassFallbackBase` 兜底均未改；降级 / 熔断路径不受影响。
- 验证：新增 `GlassR24ParamsTest`（7 例）锁定四档 `whiteAlpha ∈ [0.65,0.78]`、STATIC=0.74、按压封顶 0.78、TabIndicator 防透字；build `49808561783` 245 单测 0 失败。真机观感以出图 `04-dashboard` 为准（见第六节）。

### 3. 启动「时崩时不崩」不稳定（`LauncherIcon.kt`）— DONE

- 根因：`reconcile()` 无幂等早返，每次冷启动无条件 `forceOnlyTarget()` 对 3 个 alias 逐个 `setComponentEnabledSetting`，国产 ROM 会随机杀任务栈。
- 修在哪：`core/LauncherIcon.kt:208-260`
  - `needsReconcile(selected, effective)`（L208-211）：`selected` 夹取后与 `{selected}` 集合相等即 false；
  - `reconcilePlan(selected, effective)`（L217-218）：一致返回 `emptyList`；
  - 可测重载 `reconcile(reader, writer, selected)`（L225-233）：plan 非空才调 writer——**一致路径 writer 0 次调用**；
  - Android 入口 `reconcile(activity)`（L241-260）：保留 selected 解析（prefs → 生效集 singleton → 默认 0）与 `KEY_STALE` 清理，`forceOnlyTarget` 只挂在不一致路径 writer 内；
  - `MainActivity.kt:66-73` 调用点保留，仅补注释；`apply()` 用户主动切换路径不变。
- 单测：`LauncherIconTest.kt:186-253` 新增 6 例（`reconcileNoWriteWhenAlreadyTarget`、`reconcileFixesLegacyDoubleEnabledToSelected`、`reconcileNeedsFixWhenSelectedMissing`、`reconcileNoWriteOnFreshInstallDefaultZero`、`reconcileInjectableWriterNotCalledWhenConsistent`、`reconcileInjectableWriterCalledOnceWhenInconsistent`，含计数器 fake 断言 0 次 / 1 次写）；原 15 例保留，共 21 例；CI 245 单测 0 失败。

### 4. 4 处页面视觉与按钮偏差 — DONE

| # | 项 | 改在哪 | CI / 截图验证 | 状态 |
| --- | --- | --- | --- | --- |
| 4-1 | `TimerSheet` 纯白面板 | `ui/shell/TimerSheet.kt:113-159` 去 GlassSurface 半透，改 `Tok.card` 不透明纯白 + 26dp 外侧轻投影 + 浅色把手；保留 80dp 播放 / 46dp 跳过（L228/233/242）、沙漏+、finishEarly 跳过钮、叶子下沉、tick 节流、`closeTimer` 不落库、`setCustomDuration` 死锁修复 | build 编译 + 单测通过；`26-timer-sheet` 见第六节 | **DONE** |
| 4-2 | Dashboard 活动概要环 | `ui/screens/Dashboard.kt:254-278`：死灰实心圆 → 暖橙空心进度圆环（`Tok.goalTrack` 轨 + `Tok.goalArc` 弧描边 + 纯白内圆 + `Tok.goalNum` 橙数字）；**首版缺陷**：`size(150.dp).padding(top=8,bottom=22)` 使内容区变 150×120，`matchParentSize` 内圆被 CircleShape 裁成椭圆，把环左右两侧整段盖白、只剩上下两段弧（CI 04 出图暴露）→ commit `f882bb3` 修：padding 移到 size 外层保持 1:1 正方形，内圆 padding 9→15dp（半径 60<环内沿 61），露出完整 14dp 橙环 | build `49819855586` 编译 + 245 单测通过；修复后截图在 run `49819855985`（落笔时 in_progress，未目验） | **DONE（代码+编译）· 修复后出图待验 PARTIAL** |
| 4-3 | 活动每日目标环白底空心 | `ui/screens/ActivityParts.kt:137-142`：内圆 `Tok.goalFill` 淡橙饼 → `Tok.card` 纯白 + 内圆 padding 9→15dp（半径 80<环内沿 81，露出完整 14dp 环带）；run `49814527454` 的 `13-activity-top` 已目验（橙环 + 白底 + 橙 0） | 编译通过；出图已目验 | **DONE** |
| 4-4 | 活动顶栏补第 4 枚 `...` + 菜单可用 | `ActivityScreen.kt:256-269` 顶栏顺序 日历/分享/+/...；`...` 打开 `ActivityMoreMenu`（L281-317，`BubbleOverlay` 右上锚点气泡）；菜单「编辑活动」→ `actEditing=true` → 内容列顶部渲染 `ActivityEditPanel`（L124-167），五卡（目标/概要/近期/任务/时间线）逐行 上移/下移/隐藏(红 `XCircle`)/显示，隐藏卡真实不渲染（L100-103）；顶栏 ✓ 退出并复位；返回键优先级 菜单 → 编辑态 → 既有浮层（`UiBridge.kt:137-138`）；路由切换 `reset()` 清残留（L175-177） | 新增 `ActivityCardOrderTest`（5 例 `actMove`）随 build 通过；静态路径核对 | **DONE**（编辑态为面板式编排，卡片内联 `-`/`+` 角标属指南描述增强，留 PARTIAL 见第五节） |
| 4-5 | BottomCluster 收起/展开防抖 | `ui/shell/BottomCluster.kt:82-90` 纯函数 `clusterStateFor(scroll, threshold, hysteresis, wasCompact)`：进入收起 > threshold，退回展开 < threshold − hysteresis（=threshold/3），带内保持当前态；接线 L96-103（`1934384` 修 Int 类型）；两态仍互斥 | 新增 `BottomClusterHysteresisTest`（6 例）随 build 通过 | **DONE** |
| 4-6 | 收起态时间文字不截断 | 已核符合：`BottomClusterParts.kt:59-70` `CapsuleClockText` `maxLines=1, softWrap=false`，`widthIn(min=56.dp)`（D 线未改动，核验通过） | 静态 | **已核符合** |

### 5. 对照 `docs/INTERACTION_GUIDE.md` 全局逐页核对

- 完整逐条核对表：`docs/evidence/r24_interaction_guide_audit.md`（基线 `fd648f1` 静态只读：已核符合 29 条 / 偏差 20 条 = A 3 + B 1 + C 1 + D 4 + E 11）。
- 本轮已由 A/B/C/D 修掉的偏差：A1 / A2 / A3 / B1 / C1 / D1 / D2 / D3，及 D4 的入口（`...` 菜单 + 编辑态编排）。
- 重点条目核对结果（用户点名的项）：

| 核对项 | 结论 | 依据 |
| --- | --- | --- |
| 底栏收起态时间文字不截断 | **已核符合** | `BottomClusterParts.kt:59-70` |
| 搜索圆钮进搜索页 | **已核符合** | `BottomCluster.kt:194-196` `push(Route.Search)`；`SearchScreen.kt:57-66` 实时过滤 |
| 返回键收口顺序 全屏计时器→模态Sheet→气泡/滚轮→草稿确认→二级页弹栈 | **已核符合**（R24 新增：菜单 → 编辑态 位于最前） | `AppShell.kt:102-111`；`UiBridge.kt:137-146` |
| 仪表板布局钮进编辑模式不跳设置 | **已核符合** | `TopBars.kt:69-73` `bridge.dashEditing.value = !editing` |
| 任务总览四色卡 / 已删除 / FAB 不遮挡 | **已核符合** | `TasksOverview.kt:79-122`；`AppOverlays.kt:60-76`（DeletedRow 右端留 80dp 让位） |
| 活动页顶栏固定不随滚动走 | **已核符合** | `AppOverlays.kt:48` `ActivityHeaderBand` 挂浮层 |
| 7 天日期条周日至周六正序 | **已核符合** | `ActivityParts.kt:81-117` |
| 每日目标空心橙环（中间纯白） | **DONE（本轮修）** | `ActivityParts.kt:137-140` 改 `Tok.card` |
| 活动顶栏 4 图标胶囊含 `...` + 编辑活动菜单可用 | **DONE（本轮修）** | `ActivityScreen.kt:256-317` |
| 引导页三图标完整方卡不裁切 | **已核符合** | `Onboarding.kt:227-267,371-397`；`drawable-nodpi/ic_onb_*` |
| 「下一步」禁用态 / 「跳过」可见 | **已核符合** | `Onboarding.kt:274+` |

- **未在本轮范围内修复的 E 线功能缺口**（指南有描述、但不在专家 R24 五点清单内，按「只做清单内、不堆新功能」不扩 scope，如实留 PARTIAL）：
  - E1 TimerSheet 延长菜单缺分割线 +「自定义」滚轮（`setCustomDuration` 无 UI 调用方）
  - E2 计时胶囊主体上滑打开计时器 / `...` 快捷菜单（延长/跳过/重置）
  - E3 5 个任务子页 FAB 未挂载（`Cfg.fab` 未渲染）
  - E4 活动日期条点击未联动下方数据
  - E5 添加活动缺冲突红框 UI / 关联任务选择
  - E6 活动日历钮回仪表板未挂 `YearOverview`
  - E7 设置页无应用图标切换入口；专注时长固定 25 分钟
  - E8 仪表板编辑态为面板式，缺卡片左上红 `-` 角标 / `+` 添加 / 蓝 ✓ 内联（活动页同为面板式编排）
  - E9 计时器阶段圆点未完成态非空心描边
  - E10 仪表板概要第三格 reading 分钟 vs 指南长休
  - E11 时间线色块左侧深色强调竖条未见
  - 活动底部第二枚「编辑活动」胶囊未恢复（入口已由顶栏 `...` 承载，不顺带堆入口）。

---

## 三、命令与提交

- 各线提交：A `d6bf5cf`（r24/a-gesture）· B `6dd293b`（r24/b-glass）· C `f8a6c36`（r24/c-launcher）· D `bc964ad` + `b224645`（r24/d-visual）· E `6c51c55`（r24/e-audit）· 整合修复 `1934384`（integrate/r24）
- 变更文件 25 个（+1063 / −111），未触碰 `core/State.kt` 数据层、未新增依赖、未改主蓝 `#55A5F8`。

## 四、风险与已知项

1. 玻璃提白到 0.65~0.78 后明显更乳白，通透感下降——为去灰 / 防穿字的专家口径；若真机偏闷可在区间内下调 `whiteAlpha`，不得回退暗色内阴影。
2. 活动编辑态顺序 / 隐藏为页内 in-memory（退出编辑态或切路由复位），不落库。
3. 活动编辑为顶部列表面板式编排，卡片内联角标（红 `-` / `+` / 蓝 ✓）未做。
4. `Tok.goalFill` 令牌保留未删（主代码已无引用）。
5. R23 遗留项（主线程 IO、specialUse 真机、§8.1 登记等）仍在 `docs/evidence/r23_acceptance.md`，本轮未扩 scope。

## 五、CI 出图目验与遗留（第六节前移）

**emulator-shots run `49814527454`（main 39f89ab；双档 auto + static，各 34 张目标帧）**
- manifest：**33 / 34 hit = 0.971**（auto 与 static 相同）；仅 `33-year-overview` not-on-page（脚本尾部 drift，见下）。
- R23 遗留的 add 簇全部转有效：`22-add-default`、`23-add-kind-menu`、`24-add-short`、`25-add-long`、`26-add-wheel-start`、`27-add-wheel-end`、`28-add-discard` 全部 hit=1；STATIC-GROUP 豁免生效（`16 activity-topbar` 等）；`settings-top/mid/bottom` 全部 hit=1；`29-timer-sheet` hit=1（R24 改名自 26）。
- 目验（截图已复制到 `/home/user/Doubao/chats/38460199372331266/r24_shots/`）：
  - `auto-02-onboarding-icon.png` / `static-02-onboarding-icon.png`：引导页三枚图标白圆角方卡完整不裁切，下一步禁用态可见，已核符合。
  - `auto-13-activity-top.png` / `static-13-activity-top.png`：活动顶栏玻璃胶囊 **4 枚完整图标 日历 / 分享 / + / ...** ✓；每日目标卡**白底 + 暖橙空心环 + 中心橙 0** ✓；7 天日期条周日→周六正序 ✓。
  - `auto-29-timer-sheet.png` / `static-29-timer-sheet.png`：全屏计时面板 **不透明纯白**（无底层透出）、顶部浅灰把手、标题「计时器」、右上沙漏+、大号蓝环 + 等宽 05:00、4 阶段圆点、3 枚实心主题蓝控制钮（46/80/46）✓。
  - `auto-04-dashboard.png`：底栏导航胶囊 + 计时胶囊为亮白磨砂，无灰边/重影；底层卡片的「FOCUS/休息」字样在 0.78 白罩下仅剩极淡痕迹（首版 0.66~0.70 时较明显，已抬到区间上界）；**但概要环此时被椭圆内圆遮断成上下两段弧** → commit `f882bb3` 修复；`r24_shots/auto-04-dashboard.png` 是修复前版本，修复后的 04 帧在 run `49819855985`（落笔时 in_progress，未目验）。
- 脚本修复（tools/shots.sh，均不涉产品代码）：`_py_discard_ok` 点「放弃更改」胶囊右侧 ✓ 确认钮（BACK 只会收胶囊，原写法导致后续全卡在添加页）；`_py_dots_after_clock` 把 max_x2 参数真正传入 python（排除搜索圆钮）；`recover_from_drift` 的添加页 token 改「该时段/Session」（原「添加」会命中活动顶栏 + 钮 desc 把根 Activity BACK 掉）；计时面板 BACK 复核/指纹改「下一时段/Next:」（底栏圆点 desc「计时器更多选项」含「计时器」会误报）。修后 run `49814527454` 从 29/33 提升到 33/34。
- icon-dump.txt：API 34 模拟器 `cmd package get-component-enabled-setting` 不支持（Unknown command）；`query-activities -a MAIN -c LAUNCHER` 命中 com.focus.app 条数 10（含 3 个 alias 入口）；`dumpsys package` 列出 Launcher1/2/3 三条 MAIN/LAUNCHER filter。**无法在模拟器直接回读 enabled 态**，单入口由 `LauncherIconTest` 21 例单测锁定。
- run `49819855985`（main f8e1f81，最终 APK 同源）：落笔时 in_progress，**未取到 artifact、未目验** → 本项记 **PARTIAL**。

## 六、最终 APK

- 路径：`/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r24.apk`
- 来源：main `f8e1f81` → build.yml run **`49819855586`** artifact `focus-app-debug`（id `17011820443`）
- 字节：**39,550,732**
- md5：**d234e9f50dbef2e90461349793cfdc5c**
- sha256：**e8dd6b692b4412db3e6f48494939a6a9ca302aa91d9b66e2066b7bc590a300b4**
- versionCode **5** / versionName **1.4**（aapt2 dump badging 实测）
- 证书 SHA-256：**9c189394a4daf37f10ab8e3a809947740c7c0338f63a347cb68aa7cd488b01da**（CN=Focus Debug, O=Focus, C=CN）
- 单测：`files=41 tests=245 failures=0 errors=0 skipped=0`

## 七、产物

- APK：`/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r24.apk`
- 重点截图：`/home/user/Doubao/chats/38460199372331266/r24_shots/`（auto/static 各 02、04、13、29 + manifest + icon-dump）
- 验收 / 参数 / 核对：`docs/evidence/r24_acceptance.md`（本文件）、`docs/evidence/glass_r24_params.md`、`docs/evidence/r24_interaction_guide_audit.md`

## 八、提交轨迹（main）

`fd648f1` 基线 → 各线合并 → `2c04aaa` R24 merge → `39f89ab` 白罩上界 0.78 + shots 放弃确认/参数修 → `f882bb3` Dashboard 环几何修复 + Activity 内环 15dp + shots token 修正 → **`f8e1f81` R24 最终 merge**

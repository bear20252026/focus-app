# R24 专家第 5 项：`docs/INTERACTION_GUIDE.md` 全局逐页核对报告

- 基线：`origin/main` `fd648f1`（分支 `r24/e-audit`，独立 worktree `wt-r24-e-audit`）
- 方法：静态只读审查（未跑 gradle / 编译 / 单测）；逐条对照 `ui/screens/*.kt`、`ui/shell/*.kt`、`ui/common/*.kt`、`core/*.kt`。
- 归属线：A=手势/面板材质（AppShell、TimerSheet/Sheets）；B=玻璃洁净度/阴影；C=冷启动 LauncherIcon 对账；D=活动页视觉（空心环、顶栏胶囊、双胶囊）；E=功能缺口（待主 organizer 分派，未占用 A/B/C/D 文件域）。
- 说明：本报告只标注现状与归属，不改业务代码；极低风险一行文案/断言类改动不在本次范围。

---

## 一、统计汇总

| 类别 | 条数 |
| --- | --- |
| 已核符合 | 29 |
| 偏差（合计） | 20 |
| 其中：归 A 线修 | 3（A1 全屏手势罩 / A2 大面板挂采样 / A3 TimerSheet 非纯白） |
| 其中：归 B 线修 | 1（B1 重阴影 `Shadow.Default`/`InnerShadow.Default`） |
| 其中：归 C 线修 | 1（C1 `reconcile()` 缺幂等早返回） |
| 其中：归 D 线修 | 4（D1 概要灰底实心环 / D2 目标环内填米色 / D3 缺 `...` 钮 / D4 缺「编辑活动」胶囊） |
| 其中：E 线功能缺口（待分派） | 11（E1–E11，见第四节清单） |

> 注：A2/A3 同属「大面板材质边界」一组，按指南两条目分别计数；D1/D2 为同一类空心环规范在两页的落点。偏差 20 = A 3 + B 1 + C 1 + D 4 + E 11。

---

## 二、逐条核对表

### 1. 全局导航与手势法则（指南 §1）

| # | 指南条目 | 代码位置 file:line | 结论 | 建议 / 归属 |
| --- | --- | --- | --- | --- |
| 1.1-a | 三 Tab 点击切换；选中态液态玻璃药丸滑块从旧 Tab 平滑弹性滑到新 Tab；图标/文字高亮主题色；触发极轻 `CLOCK_TICK` 触觉 | `ui/shell/BottomCluster.kt:175-191`（`GlassTabIndicator` morph 0→1 弹簧）；`ui/shell/BottomClusterParts.kt:217-220`（`navHaptics.tick()` + `setTab`）；`BottomClusterParts.kt:211,235-240`（选中图标 accent、文字 ink/w600） | 已核符合 | — |
| 1.1-b | 展开 ↔ 收起两态严格互斥，不在同一帧叠加两套按钮；临界点无抖动 | `BottomCluster.kt:73-75`（`clusterNavPillVisible`/`clusterCompactButtonVisible` 纯函数互斥）；`BottomCluster.kt:143-192`（`if (compact)` 单圆钮 / `else` 导航 pill，二选一绘制） | 已核符合 | — |
| 1.1-c | 收起态计时胶囊时间文字完整显示、绝不截断 | `BottomClusterParts.kt:58-70`（`CapsuleClockText`：`maxLines=1, softWrap=false`，`tnumStyle` 等宽数字） | 已核符合 | — |
| 1.1-d | 搜索圆钮：任意主 Tab 点击进搜索页；最近编辑列表随输入实时过滤；键盘上方悬浮输入框 + 圆形 `X` 关闭钮 | `BottomCluster.kt:194-196`（`push(Route.Search)`）；`ui/screens/SearchScreen.kt:57-66`（`tasks.filter` 实时匹配 query + 分组）；`SearchScreen.kt:111-115`（底部输入条）；`SearchScreen.kt:117-131`（52dp 圆形白底描边 X，`pop()`）；`AndroidManifest.xml:23`（`windowSoftInputMode=adjustResize` 保证键盘上方） | 已核符合 | — |
| 1.2-a | 边缘侧滑返回：仅最左缘 `24dp` 窄条监听向右跟手拖拽；**严禁铺满全屏拦截水平手势** | `ui/common/Interactions.kt:54`（`edgeZone = 24.dp`）；`ui/shell/AppShell.kt:196`（`edgePx`）；`AppShell.kt:290-319`（手势罩 `Modifier.matchParentSize().draggable(Orientation.Horizontal, …)`，`onDragStarted` 内 `inEdge = start.x <= edgePx` 才跟手） | **偏差：A 线修** | 现状手势罩仍是 `matchParentSize()` 全屏水平 `draggable`（`AppShell.kt:300-318`），仅靠起手坐标判断窄条；未把监听收窄到 24dp 条。按指南应改为窄条独立手势层（或仅边缘 hit-test），避免与分享卡翻页/横滑冲突。归属 A 线。 |
| 1.2-b | 返回键 / 手势返回收口顺序：全屏计时器 → 模态 Sheet → 气泡菜单/选择滚轮 → 未保存草稿确认 → 二级页面弹栈 | `AppShell.kt:102-111`（`BackHandler` 链：`timerOpen` → `actSheet` → `bridge.dismissTopmost()` → `ActivityAdd && addDirty` 弹 `discardAsked` → `pop()`）；`ui/shell/UiBridge.kt:110-121`（`dismissTopmost` 层级：actSheet → 确认胶囊 → 菜单/滚轮 → 详情/设置 sheet → 排序/清空/气泡 → 草稿） | 已核符合 | 顺序与指南一致；草稿确认位于浮层之后、弹栈之前。 |
| 1.3-a | 材质边界：液态玻璃仅用于小型悬浮控件；大面积面板/正文卡片严禁挂玻璃采样（纯白底 + 轻柔投影） | 小控件清单合规：`ui/common/Atoms.kt:134,161,277,307,376`（圆钮/方钮/胶囊/Sheet 图标钮/FAB）；`BottomCluster.kt:151,169,216`（单圆钮/导航 pill/计时胶囊）；`BottomClusterParts.kt:133,167`（内环/搜索钮）；`ui/screens/ActivityScreen.kt:146`（顶栏工具胶囊）；`ui/shell/TopBars.kt:202`（吸顶栏背板，Bar 档）。正文卡片：`Atoms.kt:99-110`（`Card` 纯 `Tok.card` 底 + 1dp 阴影，无玻璃） | **偏差：A 线修** | 大面板仍挂 `GlassSurface` 采样（详见第四节 A2 清单）：`ui/shell/TimerSheet.kt:132`、`ui/screens/TaskSheets.kt:80`、`ui/screens/parts/SettingsParts.kt:64`、`ui/screens/ActivityExtras.kt:49`。按指南这些应改纯白底、不挂 `drawBackdrop`。归属 A 线。 |
| 1.3-b | 玻璃洁净度：亮白微透磨砂，不发灰发脏、不透底层黑字与前景按钮文字打架 | `ui/common/Glass.kt:225-226`（每块 `GlassSurface` 效果挂 `Shadow.Default` + `InnerShadow.Default`）；`Glass.kt:186-190`（白罩 alpha 分档） | **偏差：B 线修** | 重阴影/内阴影为 B 线待修项；洁净度现状未做逐帧目检（静态审查），按 B 线玻璃台账收口。归属 B 线。 |

### 2. 计时胶囊与全屏计时器（指南 §2）

| # | 指南条目 | 代码位置 file:line | 结论 | 建议 / 归属 |
| --- | --- | --- | --- | --- |
| 2.1-a | 点击左侧进度圆钮：切换 Focus/休息模式（或展示当前阶段图标与实时进度弧） | `BottomClusterParts.kt:94-142`（`CapsuleRing`：进度弧 + 48 白圆内钮 `clickable { st.toggleMode() }`） | 已核符合 | — |
| 2.1-b | 点击胶囊主体区域：上滑打开全屏计时器（`TimerSheet`） | `BottomCluster.kt:200-265`（胶囊主体 `Box` 未挂拖拽手势；仅右侧 dots 钮 `openTimer`，见 `BottomCluster.kt:242-247`） | **偏差：E 线功能缺口（待分派）** | 现状无「主体上滑」跟手手势；dots 钮直接打开面板。建议补主体上滑手势或确认入口形态。归属待 organizer 分派（交互缺口）。 |
| 2.1-c | 点击 `...` 按钮：弹出快捷操作菜单（延长、跳过当前时段、重置） | `BottomCluster.kt:242-247`（dots 钮仅 `st.openTimer()`，无快捷菜单）；`core/TimerController.kt` 未见对外 `reset`/快捷菜单入口 | **偏差：E 线功能缺口（待分派）** | 延长/跳过/重置快捷菜单未实现；跳过/重置能力散在 TimerSheet 与控制器内。归属待分派。 |
| 2.1-d | 点击右侧播放/暂停键：直接开始或暂停计时（微震动，前台服务同步启停） | `BottomCluster.kt:249-254`（`clickable { haptics.click(); st.toggleTimer() }`）；`core/TimerController.kt:125-136`（`toggleTimer` 跑/停锚点）；`MainActivity.kt:75,79-81`（前台服务跟随 `timerRunning`） | 已核符合 | — |
| 2.2-a | 外观：干净纯白面板（绝不半透明透出底层仪表板） | `ui/shell/TimerSheet.kt:132-137`（面板 `GlassSurface`，`role=Capsule`，`base=Tok.bg.copy(alpha=0.25f)`，仍挂采样） | **偏差：A 线修** | 现状为半透玻璃面板，非纯白不透底。按指南 §2.2/§1.3 改纯白底、摘采样。归属 A 线。 |
| 2.2-b | 顶栏：顶部居中抓手（跟手下拉 + 甩动关闭）+ 标题「计时器」+ 右侧浅色圆底「沙漏+」延长钮；**无左上角 X** | `TimerSheet.kt:145-153`（居中抓手条）；`TimerSheet.kt:155-166`（`timer_title` 大标题，`weight(1f)` 左对齐）；`TimerSheet.kt:167-169`（`CircleBtn` 沙漏+）；全文件无左上 `X` 关闭钮 | 已核符合 | 抓手下拉/甩动关闭：`TimerSheet.kt:116-129`（纵向 `draggable` + `commitSheet` 速度/位移判定）。 |
| 2.2-c | 延长流程：点沙漏+ 从按钮锚点弹性展开气泡菜单（`延长 5/10/15/20 分钟` + 分割线 + `自定义`）；点 `自定义` 弹底部滚轮（左上 X 取消、右上主题色 ✓ 确认，滚轮吸附 + 微震动） | `TimerSheet.kt:172-191`（仅 `listOf(5,10,15,20)` 四个 `PressableRow`；无分割线、无「自定义」入口）；`core/TimerController.kt:190-196`（`setCustomDuration` 存在但 **无 UI 调用方**，全仓 grep 仅定义与 `State.kt` 转发） | **偏差：E 线功能缺口（待分派）** | 菜单缺分割线 + 自定义项；自定义滚轮（X/✓、吸附、微震动）未在 TimerSheet 挂载。归属待分派。 |
| 2.2-d | 主体：大号主题色进度圆环 + 等宽倒计时读数（`tnum` 不抖动）+ 当前/下一阶段提示 | `TimerSheet.kt:193-205`（316dp 环）；`TimerSheet.kt:256-268`（`SheetRing` 双弧）；`TimerSheet.kt:272-282`（`SheetClockText`：58sp `tnumStyle`）；`TimerSheet.kt:286-300`（`SheetSubtitle`：运行态当前阶段 / 暂停态下一阶段） | 已核符合 | — |
| 2.2-e | 4 个阶段圆点（已完成/当前实心、未完成空心描边）+ 3 个实心主题色控制钮（左 SkipPrev 46dp / 中 Play·Pause 80dp / 右 SkipNext 46dp） | `TimerSheet.kt:304-318`（`SheetPhaseDots`：当前 `accent` 实心，其余 `Tok.line` 填充）；`TimerSheet.kt:220-238`（左 46 / 中 80 / 右 46 `ControlBtn` 实心 accent 底） | 部分符合 / **偏差（轻微视觉）** | 三钮尺寸/实心符合；圆点未完成态为浅线实心填充，指南要求空心描边；已完成段亦未做实心区分。归 D 线视觉收口（轻量）。 |
| 2.2-f | 数据记账底线：下拉关闭仅收 UI 不落库；自然结束/显式跳过/提前结束才结算落库；运行中改时长同步起始戳；脉冲仅运行中且整秒真正变化时更新 UI | `core/TimerController.kt:107-109`（`closeTimer` 仅 `_open=false`）；`TimerController.kt:112-122`（`finishEarly` 落库）、`142`（`next` 先落库）、`154`（`setPhase` 先落库）、`235-246`（`onFinish` 自然结束落库）、`148`（`prev` 不落库）；`TimerController.kt:190-196`（`setCustomDuration` 重置 `_runningSinceMs`）；`TimerController.kt:222-233`（`tick`：暂停直返；仅 `left != lastReportedSec` 才推进 `_tick`） | 已核符合 | R18–R23 已落地，口径与指南一致。 |

### 3. 仪表板（指南 §3）

| # | 指南条目 | 代码位置 file:line | 结论 | 建议 / 归属 |
| --- | --- | --- | --- | --- |
| 3-a | 左上「用户头像圆钮」→ 打开设置页 | `ui/shell/TopBars.kt:65-68`（`CircleBtn` → `push(Route.Settings)`，`Ico.User`） | 已核符合 | — |
| 3-b | 右上「布局图标圆钮」→ 进入编辑仪表板模式（**不要跳设置页**） | `TopBars.kt:69-73`（`SquareBtn` 切 `bridge.dashEditing`，未 push Settings）；`ui/screens/Dashboard.kt:75,96-114`（`editing` 驱动 `EditPanel`） | 已核符合 | 开关接线符合：进页内编辑态，不跳设置。 |
| 3-c | 编辑态：卡片左上角红色 `-` 移除角标；顶栏右侧切换为 `+` 添加卡片与蓝色 `✓` 完成钮 | `TopBars.kt:69-73`（现状选中/未选中为 `X` ↔ `Grid`，无 `+`/`✓`）；`Dashboard.kt:166-212`（`EditPanel`：逐行上移/下移/显隐，无卡片角标 `-`、无添加卡片入口） | **偏差：E 线功能缺口（待分派）** | 缺红 `-` 角标、`+` 添加卡片、蓝色 `✓` 完成钮；现状为列表式显隐/排序。归属待分派（可与 D 线视觉一并评估）。 |
| 3-d | 滚动分层：静止左对齐大标题「仪表板」；下滚后标题收束顶部正中央吸顶，顶栏渐变羽化/洁净玻璃背板，卡片从顶栏下方穿过不叠字 | `Dashboard.kt:90-95`（静止大标题）；`ui/shell/TopBars.kt:160-236`（`StickyTopBar`：阈值浮现、居中标题、88dp 玻璃背板羽化）；`Dashboard.kt:82-87`（内容顶栏让出 `12dp + btnSize`） | 已核符合 | — |
| 3-e | 今日引语：直接印在浅灰背景上（**无白色卡片外框**）；居中灰色大引号 + 衬线斜体引文 + 右对齐署名 | `Dashboard.kt:138-162`（`QuoteBlock`：无 `Card` 包裹；引号 `quoteMark 0.55`、衬线斜体居中、署名 `TextAlign.End`） | 已核符合 | — |
| 3-f | 活动概要卡：左对齐星期名 + 中间**暖橙色空心进度圆环**（中心橙色数字，非灰底实心圆）+ 底部 Focus/短休/长休三格真实统计分钟 | `Dashboard.kt:242-245`（星期名）；`Dashboard.kt:247-253`（现状 `150dp` 圆底 `Tok.panelDeep` 灰底实心 + `Tok.sub` 数字，**非暖橙空心环**）；`Dashboard.kt:258-263`（三格：Focus / 短休 / 第三格为 `reading` 阅读分钟） | **偏差：D 线修** | 环需改为暖橙空心环、中心橙数字（D1）；第三格口径为 reading 而非长休（见 E10）。归属 D 线。 |
| 3-g | 当日时间线卡：整点刻度网格 + 专注/休息色块（左侧深色强调竖条，显示起止时间与时长，如 `11:56–12:16 (20 分钟)`） | `Dashboard.kt:314-330`（整点刻度行 + `00:00` 标签）；`Dashboard.kt:331-345`（色块 `accentMid` 圆角块）；`Dashboard.kt:363-368`（`pillLabel`：起止时刻 + 时长）；`Dashboard.kt:350-357`（时长 plural/分秒） | 部分符合 / **偏差（轻微视觉）** | 起止+时长符合；色块左侧深色强调竖条未见（现状整块 `accentMid`）。归 D 线轻量收口（E11）。 |

### 4. 任务总览与 5 个子页（指南 §4）

| # | 指南条目 | 代码位置 file:line | 结论 | 建议 / 归属 |
| --- | --- | --- | --- | --- |
| 4-a | 顶栏右侧「用户头像圆钮」→ 设置页；大标题「任务」下滑居中吸顶 | `TopBars.kt:112-119`（`Route.Tasks` 头像钮 → `push(Route.Settings)`）；`ui/screens/TasksOverview.kt:69-78`（大标题）；`TopBars.kt:181-184,244-247`（吸顶标题 + 设置钮） | 已核符合 | — |
| 4-b | 2×2 彩色渐变统计卡（今日/即将到期/全部/已完成）：柔和渐变底 + 纯白图标（26–28dp）+ 纯白大数字 + 纯白标签，图标与文字清爽分离不重叠 | `TasksOverview.kt:79-118`（两行两列四张卡）；`TasksOverview.kt:167-209`（`StatCard`：图标 27dp 左上、数字 30sp 右上、标签 17sp 左下，三段锚点分离）；`TasksOverview.kt:161-165`（135° 极轻渐变 `cardBrush`） | 已核符合 | — |
| 4-c | 已删除入口：独立白色圆角卡片，点按进回收站子页 | `TasksOverview.kt:119-122`（`DeletedRow` → `TaskList(DELETED)`）；`TasksOverview.kt:128-153`（52dp 高、24 圆角、`Tok.card` 白底整行卡） | 已核符合 | — |
| 4-d | 新建 FAB：悬浮右下角、底部计时胶囊上方，绝不遮挡「已删除」卡 | `ui/shell/AppOverlays.kt:60-76`（`BottomEnd`，`bottom = capExpandedBottom + capExpandedHeight + 16dp`，`end=16dp`）；`TasksOverview.kt:137-139`（已删除卡 `end=80dp` 给 FAB 让位，箭头完整露出） | 已核符合 | 几何：胶囊顶边 139dp，FAB 底边 155dp，悬于胶囊上方 16dp。 |
| 4-e | 5 个子页（全部/今日/即将到期/已完成/已删除）：点卡水平推入；左缘右滑跟手返回；顶栏左返回圆钮、右排序圆钮（锚点气泡）或回收站清空圆钮；任务行左圆圈勾选（微震动）、行主体进详情；FAB 新建 | 返回：`TopBars.kt:79-87`（子页左返回钮）；排序/清空：`ui/screens/TaskListScreens.kt:83-93`（`cfg.sortable` 排序钮 / `cfg.trash` 清空钮）、`126-129`（`SortSheet` 气泡）；左缘右滑：`AppShell.kt:290-319`；行勾选：`TaskListScreens.kt:242-247`（`rowHaptics.click()` + `toggleTaskDone`）；行主体进详情：`TaskListScreens.kt:238,108`（`onOpen` → `Detail`） | **偏差：E 线功能缺口（待分派）** | 子页 FAB 未挂载：`AppOverlays.kt:60` 仅 `Route.Tasks` 出 FAB；`TaskListScreens.kt:284-298` 的 `Cfg.fab` 字段未被渲染。其余返回/排序/清空/左滑/勾选/进详情符合。归属待分派。 |

### 5. 活动（指南 §5）

| # | 指南条目 | 代码位置 file:line | 结论 | 建议 / 归属 |
| --- | --- | --- | --- | --- |
| 5-a | 前景固定控制台：始终固定顶部，绝不随下方卡片滚走（R23 #5 已提升到浮层） | `ui/shell/AppOverlays.kt:47-49`（`ActivityHeaderBand` 仅 Activity 路由挂载）；`ui/screens/ActivityScreen.kt:112-134`（`ActivityHeaderBand`：顶栏行 + 标题 + 日期条 + 渐变羽化，整带测量回传占位）；`ActivityScreen.kt:87-93`（内容列 `top=headerHeight` 让位） | 已核符合 | R23 #5 提升到浮层，静态核对成立。 |
| 5-b | 顶栏左「用户头像圆钮」→ 设置页 | `ActivityScreen.kt:141-144`（`CircleBtn` → `push(Route.Settings)`，`Ico.User`） | 已核符合 | — |
| 5-c | 顶栏右**白色玻璃胶囊内完整 4 枚图标**：日历 / 分享 / `+` / `...` | `ActivityScreen.kt:146-163`（玻璃胶囊内仅 3 枚：日历 `153-155`、分享 `156-158`、`+` `159-161`）；无 `...` 更多钮 | **偏差：D 线修** | 缺第 4 枚 `...`（编辑活动菜单入口）。归属 D 线补。 |
| 5-d | 日历：打开年度/月度历史汇总 Sheet | `ActivityScreen.kt:153`（日历钮 `st.setTab(Route.Dashboard)`，回仪表板）；`ui/screens/ActivityParts.kt:271-276`（`AllTrailing`：时间线卡「全部」→ `push(Route.YearOverview)`） | **偏差：E 线功能缺口（待分派）** | 日历钮未挂年度/月度汇总；`YearOverview` 仅从时间线卡尾部入口可达。接线不符，归属待分派。 |
| 5-e | 分享：打开「分享活动」Sheet（4 张精美统计卡左右流畅翻页 + 底部通栏蓝色「共享」按钮） | `ui/screens/parts/ActivityExtrasShareParts.kt:66-83`（`HorizontalPager` 4 页：引语/圆环/进度/月报）；`ActivityExtrasShareParts.kt:103-128`（通栏 54dp `fabBlue` 共享钮 → 系统分享） | 已核符合 | — |
| 5-f | `+`：打开「添加」手动补录时段 Sheet（类型行可点切换 Focus/短休/长休、日期单行不折行、起止时间滚轮、实时时间线冲突红框检测、关联任务选择） | `ActivityScreen.kt:159-160`（`+` → `push(Route.ActivityAdd)` 进整屏，非 Sheet）；`ui/screens/AddActivity.kt:164-179`（类型行 + 菜单 Focus/短休/长休）、`187-190`（起止 `DateRow`）；`ui/screens/parts/AddActivityParts.kt:82-97`（`DateRow` `maxLines=1, softWrap=false`）；`AddActivity.kt:298`（`TimeWheel` 气泡）；`ui/screens/parts/ActivityExtrasAddParts.kt:36-66`（`ActSheet.ADD` 简单表：仅活动名 + 分钟数，**无 UI 入口**） | **偏差：E 线功能缺口（待分派）** | ① 类型行/日期单行/起止滚轮在 `ActivityAdd` 屏具备；② **实时冲突红框检测 UI 缺失**：后端闸门 `core/ActivityRepository.kt:114-144` 拒重叠入库，但表单无红框提示；③ **关联任务选择缺失**：`AddActivity` 表单无任务选择/`taskId` 回填；④ `ActSheet.ADD` 简单表为死入口。归属待分派。 |
| 5-g | 标题「今天」+ **周日 → 周六正序横排 7 天日期条**（今日主题色圆高亮、点击任意日期联动切换下方当日数据）+ 底部柔和渐变羽化承接 | `ActivityScreen.kt:124-127`（标题 + `WeekStrip`）；`ActivityParts.kt:81-117`（周日起序 `w=0..6`，今天 `accent` 圆高亮）；`ActivityScreen.kt:130-131`（`bg→透明` 纵向渐变羽化）；`ActivityParts.kt:85,101-104`（`selectedMs` 局部内存态，点击仅改本地态） | **偏差：E 线功能缺口（待分派）** | 日期条正序/高亮/羽化符合；**点击切换未联动下方数据**：`GoalCard`/`SummaryCard`/`RecentCard` 仍读 `st.nowDate`，`selectedMs` 未进 `AppState`（`ActivityParts.kt:78` 注释亦注明）。归属待分派。 |
| 5-h | 每日目标卡：白底**暖橙色空心进度圆环**（中间纯白不填满橙色）+ 中心橙色时段数 | `ActivityParts.kt:120-144`（`GoalCard`：190dp 环 `goalTrack/goalArc`，内层 `goalFill=0xFFFBEADB` 米色圆填，数字 `goalNum=0xFFE8823C`） | **偏差：D 线修** | 内环现状米色填充（非纯白），按指南应白底空心环；弧色已是暖橙。归属 D 线（D2）。 |
| 5-i | 概要卡：Focus 时段 / 专注时间 / 短暂休息 / 长时间休息（真实统计 + 对比趋势符号） | `ActivityParts.kt:147-167`（`SummaryCard` 四格：focus.count / focusMinutes / short.count / long.count）；`ActivityParts.kt:170-178`（`SummaryStat`：真实值 + `showUp` 趋势上箭头） | 已核符合 | — |
| 5-j | 近期活动卡：`本周 / 过去 10 天 / 本月` 三段真实数据切换（灰底白滑块），柱宽按桶数弹性自适应（本月 30 根不拥挤、横轴标签稀疏展示） | `ActivityScreen.kt:183-204`（`range` 三段 `WEEK/LAST_10/MONTH`，`rangeStats` 真实聚合）；`ActivityScreen.kt:205-219`（柱列 + 纵轴）；`ActivityParts.kt:182-186`（`barWidthMode`：7→24dp / 10→16dp / 月→≤8dp）；`ActivityParts.kt:189-190`（`barLabelVisible`：本月首/尾/每 5 天稀疏标签） | 已核符合 | — |
| 5-k | 任务活动卡 & 时间线卡 | `ActivityScreen.kt:276-300`（`TaskActivityCard`：最近 focus 任务 + 时段数/时长，点行进详情）；`ActivityParts.kt:213-225`（`ActivityTimelineCard`）；`ActivityParts.kt:228-243`（`TimelineRow`：圆点 + 类型 + 起止 + 时长） | 已核符合 | — |
| 5-l | 底部「共享 / 编辑活动」双胶囊 | `ActivityParts.kt:279-286`（`BottomPills`：仅一枚实心「共享」胶囊；`PillBtn(ghost=…)` 幽灵档已备但未挂第二枚「编辑活动」） | **偏差：D 线修** | 缺「编辑活动」幽灵胶囊（D4）。归属 D 线。 |

### 6. 引导页与设置（指南 §6）

| # | 指南条目 | 代码位置 file:line | 结论 | 建议 / 归属 |
| --- | --- | --- | --- | --- |
| 6-a | 引导三步：选 12 色主题（实时预览全局主题色） | `ui/screens/Onboarding.kt:182-207`（`ColorStep`：`Palette.HEXES` 3 列网格，`st.setTheme(i)` 实时联动）；`core/Tokens.kt:31-35`（`HEXES` 12 色） | 已核符合 | — |
| 6-b | 选 3 款应用图标：白圆角方卡 + 正圆预览，**未裁切**（R23 热修已去 clip） | `Onboarding.kt:274-296`（`IconCard`：`aspectRatio 1` 方卡，clip 仅作用于卡底）；`Onboarding.kt:300-307`（`AppIcon`：`ContentScale.Fit` 76dp，图像本体不裁圆角/白边） | 已核符合 | R23 热修已去图裁，静态核对成立。 |
| 6-c | 未选时底部「下一步」置灰禁用；右上「跳过」在白底清晰可见 | `Onboarding.kt:231,261-264`（`chosen` 空 → `onbNextEnabled=false`，`OnbPill` 禁用）；`Onboarding.kt:84-92`（`step<2` 右上 `SkipButton`，垫 140dp 落白区） | 已核符合 | — |
| 6-d | 设置完成进入仪表板；底部主按钮始终自适应吸底不被挤出屏幕 | `Onboarding.kt:97-101`（`finishOnboarding`：`markOnboarded` → `setTab(Dashboard)` → 复位步骤）；`Onboarding.kt:184-205`（`ColorStep`：`weight(1f)` 滚动区 + 底部 `OnbPill`）；`Onboarding.kt:232-265`（`IconStep`：底部按钮列） | 已核符合 | — |
| 6-e | 设置页：中英双语切换（跟随系统/中文/English）、主题色、专注与休息时长、应用图标切换 | 语言：`ui/screens/SettingsScreen.kt:104` + `parts/SettingsParts.kt:200-217`（`SYSTEM/ZH/EN` 三段）；主题色：`SettingsParts.kt:175-188`（`ThemeSheet` 12 色）；时长：`SettingsParts.kt:85-109`（`SessionSheet`：目标/周始/短休/长休步进） | **偏差：E 线功能缺口（待分派）** | ① **设置页无应用图标切换入口**：`st.setAppIcon` 仅 `Onboarding.kt:243` 调用，`SettingsScreen`/`SettingsParts` 无图标行；② 专注时长不可配：`core/TimerController.kt:50-53` focus 段固定 `25` 分钟，无设置步进。归属待分派。 |
| 6-f | 冷启动稳定底线：`LauncherIcon.reconcile()` 先判断当前生效集合是否已正确；一致时直接返回，**绝不调用** `PackageManager.setComponentEnabledSetting` | `core/LauncherIcon.kt:205-220`（`reconcile`：读 `stored`/`effective` 算 `selected`，随后**无条件** `forceOnlyTarget(activity, selected)`，内部 `216` 起逐 alias `setComponentEnabledSetting`，无「已一致即返回」早返）；`LauncherIcon.kt:161-199`（`apply` 有 `effective == setOf(target)` 早返 `169`，但 `reconcile` 没有同口径判断）；`MainActivity.kt:68-73`（冷启动无条件调 `reconcile`） | **偏差：C 线修** | `reconcile` 缺幂等早返回：一致时仍下发组件启用/禁用命令。按指南应先比对生效集合，一致直接 `return`。归属 C 线。 |

---

## 三、grep 残留清单（静态扫描）

### 3.1 全屏 `matchParentSize().draggable` 水平手势罩

| 文件:行 | 现状 | 归属 |
| --- | --- | --- |
| `app/src/main/java/com/focus/app/ui/shell/AppShell.kt:300-318` | `Box(Modifier.matchParentSize().draggable(state, Orientation.Horizontal, onDragStarted={ inEdge = start.x <= edgePx }, …))`。手势罩铺满全屏水平拖拽，仅起手坐标判断 24dp 窄条；未收窄为边缘条独立层。 | **A 线修**（A1） |

其余 `draggable` 均为竖向面板拖拽，非全屏水平罩：
- `ui/shell/TimerSheet.kt:116-129`：TimerSheet 面板纵向 `draggable`（下拉关闭）。
- `ui/common/Interactions.kt:297-313`：`BottomSheetHost` 面板纵向 `draggable`（`SheetScaffold` 共用）。

### 3.2 大面积 `GlassSurface` / `drawBackdrop` 清单

**大面板挂采样（指南 §1.3 禁项，A 线修）：**

| 文件:行 | 角色 / 尺寸 | 说明 |
| --- | --- | --- |
| `app/src/main/java/com/focus/app/ui/shell/TimerSheet.kt:132-137` | 全屏 TimerSheet 面板，`role=Capsule`，`base=Tok.bg.copy(alpha=0.25f)` | 大面板挂 `drawBackdrop` 采样；应改纯白底。 |
| `app/src/main/java/com/focus/app/ui/screens/TaskSheets.kt:80-90` | 底部大 Sheet 底板，`fillMaxWidth`，`role=Capsule`，`base=bg 0.25f` | 大型 Sheet 挂采样；应改纯白底。 |
| `app/src/main/java/com/focus/app/ui/screens/parts/SettingsParts.kt:64-71` | 设置弹层（目标/主题）底板，`fillMaxWidth`，`role=Capsule`，`base=bg 0.25f` | 大型 Sheet 挂采样；应改纯白底。 |
| `app/src/main/java/com/focus/app/ui/screens/ActivityExtras.kt:49-54` | 分享/扩展 Sheet 骨架面板，`fillMaxWidth`，`role=Capsule`，`base=bg 0.25f` | 大型 Sheet 挂采样；应改纯白底。 |

**中小控件 / 允许档（合规列出）：**

| 文件:行 | 控件 | 档位 |
| --- | --- | --- |
| `ui/common/Atoms.kt:134` | 圆形按钮 `CircleBtn` | SmallButton |
| `ui/common/Atoms.kt:161` | 方形按钮 `SquareBtn` | SmallButton |
| `ui/common/Atoms.kt:277` | 胶囊按钮（`OnbPill`/通用胶囊） | Capsule |
| `ui/common/Atoms.kt:307` | Sheet 图标钮 `SheetIconBtn` | SmallButton |
| `ui/common/Atoms.kt:376` | FAB `FocusFab` | SmallButton |
| `ui/common/Glass.kt:287` | 底栏选中片 `GlassTabIndicator` 内部 | TabIndicator |
| `ui/screens/ActivityScreen.kt:146` | 顶栏工具胶囊（日历/分享/+） | Bar |
| `ui/screens/AddActivity.kt:273` | 类型下拉气泡底板（200dp） | Capsule（小气泡，边界项） |
| `ui/screens/AddActivity.kt:319` | 放弃更改胶囊（240×64） | Capsule（小胶囊） |
| `ui/screens/TaskSheets.kt:80` | 见上大面板 | — |
| `ui/screens/parts/AddActivityParts.kt:159` | 时间滚轮底板（230×132） | Capsule（小气泡，边界项） |
| `ui/screens/parts/AddActivityParts.kt:227` | 保存对勾钮 `SaveCheckBtn`（46 圆） | SmallButton |
| `ui/screens/parts/SettingsParts.kt:64` | 见上大面板 | — |
| `ui/screens/ActivityExtras.kt:58` | 面板顶部把手条（36×5） | SmallButton |
| `ui/screens/TaskListScreens.kt:200` | 排序/清空气泡底板（250dp） | Capsule（小气泡） |
| `ui/shell/TopBars.kt:202` | 吸顶栏背板（88dp 羽化） | Bar（指南允许吸顶背板） |
| `ui/shell/BottomClusterParts.kt:133` | 胶囊内环白圆钮 | SmallButton |
| `ui/shell/BottomClusterParts.kt:167` | 搜索圆钮 `NavCircleBtn` | SmallButton |
| `ui/shell/TimerSheet.kt:145` | TimerSheet 顶部抓手条 | SmallButton |
| `ui/shell/BottomCluster.kt:151` | 收起态单圆钮 | Bar |
| `ui/shell/BottomCluster.kt:169` | 展开态导航 pill | Bar |
| `ui/shell/BottomCluster.kt:216` | 计时胶囊 | Capsule |

`drawBackdrop` 消费者收口：全仓仅 `ui/common/Glass.kt:202`（`GlassSurface` 内部唯一调用点）；`layerBackdrop` 仅 `ui/shell/AppShell.kt:167`（内容录制层）。正文卡片（`Atoms.kt:99-110` `Card`）无玻璃、无采样。

### 3.3 `Shadow.Default` / `InnerShadow.Default`（B 线修）

| 文件:行 | 现状 | 归属 |
| --- | --- | --- |
| `app/src/main/java/com/focus/app/ui/common/Glass.kt:225` | `shadow = { Shadow.Default }` | **B 线修**（B1） |
| `app/src/main/java/com/focus/app/ui/common/Glass.kt:226` | `innerShadow = { InnerShadow.Default }` | **B 线修**（B1） |

两处为 `GlassSurface` 效果链统一挂载点，随每块玻璃生效；全仓无其他 `Shadow.Default`/`InnerShadow.Default` 散点。

### 3.4 `painterResource(R.mipmap…)`

- 扫描结果：**0 处** ✓
- 现有 `painterResource` 仅两处合规来源：
  - `ui/screens/Onboarding.kt:302` → `onboardingPreviewRes(kind)`（`R.drawable.ic_onb_1/2/3`，drawable-nodpi 位图，见 `Onboarding.kt:115-118`）；
  - `ui/common/Glyphs.kt:70` → `layer.res`（`res/drawable` Vector Drawable，见 `Glyphs.kt:55-57`）。
- 无 mipmap 位图经 Compose `painterResource` 加载（adaptive-icon XML 不在 Compose 侧解析）。

---

## 四、偏差清单（逐条 file:line + 说明 + 归属线）

| 编号 | 归属线 | 偏差说明 | 代码位置 |
| --- | --- | --- | --- |
| A1 | A 线（手势/面板材质） | 全屏水平 `draggable` 手势罩未收窄到最左 24dp 窄条；现状 `matchParentSize()` 铺满，仅起手坐标判断边缘，存在与横滑/翻页冲突风险。 | `AppShell.kt:300-318`（`edgeZone` 24dp：`Interactions.kt:54`） |
| A2 | A 线（面板材质） | 四块大面板/大型 Sheet 仍挂 `GlassSurface` 采样（`role=Capsule`，半透底）；指南 §1.3 要求大面板纯白底 + 轻柔投影、不挂玻璃采样。 | `TimerSheet.kt:132`；`TaskSheets.kt:80`；`SettingsParts.kt:64`；`ActivityExtras.kt:49` |
| A3 | A 线（TimerSheet 外观） | TimerSheet 面板非纯白：`base=Tok.bg.copy(alpha=0.25f)` 半透，会透出底层仪表板；指南 §2.2 要求干净纯白不透底层。 | `TimerSheet.kt:132-137` |
| B1 | B 线（玻璃洁净度/阴影） | 每块 `GlassSurface` 效果链挂 `Shadow.Default` + `InnerShadow.Default` 重阴影/内阴影，待 B 线按玻璃台账收口。 | `Glass.kt:225-226` |
| C1 | C 线（冷启动图标对账） | `reconcile()` 未做「生效集合已一致即返回」判断：冷启动无条件 `forceOnlyTarget` 逐 alias 调 `setComponentEnabledSetting`；指南要求一致时直接返回、不下发组件命令。`apply()` 已有同口径早返，`reconcile` 缺。 | `LauncherIcon.kt:205-220`（早返参照 `169`）；调用点 `MainActivity.kt:68-73` |
| D1 | D 线（活动页视觉） | 仪表板活动概要环为灰底实心圆（`Tok.panelDeep` + 灰字），指南要求暖橙色空心圆环、中心橙色数字。 | `Dashboard.kt:247-253` |
| D2 | D 线（活动页视觉） | 活动每日目标环内层为米色实心填（`goalFill 0xFFFBEADB`），指南要求白底空心、中间纯白不填满橙色。 | `ActivityParts.kt:127-141` |
| D3 | D 线（活动页视觉） | 顶栏玻璃胶囊缺第 4 枚 `...`（编辑活动菜单入口）；现状仅日历/分享/+ 三枚。 | `ActivityScreen.kt:152-161` |
| D4 | D 线（活动页视觉） | 活动页底部缺「编辑活动」幽灵胶囊；现状仅一枚实心「共享」。 | `ActivityParts.kt:279-286` |
| E1 | E 待分派（功能缺口） | TimerSheet 延长气泡菜单缺分割线 +「自定义」入口；自定义滚轮（X/✓、吸附、微震动）未挂载；`setCustomDuration` 无 UI 调用方。 | `TimerSheet.kt:172-191`；`TimerController.kt:190-196` |
| E2 | E 待分派（功能缺口） | 胶囊主体上滑打开手势未实现；`...` 快捷菜单（延长/跳过/重置）未实现（dots 钮直接开面板）。 | `BottomCluster.kt:200-265`（dots `242-247`） |
| E3 | E 待分派（功能缺口） | 5 个任务子页 FAB 未挂载：FAB 仅 `Route.Tasks` 出，`Cfg.fab` 字段未渲染。 | `AppOverlays.kt:60-76`；`TaskListScreens.kt:284-298` |
| E4 | E 待分派（功能缺口） | 活动日期条点击不联动下方数据：`selectedMs` 局部内存态，概要/目标/近期卡仍读 `st.nowDate`。 | `ActivityParts.kt:85-104` |
| E5 | E 待分派（功能缺口） | 添加活动缺实时冲突红框检测 UI（后端闸门拒重叠，表单无提示）；缺关联任务选择/`taskId` 回填；`ActSheet.ADD` 简单表为死入口。 | `AddActivity.kt:164-190,298`；`ActivityExtrasAddParts.kt:36-66`；后端闸门 `ActivityRepository.kt:114-144` |
| E6 | E 待分派（功能缺口） | 日历钮接线不符：现状回仪表板，未打开年度/月度历史汇总（`YearOverview` 仅时间线卡尾部入口可达）。 | `ActivityScreen.kt:153`；`ActivityParts.kt:271-276` |
| E7 | E 待分派（功能缺口） | 设置页无应用图标切换入口（`setAppIcon` 仅引导页调用）；专注时长不可配（focus 段固定 25 分钟）。 | `SettingsScreen.kt:93-105`；`Onboarding.kt:243`；`TimerController.kt:50-53` |
| E8 | E 待分派（功能缺口） | 仪表板编辑态缺卡片红 `-` 角标、`+` 添加卡片、蓝色 `✓` 完成钮；现状为列表式上移/下移/显隐 + 顶栏 X/Grid 切换。 | `TopBars.kt:69-73`；`Dashboard.kt:166-212` |
| E9 | E 待分派（轻微视觉） | TimerSheet 阶段圆点未完成态非空心描边、已完成段未做实心区分（现状浅线填充）。 | `TimerSheet.kt:309-316` |
| E10 | E 待分派（轻微口径） | 仪表板概要第三格为 `reading` 阅读分钟，指南口径为「长休」。 | `Dashboard.kt:262-263` |
| E11 | E 待分派（轻微视觉） | 时间线色块左侧深色强调竖条未见（现状整块 `accentMid` 圆角块）。 | `Dashboard.kt:332-344` |

---

## 五、复核说明与边界

- 本报告为静态审查结论：未在真机/模拟器目检玻璃洁净度、动画弹簧与触觉强度；B 线玻璃台账、D 线视觉出图以对应线交付物为准。
- 未改动任何业务代码；未执行 gradle 编译 / 单测 / 打包（遵守本 worktree 硬约束）。
- 归属线 A/B/C/D 的待修项已按任务预划分标注；E 类为指南与现状的功能缺口，留待主 organizer 分派，本报告不抢占其它线文件域。

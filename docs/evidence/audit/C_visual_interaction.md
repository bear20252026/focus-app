# C 维度审计报告：视觉 / 交互 / 真机适配

- 仓库：`wt-r28-audit`（分支 `r28/audit`，HEAD `b4f30b1`，与 `origin/main` 一致）
- 审计范围：`app/src/main/java/com/focus/app/ui/`（common/、shell/、screens/、screens/parts/）、`core/Theme.kt`、`core/Tokens.kt`、`core/DesignTokens.kt`、`AndroidManifest.xml`、MainActivity；CI run `50093448563`（emulator-shots，auto/static 两档）产物与本地历史截图只读核对。
- 审计方式：只读代码逐文件核对规范 → grep 系统性排查硬编码色 / 玻璃使用点 / 输入框 / 触控目标 / 语义 → 下载 CI artifact 截图与 `FATAL.txt`、`manifest.tsv`、`duplicates.txt`、`device.txt`、`errors.txt`、`monkey-fuzz.txt` 交叉验证。未修改任何 app/tools/.github 代码或配置。
- 规范基准：Issue #4《代码原生化优化指南》、Issue #1、`docs/INTERACTION_GUIDE.md`、`docs/VISUAL_SPEC.md`、`docs/evidence/r27_plan.md`、`docs/evidence/r27_acceptance.md`、`docs/evidence/r24_interaction_guide_audit.md`、`docs/evidence/edge_to_edge_insets_report.md`。
- 严重度口径：P0=崩溃/数据丢失/核心流程完全不可用/隐私安全/阻断主分支；P1=明显功能缺陷/明确规范违背/关键路径无有效测试；P2=代码质量、可维护性、轻微视觉/文案/重复实现。

## 1. 范围与方法

### 1.1 已核对的规范条目

**Issue #4（原生化指南 10 条）逐条核对：**

| # | Issue #4 条目 | 现状结论 | 证据 |
|---|---|---|---|
| 1 | 去重后的定时目标 / 时长 / 颜色 | 已落地：目标环、时长、强调色均走令牌与 core 派生，未在屏幕写死 | `core/Tokens.kt`；`ui/screens/Dashboard.kt:321-346` |
| 2 | 点击态显式动画（时长/触发条件/角色一致） | 部分落地：按压缩放 `pressScale` 统一在 `Atoms.kt:90-96`；无 tooltip/长按说明；各角色按压缩放值一致（按钮 0.96 / 行 0.98 / FAB 0.95） | `ui/common/Atoms.kt:88-96,210-236,338-370` |
| 3 | 计时胶囊三态联动（运行/休息/暂停） | 已落地：胶囊环/时间/播放图标读 `timerRunning/timerMode/timerLeftSec` 最小叶子节点 | `ui/shell/BottomClusterParts.kt:60-94,98-150` |
| 4 | 空态插画/文案 | 部分落地：任务各分组有空态图标+文案；无独立插画资源，仅矢量图标 | `ui/screens/TaskListScreens.kt:117,326-333` |
| 5 | 截图导出四页 | 已落地：QUOTE / LAMP_RING / PROGRESS / MONTH 四页，上屏与离屏导出共用同一 `ShareCardPage` | `ui/screens/parts/ActivityExtrasParts.kt:71-106`；`app/src/test/java/com/focus/app/R27ShareCardSpecTest.kt`、`R28ShareExportLogicTest.kt` |
| 6 | 手动添加活动：日期/时段/类型 | 已落地：类型菜单、起止日期滚轮、时间线拖拽；但「工作内容」行不可编辑（见 C-09） | `ui/screens/AddActivity.kt:157-229` |
| 7 | 任务 / 活动统计页 | 已落地：本周卡 / 时段卡 / 专注时间卡 + 对比指标开关，数据来自 core 聚合 | `ui/screens/parts/ActivityExtraCards.kt:80-250` |
| 8 | 通知与提醒权限引导 | **部分缺失**：仅启动时申请一次 `POST_NOTIFICATIONS`，设置内开关不校验权限、无 rationale、无被拒后回跳入口（见 C-06） | `MainActivity.kt:118-123`；`ui/screens/SettingsScreen.kt:144-158,256-267` |
| 9 | 服务后台提醒 | 已落地：`TimerService` 前台服务 + 常驻通知；manifest 声明 FGS/SPECIAL_USE | `app/src/main/AndroidManifest.xml:5-6,27-34`；`TimerService.kt` |
| 10 | 深色模式 | 已落地：`FocusTheme` 双令牌；R28 新增 6 令牌成对定义并被消费（见 §3 已核实无问题） | `core/Theme.kt`、`core/Tokens.kt:147-152`；`app/src/test/java/com/focus/app/core/R28ThemeTest.kt` |

**Issue #1 / R28 收口项核对：**

- 深色 6 令牌（`addSheetBg`/`previewTagBg`/`weekPillPast`/`shareSheetTint`/`sheetHandle`/`actCompareTrack`）：均在 `core/Tokens.kt:147-152` 定义，且在对应屏被消费，单测成对与亮度断言存在 —— 已核实无问题。
- `ActivityScreen` / `TimerSheet` 拆分：已按 shell / screens / parts 拆分，行为等价 —— 已核实无问题。
- 分享导出：离屏 ComposeView 渲染、IO 落库、clipData、API29 门控、位图回收、activity 销毁兜底均已落地（见 §3）。

**R27 设计稿要点（r27_plan.md / r27_acceptance.md）核对：**

- 分享四页 pager、圆点、共享按钮；删除确认 / 恢复彻底删除；任务 FAB 弹出；设置内深浅色预览；强调色选择页 —— 代码均存在；但 CI 截图除引导页/仪表板/外观页外，其余目标屏均未成功抓到（见 C-14 覆盖缺口）。
- 活动页固定前景 Header（顶栏 + 大标题 + 日期条不折叠）、底部 12dp 渐变羽化让卡片穿过 —— 已落地。
- 底栏合并态阈值 56dp、吸顶栏与大标题互斥 —— 已落地。

### 1.2 核对方法与取证位置

- 代码取证：`nl -ba` / Read 逐行核对，行号为当前 HEAD 真实行号。
- CI 取证：`gh run download 50093448563` 解压至 `/tmp/audit_shots/auto`、`/tmp/audit_shots/static`；`FATAL.txt`（断言失败清单）、`manifest.tsv`（命中/重复 md5）、`duplicates.txt`、`device.txt`（1080×1920 @420dpi ≈ 411dp×731dp，locale en-US）、`errors.txt`、`monkey-fuzz.txt`。
- 本地历史截图：`~/Doubao/chats/38460199372331266/r26_shots/...`（R26 旧包，仅作布局参考，不作为 R28 代码证据）。

---

## 2. 发现表（P0 > P1 > P2）

### P0

无。本次审计未发现崩溃、数据丢失、隐私安全或阻断主分支/发布的问题；`errors.txt` 中无 `AndroidRuntime`/`FATAL EXCEPTION` 应用崩溃记录，`monkey-fuzz.txt` 50 步随机压测无 FAIL。

### P1

#### C-01 收起（紧凑）态计时胶囊缺失打开全屏计时器面板的入口，核心查看路径在该状态不可达

- **级别**：P1
- **标题**：滚动收起后，TimerSheet 仅有的入口（胶囊圆点）被条件移除，且胶囊主体未绑定打开动作，全屏计时器面板不可达。
- **证据**：
  - `ui/shell/BottomCluster.kt:319-326`：圆点（更多选项）按钮仅在非紧凑态渲染——
    ```kotlin
    if (!compact) {
        Box(
            Modifier.width(34.dp).height(40.dp)
                .a11y(R.string.timer_dots_desc)
                .clickable(...) { st.openTimer() },
            ...
        ) { Ico.Dots(tint = Tok.ink) }
    }
    ```
  - 全仓 `openTimer()` 仅这一处调用（`grep -rn "openTimer" app/src/main/java` 仅命中 `BottomCluster.kt:323` 与 `core/State.kt` 定义）。
  - 紧凑态胶囊其余控件：圆环内层 = 切换 Focus/休息（`BottomClusterParts.kt:76-90`，`toggleMode`）；播放钮 = 开始/暂停（`BottomCluster.kt:327-332`，`toggleTimer`）；时间文字与标题无 `clickable`。
  - `docs/INTERACTION_GUIDE.md` §2.1-b 明确：「点击胶囊主体区域：上滑打开全屏计时器」。当前实现主体无点击动作。
  - 截图佐证：`/tmp/audit_shots/auto/06-dashboard-scrolled.png`（紧凑态）胶囊行渲染为 `[圆环] 05:00 [播放] [搜索钮]`，无圆点；`zoom-05-nav-pill.png` 同态。
- **影响**：用户在列表向下滚动（胶囊合并收起）后，无法从底栏打开全屏计时器面板查看完整计时/延长时段/阶段进度；该状态下核心计时信息只能看胶囊上的单行时间，属于明确规范违背 + 关键路径可达性缺陷。
- **可落地修复建议**：
  1. 紧凑态保留打开入口：在胶囊主体（时间/标题区）挂 `clickable { st.openTimer() }`，与播放钮、圆环切换动作在触摸分区上互不重叠；或紧凑态也保留一个小尺寸圆点钮。
  2. 给主体点击补语义（如 `timer_more_desc`）与触觉反馈。
- **验证方式**：滚动越过 56dp 阈值进入紧凑态后，uiautomator 层级中存在可点击的计时器面板入口；真机点击主体能打开 `TimerSheet`；TalkBack 可聚焦并读出该入口。

### P2

#### C-02 多处可点击控件触控目标短边 < 48dp（无障碍 / 大触模）

- **级别**：P2
- **标题**：圆钮、行内步进钮、胶囊圆点、滚轮行、工具钮等触控目标普遍小于 Android 推荐 48dp。
- **证据**（视觉尺寸 ≠ 热区；以下均为 `Modifier.size/height` 直接绑定的点击容器）：
  | 组件 | 文件:行号 | 尺寸 |
  |---|---|---|
  | 通用圆形钮 `CircleBtn` | `ui/common/Atoms.kt:123,130` | 默认 `Tok.btnSize`=46dp |
  | Sheet 头部图标钮 `SheetIconBtn` | `ui/common/Atoms.kt:293` | 44dp |
  | 活动页顶栏工具钮 `ToolBtn` | `ui/screens/parts/ActivityScreenHeaderParts.kt:203` | 44×38dp |
  | 仪表板编辑面板步进钮 `CompactStep` | `ui/screens/Dashboard.kt:277` | 36dp |
  | 添加卡片 Sheet 管理钮 `ManageStep` | `ui/screens/parts/ActivityAddCardSheet.kt:167` | 36dp |
  | 设置步进钮 `StepButton` | `ui/screens/parts/SettingsParts.kt:175` | 32dp |
  | 周起始日 chip | `ui/screens/parts/SettingsParts.kt:136` | 高 32dp |
  | 胶囊圆点（更多选项） | `ui/shell/BottomCluster.kt:321` | 34×40dp |
  | 紧凑态播放钮 / 圆环内圆 | `ui/shell/BottomCluster.kt:190,328`；`BottomClusterParts.kt:76-90` | 34dp |
  | 延长时段菜单项行 | `ui/shell/parts/TimerSheetParts.kt:67,104,128` | 行高 44dp |
  | 时间滚轮单行 | `ui/screens/parts/AddActivityParts.kt:197,234` | 行高 40dp |
- **影响**： TalkBack 焦点框偏小、手指误触率高；不影响功能，但属于明确的无障碍规范偏差。
- **可落地修复建议**：视觉尺寸保持不变，用 `Modifier.padding()`/`sizeIn(minWidth=48,minHeight=48)` 扩大点击热区；或在这些通用组件内统一把最小热区提升到 48dp。
- **验证方式**：对各屏 dump 层级 bounds，断言可点击节点短边 ≥48dp；接入无障碍扫描（如 Accessibility Scanner）。

#### C-03 分享大 Sheet 仍走玻璃采样，违背「底部大型 Sheet 一律干净实色面板」规则

- **级别**：P2
- **标题**：分享 Sheet 是约 506dp 高的底部大型面板，底板使用 `GlassSurface` 采样外壳录制层，与 TimerSheet / TaskSheet 已改回的纯白面板规则不一致。
- **证据**：
  - `ui/screens/ActivityExtras.kt:110-115`：分享弹层调用 `SheetScaffold(..., glass = true)`。
  - `ui/screens/ActivityExtras.kt:71-81`：`glass` 分支内 `GlassSurface(role = GlassRole.Bar, tint = Tok.shareSheetTint, base = Color.Transparent)`，底板随采样的活动页内容模糊透出。
  - 对照：`ui/shell/TimerSheet.kt:131`、`ui/screens/TaskSheets.kt:95`、`ui/screens/parts/SettingsParts.kt:70` 大型面板均为 `Tok.card` 实色。
  - 规范：`docs/INTERACTION_GUIDE.md` §1.3「底部大型 Sheet、正文卡片一律使用干净纯白底，禁止 `drawBackdrop` 采样」；`docs/evidence/r24_interaction_guide_audit.md` A2/A3 已将此列为偏差，TimerSheet/TaskSheet 已修，分享 Sheet 为残留项。
- **影响**：复杂/深色背景下磨砂底板可读性与采样成本偏高；深色模式下 `shareSheetTint` 虽有暗令牌配对，但规则一致性被破坏。
- **可落地修复建议**：分享 Sheet 底板改为 `Tok.card` 实色（玻璃仅保留给其上的小圆钮/胶囊等小组件）；如设计稿坚持磨砂，应在规范中显式豁免该 Sheet 并补深色可读性验收。
- **验证方式**：在带密集内容的活动页背景上打开分享 Sheet，截图核对底板为实色；深色模式下文字与底板对比度达标。

#### C-04 计时器阶段圆点未区分「已完成」段（R24 E9 残留）

- **级别**：P2
- **标题**：阶段指示器仅区分当前段（accent）与其余段（灰线），已完成段与未到段同色。
- **证据**：`ui/shell/parts/TimerSheetParts.kt:295-301`（阶段圆点）：当前段 `Tok.goalArc` 实心，其余统一 `Tok.line`；没有读取「该阶段是否已完成」的分支。`docs/evidence/r24_interaction_guide_audit.md` E9 记录同项。
- **影响**：用户无法从圆点判断哪几个阶段已跑完，进度感知不准确。
- **可落地修复建议**：已完成段用 accent 实心或 accent 描边、当前段实心加粗、未到段灰线，三态区分；完成态由 core 阶段序号派生。
- **验证方式**：跑过一个 Focus 段后打开 TimerSheet，截图核对圆点三态；层级语义可读出完成/当前/未到。

#### C-05 自定义延长为 ± 步进，非指南要求的底部滚轮（R24 E1 部分残留）

- **级别**：P2
- **标题**：延长菜单「自定义」入口展开的是 ± 步进卡片，指南要求底部滚轮选择面板（吸附 + 触觉）。
- **证据**：`ui/shell/parts/TimerSheetParts.kt:125-150` 自定义行（± 图标 + 文案）；`CustomExtendCard` 为步进器；`docs/INTERACTION_GUIDE.md` §2.2-d 与 r24 E1 要求「底部滚轮选择面板」。
- **影响**：交互形态与规范不一致；步进可用，但长时长选择效率低于滚轮。
- **可落地修复建议**：评估改为底部滚轮（复用 `AddActivityParts.kt` 的 `TimeWheel` 闭环滚轮 + snap 行为）；或在规范中把自定义延长明确为步进器并记录豁免。
- **验证方式**：真机走延长 → 自定义流程，核对选择控件形态与规范一致；滚轮停止有触觉反馈。

#### C-06 通知/提醒开关未校验通知权限，无被拒后的 rationale 与回跳入口

- **级别**：P2
- **标题**：设置内「提醒」「智能提醒」开关直接持久化偏好，不检查 `POST_NOTIFICATIONS` 是否已授予；权限被拒时开关仍显示开启，但通知不会送达。
- **证据**：
  - `ui/screens/SettingsScreen.kt:144-158`：提醒行 / 智能提醒行 `onClick = { st.setReminders(!st.reminders) }`；`:256-267` `ReminderSwitch` 直接绑定 `st.reminders`，无权限判断。
  - `MainActivity.kt:118-123`：仅冷启动 `requestNotificationPermissionIfNeeded()` 申请一次；无 `areNotificationsEnabled` 回查、无二次 rationale。
  - 唯一系统设置入口是「实时活动」行（`SettingsScreen.kt:154-155` 跳应用通知设置），提醒开关本身不引导。
- **影响**：用户拒绝权限后，开关呈现「已开」假象，提醒静默失效；属于权限引导缺陷（Issue #4 第 8 条部分未闭环）。
- **可落地修复建议**：切换前查 `NotificationManager.areNotificationsEnabled()`；被拒时弹 rationale 并提供「去设置」跳应用通知页；开关态与真实权限一致性展示。
- **验证方式**：模拟器/真机拒绝通知权限后进入设置，核对提醒开关文案/状态与引导；授予后提醒通知可达。

#### C-07 时间滚轮列 TalkBack 语义缺失，读不到当前时/分值

- **级别**：P2
- **标题**：滚轮容器只有一条笼统描述，选中项数字节点未暴露 selected/value 语义，读屏无法播报当前时间。
- **证据**：
  - `ui/screens/parts/AddActivityParts.kt:164-166`：滚轮底板挂 `a11y(R.string.act_add_wheel_desc)`；
  - `:224-248` `WheelColumn` 每项为 `Box.clickable` + 纯 `Text("%02d")`，无 `selected`、无 value 语义；列内也没有 `state.firstVisibleItemIndex` 与选中项的语义关联。
- **影响**：视障用户无法通过读屏知道滚轮当前停在几点几分。
- **可落地修复建议**：选中项加 `semantics { selected = true; contentDescription = "14:30" }`；容器播报「开始时间滚轮，当前 14:30」。
- **验证方式**：开启 TalkBack 展开起止时间滚轮，核对焦点播报当前时/分与选中态。

#### C-08 强调色 Swatch 无障碍标签为 hex 颜色串

- **级别**：P2
- **标题**：强调色选择页色块的读屏标签是 `#RRGGBB` 原始串，无语义色名/选中态。
- **证据**：`ui/screens/ThemeScreens.kt:285-298`：`AccentSwatch` 的 `semantics { contentDescription = hex }`（`:294`）；选中态仅靠描边 + 对勾图标，未进语义。
- **影响**：读屏用户无法区分色块，也听不到「已选中」。
- **可落地修复建议**：标签改为色名（资源串）+ 选中/未选中语义；选中对勾角色 `Role.Checkbox`。
- **验证方式**：TalkBack 遍历色块，播报色名与选中态。

#### C-09 添加活动「工作内容」行不可编辑（占位文本，无输入框），需产品/规范确认

- **级别**：P2（待确认）
- **标题**：「工作内容」卡片的 `+` 只追加空占位行，每行仅渲染灰色提示文本，没有可输入的文本框。
- **证据**：`ui/screens/AddActivity.kt:213-220`：`workRows.forEach { row -> Row { Text(row.ifBlank { hint }, ...) } }`；`:221-228` 加号只 `workRows.add("")`。全仓 `TextField/BasicTextField/OutlinedTextField` 仅出现在 `NewTask.kt`、`TaskDetail.kt`，添加活动页无输入框。
- **影响**：用户无法在添加活动时记录工作内容；若 Issue #1/原型预期可填写，则为功能缺口。当前 `docs/` 未检索到「工作内容」录入的明确规范条目，故定级待确认。
- **可落地修复建议**：产品确认该字段是否需要录入；需要则把占位行换成 `BasicTextField`（绑定 `workRows` 元素），并补 IME 避让；不需要则移除 `+` 与空行占位。
- **验证方式**：添加活动页点击 `+`，核对出现可聚焦可输入的文本框；键盘弹出时表单上移不遮挡。

#### C-10 深色主题下导出分享图的白/浅灰卡片跟随变深，社交分享图预期为浅色

- **级别**：P2
- **标题**：离屏导出沿用当前 App 主题；第 3 页（白卡进度环）/第 4 页（浅灰月报卡）在深色模式导出时底色变深，与社交分享图预期的浅色版式不符。
- **证据**：
  - `ui/screens/parts/ShareImageRenderer.kt:57-64`：离屏 `FocusTheme(palette, mode, systemDark)` 透传当前主题模式；
  - `ui/screens/parts/ActivityExtrasParts.kt:279`（`ShareWhiteCard` 底 `Tok.card`）、`:295`（`ShareLightCard` 底 `Tok.bg`）、`:231`（子卡 `Tok.card`）均随主题解析；深色令牌下 `card/bg` 为暗色。
- **影响**：深色模式下导出的分享图偏暗，第 3/4 页白卡质感丢失；不同主题导出图观感不一致。
- **可落地修复建议**：导出位图固定使用浅色令牌（显式构造浅色 `FocusTheme`/令牌快照），不随系统/主题模式翻转；或在规范中明确分享图允许深色。
- **验证方式**：App 切深色后分别导出四页，核对 p3/p4 位图为浅色底；明暗两主题导出图色调一致。

#### C-11 离屏导出依赖固定 420ms 延迟抓帧，无首帧完成回调兜底

- **级别**：P2
- **标题**：分享位图在 `postDelayed(420L)` 后直接 `measure/layout/draw`，未监听 Compose 首帧完成；低端机/卡顿场景首帧未就绪可能抓到空白或半截图。
- **证据**：`ui/screens/parts/ShareImageRenderer.kt:95-105`：固定 `420L` 延迟后 `captureNow()`；`:79-87` 同步 `measure`/`layout`/`draw(Canvas)`。代码注释已注明「固定延迟保证首帧已绘制」，但无 `OnPreDrawListener` 或 composition 就绪回调。
- **影响**：设备较慢时导出图不完整；用户侧仅看到 `share_failed` 提示或拿到残缺图。
- **可落地修复建议**：改为监听离屏 View 首帧 `OnPreDraw`/`recomposition` 就绪后再抓帧（保留超时兜底）；抓帧失败时返回 null 并走现有失败提示。
- **验证方式**：低端机/压低渲染优先级连导四页，核对位图完整；测试覆盖就绪回调路径。

#### C-12 多处遮罩色硬编码在 ui 层，未收口令牌，深浅色未区分

- **级别**：P2
- **标题**：气泡/Sheet/面板遮罩使用固定 hex 常量，未进 `Tokens.kt`；浅色与深色共用同一组遮罩 alpha。
- **证据**：
  - `ui/common/Atoms.kt:51-57`：`ScrimDark`、`BubbleScrim=0x29121418`、`SheetShadow`、`NavInactive=0xFF6B7280`；
  - `ui/screens/TaskDetail.kt:214`：`NewTaskScrim=Color(0x66121418)`；
  - `ui/screens/TaskSheets.kt:63`：`SheetScrim=Color(0xFF121418)`，`:77` 以 `alpha = 0.16f` 挂到 `BottomSheetHost`；
  - `ui/screens/SettingsScreen.kt:191`：`SettingsSheetScrim=Color(0x33121418)`。
  - 其余 Sheet 走 `BottomSheetHost` 默认 scrim（`Interactions.kt`），同样未按主题区分。
- **影响**：可维护性偏差；深色下深灰遮罩压暗力度不足/偏色，无法按主题调参。
- **可落地修复建议**：遮罩色与 alpha 收口到令牌（浅/深各一组），删除 ui 层私有 hex 常量。
- **验证方式**：grep 复核 ui 层无私有遮罩 hex；深浅色截图遮罩力度一致。

#### C-13 外观页「计时器外观」行是无行为死入口

- **级别**：P2
- **标题**：外观与显示页「计时器外观 / 经典」行点击不响应（`onClick = {}`），却展示可点行样式与右侧 chevron。
- **证据**：`ui/screens/ThemeScreens.kt:155-164`：`AppearanceRow(..., onClick = { })`；右侧 trailing 为「经典」文案 + `Chevron()`。
- **影响**：用户点击无反馈，疑似未实现的功能入口；误导交互。
- **可落地修复建议**：未实现前隐藏该行，或置灰并标注「即将上线」；后续接入计时外观选择后再补点击行为与语义。
- **验证方式**：点击该行无跳转/无展开时，界面不呈现可点样式；真机走查外观页各行行为。

#### C-14 CI 视觉 / 真机适配断言覆盖缺口：深色主屏、任务列表、活动页、分享四页、添加活动、计时器面板、设置主页、年度概览均未成功截图；无窄屏/大字体/横竖屏/对比度门禁

- **级别**：P2（覆盖缺口；断言失败根因由 D 维度负责，本条只记录视觉/交互侧覆盖不到的关键界面）
- **标题**：本轮 emulator-shots 两档（auto/static）导航步骤大面积失败，目标屏截图与重复帧无法核对；CI 也未覆盖 320–360dp 窄屏、fontScale 1.3–2.0、横竖屏/配置变化、深色主屏与文字对比度。
- **证据**：
  - `FATAL.txt`（auto/static 一致）：`tasks / tasks-today/due/all/done/deleted` 文案未命中、`tasks-fab` 未出现；`activity-top / dashboard-top / activity-mid / activity-topbar / activity-bottom` 未命中；`share-quote / share` 分享 Sheet 未打开；`add-default / add-wheel-start / add-wheel-end / add-discard` 未命中；`timer-sheet` 圆点点击后未进入面板；`settings-top/scrolled/bottom` 未命中；`year-overview` 未命中。
  - `manifest.tsv`：多组同 md5 重复帧（07=08、16=17=18、25=26=27 等），`hit=0`；实际落盘截图如 `13-activity-top.png`、`28-year-overview.png` 内容均为外观页（导航停留在 Appearance），非目标屏。
  - `device.txt`：1080×1920 @420dpi（≈411dp×731dp），locale en-US；无 320/360dp 宽度档位、无字体缩放档位、无横屏档位。
  - `tools/color_gate.py` 注册表仅浅色设计基准（`#F7F7FA` 等），无深色对比度门禁；单测（`app/src/test`）为 core 逻辑与 metrics 断言，无渲染色值/布局溢出断言。
  - 代码侧未发现 `fontScale` 限制或宽窄屏分支；`AndroidManifest.xml:24` `configChanges="orientation|screenSize|uiMode"` 交给 Activity 自行处理，Comp 布局以滚动 + weight 为主，但横屏/大字体下的截断与重叠未经真机或 CI 验证。
- **影响**：以下关键界面在 R28 代码下没有任何截图/层级断言佐证视觉与交互正确：任务列表五态 + FAB、活动页（概要/本周/时段/专注时间/时间线）、分享 Sheet 四页、添加活动（类型菜单/双滚轮/脏态放弃胶囊）、TimerSheet（圆环/延长菜单/阶段点）、设置主页、年度概览；深色模式仅外观页被截图，其余主屏深色渲染未核实。
- **可落地修复建议**：
  1. 先修复导航/截图脚本（D 维度），使上述目标屏拿到唯一帧与层级 dump；
  2. 补窄屏（320/360dp）、fontScale 1.3/2.0、横屏、深色主屏的截图档位；
  3. 增加文字-底色对比度静态/截图门禁；
  4. 对固定高度行（滚轮 40dp、延长行 44dp、chip 32dp）做大字体下不截断的专项验证。
- **验证方式**：重跑 emulator-shots 后 `manifest.tsv` 各目标屏 `hit=1` 且无重复 md5；新增档位截图入库；对比度门禁无 FAIL。

---

## 3. 已核实无问题清单（带证据）

| # | 结论 | 证据（文件:行号 / 截图 / 日志） |
|---|---|---|
| N-01 | 真·边到边已启用，系统栏不隐藏 | `MainActivity.kt:64-67` `enableEdgeToEdge(...)`；`AppShell.kt:163` 根 `Box.fillMaxSize().background(Tok.bg)` |
| N-02 | 状态栏 / 导航栏图标明暗随主题切换 | `MainActivity.kt:94-101`：dark 用 `SystemBarStyle.dark`、light 用 `light`；截图 `/tmp/audit_shots/auto/23-timer-sheet.png`（深色外观页）状态栏图标为白色 |
| N-03 | 边缘手势条 24dp 避让，底栏不压系统返回手势 | `AppShell.kt:338-342`：底部 `start=24.dp` 边缘条 |
| N-04 | IME / 导航栏底部 inset 统一收口，无硬编码键盘高度 | `ui/common/Insets.kt:20-29` `imeBottomInset()` 取 `max(ime, navigationBars)`；搜索屏 `SearchScreen.kt:76` `imeOrNavBottomPadding()`；任务详情两态 `TaskDetail.kt:142,199` `imePadding()`；Manifest `adjustResize`（`AndroidManifest.xml:23`） |
| N-05 | R28 新增 6 令牌在 Tokens 定义并被各屏消费，单测成对/亮度断言存在（`core/Tokens.kt:147-152`） | `core/Tokens.kt:147-152`（亮/暗成对解析见 :274-276）；消费点：`ActivityAddCardSheet.kt:85`（previewTagBg）、`ActivityParts.kt:156`（weekPillPast）、`ActivityExtras.kt:79`（shareSheetTint）、`TaskSheets.kt:104`（sheetHandle）、`ActivityExtraCards.kt:213`（actCompareTrack）、`ActivityAddCardSheet.kt:61`（addSheetBg）；`app/src/test/java/com/focus/app/core/R28ThemeTest.kt:27-32,75-81` |
| N-06 | ui 层无残留旧浅色硬编码 hex（旧值仅存于令牌定义） | grep `F3F4F6 / FFE7D1 / D9FFFFFF / F4F8FF / DDE1E7 / DDE3EA` 仅命中 `Tokens.kt`；`Color.White` 残留均在 accent/渐变/蓝底白字等固定语义表面上 |
| N-07 | TimerSheet / TaskSheet / 设置 Sheet 大型面板为实色 Tok.card，不再玻璃采样 | `TimerSheet.kt:131`、`TaskSheets.kt:95`、`SettingsParts.kt:70`；无 `GlassSurface` 包裹面板底板 |
| N-08 | 玻璃角色/参数统一收口；R24 B1 的 `Shadow.Default`/`InnerShadow.Default` 已去除 | `ui/common/Glass.kt` 统一 `GlassRole/GlassState` 与 alpha；`Atoms.kt` 各阴影显式中性 hair shadow，无默认态色 |
| N-09 | 非模态浮层（排序菜单）无 scrim、透明触点层仅拦截点外关闭 | `ui/common/NonModalOverlay.kt`；`TaskListScreens.kt:218-238` `SortMenuOverlay` 走 `NonModalOverlay` |
| N-10 | 吸顶栏与页内大标题按同一 56dp 阈值互斥，阈值翻转才重组 | `ui/shell/TopBars.kt:56-62,171-184` `derivedStateOf { scroll.value > thresholdPx }` |
| N-11 | 活动页 Header 固定前景，日期条不折叠，底部 12dp 渐变羽化让卡片穿过 | `ui/screens/parts/ActivityScreenHeaderParts.kt:62-99`；`WeekStrip` 在 HeaderBand 内（`:94`） |
| N-12 | 关键数字均使用等宽数字（tabular figures） | `tnumStyle` 覆盖 15 个 ui 文件（仪表板/活动/任务/添加活动/概览/分享卡/滚轮/胶囊等）；胶囊时间 `BottomClusterParts.kt:65` |
| N-13 | 主要交互有触觉反馈：Tab 切换、播放暂停、分段、滚轮、日期选择、色块、行点击、FAB | `BottomClusterParts.kt:232`、`TimerSheet.kt:205`、`BottomCluster.kt:328`、`TaskSheets.kt:189,233`、`AddActivityParts.kt:219`、`SettingsParts.kt:139,210`、`TaskListScreens.kt:296`、`Atoms.kt:363`、`ActivityParts.kt:176`、`ThemeScreens.kt:292` |
| N-14 | 分享四页规格/索引区分；导出落库走 IO、clipData、API29 门控、位图回收、activity 销毁兜底 | `ActivityExtrasParts.kt:71-106`；`ActivityExtrasShareParts.kt:202-205`（IO）、`:217,226`（recycle）、`:277-279`（clipData）、`:335-338`（API29 门控）、`:209-211`（finishing/destroyed 跳过）；`R28ShareExportLogicTest.kt` 覆盖命名/LIKE/保留 12 张/非分享图不计配额/API29 门控/四页索引 |
| N-15 | 分享卡圆环 1:1 防椭圆（尺寸约束写在 padding 外层） | `ActivityExtrasParts.kt:148-157` 显式 `size(RING_*)` 三层等圆；仪表板圆环同规则 `Dashboard.kt:326-340` |
| N-16 | 配置变化（横竖屏/尺寸/深色）不重建 Activity，状态由 ViewModel 持有 | `AndroidManifest.xml:24` `configChanges="orientation|screenSize|uiMode"`；`MainActivity.kt:70` 状态容器由 VM 发布 |
| N-17 | 深色外观页渲染正确，无残留白底/白字错配 | 截图 `/tmp/audit_shots/auto/23-timer-sheet.png`（深色）、`28-year-overview.png`（深色滚动）：深底、浅字、预览卡明暗双保留；`ThemeScreens.kt:68,202-210` 走 `Tok.bg/Tokens` 与 `ThemeTokens` |
| N-18 | 空态有图标 + 文案；年度概览空记录有文案 | `TaskListScreens.kt:326-333`；`ActivityExtrasOverviewParts.kt:159-164` |
| N-19 | 分享卡导出位图几何无裁剪：density=1080/296，274dp 高映射 ≈1000px，与 `SHARE_BITMAP_H=1000` 吻合 | `ShareImageRenderer.kt:23-24,49,58-59`；`ShareMetrics.CARD_WIDTH_DP=296 / CARD_HEIGHT_DP=274`（`core/DesignTokens.kt:39-40`） |
| N-20 | 应用崩溃/猴子压测本轮未发现应用侧异常 | `errors.txt` 无 `AndroidRuntime`/`FATAL EXCEPTION`；`monkey-fuzz.txt` 50 步「无 FAIL」 |

---

## 4. 本维度 P0 / P1 统计

- **P0：0 条**
- **P1：1 条**（C-01 紧凑态 TimerSheet 入口缺失）
- **P2：13 条**（C-02 ~ C-14，其中 C-09 为待产品确认项）

### 最重要的 3 条结论

1. **C-01（P1）**：底栏胶囊滚动收起后，全屏计时器面板唯一入口被条件移除且主体未绑打开动作，该状态下 TimerSheet 不可达；需在紧凑态补回入口并绑定主体点击。
2. **C-14（P2，覆盖缺口）**：本轮 CI 两档截图导航大面积失败，任务列表五态、活动页、分享四页、添加活动、TimerSheet、设置主页、年度概览均无成功帧佐证；且 CI 未覆盖深色主屏、320/360dp 窄屏、fontScale 1.3–2.0、横屏与对比度，R28 视觉/交互正确性缺乏有效测试兜底。
3. **C-03 / C-06（P2，规范一致性）**：分享大 Sheet 仍走玻璃采样（与大型面板实色规则不一致）；通知提醒开关不校验 `POST_NOTIFICATIONS` 权限、无被拒引导，存在「开关已开但提醒不发」的假象。

# R27 / v1.7 验收记录（PARTIAL：构建/模拟器出图进行中）

> 状态说明：提交 `3078bcb` CI build run `49980735202` = SUCCESS（编译+单测通过）；`mode=r27` 模拟器 shots 已 dispatch 待结果；未拍图项一律不写 DONE。完整总表见 `docs/evidence/r27_plan.md`。

## 1. 架构：单一数据源 + 单向数据流

```
UI Screens / Sheets / Overlays
        │  (仅临时 UI 输入态：草稿输入、展开态、拖拽位移)
        ▼ 调用 action / reducer
AppState  (全局唯一门面；唯一内存业务状态源)
  ├─ SettingsRepository  ← Store 写穿（语言/主题/12色/时段/卡片配置/引言索引…）
  ├─ TaskRepository      ← Store 写穿（任务 due/completed/deleted/segments/minutes + 回收站）
  ├─ ActivityRepository  ← Store 写穿（Focus/短休/长休/阅读真实记录）
  └─ TimerController     ← Store 写穿（当前任务/阶段/剩余/运行态）
        │
        ▼ 纯函数
Repo / AppSelectors / ActivityCardEdit / TasksFab / QuoteRotation / TimelineLayout
        │
        ▼
各页面只读派生结果（任务计数/列表、活动摘要、仪表板、分享、设置统计同一口径）
```

### 本轮整理清单
- 新增 `core/AppSelectors.kt`：`TaskOverviewCounts`（今日/即将到期/全部/已完成/已删除计数）与 `ActivityDigest`（今日 Summary、今日/本周/本月 Stats、本周柱图、本周分钟柱图、今日时间线）统一纯函数 selector；活动页各卡、仪表板、分享导出的统计口径全部来自 `Repo.rangeStats/summarize/alignedWeekBars/timelineToday` 同一实现。
- `Repo.count` 改为复用 `Repo.filter` 的结果（列表与计数同源，不再各写一套过滤条件）。
- 新增 `core/TasksFab.kt`：FAB 行为纯状态机——任务总览=花朵展开；今日子页→新建且默认到期日 today；即将到期→tomorrow；全部/已完成/已删除→none；由 `Route.Detail(dueSeed)` 参数注入，不写死。
- 任务默认到期日、分配时段、持续时长（Focus 分钟）在保存时一次写回任务模型；短暂/长休息分钟写入 Settings（持久化），自定义时长 Sheet 初始值读设置而非写死 5/20。
- 活动卡片配置（顺序/比较指标）、`actOrder` 过滤未知 key、活动编辑状态机 `ActivityCardEdit`、分享卡统一 `ShareCardSpec`、非模态 `NonModalOverlay`、子 Sheet 统一 `TaskSheet` 头/`WheelPicker`/`DraftField`/FAB 展开均为唯一实现。
- 存储：JSON 持久化 + `FileStore` 单线程写队列，损坏/缺字段回退安全默认；重启后从同一 Store 读回一致。

### 单测（纯函数 / 跨页联动）
- `R27CrossPageLinkageTest`：任务创建/完成/删除/恢复 → 总览计数与列表同步；真实 Focus 记录 → 今日/本周/本月摘要、时间线、重启后一致；语言/主题/时段/卡片配置跨重启持久化；空数据输出真实 0。
- `R27TasksFabTest`：overview 展开、今日 today、到期 tomorrow、全部/完成/已删除 none、seed 换算；保存后 due/segments/minutes 重启仍在。
- `R27ActivityCardEditFlowTest` / `R27ActivityCardPersistenceTest` / `R27ShareCardSpecTest`：活动编辑状态机、卡片持久化、分享卡规格。

### 仍存差异（如实）
- 部分 UI 文本/空态布局与 1170×2532 设计稿仍有像素级差异，以 CI 出图逐张对照为准。
- 活动页/仪表板局部展示仍保留少量页面级格式化工具（如日期短标签、周行标签），数据来源已统一，纯格式化不另存状态。

## 2. 本轮用户追加要求对应

| 项 | 实现 | 状态 |
|---|---|---|
| 任务总览 2×2 彩卡/已删除/FAB | `TasksOverview.kt` | 代码已有，待 CI 出图复核 |
| 子页空态/排序 | `TaskListScreens.kt` 空态灰图标+文案，排序白卡 `NonModalOverlay` | 代码已有，待 CI 出图复核 |
| 花朵 FAB（仅总览） | 点 FAB 展开三白圆（今日/即将到期/全部），点外/返回收起 | 已改，待 CI 出图 |
| 子页 FAB 直接新建 | `TasksFab.tap`：今日→today、即将到期→tomorrow、全部→none | 已改+单测 |
| 新任务 Sheet | `TaskDetail` 新建态：全高底部弹层顶部 40dp 圆角、左白圆 ×、居中粗体「新任务」、右蓝实心 ✓、标题/附注输入框、到期日胶囊、右对齐分配/持续时间胶囊、任务活动白卡真实数据 | 已改，待 CI 出图 |
| 设定到期日 Sheet | `DueSheet`：handle + 左取消 + 居中标题 + 右红垃圾桶（清除到期日）+ 蓝 ✓；今日浅蓝圈/选中黑底白字；点选后确认写回 | 已改，待 CI 出图 |
| 分配 Sheet | `AllocSheet`：分段「时段/时间」+ 有界滚轮写入任务 segments | 代码已有，待 CI 出图 |
| 自定义持续时间 Sheet | `DurSheet`：说明两段 + Focus 白卡 + 短暂/长时间休息白圆角行、滚轮有界、确认写回任务并持久化短/长休息设置 | 已改，待 CI 出图 |
| 搜索页 IME | `Insets.kt imeBottomInset`、`SearchScreen` imeOrNavBottomPadding、`BottomSheetHost` imePadding、Manifest adjustResize + enableEdgeToEdge | 已改，待 CI 出图 `search-keyboard-open` |
| 活动页编辑流程 | `ActivityCardEdit` + `ActivityAddCardSheet` + `EditableActCard` 抖动/删除/拖拽 | 已改，待 CI 出图 |
| 分享 4 页 + 按页导出 | `ActivityShareSheet`/`ShareCardSpec`/`exportShareCardBitmap` | 已改，待 CI 出图 |
| 版本 | versionCode 8 / versionName 1.7 | 已改 |

## 3. CI 出图清单（待 shots 完成后补结果）

期望产物目录 `r27_shots/`：
`tasks-overview`、`tasks-fab-expanded`、`task-new-today`、`task-new-due`、`task-new-all`、`task-due-sheet`、`task-alloc-sheet`、`task-dur-sheet`、`task-sort-menu`、`tasks-empty-today/due/all`、`search-keyboard-open`、`activity-*`、`share-1..4`、`share-export-p1..4.png`、`r27-quote-1..3` 等。

## 4. 模拟器端到端联动脚本

`tools/shots.sh run_r27_only`：任务总览→花朵 FAB→今日子页→排序→新任务 Sheet（today）→到期日/分配/持续时间子 Sheet→即将到期新建（tomorrow）→全部新建（none）→活动页编辑/添加卡片/拖拽→分享 4 页与导出→搜索键盘弹出；CI 完成后的实际结果与差异截图在验收时补齐。

## 5. APK

`FocusApp-debug-r27.apk`：待 CI build green → 下载 artifact → 记录大小/md5/versionCode 8/versionName 1.7。

## 6. 逐项核对清单（最终汇总口径；未验证一律 PARTIAL）

| # | 反馈项 | 设计稿依据 | 实现/文件 | 验证 | 结论 |
|---|---|---|---|---|---|
|1|仪表板比例|R27 仪表板设计稿1/2|Dashboard.kt + DesignDimens|既有 shots `dashboard-*`|已在代码，本轮未重拍→PARTIAL|
|2|英文引言100句冷启轮播|引言设计|QuotesEn.kt/QuoteRotation.kt + 单测|既有 shots `r27-quote-1..3`|代码+单测，CI 待跑|
|3|时间线自适应（空/1小时窗）|时间线设计稿|TimelineLayout.kt + Dashboard|shots `dashboard-timeline-empty`|代码，CI 待跑|
|4|底栏白玻璃+水光+下移|底栏设计稿|BottomCluster*.kt|shots `r27-tab-*`|既有代码，CI 待跑|
|5|头像左上统一|三主 Tab 稿|TopBars/ActivityHeaderBand|`_r27_avatar_bounds` 断言|代码，CI 待跑|
|6|任务总览 2×2 彩卡/已删除|稿1|TasksOverview.kt|shots `tasks-overview` + `_r27_tasks_check`|代码，CI 待跑|
|7|任务子页空态/排序下拉不压暗|稿2/3|TaskListScreens.kt + NonModalOverlay|shots `task-sort-menu`|代码，CI 待跑|
|8|花朵 FAB：仅总览点击展开|稿4|TaskFabCluster + TasksFab|单测 `R27TasksFabTest`|已改+单测，CI 待跑|
|9|子页 FAB 直接新建+默认到期日三态|最新澄清|TasksFab.tap/seedDue、Route.Detail(dueSeed)|单测 + shots `task-new-today/due/all`|已改，CI 待跑|
|10|新任务全高 Sheet（居中标题/×/✓/输入框/胶囊/真实活动卡）|稿5+更正|TaskDetail 新建态复用 DraftField/DraftActivityCard|shots `task-new-today`|已改，CI 待跑|
|11|设定到期日 Sheet（红垃圾桶+蓝✓/今日浅蓝/选中黑）|稿6|DueSheet + TaskSheet 统一头|shots `task-due-sheet`|已改，CI 待跑|
|12|分配 Sheet（分段+滚轮有界）|稿7|AllocSheet|shots `task-alloc-sheet`|代码，CI 待跑|
|13|自定义持续时间（持久化 Focus/短休/长休）|稿8|DurSheet→任务 minutes + Settings 短/长休息|shots `task-dur-sheet`；单测 `R27CrossPageLinkageTest`|已改，CI 待跑|
|14|活动圆环缩版/日期条横滑/标题映射/年度总览|活动设计稿|ActivityParts/WeekStrip/ActivityDateTitle/Overview|shots `activity-*`|既有代码，CI 待跑|
|15|添加卡片二级 Sheet+编辑态抖动/删除/拖拽/比较开关|最终流程稿|ActivityCardEdit/ActivityAddCardSheet/EditableActCard|单测 `R27ActivityCard*` + shots `activity-card-*`|既有代码，CI 待跑|
|16|底部共享/编辑活动两枚大胶囊（有数据才显示）|最新更正稿|ActivityFooterActions（空数据不渲染）|shots `_r27_activity_check` 断言 bottom-share/edit|已改，CI 待跑|
|17|...→原位「编辑活动」胶囊不压暗；点它进编辑态+Sheet|最终流程稿|ActivityTopBar+NonModalOverlay|shots `activity-edit-entry`|既有代码，CI 待跑|
|18|搜索独立页：最近编辑/完成圆/到期胶囊/chevron/底行三段/IME|搜索稿1/2+空态|SearchScreen.kt（共用路由入口）|shots `search-recent`、`search-keyboard-open`|已改，CI 待跑|
|19|搜索数据实时联动/单一数据源|最新要求|st.tasks 直接派生，无副本|`R27CrossPageLinkageTest`|已改+单测|
|20|分享 Sheet 四页磨砂+外露边+当前页导出|分享4稿|ActivityShareSheet/ShareCardSpec/exportShareCardBitmap|shots `share-1..4`、`share-export-p1..4`|既有代码，CI 待跑|
|21|全局颜色跟随主题：强调色统一取自 palette|最新主题要求|Atoms FocusFab/PrimaryButton、Share 按钮、活动 glow、比较框、搜索到期胶囊改用 `LocalPalette.current.accent/onAccent`；新增 `tools/theme_lint.py`|`theme_lint` PASS；两主题同屏图未拍→PARTIAL|已改，CI 待跑|
|22|单一 AppStore+selector+共享组件|架构硬要求|`AppSelectors.kt`（TaskOverviewCounts/ActivityDigest）、`Repo.count` 复用 filter、`TasksFab.kt`；已有 AppState+4 仓库、NonModalOverlay、TaskSheet、WheelPicker、DraftField、ShareCardSpec|`R27CrossPageLinkageTest` 等|部分完成，详见第1节|
|23|端到端联动模拟器脚本+截图|最新要求|`tools/shots.sh run_r27_only` 扩展任务/搜索流程|未在 CI 跑通→PARTIAL|未验证|
|24|APK vc8/vn1.7 与 md5|最终|待 CI build green 后下载|未完成→PARTIAL|未验证|

### 全局颜色审计（`tools/theme_lint.py`）
- 禁止：UI 层 `Color.Blue`、`Tok.fabBlue`、`0xFF55A5F8`；`Color(0x...)` 仅允许语义/中性 token 白名单（BrandRed、SheetHandleColor、SheetScrim、NewTaskScrim、ActCompareTrack、AddSheetBg、PreviewTagBg/Fg、NavInactiveTint、HairShadow、ScrimDark、BubbleScrim、SheetShadow、NavInactive、ShareSheetTint、WeekPillPast）。
- 结果：`PASS theme audit: no hardcoded theme accent in UI layer`。
- 仍存：任务总览四张分类彩卡（黄/紫/橙/灰）与预览橙标签按设计稿属语义分类色，保留在 Tok/文件顶私有 token，不随主题强调色变化（文档明示，不冒充已完成）。

### 组件删除/归一清单
- 删除旧活动页内联编辑面板、旧底部重复 `BottomPills/PillBtn`（本轮按最新口径以 `ActivityFooterActions` 两胶囊替代，仍唯一实现）。
- 删除 `ShareImageRenderer.kt` 旧 Canvas 绘制（改为离屏 Compose 导出，与上屏同 `ShareCardSpec`）。
- 删除 `ActivityExtraCards.kt` 重复 `ActivityFocusTimeCard/TimeColumn` 副本。
- 统一：`TaskSheet` 头（左取消/居中标题/右红垃圾桶+蓝✓）、`WheelPicker`、`DraftField`、`TaskFabCluster`(经 `TasksFab`)、`NonModalOverlay`、`SearchScreen` 单一入口、`AppSelectors` 统一派生。

### 诚实未完成（PARTIAL）
- 本轮最新 CI 构建结果尚未确认；`mode=r27` emulator-shots 未跑，因此所有出图项、两主题对照图、滑动黄金、APK 打包/md5 均未验证，未写 DONE。

## 7. 设置改为底部二级 Sheet（最新追加，PARTIAL）
- 实现：`SettingsScreen` 外层改为全屏底部 Sheet 视觉（顶部 40dp 圆角 + handle + 左上白色圆 52dp ×），滚动顶部左对齐大标题「设置」，滚动超过 56dp 标题收进顶栏居中并出现细分隔线；顶部原 AppShell 浮层关闭钮对 Settings 隐藏（避免重复）；底色/文字用 Tok 主题令牌，无写死蓝。
- 已有真实可用项：时段（Focus/短休/长休 + 周起始日 Sheet）、通知提醒开关、活动入口、外观（12 色主题 + 深浅 + 中英）、语言、版本信息；均写 AppState/SettingsRepository 持久化（`R27CrossPageLinkageTest`）。
- 未完成（如实）：设计稿中的「声音、实时活动、智能提醒、隐私、无障碍、关于详情、喜欢 Focus/评价、账户/订阅/iCloud、Moment 推广卡、我们新 App 分组」等行尚未补齐，也**未添加任何假按钮**；现有设置行仍为原精简集合。`settings-scrolled` 已补入 shots.sh，`settings-top`/`settings-scrolled` 待 CI 出图复核。


## 8. 最新追加（两维主题/深色/外观页/设置完整稿，PARTIAL）
- 现有：12 色强调色 + 语言 + 时段设置已持久化；FAB/主按钮/分享按钮/glow/比较框/搜索到期胶囊已改用 `LocalPalette.current.accent`；theme_lint PASS。
- **未实现**：`ThemeMode`(浅/深/自动) × `AccentColor` 两维正交体系、深色全量令牌与 15 张深色稿适配、外观与显示页、三列强调色网格页、防止休眠真实开关、计时器外观行、设置稿中其余行（声音/实时活动/智能提醒/隐私/无障碍/关于/评价/推广）。以上保持 PARTIAL，不虚报。

## 9. 本轮最新验证收口（如实，未虚报）
- 分支/提交：`integrate/r27`，最新代码 `f298ce7`（该提交的 Build 在收口时仍 in_progress，未验证）；上一已验证提交 `6886fa9`。
- 已验证 Build：run `49998745983`（`6886fa9`）SUCCESS，编译 + 单测全绿（含新增 `R27ThemeTest`、修正旧主题索引/仪表板比例断言）。
- emulator-shots：`49999473044`（`6886fa9`）= failure。已修复并通过项：仪表板比例 `_r27_layout_check` PASS（标题/星期/统计三列在计时胶囊上方/底栏）、任务总览 `_r27_tasks_check` PASS、花朵 FAB 展开三项几何 PASS、排序菜单几何/选中✓ PASS、四子页 FAB 同坐标 PASS、头像三 Tab 容差 PASS、活动标题今天/昨天/前天/完整日期 PASS、未来日期点击冻结 PASS、活动编辑入口/添加卡片/抖删除/重排/比较开关 PASS、搜索最近编辑有真实任务 `r27report` PASS。
- 仍未通过（`49999473044` 结果，后续 `f298ce7` 已做对应修复但尚未重跑验证）：活动页底部两胶囊初始视口不可见（已改为滚到底部单独断言）、分享导出 p1 文件仍缺失（已加 `decor.postDelayed(420ms)` + `ActivityShare.IS_PENDING` + 日志诊断，未重跑确认）、分享后返回关闭 Sheet/后续引言断言连带失败（已改逐页重开分享 Sheet + 关闭回活动页）。因此分享导出、滑动黄金、最终 emulator-shots 全绿仍为 **PARTIAL / 未验证**。
- APK：`/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r27.apk`（来自 build `49998745983` / 提交 `6886fa9`）大小 `39,930,213` 字节；md5 `d31b337b6a5c10e72231ee239381eb69`；sha256 `5027767dddd86b85c25371276b4ae3562c9e18317ab7f19287fdc601a92dd9ab`；`aapt2` 验证 package `com.focus.app` versionCode `8` versionName `1.7`。
- 合并 main：未执行（因最终 shots 未全绿，避免把未收口提交合入 main）。
- 新实现：ThemeMode(浅/深/自动)×AccentColor(季节3/默认9含黑白/柔和7=19色)、ThemeTokens 深浅全量、Tok 动态状态换肤、外观与显示页（双预览/自动深色/强调色/App图标/计时器外观/防止休眠 FLAG_KEEP_SCREEN_ON）、强调色三列网格页、设置页 Sheet + 新增真实行（声音/实时活动/智能提醒/隐私/无障碍/关于详情/评价）、新任务 Sheet handle/白圆×/蓝✓、分享导出修复与日志。仍 PARTIAL：散落 dp 未全收口、计时器外观仅展示「经典」无可选二级、深色图片对比虽已出图（appearance-light / appearance-dark-blue / accent-page-blue-dark / accent-page-purple-dark / appearance-purple-dark / dashboard-dark-blue / dashboard-dark-purple）但未逐张人工复核。

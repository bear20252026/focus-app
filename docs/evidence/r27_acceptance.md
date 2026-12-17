# R27 / v1.7 验收记录（PARTIAL：构建/模拟器出图进行中）

> 状态说明：以下代码与单测均已提交至 `integrate/r27`；CI 构建与 `mode=r27` 模拟器 shots 尚未完成最终 green，未拍图项一律不写 DONE。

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

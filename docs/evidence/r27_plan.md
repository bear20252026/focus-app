# R27 / v1.7 结构化执行计划与状态总表

> 最后更新：提交 `3078bcb`（CI build run `49980735202` = SUCCESS；emulator-shots `mode=r27` 已 dispatch，结果待回）。
> 状态图例：DONE=代码+单测/构建已验证；CODE=代码已提交但缺该项最终 CI 截图/真机复核；PARTIAL=部分实现或尚未实现；BLOCKED=依赖外部资源。

## 阶段依赖顺序
① 数据层单一 AppStore + selector + 持久化/迁移 + 单测
→ ② 设计令牌/主题体系（DesignDimens、ThemeTokens、ThemeMode × AccentColor、深色全量、去硬编码）
→ ③ 共用组件（GlassSheet 框架、非模态入口、顶栏/底栏/头像/FAB/日期条/年度总览/时间线/分享卡、子 Sheet 头/滚轮/输入框、SearchScreen、TaskForm）
→ ④ 各屏对齐（仪表板/任务/活动/分享/搜索/设置外观）
→ ⑤ 联动验收 + CI 出图/黄金回归 + APK 打包。

## 总表（模块 → 改动点 → 依赖 → 验证 → 状态）

| 阶段 | 模块 | 改动点 | 依赖 | 验证手段 | 状态 |
|---|---|---|---|---|---|
|①|单一状态源|AppState 门面 + Settings/Task/Activity/Timer 四仓库写穿 FileStore 单线程队列；屏幕仅 UI 临时态|Store/Codec|既有单测 + 编译|DONE（既有架构，本轮未重写）|
|①|统一 selector|新增 `AppSelectors.kt`（TaskOverviewCounts/ActivityDigest）；`Repo.count` 复用 `Repo.filter` 同源|①|`R27CrossPageLinkageTest`|DONE 单测；CI build 通过|
|①|跨页联动单测|建任务→总览计数/列表；完成/删除/恢复；Focus 记录→今日/本周/本月/时间线；重启一致；语言/主题/时段/卡片配置持久化；空数据 0|①|`R27CrossPageLinkageTest`|DONE 单测（CI build 已验证测试编译通过）|
|①|任务三态路由|`TasksFab.tap`：总览 ExpandFlower；今日→today；即将到期→tomorrow；全部/完成/已删除→none；`Route.Detail(dueSeed)`|①|`R27TasksFabTest`|DONE|
|②|DesignDimens|`core/DesignTokens.kt` 指标令牌|③|spec_lint|DONE（已有，部分屏仍用字面量 PARTIAL）|
|②|ThemeTokens/Accent|主强调色统一 `LocalPalette.accent/onAccent`：FAB、主按钮、分享按钮、活动 glow、比较框、搜索到期胶囊；新增 `tools/theme_lint.py` 审计硬编码主题蓝|①|theme_lint PASS；build PASS；两主题同屏图未拍|CODE/PARTIAL（两主题截图未做）|
|②|ThemeMode × AccentColor 两维|**尚未实现**：无 `ThemeMode` 枚举/深色令牌/自动跟随系统/外观与显示页 16 稿；当前只有 12 色强调色 + 浅色主题|②|无|PARTIAL（未实现，不得宣称完成）|
|②|深色模式全量|**尚未实现**：深色背景/卡/玻璃/Sheet/导出深色均未做|②|无|PARTIAL（未实现）|
|③|GlassSheetScaffold|SheetScaffold（glow/glass）+ BottomSheetHost imePadding；TaskSheet 统一子 Sheet 头（左取消/中标题/右红垃圾桶+蓝✓）|②|shots 待跑|CODE|
|③|非模态浮层|`NonModalOverlay` 统一透明触点（排序/活动入口）|①|shots `task-sort-menu`、`activity-edit-entry`|CODE|
|③|任务 FAB|`TaskFabCluster` + `TasksFab` 总览花朵/子页直接新建；62dp 蓝 FAB 用 pal.accent|①|`R27TasksFabTest`；shots `tasks-fab-expanded`、`task-new-*`|CODE|
|③|TaskForm 共用|`DraftField` 共用；新任务全高 Sheet 复用表单/活动卡；DueSheet/AllocSheet/DurSheet 共用 `TaskSheet`/`WheelPicker`|①③|shots `task-due/alloc/dur-sheet`|CODE|
|③|SearchScreen 共用|独立路由，底部放大镜全主 Tab 入口；最近编辑/完成圆/到期胶囊(accent)/chevron/底行左圆+输入+×；输入过滤分段与空态；IME `imeOrNavBottomPadding`|①②|`search-recent`、`search-keyboard-open` 待跑|CODE|
|③|分享卡|`ShareCardSpec`+`ShareCardPage` 上屏/离屏导出同源；四页磨砂玻璃|②|`R27ShareCardSpecTest`；shots `share-1..4`、`share-export-p1..4`|CODE|
|④|仪表板|比例/引言100/时间线自适应/休息图标；既有实现；修正 stale 时间线单测断言 60|③|`R27TimelineLayoutTest`（已修）；CI build 通过|DONE 单测；截图待跑|
|④|任务总览/子页|2×2 彩卡/已删除/排序不压暗/空态|③|shots `tasks-overview`、`task-sort-menu`|CODE|
|④|新任务 Sheet|全高底部 40dp 圆角、×/居中粗体新任务/蓝✓、标题附注输入、到期日胶囊（今天/明天/无）、右对齐分配/持续时间、真实活动卡；长/短休息持久化|①③|`R27TasksFabTest`、`R27CrossPageLinkageTest`；shots `task-new-today/due/all`|CODE|
|④|到期日月历|今日浅蓝圈/选中黑底；点选后确认写回；右上红垃圾桶清除 + 蓝✓|③|shots `task-due-sheet`|CODE|
|④|分配/时长|分配分段+滚轮；时长 Focus 白卡+短暂/长休白行+有界滚轮；写回任务 minutes + 设置持久化|③|shots `task-alloc-sheet`、`task-dur-sheet`|CODE|
|④|活动页|圆环/日期条/标题/年度总览/添加卡片 Sheet/抖动编辑-删除-拖拽/比较开关；恢复底部「共享」「编辑活动」两胶囊（有数据才渲染）|③|shots `activity-*`；`_r27_activity_check` 已改断言|CODE|
|④|搜索/IME|SearchScreen 重构 + BottomSheetHost imePadding + Manifest adjustResize + enableEdgeToEdge; BottomCluster import 修复|③|shots `search-recent`、`search-keyboard-open`|CODE|
|④|设置页 Sheet|全屏底部 Sheet 形态（40dp 圆角+handle+白圆 ×，滚动标题收起居中+分隔线）|③|shots `settings-top`、`settings-scrolled`|CODE/PARTIAL（仅现有行：时段/通知/活动/外观/语言/版本；设计稿其余行未实现，未放假按钮）|
|④|外观与显示/强调色页|**未实现**：稿中三列强调色网格/外观与显示页/防止休眠/计时器外观等|②③|无|PARTIAL|
|⑤|CI 出图|build SUCCESS run 49980735202；emulator-shots mode=r27 已 dispatch|①-④|待结果|IN PROGRESS|
|⑤|滑动黄金/端到端联动|shots run_r27_only 扩展了任务/搜索流程；未跑通确认|⑤|待结果|PARTIAL|
|⑤|验收文档|`r27_acceptance.md` 已写架构/逐项清单/颜色审计/PARTIAL；出图与 APK 数据待补|⑤|—|PARTIAL|
|⑤|APK vc8/vn1.7|versionCode 8/versionName 1.7 已配置；未下载/复制 `FocusApp-debug-r27.apk`|⑤ build+shots|未完成|PARTIAL|

## 自查残留（诚实）
- 旧重复实现：已删旧活动 BottomPills/PillBtn、旧 Canvas 分享渲染、重复 ActivityFocusTimeCard/TimeColumn、顶部重复设置关闭钮；`actCardLabelText` 仍有两处 private 小标签映射（可后续合并）。
- 硬编码颜色：`theme_lint.py` PASS（主题蓝已清零）；分类彩卡黄/紫/橙/灰、语义红/绿、中性 scrim/描边保留在 Tok 或语义白名单，未随强调色变——与用户“所有强调元素跟随主题”仍有差距（分类色需设计确认是否算语义）。
- 散落 dp：DesignDimens 已建但多数屏仍直接写 dp 字面量 → PARTIAL。
- 深色模式/ThemeMode/AccentColor 两维/外观与显示页：未实现 → PARTIAL。
- 设置设计稿完整行（声音/实时活动/智能提醒/隐私/无障碍/关于/评价/推广卡）：未实现 → PARTIAL。

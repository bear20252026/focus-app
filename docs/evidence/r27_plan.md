# R27 / v1.7 结构化执行计划与状态总表

> 最后更新：代码提交 `6886fa9`（Build APK run `49998745983` = SUCCESS，单测全绿；emulator-shots `mode=r27` 以该提交重新触发，结果见 `r27_acceptance.md` 与本文件末尾“最终验证”）。
> 图例：DONE=代码+单测/构建/CI 截图已验证；CODE=代码已提交、CI 证据待回；PARTIAL=仅部分实现或未验证；BLOCKED=外部依赖。

## 阶段与依赖（按顺序推进）
① 数据层单一 AppStore + AppSelectors + 持久化/迁移 + 单测
→ ② ThemeTokens = f(ThemeMode × AccentColor) + DesignDimens + 深色/强调色全量 + theme_lint
→ ③ 共用组件（GlassSheet/非模态浮层/顶栏底栏头像/FAB/TaskSheet 头/滚轮/日期条/时间线/分享卡/搜索）
→ ④ 各屏对齐（仪表板、任务总览与子页、三种新任务默认到期日、新任务/到期日/分配/时长子 Sheet、活动页编辑卡片流程、底部分享/编辑活动、分享 4 页+真实导出、搜索/IME、设置 Sheet、外观与显示、强调色网格）
→ ⑤ 联动单测 + CI 编译/单测 + emulator-shots 逐张复核 + 滑动黄金 + 合并 main + APK vc8/vn1.7。

## 总表（模块 → 改动点 → 依赖 → 验证手段 → 状态）

|阶段|模块|改动点|依赖|验证手段|状态|
|---|---|---|---|---|---|
|①|单一状态源|`AppState` 门面 + Settings/Task/Activity/Timer 仓库写穿 `FileStore` 单线程队列；屏幕仅 UI 临时态|Store/Codec|既有单测 + CI build|DONE|
|①|纯 selector|`core/AppSelectors.kt`：`TaskOverviewCounts`/`ActivityDigest`；`Repo.count` 复用 `Repo.filter` 同源|①|`R27CrossPageLinkageTest`|DONE|
|①|跨页联动单测|建/完成/删除/恢复任务 → 列表+总览计数；Focus 记录 → 今日/本周/本月/时间线；重启一致；空数据 0|①|`R27CrossPageLinkageTest`|DONE|
|①|任务三态路由|`core/TasksFab.kt`：总览→花朵展开；今日→today；即将到期→tomorrow；全部/完成/已删除→none；非任务路由 Ignore；`Route.Detail(dueSeed)`|①|`R27TasksFabTest`|DONE|
|①|主题/外观持久化|`SettingsRepository`：`themeHex`（19 色迁移旧 `theme` 索引）、`themeMode`（LIGHT/DARK/AUTO）、`preventSleep`；`AppState` 转发|①|`R27ThemeTest`、`PersistenceTest`、`InteractionLoopTest`、`R21LocaleSettingsTest`|DONE|
|②|ThemeTokens|`core/Theme.kt`：`ThemeMode`、`AccentGroup`(季节3/默认9含黑白/柔和7，共19)、`ThemeTokens.light()/dark()`、`resolve(mode, systemDark)` 纯函数；`Tok` 颜色令牌改为 Compose state（`applyTheme`），全部页面/Sheet/Canvas 读 Tok 自动换肤|①|`R27ThemeTest`|DONE（深色全量基于 Tok 动态令牌；个别语义固定色见 PARTIAL 说明）|
|②|深色模式|`FocusTheme(palette, mode, systemDark)`：深浅 ColorScheme + Tok 同步；`MainActivity` 边到边状态栏/导航栏随深浅切换；`FLAG_KEEP_SCREEN_ON` 真实绑定 `preventSleep`|①|`R27ThemeTest`; CI `appearance-dark-blue`/`dashboard-dark-purple`/`accent-page-purple-dark` 等|CODE（待本轮截图复核）|
|②|主题色审计|`tools/theme_lint.py` 禁止 UI 层写死主题蓝；强调色点（FAB/主按钮/分享按钮/glow/比较框/搜索到期胶囊/外观页）走 `LocalPalette.current.accent/onAccent`|②|`theme_lint` PASS|DONE|
|②|DesignDimens|`core/DesignTokens.kt` 已有顶栏/卡片/圆角/环/底栏/FAB/分享/图标令牌；新页面优先引用；仍有屏内 dp 字面量未完全收口|②|`spec_lint` 0 FAIL|PARTIAL（未清零全部散落 dp）|
|③|TaskSheet 统一头|`TaskSheet(onDelete,onConfirm)`：handle + 白圆 × + 居中标题 + 白圆红垃圾桶 + 蓝实心 ✓（均带 semantics）；新建任务全高 Sheet 加 handle/白圆 ×/蓝 ✓|②|CI `task-due/alloc/dur-sheet`、`task-new-today`|CODE（待本轮图）|
|③|非模态浮层|排序菜单/活动「…」入口不压暗、不弹窗|①|`task-sort-menu`、`activity-edit-entry`|CODE（待本轮图）|
|③|任务 FAB 花朵|`TaskFabCluster` 展开偏移用 `LocalDensity` 把 dp 常量转 px 再乘进度（修复 0.0.73 挤压）|②|`_r27_sort_check` 之前 fab 断言已 PASS（上一轮）；本轮回归|CODE|
|③|SearchScreen|独立页：最近编辑、完成圆、到期胶囊（accent）、chevron、底行任务视图/输入/×、IME 上移、无结果空态|①②|`search-recent`、`search-keyboard-open`|CODE|
|③|分享卡|`ShareCardSpec`+`ShareCardPage` 上屏与离屏导出同源；`exportShareCardBitmap` 改用 320ms 延迟抓帧并直接回调（修复 View.post 在 removeView 后丢失）；MediaStore 写入加 IS_PENDING；分享按钮独立 desc「分享并导出/Share image」|②|`R27ShareCardSpecTest`; `share-1..4`、`share-export-p1..4`、PNG 逐页校验|CODE|
|④|仪表板|标题 30sp/引语 108sp 行高压缩留白/星期 24sp/圆环 88dp/时间线自适应；本轮压减引言垂直留白使三列统计值完整位于计时胶囊上方|②③|`R27DashboardMetricsTest`、`R27TimelineLayoutTest`; `_r27_layout_check`|CODE|
|④|任务总览/子页|2×2 彩卡/已删除条/排序下拉白卡不压暗/子页直接新建三态默认到期日|①③|`tasks-overview`、`task-sort-menu`、`task-new-due/all`|CODE|
|④|新任务/子 Sheet|全高 Sheet、标题/附注、到期日标签+胶囊、分配/持续时间右对齐胶囊、真实任务活动卡；到期日底部 Sheet 选中/清除/✓；分配滚轮；自定义时长三段有界滚轮并持久化短/长休|①②③|`task-new-*`、`task-due/alloc/dur-sheet`；`R27CrossPageLinkageTest`|CODE|
|④|活动页|圆环缩版、日期条横滑与未来禁用、标题映射（今天/昨天/前天/完整日期）、年度总览、更多→原位编辑活动胶囊→添加卡片 Sheet→抖动/删除/拖拽、底部「共享」「编辑活动」两胶囊（有数据才显示）|①③|`activity-*`、`_r27_activity_check`|CODE|
|④|设置页 Sheet|全屏底部 Sheet（40dp 圆角+handle+52dp 白圆 ×，滚动标题收顶）；通用：时段/通知和闹钟/活动/外观/语言；新增真实行：声音→系统声音设置、实时活动→应用通知设置、智能提醒、隐私→系统隐私设置、无障碍→系统无障碍、评价→Play/网页、关于详情 Sheet（版本/版本号/本地数据说明）；无后端账户/订阅/iCloud/Moment 推广未放假按钮|①③|`settings-top/scrolled/mid/bottom`|CODE（待本轮图）|
|④|外观与显示页|`Route.Appearance`：返回圆+彩色太阳标题、大卡内浅/深双预览（点选立即切换 ThemeMode）、自动深色开关+说明；外观区强调色/App图标（真实切换 LauncherIcon）/计时器外观；显示区防止休眠真实 FLAG_KEEP_SCREEN_ON|①②|`R27ThemeTest`; `appearance-light`、`appearance-dark-blue`、`appearance-purple-dark`|CODE|
|④|强调色页|`Route.Accent`：季节3/默认9/柔和7 三列网格、选中双描边+对勾、点选立即全局换色并持久化|①②|`accent-page-blue-dark`、`accent-page-purple-dark`|CODE|
|⑤|单测|`R27CrossPageLinkageTest`、`R27TasksFabTest`、`R27ThemeTest`、`R27DashboardMetricsTest`、`R27TimelineLayoutTest`、`R27ShareCardSpecTest`、`R27ActivityCard*`|①-④|CI build run `49998745983` SUCCESS|DONE|
|⑤|emulator-shots|修正脚本定位/断言（排序 checked、活动标题断言、D3 日期、滚动正则、搜索键盘文案、子页回总览、分享 desc/冷启重置今日）；新增外观/强调色/深色截图流程|①-④|本轮 run 进行中|IN PROGRESS|
|⑤|滑动黄金|沿用 shots 既有两条滑动黄金复现|⑤|见最终验收|待本轮结果|
|⑤|合并 main / APK|`integrate/r27` → `main`；下载 build artifact 为 `FocusApp-debug-r27.apk`，校验 vc8/vn1.7/md5/sha256|⑤|待本轮 shots 收口|IN PROGRESS|

## 自查残留（诚实）
- 旧实现/重复：旧分享 Canvas 渲染、旧活动内联面板、重复 `BottomPills` 已删；`ThemeSheet` 旧 12 色底部弹层仍预留但设置已改跳 `Route.Appearance`（未死代码清理，记为小残留）。
- 颜色：theme_lint PASS；任务总览分类黄/紫/橙/灰与语义红绿属设计固定分类色，保留于 Tok（未跟随强调色，属预期语义色）；个别文件内白/黑属玻璃高光/按钮对比色。
- dp 字面量：DesignDimens 已用于关键几何（FAB/分享/顶栏等），新外观页仍有若干 dp 字面量未全部收口 → PARTIAL。
- 计时器外观行：当前仅展示「经典」且行点击无二级选择（避免无后端假切换），如实标 PARTIAL。
- 无后端账户/订阅/iCloud/Moment 推广卡：未实现（按用户要求不放假按钮）。

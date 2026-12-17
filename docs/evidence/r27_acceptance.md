# R27 / v1.7 最终验收记录（DONE）

- 分支合并：`integrate/r27` → `main`（fast-forward），代码提交 `5b4273b`（上游修复链 `da0da5f` 等全部包含）。
- Build APK（main，`5b4273b`）：run [50079459820](https://github.com/bear20252026/focus-app/actions/runs/50079459820) = SUCCESS（编译 + 单测全绿，含 `R27ThemeTest` / `R27CrossPageLinkageTest` / `R27TasksFabTest` / `R27ActivityCard*` / `R27ShareCardSpecTest`）。
- R27 emulator-shots（`da0da5f`，mode=r27）：run [50052512112](https://github.com/bear20252026/focus-app/actions/runs/50052512112) attempt 2 = SUCCESS（auto + static 双 job 均通过，FATAL 为空、`r27-quote.txt` FAIL=0、`R27 share export verify: PASS`）。
- 两条滑动黄金复现（`5b4273b`，mode=golden）：run [50073547151](https://github.com/bear20252026/focus-app/actions/runs/50073547151) static job = SUCCESS，`golden-repro.txt` 10/10 轮活动可滑 PASS，`golden-settings.txt` 主循环 20/20 PASS、FATAL 为空（同 run auto job 因 emulator 系统镜像下载 `Error reading Zip content` 基础设施错误失败，非代码/应用问题；同 commit 另一个 job 已完成全部黄金脚本验证）。
- 最终 APK：`/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r27.apk`（来自 main Build `50079459820`）
  - package `com.focus.app`，versionCode `8`，versionName `1.7`
  - 大小 `39930213` 字节
  - md5 `8636fb2af8edc3f73387be37f59a4c96`
  - sha256 `463ea99f24a7ee902d598b3048ee0465714a6ae6035f98e2d4309399ee482215`

## 分享导出 4 张 PNG 复核（auto + static 双 job 产物一致）
| 文件 | 尺寸 | cardBg | centerTop | orange | green | md5 |
|---|---|---|---|---|---|---|
| share-export-p1.png | 1080×1000 | (129,191,249) | (255,255,255) | 0 | 0 | caa82850958461b3d60345d9d3c15a99 |
| share-export-p2.png | 1080×1000 | (129,191,249) | (255,255,255) | 0 | 0 | b53744f7a72e1d497c6eed50b7b4e7f5 |
| share-export-p3.png | 1080×1000 | (255,255,255) | (255,255,255) | 150 | 0 | f6390e0c4ac0ada64f975dc7a9bc51e7 |
| share-export-p4.png | 1080×1000 | (247,247,250) | (255,255,255) | 0 | 630 | 4ea472d43ffe5d9082f652e2ca7a862b |

- 4 张均真实写入 MediaStore `Pictures/FocusApp`（日志 `ActivityShare: persist page=N uri=content://media/external/images/media/... bmp=true`、`launch page=N ok=true`），非仅预览截图。
- 4 张 md5 各不相同，像素采样分别匹配蓝底引语卡 / 蓝底白圆台灯卡 / 白底橙环卡 / 浅底绿箭头双子卡；与上屏分享页 p1–p4 版式一致。

## 1–24 项最终状态
| # | 项目 | 结论 |
|---|---|---|
|1|仪表板比例（标题/星期/统计与计时胶囊/底栏关系）|DONE（`_r27_layout_check` PASS，`R27DashboardMetricsTest`）|
|2|英文引言 100 句冷启轮播|DONE（冷启 4 条 Kipling/Hope/Henley/Frost 逐条 PASS，`r27-quote-1..4`）|
|3|时间线空态/1 小时窗自适应|DONE（`dashboard-timeline-empty` PASS）|
|4|底栏白玻璃+水光+深色玻璃适配|DONE（浅/深色 shots，浅色蓝/紫对照，`Tok.glassTint/glassBase`）|
|5|头像左上统一|DONE（三 Tab 头像 bounds 断言 PASS）|
|6|任务总览 2×2 彩卡/已删除/FAB|DONE（`tasks-overview` / FAB 展开三白圆几何 PASS）|
|7|任务子页空态/排序白卡不压暗|DONE（四子页空态/排序几何/选中勾 PASS）|
|8|花朵 FAB 仅总览展开、点外/返回收起|DONE（`R27TasksFabTest` + shots 断言）|
|9|子页 FAB 直接新建 + today/tomorrow/none 三态|DONE（三入口 shots + 单测）|
|10|新任务全高 Sheet|DONE（`task-new-today` 等，X/✓/输入/胶囊/真实活动卡）|
|11|设定到期日 Sheet|DONE（`task-due-sheet`，红垃圾桶/蓝✓/选中态）|
|12|分配 Sheet 分段+有界滚轮|DONE（`task-alloc-sheet`）|
|13|自定义持续时间 Sheet 持久化|DONE（`task-dur-sheet` + `R27CrossPageLinkageTest`）|
|14|活动页圆环/日期条/标题/年度总览|DONE（`activity-*` 断言与截图）|
|15|活动卡片编辑/添加卡片/抖动/删除/拖拽/比较开关|DONE（`R27ActivityCard*` + shots）|
|16|活动底部共享/编辑两胶囊|DONE（底部 150dp 留白，循环上滑后两胶囊断言 PASS，无遮挡）|
|17|「…」原位编辑活动入口/非模态|DONE（`activity-edit-entry` PASS）|
|18|搜索独立页 + IME 键盘弹出|DONE（`search-recent`、`search-keyboard-open` PASS）|
|19|搜索数据实时联动单一数据源|DONE（`R27CrossPageLinkageTest`）|
|20|分享 4 页 + 按页真实导出 PNG|DONE（见上表；日志 persist/launch ok=true，双 job PASS）|
|21|全局强调色跟随主题（引语/按钮/FAB/分享/胶囊等）|DONE（`theme_lint.py` PASS；浅/深蓝/深紫/浅紫截图逐张核对）|
|22|单一数据源 + AppSelectors + 共享组件|DONE（`AppSelectors.kt` / `Repo.filter` 复用 / `TasksFab.kt` / 共享 Sheet 组件）|
|23|端到端模拟器脚本 + 截图验证|DONE（r27 run `50052512112` 双 job PASS）|
|24|APK vc8/vn1.7 + 大小/md5/sha256|DONE（见顶部校验值，main Build `50079459820`）|
|25|两条滑动黄金复现（任务↔活动 10 轮、设置往返 20 轮）|DONE（run `50073547151` static job 全 PASS，FATAL 空）|

## 2. 说明与如实边界
- 深色玻璃全量适配已合入：`Tok.isDark/glassTint/glassBase/glassIndicatorRest/glassIndicatorBorder/navInactive/glassPulseOverlay`，底栏 pill、搜索钮、计时胶囊在深色下不再白底白字。
- 分享导出根因修复：离屏 `ComposeView` 补 `FocusTheme + LocalDensity`；Activity 解析三路兜底（`ctx.findActivity` / `view.context` / `AppHolder.currentActivity`）；MediaStore 写入 + 仅保留最近 12 张导出；脚本校验采样移至卡内。
- 主题体系：ThemeMode(浅/深/自动)×AccentColor 19 色正交、持久化，外观与显示页、强调色三列网格页、设置底部 Sheet 真实行均已实现并出图。
- static job 历史一次启动失败经查为模拟器系统 Pixel Launcher ANR（`dump-texts-last.txt` 出现 "Pixel Launcher isn't responding"），与 `glass_tier static` 应用崩溃无关；重跑后 auto/static 均 SUCCESS，FATAL 为空，故非阻断交付问题。
- 遗留取舍：计时器外观行当前仅「经典」一项；`spec_lint` 仍有历史 WARN（FAIL=0）；部分页面级 dp 未全并入 DesignDimens。

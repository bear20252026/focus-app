# 年度概览页 + 分享活动 sheet 四页 · 验收收口报告

- 项目：`FocusApp`（Kotlin + Compose 原生 Android）
- 本轮只改：`app/src/main/java/com/focus/app/ui/screens/ActivityExtras.kt`；字符串增补在 `res/values/strings_act.xml` 与 `res/values-en/strings_act.xml`；证据目录 `docs/evidence/`。
- 未触碰：`core/State.kt`、`ui/shell/AppShell.kt`、构建文件、`shot/` 测试目录、`core/Tokens.kt`、`ui/common/Glyphs.kt`、`ui/common/Icons.kt`、`res/drawable/`。

## 0. 构建与单测结果

| 验收项 | 命令 | 退出码 |
| --- | --- | --- |
| `:app:assembleDebug` | `flock -w 900 /tmp/focusapp-build.lock env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 /home/user/.toolchain/gradle-9.9.3/bin/gradle :app:assembleDebug --no-daemon` | **0**（BUILD SUCCESSFUL） |
| `:app:testDebugUnitTest` | 同上任务名 `:app:testDebugUnitTest --no-daemon` | **0**（BUILD SUCCESSFUL，52 用例，0 failures / 0 errors） |

> 说明：环境实际可用 Gradle 为 9.9.3（wrapper 已指向 9.9.3；AGP 9.5.3 要求 Gradle ≥9.6）。任务提示里的 8.7 命令已不可用，本轮按实际工具链执行。

## A. 年度概览页（设计稿 `attachment_1797222386_0`，1170×2532）

| # | 验收项 | 状态 | 实现说明 / 偏差 |
| --- | --- | --- | --- |
| A1 | 12 个月行（1月…12月），行高/行距照设计稿 | ✅ 已对齐 | `repeat(12)` 渲染 12 张月卡；首卡上间距 18dp，卡间距 12dp；月名取 `act_months` 资源数组（zh 一月…十二月 / en Jan…Dec） |
| A2 | 月份名颜色：有数据蓝色 `accent`，无数据置灰 | ✅ 已对齐 | `has = minutes > 0 || sessions > 0`；蓝用 `LocalPalette.current.accent`，灰用 `Tok.sub`，无自写色值 |
| A3 | 每行右侧「活跃 N 天」 | ✅ 已对齐 | 文案 `act_active_days`；活跃天数由 `monthExtras` 按 records 的 distinct 日期计数 |
| A4 | 两列数值：Focus 时段（次数）、专注时间（分钟） | ✅ 已对齐 | 左列时段数，右列 `durationMin`；展开态才显示两列（与设计稿展开的十二月卡片一致） |
| A5 | 绿色双层向上折线（双层，非单层） | ✅ 已对齐 | `DoubleUpChevron`：两个叠放上折角，颜色 `Tok.up`，Canvas 描边 |
| A6 | 右侧 `›` 箭头 | ✅ 已对齐 | 复用 `Chevron`（`Tok.chev`） |
| A7 | 数据来自 `yearMonths` 真实聚合，不写死；空数据显空态 | ✅ 已对齐 | 分钟数严格取 `st.yearMonths(year)`；全年为 0 时显示空态卡 `act_year_empty`，不填假数据 |
| A8 | 顶部标题、返回钮位置对齐设计稿 | ✅ 已对齐 | 左上 `X` 圆形按钮（`CircleBtn` + `Ico.X`），标题 `act_year_title`（"2026 年"），`h1/w900` |

### A 区数据缺口（未改 State.kt，如实上报）

- `core/State.kt` 的 `yearMonths(year)` 只给 12 个月度**专注分钟**；**月度时段数**与**月度活跃天数**在 core 没有聚合字段。本轮在视图层用 `monthExtras(st, year)` 从 `st.records` 现算（focus 记录、按年月分桶、distinct 日期），未往 State 塞字段。
- 建议后续（阶段 E 拆 State 时）在 `Repo`/`State` 增加 `MonthSummary(minutes, sessions, activeDays)` 月度聚合，把 `monthExtras` 下沉到 core。
- 设计稿仅给出「十二月」一张展开卡；其余 11 行的折叠态视觉细节稿面未提供，折叠态按同卡式收窄处理。

## B. 分享活动 sheet 四页（`_2` 引语 / `_1` 圆环 / `_3` 进度 / `_7` 月报）

> 注：任务提示里 `_1`/`_2` 与实际图面互换——实际 `_2` 是引语卡（圆点 1 选中），`_1` 是圆环台灯卡（圆点 2 选中）。以下按图面对应。

| # | 验收项 | 状态 | 实现说明 / 偏差 |
| --- | --- | --- | --- |
| B1 | 四页 pager，左右相邻页露出 peek | ✅ 已对齐 | `HorizontalPager`（`rememberPagerState(pageCount = {4})`），`contentPadding` 横 8dp + `pageSpacing` 16dp，两侧露出邻页边缘；设计稿卡片宽 375dp、侧露约 7.5dp |
| B2 | 底部 4 圆点，选中态随页切换 | ✅ 已对齐 | 圆点直径 7dp、中心间距 ~15.4dp；选中 `Tok.ink`，未选 `Tok.faint`；绑定 `pagerState.currentPage` |
| B3 | 全宽蓝色「共享」胶囊按钮 | ✅ 已对齐 | 复用 `PillBtn`，`fillMaxWidth()`，高 62dp，`Tok.fabBlue` 底、白字；文案 `act_share_share`（共享 / Share） |
| B3b | 弹层顶部拖拽手柄 | ✅ 已对齐 | SheetScaffold 顶部居中 36×5dp 灰色胶囊（`Tok.muted`），与设计稿 `_1` 头部一致 |
| B4a | 引语卡：衬线斜体引语 + 作者/副标题 | ✅ 基本对齐 | 蓝底渐变卡；副标题 `✨ 今天`（✨ 无对应字形，用 `Ico.Star` 顶替，见偏差说明）；引语 `QuoteFamily` + `FontStyle.Italic`，`Tok.quote` 17.5sp；底部两列统计 |
| B4b | 圆环卡：环 + 中心数字/图标 | ✅ 已对齐 | 三层同心环（`accentRing` 外圈 / 白中环 / 白心），中心 `Ico.Lamp` 蓝色；底部两列当日统计 |
| B4c | 进度卡：大圆环 + 0 状态 | ✅ 已对齐 | 白底卡；Track 环 `accentRing` 描边 14dp，中心 `accent` 数字（当日时段数），下方空态提示 `act_share_hint` |
| B4d | 月报卡：`2026年12月` + 月度统计 | ✅ 已对齐 | 标题 `act_month_report_title`；两条内卡：专注时间（`rangeSummary(MONTH).focusMinutes`）、Focus 时段（`.focus.count`）；绿色圆 + 白上折箭头 |
| B5 | 「共享」真走系统分享：`ACTION_SEND` + 图片 URI（FileProvider/MediaStore），不只 toast | ✅ 已对齐（规格层）；设备分支待补验 | 见 `SHARE_INTENT.md`：MediaStore 导出 PNG → content URI → `EXTRA_STREAM` + `EXTRA_TEXT`；单测断言 action/type/extra 通过；`resolveActivity` + `createChooser` 已接线，需设备/模拟器实跑弹窗 |

### B 区偏差 / 待办

- 引语卡副标题的 ✨ 星形：`Glyphs.kt`/`Icons.kt` 无 sparkle 字形且禁止新增，暂用 `Ico.Star` 顶替；后续可在图标库补 `sparkle`。
- 导出分享图为 Canvas 手绘汇总卡（本栈 Compose 图层快照 API 不可用）；待线 2 CI 出图流水线就绪后替换为当前卡片图层截图。
- 分享文案 `act_share_summary` 仍带读书活动计数（沿用原汇总串）；设计稿卡面只展示 Focus 时段 / 专注时间，文案 extra 不影响卡面。

## C. 验收证据图（`docs/evidence/pairs/`）

| 文件 | 内容 |
| --- | --- |
| `year_full.png` | 年度概览全页：设计稿 vs 旧实现（重构前快照，待 CI 重新出图） |
| `year_card_row.png` | 局部放大：月份行（月名 + 活跃天数 + 箭头） |
| `year_stats_chevron.png` | 局部放大：两列数值 + 绿色双层上折 |
| `share_page1_quote.png` | 分享第 1 页 引语卡 并排 |
| `share_page2_lamp.png` | 分享第 2 页 圆环台灯卡 并排 |
| `share_page3_progress.png` | 分享第 3 页 进度卡 并排 |
| `share_page4_report.png` | 分享第 4 页 月报卡 并排 |
| `dots_1.png` … `dots_4.png` | 圆点特写：第 1/2/3/4 页分别点亮第 1/2/3/4 点（设计稿逐页裁剪放大） |

> 实现侧当前无新渲染图：Paparazzi 目录已被线 2 删除、构建栈升级中，本轮未写新出图测试。并排图右侧沿用 `docs/shots/impl/` 重构前快照并已标注 "pending CI"；新实现截图需等线 2 的 CI 出图流水线就绪后补。

## D. 合规自查

- 颜色全部走 `Tok.*` / `LocalPalette.current`，无自写 hex。
- 布局数值取自 `VISUAL_SPEC.md` 实测表与本轮设计稿复测（卡边距 16dp、卡圆角 26dp、卡高 252dp、圆点 7dp、按钮高 62dp）。
- 未改 `State.kt`；缺字段已在 A 区缺口上报。
- 未碰 `AppShell.kt`、构建文件、`shot/`、`Tokens.kt`、`Glyphs.kt`、`Icons.kt`、`res/drawable/`。

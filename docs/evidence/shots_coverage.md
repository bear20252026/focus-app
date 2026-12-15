# 出图覆盖对照表（fix/shots-env）

> 诚实性说明：本表只记录在 CI 模拟器上**真实跑出并被 Read 打开看过**的结论。
> 「本轮是否拿到」以 artifact 内 `manifest.tsv` 的前台包名 `com.focus.app` + 期望文案命中为准，
> 并对关键帧逐张 Read 亲验；未打开看过的帧不写「拿到」。
> 判定口径：
> - **脚本定位不到**：导航步骤在 dump 里找不到目标 needle（返回 MISS / 前台不符），属脚本侧容错范围。
> - **UI 真不可达**：生产 UI 无入口（源码路由 / 点击接线核对后确认），非坐标或定位问题。
> - 本轮灰罩吃触点的问题由另一个代理在 app 侧修复；脚本侧对此做了容错（返回失联则 `am start` 回主入口重导航）。

## 0. 环境回读（device.txt 实测值，CI 跑后回填）

| 项 | 期望 | 实测回读 | 是否生效 |
|---|---|---|---|
| wm size | 1080x1920 | 待回填 | 待回填 |
| wm density (physical) | — | 待回填 | — |
| wm density (override) | 420 | 待回填 | 待回填 |
| locale (persist.sys.locale) | zh-CN | 待回填 | 待回填 |
| locale (ro.product.locale) | — | 待回填 | — |
| locale_effective | yes / no | 待回填 | 待回填 |

> 说明：density 旧版只读 Physical 行（160），把 Override 420 误报成未生效；本轮改为优先回读
> `Override density`，不达标先 `wm density reset` 再重设一次。locale 若未生效，脚本全部 needle
> 走中英双语兜底（`tap_node2` / `_py_has` 双 token），device.txt 记录 `locale_note`。

## 1. 覆盖清单

### 1.1 引导三屏

| 文件名 | 期望屏 | 期望特征文本（中 / 英任一命中） | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 01-onboarding-color.png | 引导 · 选颜色 | 选择你的颜色 / Choose your color | 待回填 | 待回填 |
| 02-onboarding-icon.png | 引导 · 选图标 | 选择你的应用图标 / Choose your app icon | 待回填 | 待回填 |
| 03-onboarding-done.png | 引导 · 完成态 | 设置完成 / All set | 待回填 | 待回填 |

### 1.2 仪表板（顶态 + 滚动态）

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 04-dashboard.png | 仪表板顶态 | 仪表板 / Dashboard | 待回填 | 待回填 |
| 05-dashboard-scrolled.png | 仪表板滚动态（吸顶紧凑标题浮现） | 仪表板 / Dashboard | 待回填 | 待回填 |

### 1.3 任务总览（四色卡 + 已删除行 + FAB）

| 文件名 | 期望屏 | 期望特征文本 / 结构断言 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 06-tasks.png | 任务总览 | 今日/Today、即将到期/Due soon、全部/All、已完成/Done/Completed、已删除/Deleted；FAB desc=新建任务/New task（计数 ≥1） | 待回填 | 待回填 |

### 1.4 任务五子页

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 07-tasks-today.png | 今日子页 | 今日 / Today | 待回填 | 待回填 |
| 08-tasks-due.png | 即将到期子页 | 即将到期 / Due soon | 待回填 | 待回填 |
| 09-tasks-all.png | 全部子页 | 全部任务 / All tasks | 待回填 | 待回填 |
| 10-tasks-done.png | 已完成子页 | 已完成 / Done | 待回填 | 待回填 |
| 11-tasks-deleted.png | 已删除子页 | 已删除 / Deleted | 待回填 | 待回填 |

### 1.5 活动页（初始 / 滚 300dp / 滚到底合并态）

| 文件名 | 期望屏 | 期望特征文本 / 结构断言 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 12-activity-top.png | 活动初始态 | 每日目标/Daily goal、今天/Today | 待回填 | 待回填 |
| 13-activity-mid.png | 滚 300dp 中途帧 | 概要 / Summary | 待回填 | 待回填 |
| 14-activity-topbar.png | 顶栏单实例断言 | 概要/Summary；头像(设置/Settings)×1、日历/Calendar、分享/Share、添加/Add、更多/More 各×1 | 待回填 | 待回填 |
| 15-activity-bottom.png | 滚到底合并态 | 时间线/Timeline；计时胶囊 HH:MM 必须在（合并态三元素：胶囊时钟 + 左圆钮 + 搜索圆钮，后两者无语义标签，人工看图核） | 待回填 | 待回填 |

### 1.6 分享四页（HorizontalPager）

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 16-share-quote.png | 分享第 1 页 · 引语 | 全新的开始 / A fresh start | 待回填 | 待回填 |
| 17-share-ring.png | 分享第 2 页 · 圆环 | 今天 / Today | 待回填 | 待回填 |
| 18-share-progress.png | 分享第 3 页 · 进度环 | 准备开始今天的专注之旅 / Ready to start today's focus journey | 待回填 | 待回填 |
| 19-share-month.png | 分享第 4 页 · 月报 | 专注时间 / Focus time | 待回填 | 待回填 |

### 1.7 添加活动 7 态

| 文件名 | 期望屏 | 期望特征文本 / 结构断言 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 20-add-default.png | 添加默认态 | 添加 / Add | 待回填 | 待回填 |
| 21-add-kind-menu.png | 类型菜单展开 | Focus 时段 / Focus session | 待回填 | 待回填 |
| 22-add-short.png | 短休选中态 | 休息 / Break | 待回填 | 待回填 |
| 23-add-long.png | 长休选中态 | 长时间休息 / Long break | 待回填 | 待回填 |
| 24-add-wheel-start.png | 开始时间滚轮 | 添加/Add；滚轮结构：两位数字节点 ≥4 | 待回填 | 待回填 |
| 25-add-wheel-end.png | 结束时间滚轮 | 添加/Add；滚轮结构：两位数字节点 ≥4 | 待回填 | 待回填 |
| 26-add-discard.png | 放弃更改确认胶囊 | 放弃更改 / Discard changes | 待回填 | 待回填 |

### 1.8 计时器面板全屏

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 27-timer-sheet.png | 全屏计时面板 | 计时器 / Timer | 待回填 | 待回填 |

### 1.9 设置页（上 / 中 / 下三帧）

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 28-settings-top.png | 设置 · 顶部（推广卡/账户） | 设置 / Settings | 待回填 | 待回填 |
| 29-settings-mid.png | 设置 · 中部（通用组） | 通用/General、时段/Session | 待回填 | 待回填 |
| 30-settings-bottom.png | 设置 · 底部（隐私/关于/评价） | 隐私/Privacy、关于/About | 待回填 | 待回填 |

### 1.10 年度概览

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 31-year-overview.png | 年度概览整页 | 专注时间/Focus time、活跃/Active、本年度还没有专注记录/No focus records this year | 待回填 | 待回填 |

## 2. 诊断 / 放大帧（不计入 10 类屏有效率门槛）

| 文件名 | 用途 |
|---|---|
| zoom-*-nav-pill.png | 底部导航 pill 放大复核 |
| zoom-*-act-topbar.png | 活动页顶栏胶囊放大复核 |
| seq-tab/frame-*.png | Dashboard → 任务 tab 切换帧序列（B_MOTION_SAMPLE=1 时另跑推入/sheet 序列） |

## 3. 本轮 CI 记录（跑后回填）

| 轮次 | run id | sha | matrix | 结论 | 备注 |
|---|---|---|---|---|---|
| 第 1 轮（环境验证） | 待回填 | 待回填 | auto | 待回填 | 主要验 density/locale 回读；灰罩可能仍挡部分子页（app 侧另修，属预期） |
| 第 2 轮（覆盖复核，如有富余） | 待回填 | 待回填 | auto | 待回填 | 待回填 |

## 4. 与源码路由的可达性核对（只读 app/src，未改动）

- **可达**：引导三屏、仪表板、任务总览及五子页、活动页、分享四页 pager、添加活动全屏页（类型行挂 clickable → KIND_MENU）、计时器面板、设置页、年度概览（入口：活动时间线卡「全部 / All」尾钮 → `Route.YearOverview`）。
- **历史不可达记录**：旧轮曾判类型菜单 / 长休 / 短休不可达，依据是类型行未挂 clickable；当前分支 `AddActivity.kt` 类型行已挂 `clickable`，本轮以 dump 实测为准复核。
- 源码位置：`core/Nav.kt`（路由）、`ui/shell/AppShell.kt`（浮层/FAB/簇）、`ui/screens/ActivityExtras.kt`（分享 pager / 年度概览）、`ui/screens/AddActivity.kt`（添加页 7 态）、`ui/shell/TimerSheet.kt`（计时面板）。

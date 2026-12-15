# 出图覆盖对照表（fix/shots-env）

> 诚实性说明：本表只记录在 CI 模拟器上**真实跑出并被 Read 打开看过**的结论。
> 「本轮是否拿到」以 artifact 内 `manifest.tsv` 的前台包名 `com.focus.app` + 期望文案命中为准，
> 并对关键帧逐张 Read 亲验；未打开看过的帧不写「拿到」。
> 判定口径：
> - **脚本定位不到**：导航步骤在 dump 里找不到目标 needle（返回 MISS / 前台不符），属脚本侧容错范围。
> - **UI 真不可达**：生产 UI 无入口（源码路由 / 点击接线核对后确认），非坐标或定位问题。
> - 本轮灰罩吃触点的问题由另一个代理在 app 侧修复；脚本侧对此做了容错（返回失联则 `am start` 回主入口重导航）。

## 0. 环境回读（device.txt 实测值，R1/R2 两轮一致）

| 项 | 期望 | 实测回读 | 是否生效 |
|---|---|---|---|
| wm size | 1080x1920 | 1080x1920（R1/R2 两轮一致） | 是 |
| wm density (physical) | — | 160 | — |
| wm density (override) | 420 | 420（R1/R2 两轮一致） | **是**（override 已置 420；physical 160 为基板值，不可改） |
| locale (persist.sys.locale) | zh-CN | （空） | 否 |
| locale (ro.product.locale) | — | en-US | — |
| locale_effective | yes / no | no | **否**：`setprop persist.sys.locale zh-CN` + `LOCALE_CHANGED` 广播后回读仍为空；脚本走中英双语 needle 兜底。App 侧默认 Lang=ZH，本轮文案实际仍为中文。 |

> 密度旧版只读 Physical 行（160），把 Override 420 误报成未生效；本轮改为优先回读
> `Override density`，不达标先 `wm density reset` 再重设一次。出图分辨率实测 1080×1920（PIL 核对）。
> locale 若未生效，脚本全部 needle 走中英双语兜底（`tap_node2` / `_py_has` 双 token），device.txt 记录 `locale_note`。

## 1. 覆盖清单

### 1.1 引导三屏

| 文件名 | 期望屏 | 期望特征文本（中 / 英任一命中） | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 01-onboarding-color.png | 引导 · 选颜色 | 选择你的颜色 / Choose your color | **拿到**（Read 亲验：9 色块 + 底部「下一步」） | — |
| 02-onboarding-icon.png | 引导 · 选图标 | 选择你的应用图标 / Choose your app icon | **拿到**（Read 亲验：3 枚图标候选 + 下一步） | — |
| 03-onboarding-done.png | 引导 · 完成态 | 设置完成 / All set | **拿到**（Read 亲验：对勾 + 设置完成 + 「打开 Focus」；manifest hit=0 是截图时机过早，图本身为真完成态） | — |

### 1.2 仪表板（顶态 + 滚动态）

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 04-dashboard.png | 仪表板顶态 | 仪表板 / Dashboard | **未拿到**：04 实为引导完成态残留帧；脚本从引导进入仪表板的 dump 时机过早（仍在完成态）。真仪表板见 05-scrolled 帧 | 脚本定位不到（时机过早） |
| 05-dashboard-scrolled.png | 仪表板滚动态（吸顶紧凑标题浮现） | 仪表板 / Dashboard | **拿到**（Read 亲验：头像 + 仪表板、引语、活动概要/星期二/0 大圆、FOCUS/休息/读书 0 分钟、底部胶囊 05:00 + 搜索钮） | — |

### 1.3 任务总览（四色卡 + 已删除行 + FAB）

| 文件名 | 期望屏 | 期望特征文本 / 结构断言 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 06-tasks.png | 任务总览 | 今日/Today、即将到期/Due soon、全部/All、已完成/Done/Completed、已删除/Deleted；FAB desc=新建任务/New task（计数 ≥1） | **拿到**（R2 `07-tasks.png`，Read 亲验：四色卡 今日/即将到期/全部/已完成 各 0、已删除行（垃圾桶+右箭头）、右下蓝色 FAB +，一帧齐全） | — |

### 1.4 任务五子页

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 07-tasks-today.png | 今日子页 | 今日 / Today | **部分拿到**（R2 `08-tasks-today.png`：标题「今日」+ 副标题「今天到期或已逾期」+ 空态「无今日任务」；整屏被灰罩覆盖，触摸被拦截，返回钮失效） | app 侧灰罩吃触点（另一代理修 app/src）；脚本已做回主入口容错，但灰罩下 am start 仍留在该子页 |
| 08-tasks-due.png | 即将到期子页 | 即将到期 / Due soon | **未拿到**：09 帧为今日子页灰罩残留 | 脚本定位不到（返回失联后卡在灰罩子页，同源阻塞） |
| 09-tasks-all.png | 全部子页 | 全部任务 / All tasks | **未拿到** | 同上 |
| 10-tasks-done.png | 已完成子页 | 已完成 / Done | **未拿到** | 同上 |
| 11-tasks-deleted.png | 已删除子页 | 已删除 / Deleted | **未拿到** | 同上 |

### 1.5 活动页（初始 / 滚 300dp / 滚到底合并态）

| 文件名 | 期望屏 | 期望特征文本 / 结构断言 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 12-activity-top.png | 活动初始态 | 每日目标 / Daily goal | **未拿到**：13 帧实为今日子页灰罩残留（R1 曾误命中副标题「今天到期…」，脚本已去掉「今天/Today」二级 needle） | 脚本定位不到（灰罩子页未返回，活动 tab 不可达） |
| 13-activity-mid.png | 滚 300dp 中途帧 | 概要 / Summary | **未拿到** | 同上 |
| 14-activity-topbar.png | 顶栏单实例断言 | 概要/Summary；头像(设置/Settings)×1、日历/Calendar、分享/Share、添加/Add、更多/More 各×1 | **未拿到** | 同上 |
| 15-activity-bottom.png | 滚到底合并态 | 时间线/Timeline；计时胶囊 HH:MM 必须在（合并态三元素：胶囊时钟 + 左圆钮 + 搜索圆钮，后两者无语义标签，人工看图核） | **未拿到** | 同上 |

### 1.6 分享四页（HorizontalPager）

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 16-share-quote.png | 分享第 1 页 · 引语 | 全新的开始 / A fresh start | **未拿到** | 脚本定位不到（活动页未到达，分享 sheet 未打开） |
| 17-share-ring.png | 分享第 2 页 · 圆环 | 今天 / Today | **未拿到** | 同上 |
| 18-share-progress.png | 分享第 3 页 · 进度环 | 准备开始今天的专注之旅 / Ready to start today's focus journey | **未拿到** | 同上 |
| 19-share-month.png | 分享第 4 页 · 月报 | 专注时间 / Focus time | **未拿到** | 同上 |

### 1.7 添加活动 7 态

| 文件名 | 期望屏 | 期望特征文本 / 结构断言 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 20-add-default.png | 添加默认态 | 添加 / Add | **未拿到**：19/20 帧为今日子页灰罩残留 | 脚本定位不到（活动页未到达，添加入口不可达） |
| 21-add-kind-menu.png | 类型菜单展开 | Focus 时段 / Focus session | **未拿到** | 同上 |
| 22-add-short.png | 短休选中态 | 休息 / Break | **未拿到** | 同上 |
| 23-add-long.png | 长休选中态 | 长时间休息 / Long break | **未拿到** | 同上 |
| 24-add-wheel-start.png | 开始时间滚轮 | 添加/Add；滚轮结构：两位数字节点 ≥4 | **未拿到** | 同上 |
| 25-add-wheel-end.png | 结束时间滚轮 | 添加/Add；滚轮结构：两位数字节点 ≥4 | **未拿到** | 同上 |
| 26-add-discard.png | 放弃更改确认胶囊 | 放弃更改 / Discard changes | **未拿到** | 同上 |

### 1.8 计时器面板全屏

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 27-timer-sheet.png | 全屏计时面板 | 计时器 / Timer | **未拿到**：R2 21 帧为今日子页灰罩残留，计时面板未打开 | 脚本定位不到（灰罩子页未返回，胶囊圆点不可达） |

### 1.9 设置页（上 / 中 / 下三帧）

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 28-settings-top.png | 设置 · 顶部（推广卡/账户） | 设置 / Settings | **未拿到**：R2 22–24 帧为今日子页灰罩残留（R1 曾误入搜索页） | 脚本定位不到（灰罩子页未返回，设置入口不可达） |
| 29-settings-mid.png | 设置 · 中部（通用组） | 通用/General、时段/Session | **未拿到** | 同上 |
| 30-settings-bottom.png | 设置 · 底部（隐私/关于/评价） | 隐私/Privacy、关于/About | **未拿到** | 同上 |

### 1.10 年度概览

| 文件名 | 期望屏 | 期望特征文本 | 本轮是否拿到 | 未拿到原因 |
|---|---|---|---|---|
| 31-year-overview.png | 年度概览整页 | 专注时间/Focus time、活跃/Active、本年度还没有专注记录/No focus records this year | **未拿到**：25 帧为今日子页灰罩残留 | 脚本定位不到（活动页未到达，「全部/All」尾钮不可达） |

> 本轮未发现「UI 真不可达」：所有未达屏在源码路由上均有入口（见第 4 节）。阻塞均为脚本侧定位问题，叠加 app 侧紧凑态/灰罩问题（app/src 由另一代理修复）。

## 2. 诊断 / 放大帧（不计入 10 类屏有效率门槛）

| 文件名 | 用途 |
|---|---|
| zoom-*-nav-pill.png | 底部导航 pill 放大复核 |
| zoom-*-act-topbar.png | 活动页顶栏胶囊放大复核 |
| seq-tab/frame-*.png | Dashboard → 任务 tab 切换帧序列（B_MOTION_SAMPLE=1 时另跑推入/sheet 序列） |

## 3. 本轮 CI 记录（跑后回填）

| 轮次 | run id | sha | matrix | 结论 | 备注 |
|---|---|---|---|---|---|
| 第 1 轮（环境验证） | 49565251690 | 1203a72 | auto | 未过有效率门槛（artifact 已上传） | 密度 override=420 生效；locale 未生效走双语兜底；阻塞在底栏紧凑态 tab 标签定位（详见 1.3–1.10） |
| 第 2 轮（覆盖复核） | 49570892051 | 4fc13da | auto | 未过有效率门槛（artifact 已上传） | 进到任务总览（真）+ 今日子页（灰罩覆盖）；之后被灰罩子页卡住，活动/分享/添加/计时/设置/年度未达。脚本补回顶展开 pill、延长落地等待、收紧误命中 needle |
| 第 3 轮（R16 集成分支） | 49576229611 | 30128ed | auto（单档省时间） | 未过有效率门槛（artifact 已上传；Capture 步骤因「有效率 < 90%」闸门 exit 1） | 灰罩不再复现；有效 12 帧（引导 3 + 仪表板 1 + 任务总览 1 + 今日子页 1 + 活动 3 + 分享引语 1 + 添加默认 1）。任务其余 4 子页 / 分享圆环·进度·月报 / 添加 6 态 / 计时面板 / 设置 3 帧 / 年度概览仍未达，详见第 5 节 |
| 第 4 轮（main 合并后双档） | 49581708915 | 5ec6204 | auto, static | 跑后回填 | main 上 dispatch，matrix 已恢复双档；最终状态见第 5 节末尾 |

## 4. 与源码路由的可达性核对（只读 app/src，未改动）

- **可达**：引导三屏、仪表板、任务总览及五子页、活动页、分享四页 pager、添加活动全屏页（类型行挂 clickable → KIND_MENU）、计时器面板、设置页、年度概览（入口：活动时间线卡「全部 / All」尾钮 → `Route.YearOverview`）。
- **历史不可达记录**：旧轮曾判类型菜单 / 长休 / 短休不可达，依据是类型行未挂 clickable；当前分支 `AddActivity.kt` 类型行已挂 `clickable`，本轮以 dump 实测为准复核。
- 源码位置：`core/Nav.kt`（路由）、`ui/shell/AppShell.kt`（浮层/FAB/簇）、`ui/screens/ActivityExtras.kt`（分享 pager / 年度概览）、`ui/screens/AddActivity.kt`（添加页 7 态）、`ui/shell/TimerSheet.kt`（计时面板）。

## 5. R16 合并轮逐帧验图（run 49576229611，integrate/r16，sha 30128ed，matrix [auto]）

> 口径：39 张 PNG（27 编号 + 2 放大 + 10 fail 帧），本地 md5 去重后 20 张唯一帧，逐张 Read 亲验。判废：拨号器 / 系统桌面 / md5 重复 / 整屏灰罩。**本轮未在任何一帧截到拨号器（Search contacts & places / Favorites/Recents/Contacts/Voicemail）或系统桌面（Clock/Contacts/Drive 网格）。**

### 5.1 有效帧（12）

| 文件 | 期望屏 | 图面实际内容（Read 亲验） | 结论 |
|---|---|---|---|
| 01-onboarding-color.png | 引导 · 选颜色 | 9 色块（3×3），标题「选择你的颜色」，右上「跳过」，底部「下一步」；无灰罩 | 有效 |
| 02-onboarding-icon.png | 引导 · 选图标 | 3 枚圆形候选（FOCUS/FOCUS/台灯），副标题「更多选项可在设置中找到」，「下一步」 | 有效 |
| 03-onboarding-done.png | 引导 · 完成态 | 蓝色对勾圆 +「设置完成」+ 副标题「现在，让我们开始专注吧！」+「打开 Focus」按钮 | 有效 |
| 06-dashboard-scrolled.png | 仪表板滚动态 | 吸顶紧凑标题「仪表板」，引语（Steve Jobs），活动概要卡，星期二，大圆 0，FOCUS/休息/读书 各 0 分钟，胶囊 05:00 + 播放 + 搜索；无整屏灰罩 | 有效 |
| 07-tasks.png | 任务总览 | 四色卡 今日/即将到期/全部/已完成 各 0，「已删除」行（垃圾桶 + 右箭头），右下蓝色 FAB +，胶囊 05:00，底栏任务选中 | 有效 |
| 08-tasks-today.png | 今日子页 | 返回钮 ← + 排序钮，标题「今日」+ 副标题「今天到期或已逾期」，空态星 +「无今日任务」；**无整屏灰罩，返回钮可见** | 有效 |
| 13-activity-top.png | 活动初始态 | 头像 + 顶栏胶囊（日历/分享/+/更多），标题「今天」，周历 13–19 日、15 日选中，每日目标圆环 0，胶囊 05:00 | 有效 |
| 15-activity-mid.png | 活动中途帧 | 概要卡：Focus 时段 0 / 专注时间 0 分钟 / 短暂休息 0 / 长时间休息 0；近期活动卡顶部（「全部」尾钮可见） | 有效 |
| 16-activity-topbar.png | 活动顶栏帧 | 头像 ×1，日历/分享/+/更多 各 ×1；概要卡可见 | 有效 |
| 17-activity-bottom.png | 活动底部帧 | 近期活动 本周/过去 10 天/本月，「0 个 Focus 时段 / 0 分钟」，12月9日至12月15日，底部周柱图；needle「时间线/Timeline」未命中（画面为真活动底部，非拨号器/桌面/灰罩/重复） | 有效（needle 未命中） |
| 18-share-quote.png | 分享第 1 页 · 引语 | 「分享活动」sheet，蓝色引语卡「★ 今天 / 全新的开始——准备好做出自己最好的成果。」，Focus 时段 0 / 专注时间 0 分钟，4 圆点第 1 选中，全宽「共享」钮；背景一层半透明 dim 为弹窗预期遮罩 | 有效 |
| 22-add-default.png | 添加活动默认态 | 标题「添加」，× 关闭 + 对勾保存；Focus 图标 + 名称 + 下拉，25 分钟；开始 2026年12月15日 15:44，结束 16:09；时间线蓝段 15:44–…(25:00) | 有效 |

### 5.2 无效帧（逐条原因）

| 文件 | 判废原因 |
|---|---|
| 04-dashboard.png | 画面为真仪表板顶态，但与 zoom-05-nav-pill md5 相同（放大帧 PIL 缺失退回整屏原图），按重复判废 |
| 09-tasks-due.png | 残留今日子页（今日 / 无今日任务），未导航到「即将到期」 |
| 10-tasks-all.png | 残留今日子页，未导航到「全部」 |
| 11-tasks-done.png | 残留今日子页；与 12-tasks-deleted md5 相同（重复） |
| 12-tasks-deleted.png | 残留今日子页；与 11-tasks-done md5 相同（重复） |
| 19-share-ring.png | 与 18-share-quote md5 相同（重复），仍是分享第 1 页 |
| 20-share-progress.png | 与 18-share-quote md5 相同（重复），第 1 页 |
| 21-share-month.png | 视觉仍分享第 1 页引语卡，未翻到第 4 页月报；needle「专注时间」系卡片内统计字样误命中 |
| 23-add-kind-menu.png | 与 22-add-default md5 相同（重复），类型菜单未展开 |
| 24-add-wheel-start.png | 与 22-add-default md5 相同（重复），开始滚轮未展开 |
| 25-add-wheel-end.png | 与 22-add-default md5 相同（重复），结束滚轮未展开 |
| 26-settings-top.png | 残留添加活动页，设置页未达 |
| 27-settings-mid.png | 与 26 md5 相同（重复），残留添加页 |
| 28-settings-bottom.png | 与 26 md5 相同（重复），残留添加页 |
| 29-year-overview.png | 残留添加活动页，年度概览未达 |
| zoom-05-nav-pill.png / zoom-14-act-topbar.png | 放大复核帧，不计入有效率门槛 |

### 5.3 本轮完全未出到的屏

计时面板全屏（27-timer-sheet，FATAL：未定位到胶囊更多圆点）；添加活动类型菜单 / 短休 / 长休 / 开始滚轮 / 结束滚轮 / 放弃确认 6 态；设置上/中/下 3 帧；分享圆环 / 进度 / 月报 3 页；年度概览整页。

## 6. R16 验收对照（专家 12 条 + 新增 3 项）

### 6.1 专家 12 条（`visual_motion.md` §四 V1–V7、M1–M4、M6）

| # | 验收项 | 状态 | 依据 / 差什么 |
|---|---|---|---|
| V1 | 四卡图标 27dp 左上、不压左下标签 | DONE | 07 帧四色卡图标左上、标签左下，互不重叠 |
| V2 | 滚到「已删除」行时箭头不被 FAB 遮挡 | DONE | 07 帧已删除行 › 在 FAB 上方，未被遮挡 |
| V3 | 收起态 `05:00` 五位完整、不被播放钮裁切 | DONE | 07/13/17/22 多帧胶囊 05:00 完整，未被播放钮裁切 |
| V4 | 中英文日期行单行不折行、不溢出 | DONE | 17「12月9日至12月15日」、22「2026年12月15日」均单行 |
| V5 | 引语无白卡托底、正文居中、署名右对齐 | DONE | 06 帧引语衬线斜体居中，署名 – Steve Jobs 右对齐，无白卡托底 |
| V6 | 布局钮只切编辑态、不跳设置 | NOT DONE | 本轮无设置/编辑态有效帧，未核到；源码本轮未改 |
| V7 | 吸顶背板下缘羽化、无硬边 | DONE | 06 帧吸顶背板下缘柔和过渡，静态帧可辨 |
| M1 | 推入转场 / 左缘跟手 / 快扫关闭 / 回弹 | NOT DONE | 静态截图不可验跟手/回弹；本轮无转场序列帧（seq-tab 未出图） |
| M2 | 气泡从对应角弹性展开、原点方向正确 | NOT DONE | 静态帧不可验；未截到气泡展开帧 |
| M3 | Sheet 跟手甩动 + 背景缩到 0.96 | PARTIAL | 18 帧 sheet 已弹出（标题/引语卡/圆点/共享钮齐全）；跟手甩动与背景 0.96 缩放静态帧未核 |
| M4 | Tab 滑块连续滑动、不交叉淡入 | PARTIAL | 底栏 tab 选中态见于 07/13；滑块连续滑动静态帧未核 |
| M6 | 等宽数字跳动不抖宽 | NOT DONE | 静态帧数字 0 / 05:00 字形完整；跳动抖动需动效序列帧，未核 |

### 6.2 本轮新增 3 项

| 项 | 状态 | 依据 / 差什么 |
|---|---|---|
| 灰罩（常驻遮罩吞触点） | DONE | 08 今日子页返回钮可见可点；本轮所有子页/活动/分享帧无整屏灰罩；仅 18 分享 sheet 存在弹窗预期背景 dim。`Interactions.kt` 遮罩改 `if (visible)` 条件挂载，不再常驻吞触点 |
| 出图覆盖 | PARTIAL | 目标 20+，有效 12。缺：任务 即将到期/全部/已完成/已删除 4 子页、活动底部合并态、分享圆环/进度/月报 3 页、添加类型菜单/短休/长休/开始滚轮/结束滚轮/放弃确认 6 态、计时面板全屏、设置上/中/下 3 帧、年度概览 |
| 玻璃补回 | DONE | 三处点名内容层玻璃（活动顶栏 / 任务顶栏 / 添加顶栏）源码已补本屏真采样；07/13/22 帧胶囊与顶栏玻璃面可见身后内容。遗留白罩（本轮未补、可接受）：TaskList 子页顶栏返回钮、Dashboard 顶栏编辑钮，见 `shell_fix.md` §2.5 |

**汇总：专家 12 条 DONE 6 / PARTIAL 2 / NOT DONE 4；新增 3 项 DONE 2 / PARTIAL 1。**

## 7. R16 main 出包记录（sha 5ec6204）

| 项 | 值 |
|---|---|
| 产物 | `app/build/outputs/apk/debug/app-debug.apk` |
| 字节数 | 39,915,622 |
| md5 | `18e2592ddad61a75846be42ca159e5af` |
| sha256 | `216517c91a7352831c6eabd5f9235bacd5b178f9b0fa00f5e6e01c7a7b810514` |
| versionCode / versionName | 2 / 1.1（**保持 versionCode 2，未提 3**） |
| 本地构建 | `:app:assembleDebug --offline --no-daemon` BUILD SUCCESSFUL；`:app:testDebugUnitTest` 102 用例 0 failures / 0 errors |
| 本地五道闸门 | spec_lint FAIL 0 / icon_gate / color_gate / path_lint / check_launcher_assets 全部退出码 0 |

> 真机（用户手机）未验证：以上为模拟器 + 本地 JVM 单测结论；真机安装、触摸与分享 Intent 未在本机实测。

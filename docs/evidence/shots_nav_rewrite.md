# 出图脚本导航层重写 —— CI 实测证据（feat/shots-nav）

> 诚实性说明：本文件只记录**已经在 CI 模拟器上真实跑出、并被打开看过**的结论。
> 本机无 `/dev/kvm`、无 adb 设备，以下所有画面判断均来自 CI artifact 截图；未打开看过的帧
> 一律不写 DONE，只按 manifest 的前台包名 / 断言结果判无效。
> 证据副本：`docs/evidence/nav-r1/`（两档 manifest、FATAL、crash-buffer、拼版 montage）。

## 0. 一句话结论

导航机制已从「写死坐标」改为 **dump 驱动点击 + 每步前台包名校验 + 单步可失败 + 禁止无据 BACK**；
引导三屏在 CI 上真实走通（3/3 有效），但**进入主页面（Dashboard 首屏）后 App 在 RenderThread
原生崩溃（SIGSEGV / 栈溢出），进程反复拉起反复崩**，之后所有帧前台都不是 `com.focus.app`，
本轮未能采到任何主页面有效图。崩溃属 App 侧渲染问题，按约束未改动 `app/src`，单列在 §4、§8。

## 1. 改造前后对比（工具调用计数）

基线：`main = a53e3f7` 上的旧 `tools/shots.sh`（889 行）。新版同文件大改，工作流
`.github/workflows/shots.yml` 未改（`Upload screenshots` 仍为 `if: always()`）。

| 指标 | 改前（旧脚本） | 改后（本分支） | 说明 |
|---|---|---|---|
| `input tap` 行 | 5（写死坐标） | 1（唯一入口 `tap_at`） | 所有点击经统一原语，落点 y clamp 到 `PHYS_H-80` 以内 |
| `uiautomator dump` 行 | 2 | 2 个定义行；`dump_xml()` 被调用 17 次 | 每次定位 / 断言前都重新 dump |
| `dumpsys window` 校验 | 0（完全没有前台校验） | 1（`fg_pkg()` 定义），`assert_fg` 调用 4 处 | 每步截图前断言前台包 == `com.focus.app` |
| `input keyevent BACK` | 1（无据 BACK，引导页可被退出） | 1（仅 `guard_back`：dump 确证弹层文案后才发，发完复验关闭） | 引导页 / tab 页 / 主页面禁止 BACK |
| 节点定位方式 | 部分按 index / 写死 bounds | text 或 content-desc 子串匹配 bounds 中心点；**不校验节点自身 clickable** | Compose 的 clickable 常挂父节点，子文本节点 clickable=false 属正常 |
| 单步失败处理 | 早期 `exit 1` 中断 | 单步记 `fail-<step>.png` 并继续；收尾按有效 / 期望汇总，低于 90% 才非零退出 |
| 重复画面 | 静默通过 | 重复 md5 判该步 FAIL（manifest hit=0 + `DUPLICATE` 备注），`duplicates.txt` 保留 |
| 旧脚本两条误判结论 | 「下一步被裁出视口」「类型行未挂 clickable」 | 已从判定逻辑删除 | 01 帧可见胶囊完整；`AddActivity.kt:171` 确有 clickable |

本地静态校验：`bash -n tools/shots.sh` 通过；`yaml.safe_load(.github/workflows/shots.yml)` 通过。

### 1.1 新基础函数（`tools/shots.sh`）

- `dump_xml()`：`uiautomator dump /sdcard/_focus_ui.xml` → `exec-out cat` 拉到本地 `STATE_XML`。
- `_py_find_bounds <needle>`：按 text / content-desc 子串找首节点，解析
  `bounds="[x1,y1][x2,y2]"`；MISS 时 `_py_list_texts` 打出当前层级全部文案便于诊断。
- `tap_node <needle> [重试]`：dump → 取 bounds 中心 → `tap_at`；中心落在手势区则改点上边框内 20px。
- `tap_xy <x> <y> <reason>`：仅用于无可定位节点的手势 / 滑块 / 遮罩点击，必须带 reason 注释。
- `fg_pkg()`：`dumpsys window` 取 `mCurrentFocus|mFocusedApp` 的包名。
- `assert_fg()`：前台不符则 `am start -n com.focus.app/.MainActivity` 回前台并重走，最多 2 次。
- `assert_screen <tokens...>`：dump 后任一 token 命中即通过。
- `guard_back <token>`：token 在 dump 中存在才发一次 BACK，发完再 dump 确认消失。
- `_py_dots_after_clock()`：计时胶囊「更多」圆点无语义标签，按结构定位（时钟 HH:MM 节点右侧首个
  同行 clickable 节点），不再按「右边缘 +17px」猜坐标。

## 2. CI 轮次与结论

| 轮次 | run id | job | sha | 结论 | artifact |
|---|---|---|---|---|---|
| 第 1 轮 | 49442802454 | `emulator screenshots (API 34, glass=auto)` | a6fed08 | **failure** | id 16834144377 `emulator-shots-auto`（5.47 MB） |
| 第 1 轮 | 49442802454 | `emulator screenshots (API 34, glass=static)` | a6fed08 | **failure** | id 16836455067 `emulator-shots-static`（5.68 MB） |
| 第 2 轮 | 49448381054 | `emulator screenshots (API 34, glass=static)`（判别实验，单档） | f7deefa | **failure** | id 16839035167 `emulator-shots-static`（5.47 MB） |

- 工作流 `emulator-shots`（id 453289946），`ref=feat/shots-nav`。
- 两个 tier 都产出了 artifact（upload `always()` 生效）。
- **未跑第 2、3 轮**：第 1 轮已定位到阻断点是 App 侧原生崩溃（§4），不是脚本导航定位错误；
  在不改 `app/src` 的前提下，重跑同一脚本只会复现同一崩溃。是否再跑应由 UI 侧修完崩溃后决定。

## 3. 设备与环境事实（来自 `device.txt`）

- 屏幕 1080×1920；`wm density` 实际停在 **160**（脚本下发 420 未生效，SCALE 按实测 160 计算）。
- locale：`persist` 空，`ro.product.locale=en-US`；但引导三屏 dump 到的是中文文案。
- 包名 `com.focus.app`，组件 `.MainActivity`；`glass_tier` 分别为 auto / static。
- `start.txt`：`am start -W -n com.focus.app/.MainActivity` 返回 `Status: ok / LaunchState: COLD /
  WaitTime: 1408`，冷启动本身能起来。

## 4. 崩溃证据（阻断点，App 侧）

`crash-buffer.txt`（auto）与 static 同型：

- 反复出现 `Fatal signal 11 (SIGSEGV), code 2 (SEGV_ACCERR)`，线程 `RenderThread`，
  进程 `com.focus.app`。
- `Cause: stack pointer is not in a rw map; likely due to stack overflow.`
- backtrace 全部落在 `libhwui.so` 的 `RenderNode::prepareTreeImpl` 自递归（每崩一次约 512 帧，
  auto 累计 42048 行 `prepareTreeImpl`；auto 99 次、static 102 次 SIGSEGV 记录，对应脚本反复
  `am start` 拉起的多个 pid）。
- **没有 Java / Kotlin 层异常栈**：`errors.txt` 中无 `AndroidRuntime` / Compose measure 异常；
  tombstone 里也没有 App 自身 `.so` 帧符号。
- `gfxinfo.txt`：`No process found for: com.focus.app`（取 gfxinfo 时进程已死）。
- 诊断文案（`dump-texts-last.txt`）反复出现系统崩溃弹窗：`Focus keeps stopping / App info / Close app`。

**时间线（按截图设备时钟）**：01 选色 2:11 正常 → 02 选图标 2:11 正常 → 03 完成态 2:11 正常 →
04 已不在本包（dialer），画面仍是 03 完成态残影。即：点「打开 Focus」进入主 shell 前后进程死掉，
之后再也没有回到 `com.focus.app`。

**判断**：崩溃发生在引导完成、进入主页面（Dashboard 为首屏 tab）的渲染阶段；auto / static 两个
玻璃档位都崩，说明不是单一 blur 路径触发。具体是哪个 Composable 的 RenderNode 层级过深 / 几何
异常，tombstone 无 App 符号，需 UI 侧在带符号栈的环境下复现定位（见 §8、§9.6）。

## 5. 逐图核对表（auto 档；montage 见 `nav-r1/auto-montage.png`）

前台包名取自 manifest 第 5 列；「图里实际看到什么」为本人打开 PNG / montage 后的描述。

| # | 文件 | 期望页面 | 前台包名 | 图里实际看到什么 | 判定 | 问题 |
|---|---|---|---|---|---|---|
| 01 | onboarding-color | 选颜色 | com.focus.app | 弧形蓝色头部；12 色 3 列（第 4 行贴底）；右上「跳过」；底部「下一步」胶囊**完整可见**；分页圆点 1/3 | **有效** | 第 4 行色板略贴近 pill（布局观察，未改） |
| 02 | onboarding-icon | 选图标 | com.focus.app | 三个圆形图标候选（左选中描边）；文案「更多选项可在设置中找到。」；「下一步」胶囊完整 | **有效** | — |
| 03 | onboarding-done | 设置完成 | com.focus.app | 蓝色对勾圆；标题「设置完成」；副文案「现在，让我们开始专注吧！」；底部「打开 Focus」胶囊 | **有效** | — |
| 04 | dashboard | 仪表板 | com.google.android.dialer | 画面仍为 03 完成态残影（对勾 + 打开 Focus）；dump 层级已是拨号器 | **无效** | 进主页面前后崩溃；未看到 Dashboard |
| 05 | zoom-nav-pill | 底栏 pill 放大 | com.google.android.dialer | 仅截到一条蓝色线稿边缘，无 pill、无彩色卡 | **无效** | 底栏不存在；裁剪区域落空 |
| 06 | tasks | 任务总览 | com.google.android.dialer | 拨号器：搜索条「Search contacts & places」；人物插画；「Add a favorite」；底栏 Favorites/Recents/Contacts/Voicemail | **无效** | 前台非本包 |
| 07 | tasks-today | 今日 | com.google.android.dialer | 同上拨号器画面（与 08 同 md5，DUPLICATE） | **无效** | 重复 + 前台非本包 |
| 08 | tasks-due | 即将到期 | com.google.android.dialer | 同上拨号器画面（DUPLICATE） | **无效** | 重复 + 前台非本包 |
| 09 | tasks-all | 全部任务 | com.google.android.dialer | 同上拨号器画面 | **无效** | 前台非本包 |
| 10 | tasks-done | 已完成 | com.google.android.dialer | 同上拨号器画面 | **无效** | 前台非本包 |
| 11 | tasks-deleted | 已删除 | com.google.android.dialer | 同上拨号器画面（与 12 同 md5，DUPLICATE） | **无效** | 重复 + 前台非本包 |
| 12 | activity-top | 活动顶栏 | com.google.android.dialer | 同上拨号器画面（DUPLICATE） | **无效** | 重复 + 前台非本包 |
| 13 | zoom-act-topbar | 活动顶栏放大 | com.google.android.dialer | 空白白 / 浅紫块，无顶栏胶囊 | **无效** | 顶栏不存在 |
| 14 | activity-mid | 活动中途 | com.google.android.dialer | 同上拨号器画面 | **无效** | 前台非本包 |
| 15 | activity-topbar | 活动顶栏复核 | com.google.android.dialer | 同上拨号器画面 | **无效** | 双顶栏断言未在本包执行 |
| 16 | activity-bottom | 活动滚到底 | com.google.android.dialer | 同上拨号器画面 | **无效** | 前台非本包 |
| 17 | share-quote | 分享首页 | com.google.android.dialer | 同上拨号器画面（与 18 同 md5，DUPLICATE） | **无效** | 重复 + 前台非本包 |
| 18 | add-default | 添加活动默认态 | com.google.android.dialer | 同上拨号器画面（DUPLICATE） | **无效** | 重复 + 前台非本包 |
| 19 | settings | 设置 | com.google.android.dialer | 同上拨号器画面 | **无效** | 前台非本包 |
| 20 | year-overview | 年度概览 | com.google.android.dialer | 同上拨号器画面 | **无效** | 前台非本包 |

`tab-sequence` 为帧序列占位行（md5=-），不计入有效 / 无效图。

### 5.1 static 档核对

- 已打开：01（选色，有效）、03（完成态，有效）、04（拨号器）、06（拨号器）；拼版
  `nav-r1/static-montage.png` 通览其余帧。
- manifest：01/02/03 `hit=1 fg=com.focus.app`；04–20 `hit=0 fg=com.google.android.dialer`，
  与 auto 同型。static 未出现「引导三屏之外」的本包画面。
- 重复：07=08、11=12、14=16、17=18（见 `static-manifest.tsv` / `duplicates.txt`）。

## 6. 三类数字

### 6.1 按档（每档 20 个出图帧 + 10 个未出图步骤）

| 档位 | 有效图 | 无效图 | 未出图（仍不可达） |
|---|---|---|---|
| auto | 3 | 17 | 10 |
| static | 3 | 17 | 10 |

### 6.2 合并（去重到唯一屏幕）

- **有效图：6 张**（auto/static 各 01/02/03，引导三屏）。
- **无效图：34 张**（两档各 17，均为前台 `com.google.android.dialer` 或完成态残影，
  含 2 张落空的 zoom 帧）。
- **仍不可达：10 项**（本轮未产出任何帧）：
  分享 ring / progress / month 三页、添加活动 类型菜单 / 短休 / 长休 / 开始滚轮 / 结束滚轮 /
  放弃确认、计时面板。

### 6.3 不可达原因分类（严格区分 UI 不可达 vs 脚本定位不到）

本轮**没有任何一帧到达我们的主页面**，因此下列 10 项既不能判定「UI 真不可达」，也不能判定
「脚本定位不到」——统一归为：**被前置的 Dashboard 渲染崩溃阻断，未到达该屏，待崩溃修复后复测**。

| 未出图步骤 | 阻断原因 | 备注 |
|---|---|---|
| share-ring / share-progress / share-month | 前置崩溃阻断 | 分享 sheet 未打开；pager 三页无帧 |
| add-kind-menu | 前置崩溃阻断 | 类型行「Focus」未定位到（FATAL 记录）；但此时前台已是拨号器，非 Compose clickable 判定问题 |
| add-short / add-long | 前置崩溃阻断 | 菜单未展开，选项「短暂休息」「长时间休息」无从点 |
| add-wheel-start / add-wheel-end | 前置崩溃阻断 | 未定位到 HH:MM 时间胶囊 |
| add-discard | 前置崩溃阻断 | 拖拽打脏 + 关闭后「放弃更改」胶囊未出现 |
| timer-sheet | 前置崩溃阻断 | 时钟右侧未找到 clickable 圆点；底栏不在本包 |

> 说明：旧 manifest 里「类型行未挂 clickable」属脚本误判（clickable 挂父节点），本轮已不再以此
> 作为不可达理由；这些行现在的失败原因是**前台不在本包**，不是 clickable 属性。

## 7. 视觉验收四项结论

| 验收项 | 结论 | 依据 |
|---|---|---|
| ① 玻璃：导航 pill 压彩色卡上可见身后颜色被拉开（对照 zoom-*） | **无据，不判 DONE** | 无 Dashboard / 活动页有效帧；05、13 两张 zoom 都是拨号器边缘或空白，看不到 pill 与彩色卡 |
| ② 活动页顶栏只有一套（头像 ×1、四图标 ×1） | **无据，不判 DONE** | 活动页未到达；`assert_activity_topbar_single` 在拨号器层级上跳过（FATAL: 导航后仍不在活动页） |
| ③ 四色卡图标不压字、`05:00` 不截断、添加日期单行 | **无据，不判 DONE** | 任务总览 / 添加页均未到达。引导 01 的色板不是四色统计卡，不计此项 |
| ④ 首页比例与参考视频一致（107s mp4） | **无据，不判 DONE** | 参考视频路径 `.sessions/.../attachments/559a7a419a797bcc28a83425a1285283.mp4` 在本环境不存在；且无首页有效帧可比对 |

补充观察（仅来自有效引导帧，不替代上面四项）：
- 01「下一步」胶囊完整在视口内，旧结论「被布局溢出裁出视口」**不成立**。
- 01 第 4 行色板（黄 / 绿 / 黑）下沿贴近底部 pill，是否裁切需主页面/引导复测时再看。

## 8. 仍需人工 / UI 侧确认的项

1. **主 shell 渲染原生栈溢出（最高优先）**：Dashboard 首屏（或主 shell 公共层 `layerBackdrop` /
   `GlassSurface` 区域）进入即 RenderThread SIGSEGV。需在可带符号栈的环境复现，抓 hwui 之上的
   App 帧；重点排查是否存在过深嵌套布局、0 / 无限约束下的形状或 graphicsLayer 递归。
2. 崩溃熔断 `GlassConfig.checkPanic` 本轮未拦住该签名崩溃（它针对圆角 NaN 崩溃栈）；可评估是否
   需要把 RenderThread 栈溢出也纳入熔断。
3. `wm density 420` 与 locale 下发在本 AVD 未生效（实测 density 160、ro.locale en-US）；不影响
   dump 定位（bounds 是 px），但影响 zoom 裁剪几何，复测时确认密度是否需要走 workflow 参数。
4. 拨号器为何成为崩溃后的前台：崩溃弹窗关闭后落到 Google Phone 而非 launcher；不影响导航判定，
   但可在 harness 里补一条崩溃弹窗（`keeps stopping`）关闭动作，便于回前台重试。
5. 参考视频未就位，首页比例项待视频补齐后比对。

## 9. 玻璃档位判别实验（第 2 轮，static 单档）

### 9.1 实验目的与做法

待回答的问题：**进主界面即崩溃，是不是 `com.kyant.backdrop` 的 `drawBackdrop` 渲染环造成的？**
`prepareTreeImpl` 512 帧自我递归通常指向渲染节点图成环（自引用），而非单纯布局深。本轮不改动
`app/src`，只通过启动 Intent extra 把玻璃档位强制降到 `static`，单档跑一轮 CI 对照：

- 工作流 dispatch `ref=feat/shots-nav`；matrix 临时收成 `glass-tier: [static]`（workflow_dispatch
  无 inputs，只能改 matrix 控档）。
- 启动命令：`am start -W -n com.focus.app/.MainActivity --es glass_tier static`。
  本轮脚本补了一处加固：冷启动 / `assert_fg` 回前台 / tap 后回前台三条路径统一走 `launch_app()`，
  每次 `am start` 都带上 `glass_tier` extra（原先回前台重起不带 extra，新进程会退回系统自选 AGSL，
  破坏档位对照）。另新增 `intent.txt`：启动后从 `dumpsys activity top` 回捞 `glass_tier` 行核对落地。

| 轮次 | run id | artifact | sha | 结论 |
|---|---|---|---|---|
| 第 2 轮 | 49448381054 | id 16839035167 `emulator-shots-static`（5.47 MB） | f7deefa | **failure** |

### 9.2 结论：static 档**仍崩**，崩溃不随玻璃档位变化

- `crash-buffer.txt`：**99 次** `Fatal signal 11 (SIGSEGV), code 2 (SEGV_ACCERR)`，线程全部是
  `RenderThread`，进程 `com.focus.app`；签名与首轮逐字一致：
  `Cause: stack pointer is not in a rw map; likely due to stack overflow.`，backtrace 全部落在
  `libhwui.so RenderNode::prepareTreeImpl` 自递归（每崩约 512 帧），**0 帧**非 libhwui/libc 的 App `.so`
  符号；无 Java / Kotlin 异常栈。
- 三轮同型崩溃计数对照：首轮 auto 99 次、首轮 static 102 次、本轮 static 99 次。
- 首块 tombstone：进程 uptime 42s；设备时钟 2:51 引导正常，`FATAL.txt` 首条 not-on-page 在
  02:52:13（dashboard），前台已是 `com.google.android.dialer`。
- **04-dashboard 及之后仍是崩溃 / 拨号器**：04 帧是 03 完成态残影（同 md5 `7c397a03…`，DUPLICATE）；
  05–20 前台全部 `com.google.android.dialer`，未截到任何 Dashboard / 任务 / 活动 / 添加页真实画面。
- `gfxinfo.txt`：`No process found for: com.focus.app`；`errors.txt` 无 `AndroidRuntime` / Compose
  measure 异常 / App 自身崩溃文件。

### 9.3 本轮有效 / 无效 / 不可达数字（static 单档）

口径与 §6 一致；20 个出图帧 + 10 个未出图步骤。

| 类别 | 数量 | 明细 |
|---|---|---|
| 有效图 | 3 | 01 选色、02 选图标、03 引导完成态（均在 `com.focus.app`） |
| 无效图 | 17 | 04 完成态残影；05/13 两张落空 zoom；06–12、14–20 拨号器画面（含多张 DUPLICATE） |
| 未出图（不可达） | 10 | 与 §6.3 同一批：share-ring / progress / month、add-kind-menu / short / long、
  add-wheel-start / end、add-discard、timer-sheet；全部被前置崩溃阻断 |

**逐图所见（本轮本人打开看过的帧）**：

| 文件 | 图里实际看到什么 | 判定 |
|---|---|---|
| 01-onboarding-color | 弧形蓝头；12 色 3 列；右上「跳过」；底部「下一步」胶囊完整；分页圆点 1/3 | 有效（hit=1，fg=focus） |
| 02-onboarding-icon | 三枚圆形图标候选（左枚选中描边）；「更多选项可在设置中找到。」；「下一步」胶囊完整 | 有效（hit=1，fg=focus） |
| 03-onboarding-done | 蓝色对勾圆；「设置完成」；「现在，让我们开始专注吧！」；底部「打开 Focus」胶囊 | 画面真实有效；manifest hit=0（dump 时刻断言未命中），并与 04 同 md5 |
| 04-dashboard | 与 03 同一完成态残影，未出现 Dashboard；dump 层级已是拨号器 | 无效（进主页面前后崩溃） |
| 09-tasks-all | 拨号器：「Search contacts & places」搜索条、人物插画、「Add a favorite」、底栏
  Favorites/Recents/Contacts/Voicemail | 无效（前台非本包） |
| 18-add-default | 同上拨号器画面 | 无效（前台非本包） |
| 20-year-overview | 同上拨号器画面 | 无效（前台非本包） |

其余拨号器帧：06、18 已直接打开确认；07=08、11=12、16=17 同 md5（`duplicates.txt`）；05/13 为
裁剪落空的 zoom 帧。未打开的帧没有写成通过。

### 9.4 解释力边界（本轮结论不能外推到哪里）

**STATIC 档并没有禁用 backdrop 录制 / 采样**，本轮只摘掉了 BLUR / LENS 两个效果算子：

- `Glass.kt:268-270`：`AGSL/BLUR → COLOR_FILTER+BLUR+LENS`，`STATIC → COLOR_FILTER`；
  STATIC 仍保留 COLOR_FILTER，即仍对身后采样画面染色透出。
- `Glass.kt:369-395`：只要 `source != null && !GlassConfig.panicDisabled`，无论档位都走
  `Modifier.drawBackdrop(...)`；档位只影响 effects 里挂不挂 `blur()` / `lens()`。
- `AppShell.kt:163`：`Modifier.layerBackdrop(backdrop)` 无条件包住内容层，backdrop 录制始终存在。
- 熔断 `panicDisabled` 只在上次 App 侧崩溃文本命中 `Corner size in Px` / `drawBackdrop` /
  `GlassSurface` / `Glass.kt` 时置位（`Glass.kt:206-236`）；本轮是 RenderThread 原生 SIGSEGV，
  不写 App 崩溃文件，熔断未触发，backdrop 一路保持启用。

因此「static 仍崩」只能说明：**崩溃不是 BLUR / LENS 算子单独触发的**；它**不能**证明 backdrop
录制 / 采样环本身无关。首轮 static job 同样带 `glass_tier=static` extra 且在同位置崩溃，与本轮互证。

### 9.5 blur 档对照（推断，未实测）

按约束本轮只跑 static 一档，未再跑 blur。`glassOps` 把 AGSL 与 BLUR 归为同一算子组
（`COLOR_FILTER+BLUR+LENS`，`Glass.kt:269`）；首轮 auto 在 API 34 走 AGSL 已同型崩溃，据此
**推断** blur 档极可能同崩——此条为推断，不是实测结论。

### 9.6 下一步判断

1. 现有证据不支持「单一 blur 路径触发」，但 **backdrop 成环嫌疑尚未被排除**：STATIC 仍录
   layerBackdrop、仍 drawBackdrop 采样。要把 backdrop 这条路判死，需要一次**真正摘掉采样**的对照
   （源码侧临时置 `panicDisabled=true` 或注释 `layerBackdrop` / `drawBackdrop`，本轮未改 app/src）。
2. 若摘 backdrop 后仍在 Dashboard 首屏栈溢出，则倾向**布局层级过深 / 0 或无限约束**导致的
   RenderNode 树过深，而非节点自引用环；需在带符号栈的环境抓 hwui 之上的 App 帧定位具体 Composable。
3. `intent.txt` 为空：`dumpsys activity top` 在进程已崩溃时未回捞到 extra 行；`start.txt` 仅能确认
   `(has extras)`，env 记录 `glass_tier: static`。extra 的**取值**未能从运行进程独立回读，此项存疑，
   不影响「static 同位置崩溃」的画面 / 崩溃栈结论。

## 10. 改动边界声明

- 第 1 轮只改 `tools/shots.sh`（commit `a6fed08`）；第 2 轮判别实验改 `tools/shots.sh`
  （commit `f7deefa`：`launch_app` 统一带 extra、补 `intent.txt` 探测）与
  `.github/workflows/shots.yml`（matrix 临时收 static 单档，实验结论落档后恢复 `[auto, static]`）。
  未改 `app/src`、`core/`、`res/`、`build.gradle.kts`、其它 `tools/*.py`。
- 未 push main、未 merge、未 force / reset / stash。
- 报告中所有「无效 / 不可达」均可在 `nav-r1/`、`nav-r2/` 的 manifest、FATAL、crash-buffer 中复核；
  未打开看过的帧没有写成通过。

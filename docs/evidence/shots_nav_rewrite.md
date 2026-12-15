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
异常，tombstone 无 App 符号，需 UI 侧在带符号栈的环境下复现定位（见 §9）。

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

## 9. 改动边界声明

- 本分支只改 `tools/shots.sh`（commit `a6fed08`，分支 `feat/shots-nav`）；未改
  `app/src`、`core/`、`res/`、`build.gradle.kts`、其它 `tools/*.py`；`.github/workflows/shots.yml`
  未改。
- 未 push main、未 merge、未 force / reset / stash。
- 报告中所有「无效 / 不可达」均可在 `nav-r1/` 的 manifest、FATAL、crash-buffer 中复核；
  未打开看过的帧没有写成通过。

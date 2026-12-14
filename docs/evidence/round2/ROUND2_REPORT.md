# 本轮交付报告：吸顶顶栏落地 + 气泡菜单迁入 overlay

日期：2026-12-14　范围：双层架构（`ScreenContentLayer` + `GlassOverlayLayer`）收尾。
本轮**不接玻璃**（未改 `ui/common/Glass.kt`、未接 backdrop），浮层控件仍是纯色 / 白底，只把归属搬到 overlay 层并留好挂载点。

## 1. 验收闸门

| 闸门 | 结果 |
|---|---|
| `:app:assembleDebug` | 退出码 0，`app-debug.apk` 产出（约 39.8MB） |
| `:app:testDebugUnitTest` | 退出码 0；9 个测试类共 **52** 例，failures 0 / errors 0 |
| `python3 tools/path_lint.py` | checked=57 bad=0，退出码 0 |

> 构建命令（4GB 无 swap，flock 串行；工具链已切 AGP 9.5.3 + Gradle 9.9.3）：
> `flock -w 900 /tmp/focusapp-build.lock env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 /home/user/.toolchain/gradle-9.9.3/bin/gradle :app:assembleDebug --offline`

## 2. 改动文件清单（只在授权范围内）

| 文件 | 改动 |
|---|---|
| `ui/shell/UiBridge.kt`（新增） | 浮层临时 UI 态桥接：任务子页排序 / 删除确认 / 恢复·彻底删除、详情弹层与草稿、添加活动类型 / 起止滚轮 / 脏标记 / 放弃胶囊、设置偏好弹层。纯界面态，不进 `core/State.kt`；路由切换 `reset()` 复位 |
| `ui/shell/AppShell.kt` | 持有 `UiBridge`；两层分发接入 bridge；`StickyTopBar` 落地；四类气泡菜单组合挂进 `GlassOverlayLayer` |
| `ui/screens/TaskListScreens.kt` | 本地弹层态改读 bridge；抽出 `TaskListPopups`（排序 / 清空确认 / 恢复·彻底删除）；新增 `stickyBarConfig` 供浮层顶栏读标题与右侧钮形态 |
| `ui/screens/TaskDetail.kt` | 草稿与弹层态改读 bridge；抽出 `DetailPopups`（到期日 / 时段分配 / 持续时长） |
| `ui/screens/AddActivity.kt` | 类型 / 起止时间 / 脏标记 / 弹层态改读 bridge；抽出 `AddActivityPopups`（类型下拉 / 起止滚轮 / 放弃胶囊） |
| `ui/screens/SettingsScreen.kt` | 弹层态改读 bridge；抽出 `SettingsPopups`（时段目标 / 主题） |

未触碰：`core/State.kt`、`core/Tokens.kt`、构建文件、`shot/` 测试目录、`ui/common/Glyphs.kt`、`ui/common/Icons.kt`、`res/drawable/`、`ui/common/Glass.kt`、`ui/screens/ActivityExtras.kt`。

## 3. 吸顶顶栏（落地实现）

### 已做的屏
- `Route.Dashboard`（仪表板）、`Route.Tasks`（任务）、`Route.Activity`（活动）、`Route.TaskList(kind)`（五个任务子页）。
- 形态：浮层内一行紧凑栏 —— 居中标题（20sp w700，对齐 `Tok.dHeadTitle` / 原型 `.hdr h1` 收缩态）+ 左右两侧圆钮 / 胶囊；侧钮复用各屏原有控件与动作。
- 阈值：**56dp**，与底栏合并态同源（`Motion.mergeThreshold`）。设计稿 `VISUAL_SPEC_3C.md` 未另给吸顶阈值；原型 `.scrolled` 的标题收缩阈值是 26px，但上轮预留通道即 56dp，本轮沿用，未改值。
- 过渡：`spring` 透明度 + 上移 12dp 滑入（对齐原型 `translateY(-12px)`）；未超阈值时大标题仍在内容列正常滚动，顶栏不占位、不拦截触摸。
- 背景透明（本轮不刷玻璃），内容卡片从栏下方穿过时可见；后续接玻璃只在 `StickyTopBar` 内替换背景。

### 未做的屏及原因
- `Route.Detail`、`Route.Settings`、`Route.ActivityAdd`、`Route.Search`、`Route.Onboarding`：全屏页，原型不挂吸顶栏，保持内容列原样。
- `Route.YearOverview`：顶栏返回钮在 `ActivityExtras.kt`，该文件另一条线在做年度概览 + 分享四页，**本轮禁改**，未动。

## 4. 气泡菜单迁入 overlay

### 已迁入浮层（`GlassOverlayLayer` 子树内渲染）
| 菜单 | 组合 | 屏 |
|---|---|---|
| 排序浮层 | `TaskListPopups` | 任务子页 |
| 清空回收站确认 | `TaskListPopups` | 已删除子页 |
| 恢复 / 彻底删除 | `TaskListPopups` | 已删除子页 |
| 到期日 / 时段分配 / 持续时长底部弹层 | `DetailPopups` | 详情 |
| 类型下拉菜单 | `AddActivityPopups` | 添加活动 |
| 开始 / 结束时间滚轮 | `AddActivityPopups` | 添加活动 |
| 放弃更改确认胶囊 | `AddActivityPopups` | 添加活动 |
| 时段目标 / 主题偏好弹层 | `SettingsPopups` | 设置 |

锚点跟随触发控件：弹层仍按原坐标对齐（类型菜单右上角生长、滚轮顶部居中、底部弹层贴底），状态经 bridge 同读同写；弹出时底层内容可见（本轮不模糊，结构上已允许后续加模糊 / 玻璃）。

### 上一轮已在 overlay、本轮未动
`TimerSheet`（含延长菜单 `extOpen`）、`ActivityAddSheet`、`ActivityShareSheet`、`HintBar`、`StatusBar`、`BottomCluster`、`FocusFab`。

### 本轮未迁及原因
- `SearchScreen` 底部搜索栏 / 语音钮 / 关闭钮：属于钉在屏幕底部的固定 chrome（非气泡菜单），仍在内容层；本轮未搬，留待后续连同搜索屏 chrome 一起评估。
- `ActivityExtras.kt` 内分享四页 / 年度概览的顶部与弹层：禁改文件，未动。

## 5. 证据图（`docs/evidence/round2/`）

> 约束：不写新的 Paparazzi 测试。复用 `docs/shots/impl/` 既有实现帧，PIL 裁剪 / 并排 / 标注。既有帧是迁移前快照，不含新浮层顶栏；overlay 层归属以代码结构为准（`AppShell.kt` 的 `GlassOverlayLayer`）。真机滚动中帧待 CI 出图流水线就绪后补齐。

- `01_sticky_before_after.png`：滚动 0（大标题在内容列）vs 滚动中（内容上卷，浮层顶栏位）并排。
- `02_pass_under_bar.png`：滚动中帧顶部条带，标注浮层顶栏透明区，卡片自其下穿过。
- `03_popup_kind_menu.png`：添加活动·类型下拉浮层，底层卡片 / 日期可见。
- `04_popup_due_sheet.png`：详情·到期日底部弹层，底层表单可见。

合成脚本：`docs/evidence/round2/gen_evidence.py`（可重跑）。

## 6. 已知缺口 / 待补
1. 真机 / 模拟器滚动中帧：当前证据为既有帧 + 结构说明；待线 2 CI 出图流水线就绪后补「顶栏浮现、标题居中、卡片穿越」真机帧。
2. `SearchScreen` 固定底部 chrome 未迁 overlay。
3. 玻璃 / backdrop 未接（阶段 D），浮层背景仍为纯色 / 白底。

# 观感与手感收口证据（第三阶段 · 视觉细节 + 交互动效 + 规范收口）

> 范围：仅任务书划定的 7 个文件；`core/`、`MainActivity.kt`、`Glass.kt`、`Atoms.kt`、`Hint.kt` 及其余屏幕文件未改。
> 构建 / 测试 / lint 均为本机离线实测；本机无 `/dev/kvm`、无 adb 设备，**未出真机/模拟器截图**，凡“视觉是否真的变好”的结论均需 CI emulator 截图核验。

## 0. 实测结果

| 项 | 结果 |
|---|---|
| `./gradlew :app:assembleDebug --offline` | BUILD SUCCESSFUL |
| `./gradlew :app:testDebugUnitTest --offline` | **80** 用例，**0** 失败，**0** 错误（与基线 80 全绿一致） |
| `python3 tools/spec_lint.py`（本域 7 文件） | 改前 **FAIL 18 / WARN 227** → 改后 **FAIL 15 / WARN 226** |
| 单行豁免 | 0（未使用任何 `// spec-lint:ignore`） |
| git 写操作 | 无（未 commit / push / checkout / stash / reset / merge） |

本域文件清单（相对 `app/src/main/java/com/focus/app/`）：

- `ui/screens/TasksOverview.kt`
- `ui/screens/Dashboard.kt`
- `ui/screens/AddActivity.kt`
- `ui/shell/BottomCluster.kt`
- `ui/shell/AppShell.kt`
- `ui/shell/TimerSheet.kt`
- `ui/common/Interactions.kt`

---

## 一、7 项视觉细节（逐项 改前 → 改后 → 证据）

### V1. TasksOverview 四色卡图标尺寸（26–28dp，不压文字）

- **改前**：`TasksOverview.kt` 星星 / 点阵日历 / 托盘三枚图标显式 `size = 27.dp`（L86 / L94 / L108）；已完成卡 `Ico.CheckCircle(size = 27.dp)` 实际未传尺寸、回落默认 26dp（L116）。四卡图标锚点 `TopStart`（内距 start 4 / top 6），标签锚点 `BottomStart`（内距 start 2 / bottom 16）；卡高 98dp，图标底边 ≈33dp、标签顶边 ≈59dp，纵向留缝 ≈26dp，**不压文字**。
- **改后**：已完成卡补齐显式 `size = 27.dp`（`TasksOverview.kt:116`），四卡统一 27dp，落在规格 26–28dp 区间内；纵向锚点与内边距未动。
- **证据**：`TasksOverview.kt:86 / 94 / 108 / 116`；`StatCard` 布局 `TasksOverview.kt:194-211`。
- **待 CI 核验**：四枚图标在 98dp 卡内左上、与左下标签不叠字（需 emulator 截图）。
- 结论：**DONE**。

### V2. FAB 不盖「已删除」箭头

- **改前**：`DeletedRow` 右侧内边距 `end = 78.dp`（`TasksOverview.kt:143`，旧值）。FAB 直径 62dp、右缘留 16dp → FAB 左缘距右缘 78dp，与箭头右缘**恰好相切**，无呼吸缝。
- **改后**：右侧内边距提到 `end = 80.dp`（`TasksOverview.kt:143`），即 62 + 16 + 2，箭头右缘落在 FAB 左缘之外留 2dp 缝；未删 FAB、未挪动箭头、未破坏行内布局。
- **证据**：FAB 几何 `AppShell.kt:343-358`（`BottomEnd`，end 16，`FocusFab` 62dp，`Atoms.kt:412-416`）；让位内边距 `TasksOverview.kt:141-143`。
- **待 CI 核验**：滚动到「已删除」行贴近 FAB 时，箭头完整露出、不被 FAB 圆形遮罩压住（需 emulator 截图）。
- 结论：**DONE**。

### V3. 收起态胶囊 `05:00` 不截断

- **改前**：收起态时间字号被压到 `if (compact) 20.sp`（`BottomCluster.kt:234` 旧值），低于规格 24sp；时间文本已有 `maxLines = 1`、`softWrap = false`，但字号低于规格线。
- **改后**：两态统一 `fontSize = Tok.capsuleTime`（24sp，`BottomCluster.kt:237`），保留 `maxLines = 1`、`softWrap = false` 与 `tnumStyle`；未再缩字号到规格以下。
- **证据**：`BottomCluster.kt:232-240`；规格字号 `Tokens.kt` `capsuleTime = 24.sp`。
- **几何复核**：收起态胶囊 left 86 / right 92 / 高 64（`Tokens.kt` capCompact*），圆环 52 + 播放 40 后中部时间区 ≈120dp；`05:00`（5 个等宽数字）24sp 宽 ≈70dp，可容纳。
- **待 CI 核验**：收起态 `05:00` 五位完整、右侧不被播放钮裁掉（需 emulator 截图）。
- 结论：**DONE**。

### V4. AddActivity 日期单行

- **改前**：日期正文 `Text` 已带 `maxLines = 1, softWrap = false`（`AddActivity.kt:379-381` 旧值）；但左侧标签 `Text`（L378）与右侧时间胶囊 `Text`（L388）未限单行，长文案有换行风险。
- **改后**：标签、日期、胶囊时间三枚 `Text` 全部 `maxLines = 1, softWrap = false`（`AddActivity.kt:378 / 381 / 390`）；日期 `weight(1f)` 右对齐吸收弹性宽度，中英文均不换行。
- **证据**：`AddActivity.kt:376-392`；日期格式 `LocaleHelper.yearMonthDay`（中文 `yyyy年M月d日` / 英文 `MMM d, yyyy`，core 未改）。
- **待 CI 核验**：中英文两套语言下日期行不折行、不溢出胶囊（需 emulator 截图 + 双语言跑查）。
- 结论：**DONE**。

### V5. Dashboard 引语（去白卡 / 居中 / 衬线 / 署名右对齐）

- **改前（现状核对）**：`QuoteBlock` 无 `Card`、无背景色填充，直接落在页面底色上；正文 `QuoteFamily`（= `FontFamily.Serif`）斜体、`TextAlign.Center`；署名 `QuoteFamily`、`TextAlign.End`；装饰引号居中。
- **改后**：三项要求逐项核对已满足，未再引入不透明卡片底色；未传 `base = Tok.card`。
- **证据**：`Dashboard.kt:161-185`（引号 L166-171 / 正文 L172-178 / 署名 L179-183）；`QuoteFamily` 定义 `Tokens.kt`（`FontFamily.Serif`）。
- **待 CI 核验**：引语无白卡托底、正文居中、署名贴右（需 emulator 截图）。
- 结论：**已满足（DONE，本阶段复核确认，未改代码）**。

### V6. 右上「布局」按钮不误跳设置

- **改前（现状核对）**：右上角 `SquareBtn` 的 `onClick = { editing = !editing }`，切换 Dashboard 本地编辑态（`setDashOrder` / `setDashHidden` 那套），**不导航到 Settings**；左侧头像圆钮才是进入设置的入口。
- **改后**：保留该行为，未把 onClick 改路由。
- **证据**：`Dashboard.kt:106-111`（布局钮）；编辑态回写 `Dashboard.kt:119-137`（`st.setDashOrder` / `st.toggleDashHidden`）；吸顶栏右侧对 Dashboard 留空 `Spacer`（`AppShell.kt:481`）。
- **待 CI 核验**：点布局钮只进入 / 退出编辑态，不弹出设置页（需 emulator 截图）。
- 结论：**已满足（DONE，本阶段复核确认，未改代码）**。

### V7. 吸顶标题渐变羽化 / 玻璃背板

- **选型**：选 **玻璃背板（GlassSurface）**，未用渐变 Brush。理由：全站已是液态玻璃体系，背板对身后采样画面做低 alpha 白罩 + 模糊，底部 24dp 圆角向下羽化，比一条硬渐变更统一；且不引入不透明白块。
- **现状核对**：`StickyTopBar` 背板为 `GlassSurface`（`AppShell.kt:440-448`），`role = GlassRole.Bar`，向下延伸 88dp 羽化范围，底部 `RoundedCornerShape(bottomStart/End = 24.dp)`；`base = Tok.bg.copy(alpha = 0.55f)` 为半透明底色，**不是** `Tok.card` 不透明白块。
- **证据**：`AppShell.kt:439-448`；背板随吸顶 alpha 一起滑入（`AppShell.kt:411-417, 434-437`）。
- **待 CI 核验**：吸顶后标题与上滑内容之间无硬边，背板下缘羽化自然（需 emulator 截图）。
- 结论：**已满足（DONE，本阶段复核确认，未改代码）**。

---

## 二、6 项交互动效（先判 已做 / 未做 / 做了一半，只补缺）

### M1. 推入转场 + 左缘跟手返回

- **现状核对（已做，复核生效）**：
  - 推入：`AnimatedContent` 内 `slideInHorizontally`（新页 100%→0）+ `slideOutHorizontally`（旧页 0→-¼ 宽），弹簧 `UiMotion.pushDampingRatio / pushStiffness`（`AppShell.kt:216-237`）。
  - 跟手：左缘 24dp 起手区，`dragX.snapTo(dragX.value + delta)` 1:1 跟随手指，`translationX = dragX.value`（`AppShell.kt:295-300, 261`）。
  - 松手判定：位移 > 屏宽 30% 或速度 > 800dp/s → 关闭；否则弹簧回弹（`AppShell.kt:308-317`）。
  - 派发：收栈经 `LocalOnBackPressedDispatcherOwner` 的 `onBackPressedDispatcher.onBackPressed()`，手势层不直接改路由；dispatcher 缺失才回退 `st.pop()`（`AppShell.kt:198, 314`）。
- **本阶段未改**。
- **证据**：`AppShell.kt:198-201, 216-237, 293-321`。
- **遗留（交回上层）**：`PushInMs/PushOutMs/TabInMs/NavWidthMs` 与四条自定义 easing 为旧版遗留常量，现网转场实际走 `UiMotion` 弹簧，未消费这些 ms；core `Motion` 暂无对应时长/曲线，见第三节清单。
- **待 CI 核验**：进子页有右推左入；左缘拖动页面跟手、松手快扫关闭、慢拖回弹（需 emulator 手势回放）。
- 结论：**DONE（转场 + 跟手 + 派发链路均已生效）**。

### M2. 气泡锚点弹性展开

- **现状核对**：`BubbleOverlay` 入场 `fadeIn + scaleIn`（0.6→1），退场 `scaleOut` 回锚点，弹簧 `bubbleDampingRatio 0.78 / bubbleStiffness 420`（`Interactions.kt:155-196`）；不是从屏幕中央淡入。
- **本阶段补缺**：弹性原点原先写死 `TransformOrigin(1f, 0f)`（右上）；现按 `anchor` 对齐方式取原点——右上 `(1,0)`、上中 `(0.5,0)`、左上 `(0,0)`（`Interactions.kt:179-191`），上中锚点的滚轮不再从错误的右上角原点缩放。
- **做了一半（PARTIAL）**：浮层当前对齐到屏幕角/中 + 固定 `padding` 偏移（类型菜单 `AddActivity.kt:283-289`，滚轮 `AddActivity.kt:307-314`），**尚未取触发控件的真实坐标做像素级锚定**。`UiBridge` 未带触发几何（`UiBridge.kt:25-89`），要做到“从触发控件位置展开”需在桥接层补控件坐标；该改动跨内容层/浮层，且部分触发控件属另一 agent 文件域，本轮未扩。
- **证据**：`Interactions.kt:137-196`；调用点 `AddActivity.kt:276-315`。
- **待 CI 核验**：菜单/滚轮从对应角/侧弹性展开，缩放方向与锚点一致（需 emulator 截图）。
- 结论：**PARTIAL**（弹簧弹性 + 角锚点已具备；触发控件真实坐标锚定待桥接层补几何）。

### M3. Sheet 跟手 / 甩动关闭 / 背景 0.96

- **现状核对（已做，复核生效）**：
  - 跟手：`BottomSheetHost` 竖直拖动 `offsetY.snapTo(...)` 实时跟随（`Interactions.kt:225-229, 247-251`）；`TimerSheet` 自带同款拖拽（`TimerSheet.kt:91-95, 119-129`）。
  - 甩动：速度 > 1200dp/s 或下拉 > 面板高 40% → 关闭；未达阈值弹簧回弹，不硬跳（`Interactions.kt:255-269`；`TimerSheet.kt:122-128`）。
  - 背景缩放：`UiMotion.backdropScaleClosed = 0.96f`（`Interactions.kt:73`）；AppShell 内容层 `scaleX/scaleY = backdropScale`，计时面板打开时 1.0→0.96（`AppShell.kt:156-163, 173-176`）。
- **本阶段未改**。
- **证据**：`Interactions.kt:202-275`；`AppShell.kt:155-179`；`TimerSheet.kt:112-130`。
- **待 CI 核验**：下拉跟手、快甩关闭、回弹；面板打开时背景内容缩到 0.96（需 emulator 手势回放 + 截图）。
- 结论：**DONE**。

### M4. Tab 液态滑块

- **现状核对（已做，复核生效）**：`GlassTabIndicator` 已被底栏使用（`BottomCluster.kt:167-174`）；位移由 `morph` 0→1 在旧/新槽位间插值，中段拉伸、末端回弹，同一条 `Motion.morph` 驱动，**无淡入淡出跨位**（`Glass.kt:326-368`）。收起态（compact）导航 pill 收窄到 62dp、只留当前 tab，滑块随之上屏条件关闭（`BottomCluster.kt:166-174`）。
- **本阶段未改**。
- **证据**：`BottomCluster.kt:95-110, 167-174`；`Glass.kt:327-367`。
- **待 CI 核验**：切 tab 选中片连续滑到新槽位、不闪烁不交叉淡入（需 emulator 截图/录屏）。
- 结论：**DONE**。

### M5. 触觉反馈（Haptics）

- **现状核对**：
  - 切 tab：`NavItem` 点击 `navHaptics.tick()`（`BottomCluster.kt:390-393`）。
  - 主操作：播放/暂停 `haptics.click()`（`BottomCluster.kt:260`；`TimerSheet.kt:245`）；FAB 主操作 `Atoms.kt:435`。
  - 滚轮/分段：各 wheel/segment 已接 `tick()`（AddActivity/TaskSheets/Settings/ActivityParts，非本域文件，未改）。
- **本阶段补缺**：计时**相位完成**触觉——`TimerSheet` 观察 `st.timerPhase` 跳变，相位边界且计时仍在运行时给一次 `haptics.tick()`，初始相位不触发（`TimerSheet.kt:105-111`）。
- **未覆盖（说明）**：任务书所列“长按拖拽开始/结束”在本域 7 文件内**没有长按拖拽手势**（本域拖拽为 Sheet 竖直拖动、左缘返回、时间线横向拖动，均非 long-press drag）；拖拽开始/结束触觉落在任务列表/排序等另一 agent 文件域，本轮未扩。
- **证据**：`TimerSheet.kt:105-111`；触觉出口 `Interactions.kt:94-110`（`LocalHapticFeedback`）。
- **待 CI 核验**：相位切换时机有轻震动；切 tab 有触点反馈（需真机/模拟器振动通道，CI 若不接振动通道只能核代码路径）。
- 结论：**PARTIAL**（tab / 相位 / 主操作已接；长按拖拽触觉在本域无对应手势）。

### M6. tnum（等宽数字）

- **现状核对**：计时胶囊、计时面板、添加活动滚轮/时间条/时长等数字 `Text` 已带 `tnumStyle`（`Interactions.kt:120-123` 定义；`fontFeatureSettings = "tnum"`）。
- **本阶段补缺**：Dashboard 时间线此前两处数字未挂 tnum——
  - 整点刻度 `%02d:00`（`Dashboard.kt:346-350`）→ 补 `style = tnumStyle`（`Dashboard.kt:348`）；
  - 记录胶囊起止/时长文案（`Dashboard.kt:360-364`）→ 补 `style = tnumStyle`（`Dashboard.kt:363`）。
- **证据**：`Dashboard.kt:346-350, 360-364`；`tnumStyle` 定义 `Interactions.kt:120-123`。
- **待 CI 核验**：秒/分跳动时数字位宽稳定、不左右抖动（需 emulator 录屏）。
- 结论：**DONE**。

---

## 三、本域规范收口（第三部分）

### 3.1 写死颜色（规则 3）

| 文件:行 | 改前 | 改后 |
|---|---|---|
| `BottomCluster.kt:384`（旧 381） | `else Color(0xFF6B7280)` 图标未选中色 | 抽为文件顶私有常量 `NavInactiveTint = Color(0xFF6B7280)`（`BottomCluster.kt:78`），两处引用 |
| `BottomCluster.kt:415`（旧 412） | `else Color(0xFF6B7280)` 文字未选中色 | 同上 `NavInactiveTint` |

- 说明：`#6B7280` 为 §3b 实测未选中灰，`Tok` 灰阶（sub/faint/faintStrong/muted）未覆盖此明度；按规则 §3.2b 逃生舱以文件顶命名常量落地，待 `Tokens.kt` 补对应灰阶令牌后回收。
- 引语两色 `QuoteMarkColor 0xFF9AA0A6` / `QuoteTextColor 0xFF54585E`（`Dashboard.kt:64-65`）本就是文件顶 `private val` 命名常量，规则 3 放行；一并登记待 Tok 补令牌。
- 本域**未**再引入 `base = Tok.card`（已全量 grep 复核为 0 处）。

### 3.2 写死动效（规则 5）

| 文件:行 | 改前 | 改后 |
|---|---|---|
| `AddActivity.kt:320` | `tween(300, easing = CubicBezierEasing(0.16f,1f,0.3f,1f))` | 曲线改引 `Motion.morph`；时长 300ms 无对应 Motion 常量，保留待补（见 3.4） |
| `AddActivity.kt:320 / 321` | `tween(220)` 两处 | 改引 `Motion.tabInMs`（220，与 `Motion.tabInMs` 等值） |
| `AddActivity.kt:321` | `fadeOut(tween(160))` | 160ms 无对应 Motion 常量，保留待补 |
| `AppShell.kt:103`（旧 103） | `TabInMs = 220` 写死 | 改引 `Motion.tabInMs` |

### 3.3 letterSpacing（规则 20）

- 已走 `Tok.ls*` 的赋值（`Dashboard.kt:116 lsH1 / 266 lsDayTtl`、`TasksOverview.kt:77 lsH1 / 202 lsScNum`、`AppShell.kt:471 lsCardTitle`、`BottomCluster.kt:239` 胶囊时间）：规则 20 口径下屏幕层直接赋字距仍属待收口项；`Tokens.Type` 当前只提供按语言的 `0 / -0.2sp`，表达不了设计稿的负字距，需 core 侧扩充 Type 排版出口后回收。
- 裸字距数值（无 Tok 对应）：

| 文件:行 | 现值 | 建议新增 Tok 令牌 |
|---|---|---|
| `Dashboard.kt:169` | `(-4).sp`（引语装饰引号） | `Tok.lsQuoteMark = -4.sp` |
| `Dashboard.kt:175` | `0.1.sp`（引语正文） | `Tok.lsQuoteText = 0.1.sp` |
| `Dashboard.kt:304` | `0.4.sp`（统计格标签） | `Tok.lsStatLabel = 0.4.sp` |
| `BottomCluster.kt:239` | `(-0.5).sp`（计时胶囊时间） | `Tok.lsCapsuleTime = -0.5.sp` |

### 3.4 待交回上层的缺令牌 / 缺 Motion 常量清单（本域修不动项）

**颜色（Tokens.kt 新增）**
- 未选中导航灰 `#6B7280`（现 `BottomCluster.NavInactiveTint`）。
- 引语引号灰 `#9AA0A6`（现 `Dashboard.QuoteMarkColor`）。
- 引语正文灰 `#54585E`（现 `Dashboard.QuoteTextColor`）。

**Motion（Tokens.kt `Motion` 对象新增；core 本轮禁止改，故先在 ui 内保留）**
- 推入入曲 `CubicBezierEasing(0.32,0.72,0,1)`、推入出曲 `CubicBezierEasing(0.4,0,0.6,1)`、tab 入曲 `CubicBezierEasing(0.25,0.8,0.35,1)`、导航宽度曲 `CubicBezierEasing(0.3,0.9,0.3,1)`（`AppShell.kt:98/100/102/104`）。
- 推入入时长 340ms、推入出时长 260ms、导航宽度时长 340ms（`AppShell.kt:99/101/105`）。
- 添加活动放弃胶囊：入场 300ms、退场淡出 160ms（`AddActivity.kt:320/321`）。
- `Interactions.UiMotion` 局部弹簧/阈值参数（push 0.92/360、edgeZone 24dp、关闭宽比 0.30、关闭速度 800、bubble 0.78/420/0.6、sheet 速度 1200/高比 0.40/回弹 0.85/320、backdrop 0.96、tab 0.76/350）—— 待 core `Motion` 统一登记后回收。

### 3.5 未触碰 / 禁改项核对

- 未改 `core/`、`MainActivity.kt`、`Glass.kt`、`Atoms.kt`、`Hint.kt`；未改 `SettingsScreen/TaskSheets/ActivityExtras/TaskDetail/ActivityScreen/TaskListScreens/SearchScreen/Onboarding/NewTask`。
- `AppShell.kt` 的 `BackHandler` / `canGoBack` / `hideCluster` / `LocalBackdrop provides backdrop` / `Modifier.layerBackdrop` 一行未动；仅改浮层布局与动效参数。
- 未把颜色块做成圆形；未写死数字冒充数据；所有时间/计数均由 `st` / core 派生。

---

## 四、需要 CI emulator 截图核验的项（本机无 kvm / 无设备）

1. V1 四卡图标 27dp 左上、不压左下标签。
2. V2 滚动到「已删除」行时箭头不被 FAB 遮挡。
3. V3 收起态 `05:00` 五位完整、不被播放钮裁切。
4. V4 中英文日期行单行不折行、不溢出。
5. V5 引语无白卡托底、正文居中、署名右对齐。
6. V6 布局钮只切编辑态、不跳设置。
7. V7 吸顶背板下缘羽化、无硬边。
8. M1 推入转场 / 左缘跟手 / 快扫关闭 / 回弹。
9. M2 气泡从对应角弹性展开、原点方向正确。
10. M3 Sheet 跟手甩动 + 背景缩到 0.96。
11. M4 Tab 滑块连续滑动、不交叉淡入。
12. M6 等宽数字跳动不抖宽。

> 以上“视觉变好”的结论均未经真机/截图确认；本机仅完成编译、单测与静态检查闭环。

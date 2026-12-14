# 规范闸门 FAIL 分诊台账（LINT_TRIAGE）

> 配套检查器：`tools/spec_lint.py`（Python3 标准库，无第三方依赖）。
> 本台账把闸门当前全部 FAIL 逐条拆成两类：
>
> - **误报 → 已在解析层修正**：判定逻辑不把它当违规，源码无需改动；
> - **真违规 → 待上层在源码收口**：保留规则、文件:行、具体问题，由后续源码改造逐条清零。
>
> 本轮**未使用任何单行 inline 豁免**（无 `// spec-lint:ignore` 一类标记）；全部放行都来自解析层的上下文识别规则。单行豁免计数：**0（≤3，满足约束）**。

## 1. 本轮解析层改了什么（判定口径）

只动判定 / 解析逻辑，五条目标规则（3 写死颜色、5 写死动效、15 中文泄漏、16 文案字面量直出、20 letterSpacing 收口）一条不少、未整条降级为 WARN。

### 1.1 规则 15「中文泄漏」上下文识别

**面向用户、会渲染到界面的入口（出现中文 = 真违规，必须走 strings 资源）：**
- Compose：`Text("…")`、`text = "…"`、`placeholder = "…"`、`contentDescription = "…"`；
- 框架对话框：`AlertDialog` 的 `setTitle(…)` / `setMessage(…)` / `setPositiveButton(…)` / `setNegativeButton(…)`。

**内部消息（允许出现在代码里，解析层放行）：**
- **异常 / 断言消息**：`throw …`、`require(…)`、`check(…)`、`error(…)`、`assert(…)`、`fail(…)`，以及异常构造器（`IllegalArgumentException` / `IllegalStateException` / `RuntimeException` / `Exception`）。字符串只进崩溃栈 / 断言，不显示给用户。典型例：`core/Json.kt` 解析器 `fail("期望 ',' 或 ']'")`。
- **日志消息**：`Log.x(…)`、`WarnLog.x(…)`、`Logger.x(…)`、`println(…)`。字符串只进 logcat，不面向用户。典型例：`core/*Repository.kt` 迁移坏行时的 `WarnLog.w(TAG, "跳过…")`。

判定为**行级尽力而为**：一行内命中上述内部调用上下文即放行；同一行混写 UI 入口与内部调用时仍按内部上下文放行（已知边界，由人工在本台账复核）。

### 1.2 规则 5「写死动效」注释续行豁免

KDoc / 块注释的续行（整行 `*` 开头）与 `//` 行注释、`/*` 开头行不再参与动效正则匹配，避免把注释里**描述**的参数（如 `spring(damping 0.78, stiffness 420)`）误判成代码里的写死动效。

### 1.3 规则 16「文案字面量直出」解析收窄

- **剪贴板元数据入口**放行：`ClipData.newPlainText(…)` / `newHtmlText(…)` 的字符串是 clip 标签，不渲染到界面，不算文案直出。
- **纯数字 / 空占位值**不算需要本地化的文案：字面量不含中文也不含拉丁字母（纯数字、空白、空串）时不报；只有含文案（中文或字母）的字面量才要求 `stringResource`。

### 1.4 规则 20「letterSpacing 收口」口径（未改判定，登记备查）

§9.5 口径：**屏幕里不得直接写 `letterSpacing`**，字距只能在 `Tokens.Type` 内按 `Lang` 取两套（`Type.letterSpacing(lang)` / `Type.spacing(...)`）。`Tok.lsXxx` 令牌仅供 `Tokens.kt` 内部组装 `TextStyle` 使用；屏幕直接 `letterSpacing = Tok.lsXxx` 仍属真违规，应改为消费 `Type` 排版样式。

## 2. 计数对照（真实运行，见 evidence/lint_parse.log）

| 规则 | 改前 FAIL | 改后 FAIL | 其中误报（解析层修正） | 其中真违规（待源码收口） |
|---|---:|---:|---:|---:|
| 3 写死颜色 | 8 | 8 | 0 | 8 |
| 5 写死动效 | 10 | 9 | 1 | 9 |
| 15 中文泄漏 | 19 | 6 | 13 | 6 |
| 16 文案字面量直出 | 2 | 0 | 2 | 0 |
| 20 letterSpacing 收口 | 11 | 11 | 0 | 11 |
| **合计** | **50** | **34** | **16** | **34** |

- WARN：改前 873，改后 873（未动任何 WARN 规则，无整条降级）。
- 退出码：改前 1，改后 1（仍有真违规，闸门未通过，符合预期）。

## 3. 逐条分诊明细

### 3.1 规则 3 写死颜色（8 条，全部真违规）

| # | 文件:行 | 命中片段 | 归类 | 待办（源码收口方向） |
|---:|---|---|---|---|
| 1 | ui/screens/SettingsScreen.kt:336 | `ambientColor = Color(0xFF0A0E16).copy(alpha = 0.26f)` | 真违规 | 颜色取 `Tokens.kt` 令牌或 `st.palette`；不得在屏幕写 `Color(0x…)` |
| 2 | ui/screens/SettingsScreen.kt:337 | `spotColor = Color(0xFF0A0E16).copy(alpha = 0.08f)` | 真违规 | 同上 |
| 3 | ui/screens/TaskSheets.kt:98 | `ambientColor = Color(0xFF0A0E16).copy(alpha = 0.26f)` | 真违规 | 同上 |
| 4 | ui/screens/TaskSheets.kt:99 | `spotColor = Color(0xFF0A0E16).copy(alpha = 0.08f)` | 真违规 | 同上 |
| 5 | ui/screens/TaskSheets.kt:168 | `ambientColor = Color(0xFF101828).copy(alpha = 0.1f)` | 真违规 | 同上 |
| 6 | ui/screens/TaskSheets.kt:169 | `spotColor = Color(0xFF101828).copy(alpha = 0.1f)` | 真违规 | 同上 |
| 7 | ui/shell/BottomCluster.kt:381 | `val iconTint = if (active) palette.accent else Color(0xFF6B7280)` | 真违规 | 非激活态灰取 Tokens 灰阶令牌（如 `Tok.faint`），不写 `0xFF6B7280` |
| 8 | ui/shell/BottomCluster.kt:412 | `color = if (active) Tok.ink else Color(0xFF6B7280)` | 真违规 | 同上 |

### 3.2 规则 5 写死动效（10 条：9 真违规 + 1 误报）

| # | 文件:行 | 命中片段 | 归类 | 判定依据 / 待办 |
|---:|---|---|---|---|
| 1 | ui/common/Glass.kt:275 | `infiniteRepeatable(tween(3500, easing = LinearEasing))` | 真违规 | 时长 3500ms 写死；改取 `Motion` 令牌 |
| 2 | ui/common/Glass.kt:284 | `animateTo(1f, tween(380, easing = Motion.morph))` | 真违规 | 时长 380ms 写死；曲线已取令牌，时长仍需收口到 `Motion` |
| 3 | ui/common/Interactions.kt:132 | KDoc 续行：`spring(damping 0.78, stiffness 420)` | **误报** | 位于 KDoc 注释内，是对设计参数的文字描述、不是可执行代码；解析层跳过注释续行，源码无需改 |
| 4 | ui/screens/AddActivity.kt:320 | `slideInVertically(tween(300, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))` | 真违规 | 时长 300ms 与自定义曲线均写死；改 `Motion` 令牌曲线 / 时长 |
| 5 | ui/screens/AddActivity.kt:320 | 同行 `CubicBezierEasing(0.16f, 1f, 0.3f, 1f)` | 真违规 | 自定义贝塞尔曲线收口到 Tokens Motion |
| 6 | ui/screens/AddActivity.kt:321 | `slideOutVertically(tween(220)) { -it } + fadeOut(tween(160))` | 真违规 | 时长 220 / 160ms 写死；改 `Motion` 令牌 |
| 7 | ui/shell/AppShell.kt:94 | `internal val PushInEasing: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)` | 真违规 | 自定义曲线收口到 Tokens Motion |
| 8 | ui/shell/AppShell.kt:96 | `internal val PushOutEasing: Easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)` | 真违规 | 同上 |
| 9 | ui/shell/AppShell.kt:98 | `internal val TabInEasing: Easing = CubicBezierEasing(0.25f, 0.8f, 0.35f, 1f)` | 真违规 | 同上 |
| 10 | ui/shell/AppShell.kt:100 | `internal val NavWidthEasing: Easing = CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)` | 真违规 | 同上 |

### 3.3 规则 15 中文泄漏（19 条：13 误报 + 6 真违规）

#### 3.3.1 误报（内部异常 / 日志，解析层放行）

| # | 文件:行 | 命中片段 | 归类 | 放行依据 |
|---:|---|---|---|---|
| 1 | core/Json.kt:85 | `else -> p.fail("期望 ',' 或 ']'")` | 误报 | 解析器内部异常消息（`fail(…)`），不渲染到界面 |
| 2 | core/Json.kt:113 | `else -> p.fail("期望 ',' 或 ']'")` | 误报 | 同上 |
| 3 | core/Json.kt:130 | `if (next() != c) fail("期望 '$c'")` | 误报 | 同上 |
| 4 | core/Json.kt:133 | `throw IllegalArgumentException("JSON 解析失败 @$pos: $msg")` | 误报 | `throw` + 异常构造器内部消息 |
| 5 | core/Json.kt:151 | `else -> fail("期望 ',' 或 '}'")` | 误报 | `fail(…)` 内部异常消息 |
| 6 | core/Json.kt:172 | `else -> fail("期望 ',' 或 ']'")` | 误报 | 同上 |
| 7 | core/Json.kt:184 | `for (c in lit) if (next() != c) fail("字面量损坏")` | 误报 | 同上 |
| 8 | core/Json.kt:193 | `return raw.toDoubleOrNull() ?: fail("数字损坏: $raw")` | 误报 | 同上 |
| 9 | core/Json.kt:217 | `else -> fail("非法转义")` | 误报 | 同上 |
| 10 | core/Json.kt:219 | `c.code < 0x20 -> fail("字符串内非法控制字符")` | 误报 | 同上 |
| 11 | core/TaskRepository.kt:80 | `WarnLog.w(TAG, "跳过损坏任务: $line")` | 误报 | 日志消息，只进 logcat |
| 12 | core/TaskRepository.kt:117 | `WarnLog.w(TAG, "跳过回收站损坏条目: $line")` | 误报 | 同上 |
| 13 | core/ActivityRepository.kt:72 | `WarnLog.w(TAG, "跳过损坏记录: $line")` | 误报 | 同上 |

#### 3.3.2 真违规（待源码收口）

| # | 文件:行 | 命中片段 | 归类 | 待办（源码收口方向） |
|---:|---|---|---|---|
| 1 | core/CrashLog.kt:59 | `.setTitle("上次崩溃")` | 真违规 | 崩溃兜底对话框标题，面向用户；应走 strings 资源。若 §9.1 后续对崩溃兜底开显式豁免，需在本台账登记豁免理由 |
| 2 | core/CrashLog.kt:60 | `.setMessage(summary.take(600) + "\n\n（完整堆栈已保存，可复制发给开发者）")` | 真违规 | 对话框文案，中文提示部分走 strings 资源（占位符组装） |
| 3 | core/CrashLog.kt:61 | `.setPositiveButton("复制堆栈") { _, _ -> … }` | 真违规 | 按钮文案走 strings 资源 |
| 4 | core/CrashLog.kt:65 | `.setNegativeButton("关闭并清除") { _, _ -> … }` | 真违规 | 按钮文案走 strings 资源 |
| 5 | ui/screens/TaskDetail.kt:246 | `return if (zh) "${m}月${d}日" else …` | 真违规 | 日期格式化收口到 `LocaleHelper`；中文/英文日期不得在屏幕拼字符串 |
| 6 | ui/screens/TaskSheets.kt:398 | `return if (zh) "${y}年${m}月" else …` | 真违规 | 同上 |

### 3.4 规则 16 文案字面量直出（2 条，全部误报）

| # | 文件:行 | 命中片段 | 归类 | 放行依据 |
|---:|---|---|---|---|
| 1 | core/CrashLog.kt:63 | `ClipData.newPlainText("crash", text)` | 误报 | 剪贴板 clip 标签元数据，不渲染到界面；且为英文标签，解析层按剪贴板入口放行 |
| 2 | ui/screens/ActivityExtras.kt:122 | `placeholder = "25"` | 误报 | 纯数字占位值（默认分钟数），不含需本地化的文案；无需字符串资源。若产品要提示文案（如“分钟”），须另走 strings 资源 |

### 3.5 规则 20 letterSpacing 收口（11 条，全部真违规）

| # | 文件:行 | 命中片段 | 归类 | 待办（源码收口方向） |
|---:|---|---|---|---|
| 1 | ui/screens/ActivityExtras.kt:584 | `letterSpacing = Tok.lsH1,` | 真违规 | 屏幕不写 `letterSpacing`；改为消费 `Type` 排版样式（`Type.letterSpacing(st.lang)`） |
| 2 | ui/screens/Dashboard.kt:116 | `letterSpacing = Tok.lsH1, color = Tok.ink,` | 真违规 | 同上 |
| 3 | ui/screens/Dashboard.kt:169 | `letterSpacing = (-4).sp,` | 真违规 | 裸字距数值；改 `Type` 样式 |
| 4 | ui/screens/Dashboard.kt:175 | `fontSize = Tok.quote, lineHeight = 30.sp, letterSpacing = 0.1.sp,` | 真违规 | 裸字距数值；改 `Type` 样式 |
| 5 | ui/screens/Dashboard.kt:266 | `letterSpacing = Tok.lsDayTtl,` | 真违规 | 同 #1 |
| 6 | ui/screens/Dashboard.kt:304 | `letterSpacing = 0.4.sp, color = Tok.faint,` | 真违规 | 同 #3 |
| 7 | ui/screens/TaskDetail.kt:120 | `letterSpacing = (-0.2).sp,` | 真违规 | 同 #3 |
| 8 | ui/screens/TasksOverview.kt:77 | `letterSpacing = Tok.lsH1,` | 真违规 | 同 #1 |
| 9 | ui/screens/TasksOverview.kt:202 | `letterSpacing = Tok.lsScNum,` | 真违规 | 同 #1 |
| 10 | ui/shell/AppShell.kt:461 | `letterSpacing = Tok.lsCardTitle,` | 真违规 | 同 #1 |
| 11 | ui/shell/BottomCluster.kt:236 | `letterSpacing = (-0.5).sp,` | 真违规 | 同 #3 |

## 4. 待源码收口的真违规汇总（下游按此逐行改）

- 规则 3：8 条（见 3.1，全部颜色写死）。
- 规则 5：9 条（见 3.2，Glass 2、AddActivity 3、AppShell 4）。
- 规则 15：6 条（见 3.3.2，CrashLog 4、TaskDetail 1、TaskSheets 1）。
- 规则 20：11 条（见 3.5）。
- 规则 16：0 条。

> 说明：本台账只负责把误报与真违规分清楚；真违规必须由 Kotlin 源码改造收口，不在闸门工具内清零。

---

## 5. 第二轮：源码侧字面量收口进展（本轮更新）

> 快照口径见 `docs/evidence/lint_clear.log`。本轮只改允许文件域；闸门脚本 `tools/spec_lint.py` 未改，规则一条未删、未整条降级。单行 inline 豁免累计仍为 **0**。

### 5.1 已收口条目（本任务文件域，14 条 FAIL + 1 条字面量占位）

| 原规则 | 文件:行 | 改法（文件:行 → 收口方式） |
|---|---|---|
| 3 写死颜色 | ui/screens/SettingsScreen.kt:336 | `Color(0xFF0A0E16).copy(alpha = 0.26f)` → `SheetShadow.copy(alpha = 0.26f)`；`SheetShadow` 为 `ui/common/Atoms.kt` 既有投影色常量（原值即 `0xFF0A0E16`），视觉零差异 |
| 3 写死颜色 | ui/screens/SettingsScreen.kt:337 | 同上 → `SheetShadow.copy(alpha = 0.08f)` |
| 3 写死颜色 | ui/screens/TaskSheets.kt:98 | → `SheetShadow.copy(alpha = 0.26f)` |
| 3 写死颜色 | ui/screens/TaskSheets.kt:99 | → `SheetShadow.copy(alpha = 0.08f)` |
| 3 写死颜色 | ui/screens/TaskSheets.kt:168 | `Color(0xFF101828).copy(alpha = 0.1f)` → `hair(0.1f)`；`hair(…)` 为 `Atoms.kt` 既有 `HairShadow(0xFF101828)` 封装，视觉零差异 |
| 3 写死颜色 | ui/screens/TaskSheets.kt:169 | 同上 → `hair(0.1f)` |
| 15 中文泄漏 | core/CrashLog.kt:59 | `.setTitle("上次崩溃")` → `.setTitle(activity.getString(R.string.crash_title))`；非 Composable 上下文，持 `Activity` 走 `getString`（资源 `crash_title`：上次崩溃 / Last crash） |
| 15 中文泄漏 | core/CrashLog.kt:60 | 中文提示尾巴 → `activity.getString(R.string.crash_message)`；堆栈摘要 `summary` 为异常原文，不翻译 |
| 15 中文泄漏 | core/CrashLog.kt:61 | `.setPositiveButton("复制堆栈")` → `activity.getString(R.string.crash_copy)` |
| 15 中文泄漏 | core/CrashLog.kt:65 | `.setNegativeButton("关闭并清除")` → `activity.getString(R.string.crash_close)` |
| 15 中文泄漏 | ui/screens/TaskDetail.kt:246 | `"${m}月${d}日"` → `stringResource(R.string.detail_due_day, m, d)`；en 分支仍取月份缩写语言数据 `DetailEnMonths` |
| 15 中文泄漏 | ui/screens/TaskSheets.kt:398 | `"${y}年${m}月"` → `stringResource(R.string.sheet_month_year, y, m)`；en 分支仍取 `EnMonths` |
| 20 letterSpacing | ui/screens/TaskDetail.kt:120 | 裸 `(-0.2).sp` → `Type.letterSpacing(st.lang)`（§9.5 两套语言字距入口） |
| 20 letterSpacing | ui/screens/ActivityExtras.kt:584 | `Tok.lsH1` → `Type.letterSpacing(st.lang)`（屏幕不直写字距，消费 `Type` 入口） |
| 16 字面量直出 | ui/screens/ActivityExtras.kt:122 | `placeholder = "25"` → `placeholder = stringResource(R.string.act_add_duration_hint)`；纯数字占位值，已成对进 `strings.xml` / `values-en/strings.xml` |

新增资源（中英成对，`res/values/strings.xml` ↔ `res/values-en/strings.xml`）：
`crash_title`、`crash_message`、`crash_copy`、`crash_close`、`detail_due_day`、`sheet_month_year`、`act_add_duration_hint`。

### 5.2 仍未解决条目（归属并行收口方，本轮未越界改动）

改后快照剩余 15 条 FAIL，全部不在本任务文件域；明细与归属见 `docs/evidence/lint_clear.log` §2.1：

| 归属 | 文件 | 剩余规则 |
|---|---|---|
| 并行 agent（视觉/动效） | ui/screens/AddActivity.kt | 5 写死动效（tween 时长 / 自定义曲线） |
| 并行 agent（导航栈/外壳） | ui/shell/AppShell.kt | 5 写死动效（4 条自定义曲线）、20 letterSpacing（1 条） |
| 并行 agent（视觉） | ui/screens/Dashboard.kt | 20 letterSpacing（5 条） |
| 并行 agent（任务总览） | ui/screens/TasksOverview.kt | 20 letterSpacing（2 条） |
| 并行 agent（底栏） | ui/shell/BottomCluster.kt | 20 letterSpacing（1 条） |

### 5.3 需要上游统一新增的令牌（本轮未自行加到 Tokens.kt / Motion.kt）

本轮收口**未新增颜色 / 动效令牌**；字距按 §9.5 走 `Type.letterSpacing(lang)`。

- **建议（可选）标题排版样式令牌**：h1 标题原紧排 `Tok.lsH1 = -1.0sp`，本轮以 `Type.letterSpacing(lang)`（EN -0.2sp / ZH 0）替代；若设计要求 h1 保持 -1.0sp 紧排，建议上游在 `Tokens.Type` 增加标题样式令牌（如 `titleH1: TextStyle`，内部携带 `lsH1`），屏幕消费整套样式而不是直写 `letterSpacing`。拟用位置：`ActivityExtras.kt` 年度概览标题及其它 h1 标题。

### 5.4 构建与测试

- `./gradlew --offline :app:assembleDebug`：BUILD SUCCESSFUL（退出码 0）。
- `./gradlew --offline :app:testDebugUnitTest`：BUILD SUCCESSFUL；tests=80，failures=0，errors=0（与基线 80 个用例一致）。
- `python3 -m unittest tools/tests/test_spec_lint.py`：4 条用例 OK。

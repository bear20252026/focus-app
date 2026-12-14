# 本轮交付报告（2026-12-14）

依据：最新修订版需求 + GitHub Issue #1 第 2 条评论《架构重构、启动闪退修复 & AndroidLiquidGlass 接入指南》+ 设计稿颜色实测。
口径：**只认可复现证据（模拟器日志 / 门禁输出 / 构建退出码 / 出图），不认"静态分析认为没问题"。**

---

## 1. 启动闪退：已修复，且在真模拟器上验证通过

### 根因（三条，全部有代码级定位）
| # | 根因 | 位置 | 表现 |
|---|---|---|---|
| 1 | 无条件替换 Activity 的 baseContext | `MainActivity.attachBaseContext` 调 `LocaleHelper.wrap`，而 `wrap` 无条件 `createConfigurationContext`；`readSavedLang` 未存语言时默认 `Lang.ZH` | 每次冷启动都换 baseContext，丢 Display/主题资源关联 → Android 11+ 直接崩 |
| 2 | 图标 path 非法分隔符 | `Glyphs.kt` 4 处：Play `l.7.7-1.4`、Coffee `c.9-.9.9-1.6`、Star `6.2.9`、Hourglass `c0 1.4.7 2.4` | `PathParser` 首帧绘制抛 `IllegalArgumentException` → 秒退 |
| 3 | activity-alias 名字非法 | Manifest `android:name="Launcher1"`（裸名无包名），`ComponentName(context,"Launcher1")` | `setComponentEnabledSetting` 抛 `IllegalArgumentException` |

### 修法
- `LocaleHelper`：新增 `configFor()`，`SYSTEM` 或与 `configuration.locales[0]` 同语言时返回 `null`，`wrap()` 原样返回 base；`readSavedLang` 默认改 `Lang.SYSTEM`。
- `MainActivity.attachBaseContext`：不再替换 baseContext，改在 `super.attachBaseContext` **之前** `applyOverrideConfiguration(cfg)`（符合 ContextThemeWrapper 时序，只能调一次），`IllegalException` 静默跳过，整段 `runCatching` 兜底退回原 `newBase`。
- `Glyphs.kt`：4 处全部补空格分隔；`Glyph()` 解析包 `runCatching`，失败画空 + `Log.e` 打 d 串。
- Manifest 三个 alias 改 `.Launcher1/2/3`；`LauncherIcon.aliasFqcn()` 运行期补包名；`apply()` 包 `runCatching`。
- 新增 `core/CrashLog.kt`：默认异常处理器写 `filesDir/crash/last.txt` 后交回系统处理；下次启动用系统 `AlertDialog` 弹「上次崩溃」+ 复制堆栈。

### 真机验证证据（GitHub Actions，`reactivecircus/android-emulator-runner`）
- run：https://github.com/bear20252026/focus-app/actions/runs/49231336005 —— **两个 matrix 全绿**
- API 30：`Status: ok` / `LaunchState: COLD` / `TotalTime: 1688ms` / `pidof` 返回 `3131`
- API 34：`Status: ok` / `LaunchState: COLD` / `TotalTime: 3148ms`
- `logcat -d -b crash`：**两个版本都是空文件**（0 字节）
- `logcat -d '*:E'`：**无 `FATAL EXCEPTION`**
- 首帧截图：`docs/shots/ci/first-frame-api30.png`、`first-frame-api34.png`（320×640，标准差 69.4/69.5，890/904 种颜色 —— 真有内容，不是白屏）
- 判定脚本 `tools/ci_crash_check.py`（crash buffer / FATAL / CrashLog 落盘 / 首帧纯色四道断言）

### 顺带发现并修掉的仓库级隐患
仓库只提交过 **18/51 个 Kotlin、15/118 个资源**，`res/mipmap-*`（launcher 三套图标）与 `res/drawable/ic_bg_*.xml` 从未入库 → CI 必挂在 AAPT。已补入，并把 `.chk/ .scratch/ .tmp-vec/ docs/shots/ spike-backdrop/` 写进 `.gitignore`。

---

## 2. 依赖规范解禁（P0-3）

`docs/DEV_SPEC.md` 三处已改：
- §1 依赖表 → 「白名单制」，新增 **§1.1 依赖白名单**；
- 原「**禁止**新增任何第三方依赖」→ 白名单制，禁止清单收缩为 material-icons-extended / navigation-compose / hilt / dagger / accompanist；
- §6 红线第 5 条 → 「引入 §1.1 白名单外的新依赖」。

白名单已登记：`io.github.kyant0:backdrop:2.0.2`（液态玻璃，控件与浮层专用、正文禁用，APK +3.7MB）、传递依赖 `shapes:1.2.1`、`annotations:26.1.0`、`org.jetbrains.compose.*`；另补 `lifecycle-viewmodel-compose`。
**260 行硬红线已取消**，改为「按功能模块自然拆分，禁止为压行数阉割交互；超 600 行给拆分计划，超 900 行当轮拆」，`spec_lint.py` 的 `MAX_FILE_LINES` 同步改 900。
`tools/spec_lint.py` 的 `DEP_WHITELIST` 同步加 backdrop/shapes/viewmodel，并把 testImplementation 的 junit/paparazzi 与本地 jar（非 Maven 坐标）放行。

---

## 3. AppShell 双层图层架构（P0-4）

- 外层 `verticalScroll` 已删除；拆为 `ScreenContentLayer`（路由 + 转场）与 `GlassOverlayLayer`（状态栏 / 顶栏挂载点 / 底栏簇 / FAB / 弹层 / 提示行）。
- 9 个可滚动屏幕各自持有 `ScrollState`；顶部留状态栏+顶栏高度、底部留底栏+胶囊高度，卡片能从两者下方穿过。
- FAB 迁至 overlay `BottomEnd`：实测两帧包围盒均为 `x 390–422, y 764–796`，滚动前后完全一致。
- 转场曲线（tab-in / push-in 的 alpha、translateY、translateX、cubic-bezier）原样保留。
- 出图：`docs/shots/diff/arch/{cmp_dashboard,cmp_tasks,cmp_activity,cmp_settings,cmp_search,cmp_detail,cmp_t-all}.png`、`scroll_dashboard.png`、`scroll_tasks.png`；整页长图 `docs/shots/impl/*_full.png` 重出且无重叠/重复屏/尾部空白。
- 同 token 版本下逐屏像素差异 **0.00%**。
- **未完成（如实）**：① 各屏顶部圆钮/胶囊仍在内容列内随内容滚动，吸顶顶栏只预留了挂载点与 56dp 阈值通道，未落地；② 任务子页气泡菜单仍在内容层。

---

## 4. 图标全量转 Vector Drawable（P1-6）

- 44 个 `res/drawable/ic_*.xml`（42 主图标 + 2 混合层 `ic_tasks_fx` / `ic_book_fx`），24dp 视口、线宽 1.8–2dp、`strokeCap/Join=round`。
- `Glyphs.kt` 保留原始 d 串作对照基准但不再渲染；`Glyph()` 改 `painterResource` + `Image`；`Ico.*` 42 个签名一个没变。
- `tools/icon_gate.py`：**41/41 PASS**（面积比 0.829–0.997，错配率 0.008–0.131）。
- 像素：逐格最大错配率 0.0002（抗锯齿级），无走形/粗细变化/端点变方。
- 图：`docs/shots/diff/icons-contact-vector.png`、`icons-zoom-vector.png`、`icons-contact.png`、`icon-gate-report.txt`；映射表 `docs/shots/diff/ICON_VECTOR.md`。

---

## 5. 颜色按设计稿实测返工

### 12 主题色（实测 vs 旧值，全部更新）
`#55A5F8 #7E17ED #BC36E2 #E0406A #EC6865 #EC8E43 #F2BB4B #78B855 #000000 #7FB5F2 #6B70F6 #E56196`
（两端各 5×5 均值，与用户给定值偏差 ≤ RGB ±4，无一项推翻给定值）

### 基础色（新测，旧值也偏）
| 令牌 | 旧 | 实测 |
|---|---|---|
| ink | #111214 | **#000000**（设计稿字形核心纯黑） |
| sub | #8A8F98 | #87878B |
| line | #F0F2F4 | #E7E7E8 |
| chipBg | #F1F3F6 | #EBEBEC |
| danger | #E5484D | #DF433D |
| up | #3FBF6A | **#65C466**（旧值偏深） |
| bg | #F6F7F9 | #F7F7FA |
| 订阅卡 | — | #F7DC8F → #F4B53E |

### 应用层落地
- 四卡改 135° 极轻渐变：今日 `#F5CE75→#F7D589`、即将到期 `#CC6BE9→#D078EB`、全部 `#F0AD72→#F3BB88`、已完成 `#AEAEAE→#B7B7B7`；图标数字纯白。
- 分享大卡 `#67B1F9→#84C1FA`；FAB/主按钮 `Tok.fabBlue=#54A4F8`。
- 硬编码清理：`SearchScreen` 描边、`Dashboard` 时间线、`TaskDetail` 禁用底、`SettingsScreen` 推广卡端点全部改走 token。

### 门禁
`tools/color_gate.py`：两端 5×5 均值 + **ΔE00 ≤ 3**，**11 项全 PASS，退出码 0**：
bg 1.53 / cardToday 1.32 / cardDue 1.02 / cardAll 2.30 / cardDone 0.64 / shareCard 0.81 / ink 0.00 / sub 0.00 / line 0.81 / chipBg 1.58 / up 1.07。
`danger` 与 12 主题色记 **N/A**（删除弹层与颜色选择器当前未渲染，登记待复测，未挪点凑 PASS）。
规范 `docs/VISUAL_SPEC.md §3c COLOR_SPEC` 已落盘，并写明「HTML 原型不再是颜色基准，只作布局/动效参考」。

---

## 6. 构建 / 测试真实结果

| 项 | 结果 |
|---|---|
| `:app:assembleDebug --offline` | 退出码 **0**，APK 34.9MB，14:54 |
| `:app:testDebugUnitTest --offline` | 退出码 **0**，62 tests / 0 failures / 0 errors |
| `tools/path_lint.py` | checked=57 bad=0 **PASS** |
| `tools/icon_gate.py` | 41/41 **PASS** |
| `tools/color_gate.py` | 11/11 **PASS** |
| CI `crash-check`（API 30 + API 34） | **全绿**，run 49231336005 |

---

## 7. 本轮未做（不掩饰）

- **P2-7 构建栈升级**（Kotlin 2.5.0 / AGP 9.5.3 / Gradle 9.9.3 / compileSdk 37.2 / BOM 2026.12.00）：主工程未升；spike 副本已证明可通过（2m33s），代价是 Paparazzi 1.3.5 报废。未做原因是它必须独占构建文件，而本轮三条并行线一直在同项目里构建。
- **P2-8 backdrop 玻璃接入**：`Glass.kt` 仍是编译回退桩；overlay 层挂载点已就位，但接玻璃必须建立在工具链升级之上（backdrop 需要 Compose 1.13+）。
- **阶段 E State 拆分 + org.json**：`State.kt` 仍 713 行，仍是 `joinToString("|")` 持久化；标题含 `|` 会破坏数据这个隐患还在。
- **吸顶顶栏实际落地**与**气泡菜单入浮层**（见 §3 未完成项）。
- **年度概览 / 分享四页**：代码已存在并被本轮架构重构迁移，但未做「每页 ≥3 张图」的验收收口。

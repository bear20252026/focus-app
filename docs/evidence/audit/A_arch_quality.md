# A · 架构与代码质量只读审计报告（Focus App / R28 main）

- 审计维度：分层与状态归属、计时控制器/前台服务一致性、UI 性能与质量、静态脚本实测、历史遗留抽样、代码规模。
- 审计基线：worktree `wt-r28-audit`，分支 `r28/audit`，HEAD `b4f30b1`（与 origin/main 一致）；主代码 16 635 行 Kotlin（`app/src/main`），84 个主源码 `.kt`，63 个测试 `.kt`。
- 纪律：只读审计；未修改 `app/`、`tools/`、`.github/`、gradle 任何代码/配置，未执行 commit/push/checkout。运行脚本前后均 `git status --short` 校验工作区干净。唯一写入文件为本报告。

---

## 1. 范围与方法

### 1.1 实际读取/核对的文件（核心路径）

| 分组 | 文件 |
|---|---|
| 状态/门面 | `core/State.kt`、`AppStateViewModel.kt`、`AppHolder.kt`、`core/Store.kt`、`core/ReadOnlyList.kt`、`core/Nav.kt`、`core/ShellModel.kt` |
| 计时 | `core/TimerController.kt`、`TimerService.kt`、`core/ServicePolicy.kt`、`core/ServiceDecision.kt`、`core/Clock.kt` |
| 外壳/浮层 | `ui/shell/AppShell.kt`、`UiBridge.kt`、`AppOverlays.kt`、`BottomCluster.kt`、`BottomClusterParts.kt`、`TimerSheet.kt`、`shell/parts/TimerSheetParts.kt`、`core/State.kt#TimerDriver` |
| 主题/令牌 | `core/Theme.kt`、`core/Tokens.kt`、`core/DesignTokens.kt` |
| 分享导出 | `ui/screens/parts/ActivityExtrasShareParts.kt`、`ui/screens/parts/ShareImageRenderer.kt` |
| 仓库/模型 | `core/TaskRepository.kt`、`core/ActivityRepository.kt`、`core/SettingsRepository.kt`、`core/Data.kt`、`core/PanicFlags.kt`、`core/LauncherIcon.kt` |
| 抽样屏幕 | `ui/screens/Dashboard.kt`、`SettingsScreen.kt`、`ActivityParts.kt`、`ActivityScreen.kt`、`parts/ActivityAddCardSheet.kt`、`parts/ActivityScreenListParts.kt`、`common/Atoms.kt`、`common/Interactions.kt`、`common/GlassBackdrop.kt` |
| 历史基线 | `docs/evidence/r19_arch_audit.md`（P1/P2 清单抽样核对）、`r27_acceptance.md`、`r28_hygiene.md` |

### 1.2 实际运行的命令（脚本均先读源码确认只读）

| 命令 | 退出码 | 输出摘要 | 真伪判定 |
|---|---|---|---|
| `python3 tools/theme_lint.py` | 0 | `PASS theme audit: no hardcoded theme accent in UI layer` | 真通过 |
| `python3 tools/spec_lint.py` | 0 | `结论：FAIL 0 项，WARN 1240 项；退出码 0（无 FAIL）`；Owner 汇总 Shell/A/B/C/D/E 缺失=0 | FAIL=0 属实；WARN 为裸 dp/sp 字面量、未登记文件等 advisory，见 A-12/A-13 |
| `python3 tools/path_lint.py` | 0 | `checked=62 bad=0` / `PASS 所有 path 分隔符合法` | 真通过 |
| `python3 tools/color_gate.py` | 0 | `[gate] 全部通过 ✔`；多条「实现图缺失/颜色选择器未落地」 | 真通过；缺图为本 worktree 未跑截图（环境缺图），非代码缺陷 |
| `python3 tools/icon_gate.py` | 2 | `[gate] 实现接触表缺失：…/docs/shots/impl/icons-impl.png（先跑 Shots_Icons iconsContact）` | 环境缺实现接触表导致跳过比对；proto 图已存在，未触发 `proto_icons.py` 子进程写盘。非代码 FAIL |
| `python3 tools/check_launcher_assets.py` | 0 | 3 套 alias × 位图/manifest 断言全部 `PASS` | 真通过 |
| `python3 -m unittest tools/tests/test_spec_lint.py -v` | 0 | `Ran 4 tests … OK` | 真通过 |

脚本只读核实：`theme_lint/spec_lint/path_lint/color_gate/check_launcher_assets` 源码无 `open(...,w)/write/mkdir/remove/rename/shutil` 写盘调用；`icon_gate.py:118` 仅在 `PROTO_PNG` 缺失时才子进程调 `proto_icons.py` 生成接触表，本次 proto 已存在，未发生写盘。运行后 `git status --short` 为空，工作区未被改动。

> 说明：本环境未执行 `./gradlew assembleDebug` / 单测 JVM 全量运行；344 单测/63 测试文件的结论来自基线背景与既有 CI（Build run 500934485488 SUCCESS），本次未在本地复跑 Gradle。

---

## 2. 发现表（按 P0 > P1 > P2 排序）

### 统计概览

| 级别 | 数量 | 编号 |
|---|---|---|
| P0 | 0 | — |
| P1 | 1 | A-01 |
| P2 | 17 | A-02 … A-18 |

---

### A-01 · P1 · 分享图落库在 API 24–28 缺少外部存储写权限，旧机型图片分享不可用

**证据**

- `app/src/main/AndroidManifest.xml:5-8` 仅声明 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`，**未声明 `WRITE_EXTERNAL_STORAGE`**（也无 `maxSdkVersion` 门控）。
- `app/build.gradle.kts`：`minSdk = 24`、`targetSdk = 36`。
- 落库路径 `ui/screens/parts/ActivityExtrasShareParts.kt:326-357`：

  ```kotlin
  private fun persistShareImage(ctx: Context, bmp: Bitmap?, nowMs: Long, page: Int): String? {
      bmp ?: return null
      cleanupOldShareImages(ctx)
      val resolver = ctx.contentResolver
      val scoped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
      val values = ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, shareImageDisplayName(page, nowMs))
          put(MediaStore.Images.Media.MIME_TYPE, "image/png")
          if (scoped) {
              put(MediaStore.Images.Media.RELATIVE_PATH, SHARE_RELATIVE_PATH)
              put(MediaStore.Images.Media.IS_PENDING, 1)
          }
      }
      val uri = runCatching { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }
          .onFailure { Log.e("ActivityShare", "media insert failed", it) }.getOrNull()
  ```

  调用侧 `ActivityExtrasShareParts.kt:202-219`：IO 落库返回 `null` 时 `ok=false`，仅 `st.showHint("share_failed")`，不拉分享。

**影响**：API 24–28（Android 7–9）进入外部存储共享目录写 MediaStore 需要 `WRITE_EXTERNAL_STORAGE` 运行期权限；未授予时 `insert/delete` 抛 `SecurityException/EACCES`。代码虽用 `runCatching` 兜住不崩溃，但在这些受支持的旧版本上「导出分享图」整条链路不可用（无图 URI、系统分享面板不拉起），仅提示失败。API 29+ 走分区存储不受影响。

**可落地修复建议**
1. 在 Manifest 按旧版门控补声明：`<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="28" />`；
2. 导出前在 Activity 侧按需请求该权限（仅 SDK ≤28），拒绝/未授权时降级为「仅分享文案」或应用内缓存临时 URI（`FileProvider`），不要静默失败；
3. 在 R28 分享导出单测中补一个 SDK 24/28 分支的纯函数判定（类似 `usesScopedMediaStore`），把「是否需要旧权限」纳入可测口径。

**验证方式**：在 API 26/28 模拟器上点分享导出，观察 MediaStore 是否生成 `Pictures/FocusApp/focus-share-*.png`；未授权路径降级文案分享；回归 API 33 模拟器图片落库与 IS_PENDING 收口不变。

---

### A-02 · P2 · `AppState` 门面仍把导航/浮层/计时/设置/任务/活动/会话态揉在同一对象，且保留一批零调用短别名

**证据**：`core/State.kt:74-372` 一个类内同时持有：
- 导航：`_route/_prev/backStack`（`State.kt:279-298`）、`push/setTab/pop/canGoBack`；
- 浮层桥：`overlayBridge`、`actSheet`（`State.kt:291, 350-357`）；
- 计时转发：`timerPhase…toggleMode/pulse/tick`（`State.kt:246-270`）；
- 设置/任务/活动统计转发（`State.kt:127-243`）；
- 纯会话 UI 态：`_sort`、`_onboardStep`、`_hint`（`State.kt:330-371`）。

短别名在 UI 侧无调用方（`grep` 实测）：

```kotlin
// State.kt:199-208
fun toggleTaskDone(id: String) = vm.tasks.toggleTaskDone(id)
fun toggleDone(id: String) = vm.tasks.toggleDone(id)        // UI 0 调用
fun complete(id: String) = vm.tasks.complete(id)            // UI 0 调用
fun uncomplete(id: String) = vm.tasks.uncomplete(id)      // UI 0 调用
fun softDeleteTask(id: String) = vm.tasks.softDeleteTask(id)
fun softDelete(id: String) = vm.tasks.softDelete(id)       // UI 0 调用
fun restoreTask(id: String) = vm.tasks.restoreTask(id)
fun restore(id: String) = vm.tasks.restore(id)             // UI 0 调用
fun purgeTask(id: String) = vm.tasks.purgeTask(id)
fun purge(id: String) = vm.tasks.purge(id)               // UI 0 调用
```

**影响**：门面是「读起来集中」的 god facade；新增页面仍会继续往 `AppState` 堆转发方法。成对短/长别名增加阅读与重构噪音，易误用口径不一致的入口。不构成运行缺陷。

**可落地修复建议**：按子域拆出 `Navigator`（栈 + 路由）、`OverlayState`（actSheet/bridge）、`SessionUiState`（sort/onboardStep/hint）持有方，`AppState` 只做组合门面；确认无反射/测试引用后删除零调用短别名。

**验证方式**：`grep -rn "st\.<shortAlias>" app/src/main app/src/test` 确认别名移除后无引用；跑既有 `AppStateOwnershipTest`、`NavigationStackTest`。

---

### A-03 · P2 · 活动弹层状态双轨残留：core 自持 `_actSheetFallback` 与 bridge 并存

**证据**：`State.kt:347-357`

```kotlin
private val _actSheetFallback = mutableStateOf(ActSheet.NONE)
val actSheet: ActSheet get() = overlayBridge?.actSheet() ?: _actSheetFallback.value
fun openActSheet(s: ActSheet) {
    overlayBridge?.openActSheet(s) ?: run { _actSheetFallback.value = s }
}
fun closeActSheet() {
    overlayBridge?.closeActSheet() ?: run { _actSheetFallback.value = ActSheet.NONE }
}
```

生产路径 `AppShell.kt:99-101` 总是 `remember { UiBridge() }` 后注册 `st.overlayBridge = bridge`，fallback 仅在纯业务/测试场景生效。

**影响**：同一概念存在两份可变状态；若未来 bridge 注册时机晚于一次 `openActSheet`，可能出现 core fallback 与 shell bridge 不一致。当前生产不触发，属分层收口不彻底（R19 P1-11 的残留）。

**可落地修复建议**：把 fallback 状态下移到测试注入层（或 `OverlayBridge` 的默认空实现 `NoopOverlayBridge`），core 只经接口读写，不再自持 `MutableState`。

**验证方式**：单测覆盖「bridge 未注册 / 注册后切换」两态 `actSheet` 一致；`canGoBack()` 判定不变。

---

### A-04 · P2 · `overlayBridge` 为 `AppState` 上的可变共享引用，非 volatile、由组合期赋值

**证据**：`State.kt:291` `var overlayBridge: OverlayBridge? = null`；赋值点 `AppShell.kt:101` `st.overlayBridge = bridge`（组合体内）。

**影响**：该引用只在主线程读写（Shell 组合 + BackHandler），当前无跨线程竞争；但它是业务容器上的可变外部钩子，生命周期与 composition 绑定，配置重建后依赖 `AppShell` 重新赋值。缺少注释级别的线程/归属约束，后续易被服务或其他组件误写。

**可落地修复建议**：收敛为「AppState 构造/attach 时一次性注入」的只读属性，或明确标注 `@MainThread` 与归属；避免在组合体中直接回写业务容器字段。

**验证方式**：静态核查仅 `AppShell.kt` 一处写；`grep overlayBridge` 无服务/仓库侧写入。

---

### A-05 · P2 · `actCardLabelText` 在两个文件逐字重复实现

**证据**：
- `ui/screens/ActivityScreen.kt:70-80`（`private fun actCardLabelText`）
- `ui/screens/parts/ActivityAddCardSheet.kt:176-186`（同名同体 `private fun`）

两者 `when` 分支键与字符串资源完全一致（`goal/summary/recent/task/week/slots/focusTime/else`）。

**影响**：卡片键文案一旦调整需改两处，漏改即文案不一致；纯重复实现。

**可落地修复建议**：上提到 `core/ActivityCardEdit.kt` 或 `ui/screens` 公共件为 `internal` 单份，两处复用。

**验证方式**：`grep -n "actCardLabelText" app/src/main` 仅保留一份定义；编译通过，新增卡片键文案单点修改。

---

### A-06 · P2 · 卡片键常量双份：`ACT_CARD_KEYS` 未被引用，与 `ACT_DEFAULT_CARD_KEYS` 重复

**证据**：
- `ui/shell/UiBridge.kt:20`：`internal val ACT_CARD_KEYS: Array<String> = arrayOf("goal", "summary", "recent", "task", "timeline")`
- `core/Data.kt:113-114`：`ACT_ALL_CARD_KEYS`（8 键）与 `ACT_DEFAULT_CARD_KEYS`（同 5 键）

`grep ACT_CARD_KEYS` 除定义处外无任何引用（仅 `ActivityScreenListParts.kt:121` 注释提及）。

**影响**：死常量 + 与 core 默认键列表重复，后续增删默认卡容易两边漂移。

**可落地修复建议**：删除 `UiBridge.ACT_CARD_KEYS`，统一引用 `core.Data.ACT_DEFAULT_CARD_KEYS`。

**验证方式**：删除后编译通过；`grep ACT_CARD_KEYS` 归零。

---

### A-07 · P2 · 死代码：`SquareBtn` 无调用方；`Atoms.NavInactive` 为旧硬编码浅色、已被 `Tok.navInactive` 取代

**证据**：
- `ui/common/Atoms.kt:141` `internal fun SquareBtn(...)`；全仓 `grep SquareBtn` 仅此定义，无调用。
- `ui/common/Atoms.kt:57` `internal val NavInactive = Color(0xFF6B7280)`；全仓无引用。底栏实际走 `BottomClusterParts.kt:58` `NavInactiveTint = Tok.navInactive`（深色自适应，`Tokens.kt:133`）。

**影响**：死代码增加维护面；`NavInactive` 是浅色硬编码，若被误复用会在深色模式出现未选中态对比错误。

**可落地修复建议**：确认无反射/预览引用后删除 `SquareBtn` 与 `NavInactive`；未选中灰统一只允许取 `Tok.navInactive`。

**验证方式**：`grep` 两个符号归零；编译与既有 `BottomClusterMutexTest`/`R27TabJellyTest` 通过。

---

### A-08 · P2 · `setCustomDuration` 在 UI 无入口，属保留的死路径

**证据**：`core/TimerController.kt:190-196` 实现；`core/State.kt:264` 转发；全仓 `grep setCustomDuration` 仅这两处定义/转发，UI 与测试均无调用。面板自定义时长走的是 `addMinutes(customMin)`（`TimerSheet.kt:254`）。

**影响**：接口表面积压；与「自定义相位时长」能力相关的边界（运行中重置锚点）未被真实路径覆盖。

**可落地修复建议**：要么在面板自定义卡接入 `setCustomDuration`（整段重置而非追加），要么删除该转发与控制器方法，保留单一 `addMinutes` 口径。

**验证方式**：决策后 `grep setCustomDuration` 与产品口径一致；相关单测随入口保留/移除。

---

### A-09 · P2 · 设置页图标底色用主题色、图标却硬编码 `Color.White`，浅色强调色下对比不足

**证据**：`ui/screens/SettingsScreen.kt:142-175` 多行，例如：

```kotlin
SetRow({ Ico.Hourglass(tint = Color.White) }, LocalPalette.current.accent, R.string.set_session, …)
SetRow({ Ico.Speaker(tint = Color.White) }, LocalPalette.current.accent, R.string.set_sound, …)
…
SetRow({ Ico.Star(tint = Color.White) }, LocalPalette.current.accent, R.string.set_rate, …)
```

圆形底 `SettingsScreen.kt:233` `Box(...clip(CircleShape).background(bg))`。而 `Palette.onAccent` 已按亮度推导（`Tokens.kt:50` `val on = if (lum > 0.62) Color(0xFF141414) else Color.White`），全仓 `onAccent` 有 33 处使用，设置页未采用。

**影响**：12 色主题含浅黄 `#F2BB4B`、浅蓝 `#7FB5F2`、浅绿 `#78B855` 等高亮度强调色，白图标在其上对比度偏低，可读性/可达性下降。

**可落地修复建议**：图标 tint 改取 `LocalPalette.current.onAccent`（品牌红行 `BrandRed` 另定其 onColor），与其他主按钮口径统一。

**验证方式**：切到浅黄/浅蓝/浅绿主题逐行核对图标对比；深色/深色强调色下仍为白图标。

---

### A-10 · P2 · 离屏分享图渲染在主线程固定 420ms 后 measure/layout/draw 1080×1000 位图，存在点击抖动

**证据**：`ui/screens/parts/ShareImageRenderer.kt:95-105`

```kotlin
decor.postDelayed({
    if (finished) return@postDelayed
    if (activity.isFinishing || activity.isDestroyed) { …; return@postDelayed }
    captureNow()
}, 420L)
```

`captureNow()`（`ShareImageRenderer.kt:75-91`）在主线程 `view.measure/layout` 并 `Bitmap.createBitmap(1080, 1000, ARGB_8888)` + `view.draw(Canvas(it))`。位图约 4.3MB。

**影响**：一次性导出，不泄漏；但 1080×1000 Compose 树的 measure/layout/draw 压在主线程，低端机点分享时可能掉帧/卡顿；420ms 固定延迟是经验值，首帧未就绪则抓取为空（已由 `bmp==null` 兜底）。

**可落地修复建议**：把 `measure/layout/draw` 评估移到后台 Handler/协程（ComposeView 离屏布局可在非主线程配合显式同步），或降采样位图尺寸；延迟改为首帧 `OnPreDrawListener` 回调驱动而非固定 420ms。

**验证方式**： systrace/Performance API 观察分享点击帧耗时；低端机复核导出成功率与位图尺寸。

---

### A-11 · P2 · 规格登记表与现状漂移：66 个源码文件未在 §8.1 登记

**证据**：`tools/spec_lint.py:30-53` 内置 `REGISTERED` 旧清单；实测 `python3 tools/spec_lint.py | grep -c '未在 §8.1'` = **66**（主源码 84 个 `.kt`）。样例：`AppHolder.kt`、`AppStateViewModel.kt`、`TimerService.kt`、`core/ActivityRepository.kt`、`core/Data.kt` 等均告警「发现未在 §8.1 登记的源码文件（私自扩范围）」。

**影响**：lint 的「文件清单比对」规则对当前拆分后结构基本失效；规范（DEV_SPEC §8.1）仍停留在旧文件集，新文件不会被登记校验。属规范/工具维护债，不影响编译运行。

**可落地修复建议**：按 R27/R28 拆分结果回灌 §8.1 登记表（或让 lint 以目录+owner 通配替代逐文件白名单）；补登记 66 个文件后复跑至该类 WARN 清零。

**验证方式**：`spec_lint.py` 文件清单类 WARN 数量下降到与实际未登记一致并归档；FAIL 仍为 0。

---

### A-12 · P2 · 尺寸令牌多源并存：`Tok` / `DesignDimens` / 各屏本地 `*Metrics` 对象，UI 内裸 dp/sp 字面量仍多

**证据**：
- 令牌源一：`core/Tokens.kt`（`Tok.*` 尺寸/字号，`Tokens.kt:178-256`）；
- 令牌源二：`core/DesignTokens.kt` `DesignDimens`（35 个 `const val`），消费于 `ActivityParts.kt`、`TasksOverview.kt`、`ActivityExtrasParts.kt`、`AppOverlays.kt`；
- 本地度量对象：`BottomCluster.kt:85 BottomClusterMetrics`、`ActivityExtrasParts.kt:54 ShareMetrics`、`TimerSheetParts.kt:60 TimerMetrics`、`TasksOverview.kt:54 TaskOverviewMetrics`。
- 实测 UI 层裸 `dp` 出现 **867** 处、裸 `sp` **198** 处；`spec_lint` 裸尺寸字面量 WARN 占比最高（14.dp 74、10.dp 70、4.dp 67、16.dp 65…）。

**影响**：同一类几何值分散在 3+ 套来源，后续视觉微调容易出现「大一圈小一圈」漂移；lint 无法把裸字面量收敛到令牌。

**可落地修复建议**：确立单一尺寸令牌入口（建议 `Tok`/`DesignDimens` 二选一），本地 `*Metrics` 仅保留该屏独有且不可复用的值；逐屏把高频裸 dp/sp 并入令牌。

**验证方式**：新增页面不再出现裸尺寸；lint 裸字面量 WARN 趋势下降；对照设计稿关键几何（胶囊/底栏/按钮）无漂移。

---

### A-13 · P2 · `parts/` 目录下文件包名仍声明 `com.focus.app.ui.screens`，目录拆分与包结构不一致

**证据**：`ui/screens/parts/*.kt` 共 14 个文件，首行 `package com.focus.app.ui.screens`（如 `ActivityExtrasShareParts.kt:1`、`ShareImageRenderer.kt:1`、`TaskSheetsAllocParts.kt:1`），与目录 `parts/` 不对应。

**影响**：Kotlin 不强制目录=包名，编译不受影响；但包结构与物理布局脱节，按包导航/可见性审查时易误判，R28 拆文件后的结构可读性打折。

**可落地修复建议**：将 `parts/` 文件包名改为 `…ui.screens.parts`（或回目录归位），同步调整 import。

**验证方式**：编译通过；`grep 'package com.focus.app.ui.screens$' parts/` 归零。

---

### A-14 · P2 · 偏长文件与职责混合（P2 为主，建议后续拆分）

**证据**：`wc -l` 主源码 Top：

| 行数 | 文件 | 观察 |
|---|---|---|
| 496 | `ui/screens/Dashboard.kt` | 屏 + 引语块 + 编辑面板 + 概览卡 + 时间线卡 + 两个格式化 helper 同文件 |
| 454 | `core/Data.kt` | 数据类/枚举/键常量 + `Repo` 归并逻辑混合 |
| 427 | `ui/screens/ActivityParts.kt` | 柱状条/轴/星期资源/多张卡片部件 |
| 404 | `ui/screens/Onboarding.kt` | 引导三步 + 图标步骤 + 预览 |
| 398 | `ui/screens/parts/ActivityScreenListParts.kt` | 多类活动卡片 + 轴刻度 + 星期资源 |
| 385 | `ui/screens/parts/ActivityExtrasShareParts.kt` | 分享弹层 + 落库 + 清理 + 意图组装 |
| 381 | `core/Tokens.kt` | 颜色/尺寸/字号/字重/字距/动效/排版集中 |
| 372 | `core/State.kt` | 见 A-02，god facade |
| 371 | `ui/screens/TaskListScreens.kt` | 任务子屏骨架 |
| 370 | `ui/common/Atoms.kt` | 通用按钮/遮罩/投影/灰值集中 |

**影响**：单文件职责偏多，合并冲突与定位成本上升；当前无编译或性能问题。

**可落地修复建议**：`Data.kt` 把 `Repo` 归并逻辑拆到 `ActivityRepository`/新 `RepoStats.kt`；`Dashboard.kt` 把时间线卡/概览卡下移 parts；`Tokens.kt` 按颜色/尺寸/排版拆子对象。

**验证方式**：拆分后单文件行数与职责清单对齐；既有屏幕单测/快照不破。

---

### A-15 · P2 · `LauncherIcon` 持有进程级单例 `ioScope`，从不取消

**证据**：`core/LauncherIcon.kt:29` `private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)`；`apply()` 在 `ioScope.launch { … }` 内做组件启用/禁用与重试（`LauncherIcon.kt:163-184`）。作用域为 object 单例，无 `onCleared`/取消入口。

**影响**：作用域存活期=进程存活期，属进程级后台任务，当前不泄漏 Activity（用 `applicationContext`，`LauncherIcon.kt:162`）；但若未来在其中持有 Context/View 会形成隐患，重试协程不受宿主生命周期约束。

**可落地修复建议**：明确该 scope 为进程级并注释；若切换只在启动期发生，可改为一次性 `Dispatchers.IO` 单任务回调，避免常驻 SupervisorJob。

**验证方式**：检查无 Context/View 泄漏引用；切换图标后协程正常结束。

---

### A-16 · P2 · 调试探针 `CaptureProbe` 以静态 `@Volatile` 变量留在主代码

**证据**：`ui/shell/AppShell.kt:74-76`

```kotlin
object CaptureProbe {
    @Volatile var maxScroll: Int = 0
}
```

仅出图/测试通道写入（`AppShell.kt:290-292`）。

**影响**：测试专用探针混入生产外壳对象；静态可变状态虽不被生产读取，但属调试残留面。

**可落地修复建议**：探针移入 `test/` 或 debug sourceSet，生产构建不携带；或收敛为局部测量回调。

**验证方式**：release 构建反编译/引用核查无 `CaptureProbe`；出图测试仍能读到滚动量。

---

### A-17 · P2 · 星期资源映射在 4–5 处各自重复列出

**证据**：
- `Dashboard.kt:98-99` `dash_week_*`
- `ActivityParts.kt:79-80` `act_week_*`
- `parts/ActivityScreenListParts.kt:331-332` `ActivityWeekdayRes`
- `parts/TaskSheetsDueParts.kt:41-42` `task_week_*`
- `parts/SettingsParts.kt:122` `dash_week_*`

**影响**：星期顺序/增改需多点同步；资源键分族（dash/act/task）也增加文案对齐成本。

**可落地修复建议**：抽一处 `@Composable weekdayRes(zone)` 或公共顺序常量，各屏按族取同一顺序映射。

**验证方式**：合并后单测核对周一起始日排序（`R23WeekStartTest`）；各屏星期显示不变。

---

### A-18 · P2 · 少量记录日期归并/前缀过滤仍留在 UI 组合层

**证据**：
- `parts/ActivityExtrasOverviewParts.kt:79-81`：`records.filter { it.kind==FOCUS && Repo.plausible(it) }.filter { it.startsWith(prefix) }`
- `parts/ActivityExtraCards.kt:55`：按 `Repo.recordDate` 分组 focus 记录（归并在 UI）
- `NewTask.kt:125`：`records.filter { it.taskId == taskId }`

**影响**：读侧日期前缀/分组归并未完全下沉仓库（R19 P1-9 残留）；数据口径散在 UI，测试与复用不便。当前过滤为只读派生，不写状态。

**可落地修复建议**：在 `ActivityRepository` 暴露「按 ISO 月份/任务 id 取 focus 记录」只读方法，UI 只取结果。

**验证方式**：UI 层不再出现日期前缀/`Repo.plausible` 串接；仓库方法单测覆盖跨月/空记录。

---

## 3. 已核实无问题清单（带证据）

| # | 结论 | 证据 / 命令 |
|---|---|---|
| N-1 | 主源码无 `!!` 非空断言 | `grep -rn '!!' app/src/main` 无命中 |
| N-2 | 无 `GlobalScope` 使用 | `grep -rn GlobalScope app/src/main` 无命中；协程均来自 `rememberCoroutineScope`、组件自有 `SupervisorJob` 或 `Dispatchers.IO` 单例 |
| N-3 | 计时落库时长封顶，杀进程/跨夜长间隔不会写入超长记录 | `TimerController.kt:251` `elapsedSec = (elapsedMs()/1000).toInt().coerceAtMost(_totalSec)`；恢复对账 `TimerController.kt:309-325` |
| N-4 | 快照 `running=true && runningSinceMs=null` 假活已归一降级 | `TimerController.kt:310-313` 缺锚点降级为暂停；持久化互斥 `TimerController.kt:278` |
| N-5 | 墙钟回拨不产生负流逝；前跳超相位在恢复时收口 | `TimerController.kt:96` `(clock.nowMs()-since).coerceAtLeast(0L)`；`317-323` 跑满挂起 |
| N-6 | 节流口径一致：暂停态不写状态，运行中仅整秒变化推进脉冲 | `TimerController.kt:222-233`；`lastReportedSec` 基线在显式操作后 `syncReported()` 重置（`77-80,170-176`） |
| N-7 | `setCustomDuration` 运行中改时长会重置运行锚点，不卡死 | `TimerController.kt:190-196` |
| N-8 | 持久化：单线程异步 IO 队列 + 原子写 tmp→fsync→rename→目录 fsync + `.bak` 回退 + 写穿缓存 | `Store.kt:107-184`；同键合并最后一次；退后台/`onCleared` `flush()`（`MainActivity.kt:115`、`AppStateViewModel.kt:32`） |
| N-9 | 写盘失败不再静默吞掉，记 warning 日志并清理残留 tmp | `Store.kt:145-149` |
| N-10 | 对外集合为运行期只读包装，强转 MutableList 被拒 | `ReadOnlyList.kt:14-26`；仓库 `readOnlyView`（`TaskRepository.kt:25-29`、`ActivityRepository.kt:24-26`） |
| N-11 | UI 层不直接构造 FileStore / 碰 SharedPreferences；panic 熔断走 core `PanicFlags` | `grep FileStore/getSharedPreferences app/src/main/java/com/focus/app/ui` 仅命中注释；`PanicFlags.kt` 在 core，`GlassBackdrop.kt:141` 经 `PanicFlags.fromContext` |
| N-12 | 计时态已下沉底栏/面板叶子，整秒跳动只重组叶子 | `BottomCluster.kt:196-197` 注释 + `BottomClusterParts.kt:62/78/92/98` 叶子分读；`TimerSheet.kt:84-87` 下沉 + `SheetPhaseHaptics/SheetRing/SheetClockText/SheetSubtitle/SheetPhaseDots/SheetPlayIcon` |
| N-13 | 滚动阈值用 `derivedStateOf` 收敛重组 | `BottomCluster.kt:126-129`、`TopBars.kt:61,183`、`SettingsScreen.kt:82` |
| N-14 | 前台服务拉起即前台化（占位通知兜底），FGS 类型/权限/可变性隔离到位 | `TimerService.kt:67-71,91-100`；`PendingIntent.FLAG_IMMUTABLE`（`174`）；S 分支异常类隔离（`250-252`）；空闲 `stopSelf`（`118-121,85-87`） |
| N-15 | 分享意图授予读 URI 权限；Q+ 设置 clipData；IS_PENDING 按 29 门控；旧图按数量清理；位图多路径回收；Activity 销毁守卫 | `ActivityExtrasShareParts.kt:274,278,335-338,364-385`；回收 `217,226`；销毁守卫 `209,ShareImageRenderer.kt:98` |
| N-16 | 全屏录制层单一，无三屏嵌套离屏录制自引用环 | 全仓仅 `AppShell.kt:156,178` 一处 `rememberLayerBackdrop/layerBackdrop`；`ActivityScreen.kt:23` 注释确认不自建 |
| N-17 | 拆分后部件可见性收敛：parts/shell 部件均为 `internal/private`，无公开顶层泄漏 | `grep '^fun ' ui/screens/parts ui/shell/parts` 无非 internal/private 顶层函数；成员 `rowCard` 除外 |
| N-18 | 关键路径有 JVM 单测覆盖：计时引擎/恢复/联动、服务决策、时区 DST、退出矩阵、外壳不变量、分享导出逻辑、主题令牌 | 测试文件 `TimerControllerTest/TimerEngineTest/TimerResumeTest/TimerLinkageTest/ServiceDecisionTest/R21ServiceTest/R23DstTimezoneTest/RouteExitMatrixTest/ShellInvariantFuzzTest/R28ShareExportLogicTest/R28ThemeTest` 等共 63 个测试文件 |
| N-19 | 桌面图标三套 alias 资源/manifest 断言全过 | `check_launcher_assets.py` 18 项 PASS |
| N-20 | 路由返回判定单点收口，UI 不另写浮层枚举 | `State.kt:305-307`；`AppShell.kt:112-121` BackHandler 顺序：计时面板 → 活动弹层 → bridge 浮层 → 草稿确认 → 弹栈 |
| N-21 | R28 深色 6 令牌在 `ThemeTokens` 浅/深双端均有取值并经 `applyTheme` 同步 | `Theme.kt:68-73,98-100,109-110`；`Tokens.kt:146-152,274-276`；6 令牌各有 1 处 UI 消费 |
| N-22 | 崩溃熔断/退出兜底不把启动打死：`runCatching` 包裹语言、主题、图标对账、服务启动 | `MainActivity.kt:46-53,76-81`；`TimerService.kt:98-99,239-248` |

---

## 4. 本维度 P0 / P1 统计

- **P0：0** —— 未发现崩溃必现、数据不可恢复丢失、核心流程完全不可用、隐私安全或阻断主分支发布级问题。
- **P1：1** —— A-01（分享图落库在 API 24–28 缺外部存储写权限，旧机型图片分享链路不可用；有 `runCatching` 兜底不崩溃）。
- **P2：17** —— 门面分层/别名、死代码与重复实现、尺寸与包结构治理、规格登记漂移、长文件职责、调试探针残留等可维护性与一致性问题（A-02 … A-18）。

**总体判断**：R28 后主流程（计时时间戳模型、持久化原子写、只读集合、浮层/返回链、底栏与面板叶子下沉、分享导出兼容）已较扎实，历史 R19 高优先级项（恢复封顶、快照归一、写盘告警、bridge 浮层判定、只读包装、panic 收口、分享 URI 权限与清理、单层录制）抽样核对均已落地；遗留集中在门面/规格/令牌治理与少量死代码，未见需要阻断发布的 P0。

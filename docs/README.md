# Focus · Android 原生版（Kotlin + Jetpack Compose）

把已验收的 HTML 原型 `focus-app.html` 重写为可被 Android Studio 直接打开的原生工程，**中英双语**，按 `docs/DEV_SPEC.md` 的规范与文件所有权并行开发。

> **诚实声明（先读这条）**：本工程**没有在本机编译过**。开发环境无 Android SDK / Gradle / kotlinc，所有结论来自静态自检（签名一致、import 齐全、跨文件 API 对齐、无 `!!`、资源键对齐）与自动化闸门 `tools/spec_lint.py`。首次在 Android Studio 打开时请预期还需要一轮编译期修错。

---

## 1. 怎么跑起来

1. 用 Android Studio（Koala 及以上，需 **JDK 17**）`File → Open` 选择本 `FocusApp` 目录。
2. 本工程**没有附带 `gradlew` 与 `gradle-wrapper.jar`**（生成二进制需要 Gradle 本体）。两种做法任选：
   - 让 Android Studio 自动同步，它会按 `gradle/wrapper/gradle-wrapper.properties`（Gradle 8.7）补齐；
   - 或在装有 Gradle 的机器上先执行 `gradle wrapper --gradle-version 8.7`，之后即可 `./gradlew assembleDebug`。
3. 直接 Run `app` 即可。`minSdk 24 / targetSdk 34`。
4. 跑规范闸门（不需要 Android SDK）：
   ```bash
   cd FocusApp
   python3 tools/spec_lint.py          # 中文报告
   python3 tools/spec_lint.py --json   # 机器可读
   ```

---

## 2. 工程结构（一文件一主人，主源码 48 个 Kotlin 文件；测试源码 25 个另计）

> 下表为早期快照，行数与文件清单以 `git ls-files 'app/src/main/java/**/*.kt'` 实测为准；完整归属表见 `DEV_SPEC §8.1`。

| 文件 | 职责 |
|---|---|
| `MainActivity.kt` | 入口、主题挂载、`attachBaseContext` 语言包装、计时驱动挂载 |
| `core/Tokens.kt` | 颜色/尺寸/字号/字重/字距/动效令牌，`Palette.of` 12 主题推导 |
| `core/State.kt` | 唯一状态容器 `AppState`、数据模型、持久化、**唯一计时引擎** |
| `core/Nav.kt` | `Route` / `TaskKind` / 导航栈与返回语义 |
| `core/LocaleHelper.kt` | `Lang`、locale 包装、日期/星期/时长格式化 |
| `ui/common/Atoms.kt` | `Card / CircleBtn / SquareBtn / Pill / SectionHead / Chevron / PressableRow` |
| `ui/common/Icons.kt` | 45 个 `Ico.*` 图标 API |
| `ui/common/Glyphs.kt` | 图标 path 数据拆分 |
| `ui/shell/AppShell.kt` | 屏幕分发、滚动归属、tab/push 转场、`BackHandler` |
| `ui/shell/BottomCluster.kt` | 底部导航 + 计时胶囊 + **合并动效唯一实现** |
| `ui/shell/TimerSheet.kt` | 全屏计时面板、下拉关闭 |
| `ui/screens/Onboarding.kt` | 引导三步：选色 → 选图标 → 完成 |
| `ui/screens/Dashboard.kt` | 仪表板：引语、活动概要、时间线 |
| `ui/screens/TasksOverview.kt` | 任务总览：2×2 统计卡、已删除入口、FAB |
| `ui/screens/TaskListScreens.kt` | 5 个任务子页 + `SortSheet` + `PopOverlay` |
| `ui/screens/ActivityScreen.kt` | 活动页组装、近期活动卡、任务活动卡 |
| `ui/screens/ActivityParts.kt` | 活动页纯展示块（日期条/环/柱/时间线/底部胶囊） |
| `ui/screens/SettingsScreen.kt` | 设置页 + 语言三选一 |

字符串资源 8 对（`strings.xml` / `strings_common` / `strings_hint` / `strings_onb` / `strings_dash` / `strings_tasks` / `strings_act` / `strings_set`），中英键集合逐对一致；键前缀与归属见 `DEV_SPEC §9.2`。

---

## 3. 本轮已实现

- **引导**：12 色主题选择（选中即全局联动）、应用图标选择、完成态落 Dashboard；完成后持久化，第二次启动直接进主界面。
- **仪表板**：用户/网格双入口、固定引语卡、活动概要（大号时段数 + FOCUS/休息统计）、8:00–20:00 真实时间线（条目按 `startMin` 与秒数映射高度）。
- **任务**：四张彩色统计卡（今日/即将到期/全部/已完成）、已删除入口、FAB；5 个子页（全部/今日/即将到期/已完成/已删除）各自的标题、副标题、排序项、空态；排序浮层与删除确认共用同一浮层容器。
- **活动**：190dp 进度环（跟随主题）、周柱状图（真实相对高度 + 零值弱化）、7 天日期条（真实日期）、区间摘要、纵轴刻度、任务活动卡、时间线、底部双胶囊。
- **设置**：分组列表、推广卡、**语言三选一（跟随系统/中文/English，切换后 `recreate()` 立即整体刷新）**。
- **外壳**：tab 切换 220ms 入场（alpha 0.35→1 + translateY 8→0）、push 转场、`BackHandler` 按栈回退、`navigationBars` insets 消费。
- **底部合并动效**：滚动超过 56dp，胶囊与导航条由**同一条** 420ms 曲线同步插值（start/end/bottom/height 四个量），反向滚动完全可逆；收起态为 86/92/64 的胶囊 + 64×64 白圆导航，只留当前 tab 图标。
- **计时**：单点引擎（`delay(200)`，按「开始时间戳 + 总时长」重算），暂停冻结、切模式复位、延长分钟、阶段切换、全屏面板下拉关闭。

---

## 4. 现状功能与未绑定项

按 `DEV_SPEC §8.2` 现状核对：原型中的任务详情 / 编辑页、搜索页、任务各编辑 sheet、添加活动弹层、分享活动弹层、年度概览**均已接线**，路由与源文件见 `DEV_SPEC §8.2` 对照表。

仍未绑定跳转 / 仅视觉态的条目：
- 设置页除「语言」与每日目标 / 周起始行之外的分组行（账户、订阅、同步、iCloud、学习、声音、实时活动、智能提醒、隐私、无障碍、关于、评价等原型占位项）；
- 设置各子页尚未落地。

上述占位项不构成半成品死链；后续功能开工前先在 `DEV_SPEC §8.1` 登记再实现。

---

## 5. 与原型的有意差异清单

| # | 差异 | 原因 |
|---|---|---|
| 1 | 活动页进度环改为跟随主题（弧 `accent`、轨 `accentLight`、内圈 `card`），原型是固定暖橙 `#F5A83C/#FBE7CE/#FDF8F1` | 验收要求"换主题色后环联动"，固定橙会破坏联动 |
| 2 | 不实现原型的假状态栏（时间/信号/电量）与手机外壳、侧键 | 那是设计稿的展示容器；Android 用真实系统状态栏 |
| 3 | 计时引擎 200ms 轮询 + 时间戳重算，原型是 1000ms 递减 | 后台恢复不丢秒、不多扣，是正确实现 |
| 4 | 设置页新增「语言」行 | `DEV_SPEC §9.4` 强制项，原型无 |
| 5 | 设置页保留 iOS 语汇（`App Store`、`iCloud`） | 原型既定文案，未自行改写；建议后续产品确认 |
| 6 | 仪表板第三个统计格仍是「休息」+ 书图标 | 原型即如此（疑似笔误），照原型实现未擅改 |
| 7 | 引导页为三步（选色/选图标/完成），无欢迎页；色板是 22 圆角方块不是圆点 | 与 `vOnboarding` 原文一致 |
| 8 | push 转场只做新屏自下方进入，未保留旧屏淡出层 | 轻量实现，视觉接近但非逐帧等价 |
| 9 | 计时面板延长仅 5/10/15/20 快捷档，无自定义分钟选择器 | 自定义选择器属编辑类弹层，本轮冻结 |
| 10 | 活动页「过去 10 天 / 本月」两段只做视觉态 | 数据层只有本周，不伪造区间数据 |
| 11 | 仪表板「休息分钟」显示 0 | `AppState` 本轮无休息时长字段，不臆造数据 |
| 12 | 活动页列高 38dp 的工具钮按原型保留（可点区 ≥44dp 由外层保证） | 原型尺寸优先 |
| 13 | 活动页概要「短暂休息 / 长时间休息」两栏计数为 0 | 核心记录只持久化专注时段，休息相位不落库、无休息计数字段；两栏随 `records` 汇总为 0，后续落库方案见下阶段事项 |

---

## 6. 质量闸门与自检结果

`tools/spec_lint.py` 共 21 条规则，覆盖：文件清单与所有权、行数上限、写死颜色/尺寸/动效、组件重复实现、计时器单点、编码红线（`!!`/`GlobalScope`/违禁依赖/material 图标）、依赖白名单与版本、可访问性、`BackHandler`/`navigationBars` 存在性、持久化收口、**中文泄漏**、文案字面量直出、**中英资源键双向一致**、资源键前缀、硬编码日期、`letterSpacing` 收口、语言切换链路。

设计上刻意放宽的三处（否则会误杀正确写法）：
- `tween(Motion.pressMs, easing = Motion.press)` 这类**取令牌**的写法放行，只有写死数字才判违规；
- `Type.letterSpacing(st.lang)` 允许调用，只封禁 ui 层直接给 `letterSpacing` 赋值；
- 一屏专用的一次性品牌色允许以文件顶部 `private val` 命名常量声明（`§3.2b`），但函数体内仍不许出现色值字面量。

仍存在的 WARN 主要是一屏专用的间距/字号字面量（未全量令牌化），以及装饰性 `Canvas` 的描述槽——已按 `§3.2b` 与可访问性约定逐条记录在 `docs/LINT_BASELINE.md` 的人工验收清单里。

---

## 7. 下阶段事项（按优先级）

1. ~~首次编译修复~~：CI `Build APK` 已跑通，`:app:testDebugUnitTest` 全绿；后续如在带 SDK 环境复现编译/API 细节错误，按报错逐条修。
2. 把屏内一屏专用字号/间距统一上提为命名常量（`§3.2b`），消掉剩余尺寸类 WARN。
3. 为 `tween` 的逐项错峰延迟补 `Motion.staggerMs` 令牌（活动页柱图目前写死 45ms）。
4. 补 `LocaleHelper` 的星期短称（`EEE`），活动页日期条英文更紧凑。
5. 设置各子页、设置页「外观」12 色选择入口（与引导页选色共用同一套实现，不许出现第二个主题选择器）。
6. 正式版替换 iOS 语汇，并确认「休息/阅读」统计格语义。

---

## 8. 下载与安装（真机反馈）

最新 debug APK 发布在 GitHub Release：

- 发布页：<https://github.com/bear20252026/focus-app/releases/latest>
- 当前版本：`versionCode = 3`，`versionName = 1.2`（v1.2）。

**安装步骤**

1. 用**系统浏览器**（Chrome / 系统自带浏览器）打开上面的 Release 链接；**不要**在微信、QQ 等 App 的内置预览里直接点安装。
2. 在浏览器下载通知，或文件管理 → `Downloads` 目录里找到刚下载的 APK，点按安装。
3. 若提示「该应用无访问权限 / has no access」：用「分享 → 包安装器」打开，或回到浏览器的下载管理列表里点开该文件重试。

**覆盖安装与卸载说明**

- 自 v1.2 起 debug 签名固定为本仓库 `keystore/focus-debug.jks`，**同签名**覆盖安装无需卸载旧包。
- v1.1 及更早的旧包使用的是临时 debug key，与 v1.2 签名不一致；**首次升级到 v1.2 时仍可能需要先卸载一次旧包**再安装。卸载会清除本机计时与任务记录，请先确认已不需要保留。

**校验包签名**

安装前可在能跑 `keytool` 的机器上核对证书指纹：

```bash
keytool -printcert -jarfile app-debug.apk | grep -A1 SHA256
```

指纹应与 `keystore/README.md` 记录的调试证书 SHA-256 一致；不一致说明 APK 不是本工程构建，请勿安装。

---

## 9. 文档索引

- `docs/DEV_SPEC.md` —— 开发规范（技术栈、令牌、状态、组件清单、红线、范围冻结、双语、职责归属）
- `docs/CONTRACT.md` —— 基础层接口契约（冻结 v1，含全部签名与 40 条公共字符串键）
- `docs/PROTOTYPE_MAP.md` —— 原型的精确数值地图（行号级溯源，含双语文案键表）
- `docs/LINT_BASELINE.md` —— 闸门规则说明、基线结果、人工验收清单（16 项）
- `docs/README.md` —— 本文

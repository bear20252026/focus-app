# B 维度 · 功能与数据联动只读审计报告

> 审计对象：Focus App 原生 Android（Kotlin + Compose 单模块），worktree `wt-r28-audit`，分支 `r28/audit`，HEAD `b4f30b1`（与 origin/main 一致）。
> 审计方式：逐页/逐链路读代码交叉核对；未修改 `app/`、`tools/`、`.github/`、gradle 等任何代码与配置，未执行 commit/push/checkout。
> 审计日期：2026-12-18。

## 1. 范围与方法

### 1.1 覆盖页面 / 链路

- 仪表板 `Dashboard.kt`；任务总览 `TasksOverview.kt`、任务列表/新建/详情 `TaskListScreens.kt` / `NewTask.kt` / `TaskDetail.kt`、任务子 Sheet `TaskSheets.kt` 及 parts（`TaskSheetsDueParts` / `TaskSheetsAllocParts`）。
- 活动 `ActivityScreen.kt`、`ActivityParts.kt`、`ActivityScreenListParts.kt`、`ActivityExtraCards.kt`、`ActivityAddCardSheet.kt`、`ActivityExtrasParts.kt`、`ActivityExtrasShareParts.kt`、`ActivityExtrasAddParts.kt`、`AddActivity.kt` / `AddActivityParts.kt`。
- 搜索 `SearchScreen.kt`；分享 4 页 + 离屏导出 `ShareImageRenderer.kt`。
- 设置 `SettingsScreen.kt` / `SettingsParts.kt`；主题外观 `ThemeScreens.kt`；语言 `LocaleHelper.kt`；引导 `Onboarding.kt`。
- 计时 `TimerSheet.kt` / `BottomClusterParts.kt` / `TimerController.kt` / `TimerService.kt` / `ServicePolicy.kt` / `ServiceDecision.kt` / `NotifyBuilder.kt`。
- 数据层 `Store.kt` / `Json.kt` / `OrgJson.kt` / `Data.kt` / `TaskRepository.kt` / `ActivityRepository.kt` / `SettingsRepository.kt` / `AppSelectors.kt` / `State.kt` / `UiBridge.kt` / `AppStateViewModel.kt` / `MainActivity.kt`。

### 1.2 核对口径

- 单一数据源：UI 是否只经 `AppState` 门面读数，临时态是否只落在 `UiBridge`。
- 持久化：仓库变更方法是否落盘；派生 selector 是否与持久化一致；设置项是否真实生效并重启保持；旧数据迁移与容错。
- 联动：任务增/删/改/完成/恢复；计时开始/暂停/继续/结束/延长/跳过/自定义；活动卡片增/删/排序/比较开关；日期/月/年切换与边界；分享上屏与导出同源；语言即时切换与重启保持。
- 缺陷面：残留假数据、死按钮、不一致文案、状态不同步、边界 bug、异常未处理、后台/前台服务与通知/锁屏缺口、权限拒绝场景、进程重启恢复。
- 对照物：`docs/INTERACTION_GUIDE.md`、`docs/evidence/r27_plan.md`、`r27_acceptance.md`、`r26/r25_acceptance.md`、`r24_interaction_guide_audit.md`；既有单测库存（`app/src/test/java/` 共 63 个测试文件）。

### 1.3 环境限制（必须声明）

- `gh issue view 1` / `gh issue view 4 --comments` 在本环境返回空（未认证/不可用），仓库内也无 Issue 落盘 markdown；Issue #1 / #4 条款未能逐条引用原文，本报告以 `INTERACTION_GUIDE.md` 与 `r27_plan.md` 作为功能条款替代口径。
- 本环境 JDK 11，而 Gradle 9.9.3 / 对应 AGP 要求更高 JDK；未在本机执行 `./gradlew test`。结论均来自代码阅读与交叉核对；既有单测仅核实其存在与覆盖方向，未在本轮复跑全绿。
- 行号均经 `nl -ba` 或 Read 复核；引用代码为原文节选。

### 1.4 严重级别定义（沿用审计纪律）

- **P0**：崩溃 / 数据丢失 / 核心流程完全不可用 / 隐私安全 / 主分支 CI 或发布被阻断。
- **P1**：明显功能缺陷 / 明确规范违背 / 关键性能红线或关键路径无有效测试。
- **P2**：代码质量、可维护性、轻微视觉/文案/重复实现。

---

## 2. 发现表

### 2.1 P0

**本轮未发现 P0。** 未核实到崩溃、存量数据丢失、核心流程完全不可用或阻断 CI/发布的问题。

---

### 2.2 P1

#### B-01　P1　添加活动「脏态」保存链路断裂：改动类型/时间后补录记录无法落库

- **证据**
  - `app/src/main/java/com/focus/app/ui/shell/TopBars.kt:133`：
    ```kotlin
    Route.ActivityAdd -> if (bridge.addDirty.value || bridge.discardAsked.value) Unit else Row(
    ```
    一旦进入脏态（`addDirty` 或 `discardAsked`），默认顶栏整栏被替换为 `Unit`，其中的保存钮一并隐藏。
  - `TopBars.kt:150-153`（非脏态下默认顶栏的保存钮，是唯一落库入口）：
    ```kotlin
    SaveCheckBtn(onClick = {
        st.addManualRecord(bridge.addKind.value, bridge.addStartMs.value, bridge.addEndMs.value)
        st.pop()
    })
    ```
  - `app/src/main/java/com/focus/app/ui/screens/AddActivity.kt:330-347`：脏态顶栏内两枚按钮点击都只调 `onClose`，不落库：
    ```kotlin
    // 放弃更改药丸
    .clickable(...) { onClick = onClose },
    ...
    // 蓝底白 ✓ 圆钮
    .clickable(...) { onClick = onClose },
    ```
  - 表单主体 `AddActivity.kt:144-230` 内不存在第二个保存钮；`pickKind` / `setStart` / `setEnd` / 拖动草稿均调 `markDirty()`（`AddActivity.kt:112-134`）。
- **影响**：用户在「添加活动」页改动类型、起止时间或拖动时间线草稿后，脏态唯一可见的 ✓ 与「放弃更改」等价——手动补录记录被静默丢弃，活动页时间线/概要/月度统计都不会出现该条；无任何拒绝或丢失提示。只有「未做任何改动、走默认草稿」时才能经默认顶栏保存。核心补录流程在非默认态不可用。
- **可落地修复建议**：脏态顶栏右侧 ✓ 应先调用 `st.addManualRecord(...)` 落库再 `st.pop()`；左侧药丸才是确认丢弃退出；或在脏态下保留默认顶栏的保存钮、仅把标题/关闭钮替换为放弃条。保存前复用 `ActivityRepository` 闸门结果，拒绝时留在页内并经 `showHint` 反馈（见 B-23）。
- **验证方式**：进入添加活动 → 切换类型或拖动起止时间 → 点 ✓ → 返回活动页，时间线/当日概要应出现该条记录；另测默认草稿直存路径不回归。补一条覆盖「脏态保存」的 JVM/UI 单测（现有 `AddActivityTest` 只覆盖仓库层，未覆盖此顶栏链路）。

#### B-02　P1　提醒开关持久化但无任何消费方；且设置页两行重复绑定同一开关

- **证据**
  - `app/src/main/java/com/focus/app/ui/screens/SettingsScreen.kt:144-146`（通知 Bell 行）：
    ```kotlin
    SetRow({ Ico.Bell(...) }, BrandRed, R.string.set_notifications,
        trailing = { ReminderSwitch(st) },
        onClick = { st.setReminders(!st.reminders) })
    ```
  - `SettingsScreen.kt:156-158`（智能提醒 Bulb 行）：
    ```kotlin
    SetRow({ Ico.Bulb(...) }, LocalPalette.current.accent, R.string.set_smart_reminder,
        trailing = { ReminderSwitch(st) },
        onClick = { st.setReminders(!st.reminders) })
    ```
  - 全仓检索 `reminders` / `Reminder`：仅出现在 `SettingsRepository.kt:100-105`（读写持久化）、`State.kt:151-152`（转发）、`SettingsScreen.kt`（两行绑定）；`TimerService.kt`、`ServiceDecision.kt`、`NotifyBuilder.kt` 均未读 `st.reminders`，仓内不存在定时/提醒调度器（AlarmManager/WorkManager 等）。
- **影响**：提醒设置项改了不影响任何行为——属于「假生效」设置；两行文案（通知 / 智能提醒）共用同一个 `reminders` 布尔，显示同开同关，语义误导。对照 `r27_plan.md:35` 把「智能提醒」列为真实行，但当前实现无后端消费。
- **可落地修复建议**：二选一——(a) 接入真实提醒能力（相位结束提醒、定时专注提醒，读 `st.reminders` 决定是否调度）；(b) 若本轮不做提醒，移除无消费方的字段与重复行，避免在设置页呈现不可用开关。两行若保留应拆分各自的偏好键。
- **验证方式**：grep 确认除设置/仓库外存在消费方；手测开启提醒后，相位结束/后台等待是否收到对应提醒；重启后开关状态保持。

#### B-03　P1　搜索仅覆盖前 20 个任务，超出部分在搜索中不可达

- **证据**
  - `app/src/main/java/com/focus/app/ui/screens/SearchScreen.kt:65`：
    ```kotlin
    val base = remember(st.tasks) { st.tasks.take(20) }
    val filtered = base.filter { t ->
    ```
    后续查询匹配、完成过滤、计数都在截断后的 `base` 上计算。
- **影响**：任务数超过 20 后，第 21 个及以后的任务即使标题/到期日完全匹配关键词，搜索结果中也永远不出现；底部「搜索」是全局查找入口，属于关键查找路径缺陷。
- **可落地修复建议**：去掉 `take(20)`，对全量 `st.tasks` 过滤；列表用惰性渲染（LazyColumn）避免一次性展开全量。
- **验证方式**：灌入 25 个任务，第 25 个标题含唯一关键词，搜索应命中该任务；当前实现不命中。

---

### 2.3 P2

#### B-04　P2　活动卡顺序持久化为空/全无效键时无默认兜底，页面 0 张卡

- **证据**
  - `app/src/main/java/com/focus/app/core/SettingsRepository.kt:165-169`：
    ```kotlin
    private fun readActOrder(): List<String> {
        val saved = store.getString("actOrder") ?: return ACT_DEFAULT_CARD_KEYS
        val parsed = runCatching { codec.decodeStrings(saved) }.getOrDefault(emptyList())
        return parsed.filter { it in ACT_ALL_CARD_KEYS }.distinct()
    }
    ```
    清洗后为空列表时不回退默认键。对照同文件 `readDashOrder():129-132` 会补齐 `missing` 默认卡。
  - 渲染侧 `ActivityScreen.kt:52`：`st.actOrder.forEachIndexed { ... ActCardByKey(...) }`，列表为空即整页无卡。
- **影响**：持久化 `"[]"`、损坏串或全部为无效键时，活动页启动后不展示任何卡片（非崩溃，但页面空态不符合预期）。
- **修复建议**：清洗结果为空时回退 `ACT_DEFAULT_CARD_KEYS`，与 `readDashOrder` 口径对齐。
- **验证方式**：写 `actOrder="[]"` 冷启动，活动页应出现默认卡片；补一条冷启动兜底单测。

#### B-05　P2　计数桶与分钟桶对损坏记录的过滤口径分叉

- **证据**
  - `app/src/main/java/com/focus/app/core/Data.kt:328-331`（`dailyBuckets`，计数桶）：
    ```kotlin
    val byDay = records
        .filter { it.kind == Record.KIND_FOCUS }
        .groupingBy { recordDate(it, zone) }
        .eachCount()
    ```
    未滤 `plausible`。
  - `Data.kt:392-395`（`dailyBucketMinutes`，分钟桶）：
    ```kotlin
    val secByDay = records
        .filter { it.kind == Record.KIND_FOCUS && plausible(it) }
        .groupBy { recordDate(it, zone) }
        .mapValues { e -> e.value.sumOf { it.sec } }
    ```
  - `plausible` 定义见 `Data.kt:155`：`r.sec in 1..RECORD_MAX_SEC`。
- **影响**：损坏/超长记录（sec=0 或超上限）进入计数桶但不进分钟桶，柱图「条数」与「分钟」口径可出现不自洽。
- **修复建议**：两处过滤条件统一为 `KIND_FOCUS && plausible(it)`。
- **验证方式**：注入一条 sec=0 与一条超上限 focus 记录，对比两桶当日计数与分钟。

#### B-06　P2　年度月度分钟按记录逐条 `sec/60` 截断，跨记录部分分钟被重复丢弃

- **证据**
  - `Data.kt:441`：
    ```kotlin
    if (m in 1..12) buckets[m - 1] += r.sec / 60
    ```
    而分钟桶口径（`Data.kt:395`）是先 `sumOf { it.sec }` 再 `/60`。
- **影响**：同月多条不足 60 秒的记录，每条各自截断取整，年度概览月度分钟低于「总秒数/60」的正确口径，与其他页面汇总分叉。
- **修复建议**：按月先累加 sec，最后统一 `/60`。
- **验证方式**：两条各 40 秒 focus 记录落在同月，年度概览应为 1 分钟；当前实现为 0 分钟。

#### B-07　P2　今日时间轴未滤 plausible / kind，损坏与超长记录也上轴

- **证据**
  - `Data.kt:418-419`：
    ```kotlin
    fun timelineToday(records: List<Record>, today: String, zone: ZoneId): List<TimelineSegment> =
        records.filter { recordDate(it, zone) == today }.map { r ->
    ```
    仅按日期过滤，未校验 `plausible`，也未限制 kind。
- **影响**：损坏/倒挂/超长记录会以异常色块进入时间轴，高度与起止分钟可能失真。
- **修复建议**：对齐汇总口径加 `plausible(it)` 与 kind 白名单过滤。
- **验证方式**：注入一条倒挂区间记录，今日时间轴不应出现该段。

#### B-08　P2　「本周」卡锚点硬编码周日起，忽略周起始偏好

- **证据**
  - `app/src/main/java/com/focus/app/ui/screens/parts/ActivityExtraCards.kt:58-59`：
    ```kotlin
    val d = LocalDate.parse(todayIso)
    val start = d.minusDays((d.dayOfWeek.value % 7).toLong())
    ```
    `dayOfWeek.value` 周一=1…周日=7，锚点恒为周日。
  - core 侧周对齐口径按偏好：`Data.kt` 中 `alignedWeekBars` / `alignedWeekMinuteBars` 接受 `weekStart`；近期卡本周段亦走 `st.alignedWeekMinuteBars()`（`ActivityScreenListParts.kt:252`）。
- **影响**：用户把周起始设为周一/周二等非周日时，周卡窗口与近期卡、核心统计的周窗口错位，同一「本周」在不同卡片上起止日不一致。
- **修复建议**：周卡锚点改用 core 按 `st.weekStart` 对齐的纯函数，不在 UI 内手写 `minusDays`。
- **验证方式**：周起始改为周一，对比周卡与近期卡本周窗口的起止日期。

#### B-09　P2　时间线卡 / 近期卡不跟随选中日期，与目标卡、概要卡口径不一致

- **证据**
  - `ActivityParts.kt:362-364`：
    ```kotlin
    internal fun ActivityTimelineCard(st: AppState) {
        val segs = st.timelineToday()
    ```
    只读今日，不接收 `selectedDay`。
  - `ActivityScreenListParts.kt:239-253`：`RecentCard` 的 `stats`/`buckets` 来自 `st.alignedWeekStats()` / `st.rangeStats(range)` / `st.dailyMinuteBuckets(range)`，不接选中日。
  - 对照：`ActivityScreen.kt:55/58` 把 `selectedDay` 传入 `ActCardByKey`，`GoalCard` / `SummaryCard` 按选中日聚合（`ActivityScreenListParts.kt:125-126`）。
- **影响**：在日期条选中历史日期后，目标环、概要随选中日变化，时间线与近期卡仍显示今天/本周，同一页内数据基准不一致。
- **修复建议**：时间线/近期卡支持选中日口径，或在卡面明确标注「今日」并限制选中日联动范围。
- **验证方式**：选中昨日日期，核对目标环、概要、时间线、近期卡四者日期基准。

#### B-10　P2　回收站恢复强制把完成态重置为未完成

- **证据**
  - `app/src/main/java/com/focus/app/core/TaskRepository.kt:219-225`：
    ```kotlin
    fun restoreTask(id: String) {
        val d = _deleted.firstOrNull { it.id == id } ?: return
        _deleted.removeAll { it.id == id }
        val restored = d.snapshot?.copy(done = false, deleted = false)
            ?: Task(id = d.id, title = d.title)
    ```
    `done` 被无条件写回 `false`。
- **影响**：被删前已完成的任务，从回收站恢复后变回未完成，完成状态丢失。
- **修复建议**：恢复时仅置 `deleted = false`，保留 `snapshot.done`。
- **验证方式**：完成一个任务 → 删除 → 恢复，`done` 应保持 true。

#### B-11　P2　回收站分组标题复用「今日」文案；删除日期标签已存但未在界面展示

- **证据**
  - `TaskListScreens.kt:94`：
    ```kotlin
    Text(stringResource(R.string.tasks_group_today), ...)
    ```
    回收站分组复用 `tasks_group_today`（中文「今天」、英文 `Today`，见 `res/values/strings_tasks.xml:45`、`values-en/strings_tasks.xml:45`）。
  - `TaskListScreens.kt:314-323`：`DeletedRow` 仅渲染标题，未展示删除日期；`TaskRepository.kt:212` 存入的 `whenLabel`（删除当日 ISO 日期）在 UI 无消费方。
- **影响**：回收站标题文案语义错误；删除日期字段落库但不可见。
- **修复建议**：回收站使用专用标题资源；行内展示删除日期，或在数据模型中移除未用标签。
- **验证方式**：进入回收站页核对标题文案；删除任务后检查恢复/删除浮层是否带删除日期。

#### B-12　P2　语言存在双来源：`attachBaseContext` 读 SharedPreferences，文件口径不回写 prefs；切换时 `recreate()` 分支失效

- **证据**
  - `app/src/main/java/com/focus/app/core/LocaleHelper.kt:26-31`：`readSavedLang` 读 `getSharedPreferences("focus").getString("lang", null)`。
  - `SettingsRepository.kt:78-81`（口径复核）：语言持久化读 Store 文件键；`setLang` 只写文件（`State.kt:143` 转发）。全仓检索不到对 prefs `lang` 键的写入。
  - `MainActivity.kt:46-53`：`attachBaseContext` 用 `LocaleHelper.readSavedLang(newBase)` 决定覆盖配置；pre-migration / 未写 prefs 时恒为 `SYSTEM`。
  - `AppShell.kt:140/162`：`localCtx = LocaleHelper.wrap(ctx, st.lang)`，并经 `CompositionLocalProvider(LocalContext provides localCtx)` 包裹 Compose 树。
  - `SettingsScreen.kt:310-313`：点语言段先 `st.setLang(option.lang)` 再 `(ctx as? Activity)?.recreate()`；但进入 Provider 后 `LocalContext.current` 是 `wrap` 出的 ContextWrapper，`as? Activity` 为 null，`recreate()` 实际不执行。
- **影响**：Compose 树内语言随 `st.lang` 即时切换、重启后由文件口径恢复（本链路口径闭环）；但 `baseContext` 跟随系统，非 Compose 路径（系统通知文案、Toast 等）语言可能与设置不一致；`recreate()` 是失效分支，易被误读为「已重建 Activity」。
- **修复建议**：统一单一来源（建议 `attachBaseContext` 前先读 Store 文件快照；或 `setLang` 同时回写 prefs）；移除/修正失效的 `as? Activity` 重建分支。
- **验证方式**：切英文 → 杀进程重启，检查系统通知/非 Compose 文案语言；旋转与语言切换后 Compose 文案保持。

#### B-13　P2　日期工具 `isoDate` 用系统默认时区，未走 `clock.zone()`

- **证据**
  - `LocaleHelper.kt:104-107`：
    ```kotlin
    fun isoDate(ms: Long): String {
        val cal = calendarOf(ms, java.time.ZoneId.systemDefault())
        return isoDate(cal)
    }
    ```
  - 其余日期口径（`Repo.recordDate` / `DayInfo` / `shiftDay`）均用 `clock.zone()`。调用方包括 `ActivityScreen.kt:40`、`ActivityScreenHeaderParts.kt:79`、`ActivityParts.kt:143`、`SearchScreen.kt` 等。
- **影响**：设备时区与时钟口径不一致时（跨时区/改系统时区），跨天、跨月、跨年边界可能错位，选中日判定与聚合日期分叉。
- **修复建议**：提供 `isoDate(ms, zone)` 重载并传入 `st.clock.zone()`，移除 `systemDefault()` 直取。
- **验证方式**：注入非默认时区的 FixedClock，核对跨午夜记录归属日期。

#### B-14　P2　分享链路残留调试日志；低版本写 MediaStore 未声明存储权限

- **证据**
  - 生产路径残留 `Log.d`：`ActivityExtrasShareParts.kt:182`、`191`、`206`、`210`、`216`、`221`（另 `184/194/204/214/287/341/342` 为 `Log.w/Log.e`）。
  - `app/build.gradle*`：`minSdk = 24`，`targetSdk = 36`；`AndroidManifest.xml` 未声明 `WRITE_EXTERNAL_STORAGE`（grep 无结果）。
  - 写入 `persistShareImage`：`ActivityExtrasShareParts.kt:330-341`，API 24–28 走 `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` 插入，未做权限申请。
- **影响**：调试日志留在生产路径，泄露页面/组件上下文信息；API 24–28 设备上共享存储写入可能被系统拒绝（代码已 `runCatching` 降级为 null，表现为导出失败提示，不崩溃）。
- **修复建议**：移除生产 `Log.d`；API <29 分支评估申请 `WRITE_EXTERNAL_STORAGE` 或改应用私有目录 + FileProvider 分享。
- **验证方式**：release 包日志检索无 `ActivityShare` 调试输出；在 API 24/28 设备或模拟器验证导出落库成功。

#### B-15　P2　进程被杀时相位已跑满：恢复即挂起，已完成专注段被丢弃、不记账也不进下一段

- **证据**
  - `TimerController.kt:318-323`：
    ```kotlin
    if (elapsed + extra >= _totalSec * 1000L) {
        // 恢复时已跑满相位：超出部分不计入记录；记满总时长后挂起，避免假活 / 超长落库。
        elapsed = _totalSec * 1000L
        running = false
        since = null
    }
    ```
    未调 `recordCurrentPhase()`，也未推进到下一相位。
  - 对照自然结束口径 `onFinish()`（`TimerController.kt:235-246`）：先 `recordCurrentPhase()` 落库再切下一段。
- **影响**：专注段实际已完成，但因进程在段内被杀、冷启动恢复时检测到跑满，该段不产生记录，当日专注条数/分钟少一段；用户无感知。
- **修复建议**：恢复检测到跑满时，按 `_totalSec` 封顶落库当前段，再决定挂起或进入下一相位，对齐 `onFinish` 口径。
- **验证方式**：focus 段跑满前后杀进程冷启动，应产生一条满时长 focus 记录；补 `TimerResumeTest` 同口径用例。

#### B-16　P2　`setCustomDuration` 为无 UI 调用方的死 API；`toggleMode` 为旧入口

- **证据**
  - `TimerController.kt:190-196`：`setCustomDuration(min)` 实现完整，但全仓检索仅 `State.kt:264` 转发，无 UI 调用；UI 延长只走 `addMinutes`（`TimerSheet.kt:237`、`254`）。
  - `TimerController.kt:207-216`：`toggleMode()` 仍被 `BottomClusterParts.kt:136` 调用。
- **影响**：自定义时长控制器能力未挂载，属死代码残留；旧 `toggleMode` 与 `phases()` 索引口径并存，后续维护易分叉。
- **修复建议**：把自定义时长入口接到延长卡片，或删除未用的 `setCustomDuration`；确认 `toggleMode` 与相位模型口径一致后保留单一切段入口。
- **验证方式**：grep 调用方清单与 UI 入口一一对应；补切换 focus/break 段状态断言。

#### B-17　P2　「工作内容」区为纯展示死 UI：无输入框、内容不落库；补录缺关联任务选择器

- **证据**
  - `AddActivity.kt:110`：`val workRows = remember { mutableStateListOf("") }`。
  - `AddActivity.kt:214-228`：行内只渲染 `row.ifBlank { hint }` 文本，无 `BasicTextField`；`224` 只能追加空行；行内容不参与 `addManualRecord` 保存。
  - `AddActivity.kt` 全页无任务选择器；`addManualRecord` 调用（`TopBars.kt:151`）未传 `taskId`。对照 `docs/INTERACTION_GUIDE.md:92`：补录 Sheet 需含「关联任务选择」。
- **影响**：工作内容区是空摆设，用户输入无处可去；focus 手动补录无法关联既有任务，任务活动卡统计不到该条。
- **修复建议**：移除死行或补文本输入并随记录落库；focus 类型提供任务选择器回填 `taskId`（`ActivityRepository.kt:181` 已允许 focus 带 taskId）。
- **验证方式**：补录一条 focus 并关联任务，任务活动卡应计入；工作内容文本在记录中可见或该区移除。

#### B-18　P2　任务详情时长弹层把短/长休时长写回全局设置（任务级操作污染全局）

- **证据**
  - `TaskDetail.kt:336-341`：
    ```kotlin
    short = st.shortBreakMin,
    long = st.longBreakMin,
    onConfirm = { focus, s, l ->
        bridge.draft.value = draft.copy(minutes = focus)
        st.setShortBreakMin(s)
        st.setLongBreakMin(l)
    },
    ```
    `s` / `l` 直接回写全局短休/长休偏好。
- **影响**：在某任务详情里调整休息时长，会改全局休息时长；其他任务与计时相位的休息段随之变化，副作用越界。
- **修复建议**：若该弹层定位为任务级，短/长休只回填草稿；若定位为全局设置入口，应从设置页进入并改标题。
- **验证方式**：任务详情改短休 → 退出后检查全局 `shortBreakMin` 是否被改；其他任务相位休息时长是否跟随变化。

#### B-19　P2　新建任务草稿活动卡按 taskId 过滤，未滤 kind / plausible

- **证据**
  - `NewTask.kt:125-127`：
    ```kotlin
    val records = if (taskId == null) emptyList() else st.records.filter { it.taskId == taskId }
    val segCount = records.size
    val focusMin = records.sumOf { it.sec } / 60
    ```
    未区分 focus/short/long/reading，也未滤 `plausible`。
  - 对照 `TaskActivityCard`（`ActivityScreenListParts.kt:378`）只取 `KIND_FOCUS`。
- **影响**：草稿/任务活动卡把休息、读书与损坏记录一并计入条数与分钟，与任务活动卡口径不一致。
- **修复建议**：对齐 `KIND_FOCUS && plausible` 过滤后再计数求和。
- **验证方式**：给任务挂一条 short 休息记录，草稿卡条数/分钟不应计入。

#### B-20　P2　周条用固定 `86_400_000` ms 算术推日，DST 23h/25h 切换日可能偏一天

- **证据**
  - `ActivityParts.kt:142`：`val dayMs = base.ms + offset * DAY_MS`；`147` 才用 `Calendar.getInstance(...)` 取日期。
- **影响**：夏令时切换 23/25 小时的日子，按固定日毫秒推算的日期可能错位一天。
- **修复建议**：用 `LocalDate`/`Calendar` 做日期推移，不用毫秒加减。
- **验证方式**：在 DST 切换日附近注入时钟，核对周条每日日期与 `dayInfoAt` 一致。

#### B-21　P2　任务排序模式仅会话内内存态，重启后复位

- **证据**
  - `State.kt:330-338`：`_sort` 为 `mutableStateMapOf`，`setSort` 只写内存；无对应 Store 键。
- **影响**：用户选择的排序（手动/最早/到期等）杀进程重启后回到默认，偏好不保持。
- **修复建议**：按产品要求持久化排序偏好；若定位为会话态，在文案/交互上明确。
- **验证方式**：切换排序 → 杀进程重启，排序应保持或确认为会话态。

#### B-22　P2　搜索过滤钮空查询仍可切换；`SYSTEM` 语言被按中文处理

- **证据**
  - `SearchScreen.kt:136`：`filter = (filter + 1) % 3`，查询为空时左侧钮仍循环切换；而分段 chips 仅在 `q` 非空显示（`83`）。
  - `SearchScreen.kt:226`：`val zh = st.lang == Lang.ZH || st.lang == Lang.SYSTEM`，`SYSTEM` 直接归中文分支。
- **影响**：空查询下过滤状态静默变化且无可见反馈；系统语言为英文时，到期日文案可能走中文格式。
- **修复建议**：空查询禁用过滤钮；`SYSTEM` 先解析系统实际语言再判中/英。
- **验证方式**：空查询点左侧钮，过滤不应改变隐藏状态；系统英文环境下到期日文案为英文格式。

#### B-23　P2　手动补录被闸门拒绝时静默退出，无原因反馈

- **证据**
  - `ActivityRepository.kt:174-186`：`addManualRecord` 经 `addRecord` 闸门拒绝（倒挂/空时长/超 24h/重叠，见 `130-145`）时直接返回，无返回值。
  - `TopBars.kt:150-153`：保存钮无论闸门是否放行都 `st.pop()`。
- **影响**：补录被拒（如与既有记录重叠）时页面直接退出，用户不知道记录未保存及原因。
- **修复建议**：闸门返回拒绝原因；UI 拒绝时留在页内并经 `showHint` 提示，不落库、不退出。
- **验证方式**：补录一条与既有记录重叠的时段，应留在页内并给出重叠提示。

#### B-24　P2　引导颜色步「下一步」默认可用，图标步才做选择门禁，步间不一致

- **证据**
  - `Onboarding.kt:205`：颜色步 `OnbPill(stringResource(R.string.onb_next)) { st.setOnboardStep(1) }`，无 `enabled` 门禁。
  - `Onboarding.kt:261-264`：图标步 `OnbPill(..., enabled = onbNextEnabled(chosen)) { ... }`。
- **影响**：两步交互门禁不一致；颜色步未选色也可直接进入下一步（虽有默认色兜底，但与图标步标准不同）。
- **修复建议**：统一门禁口径——颜色步若需选择则补 enabled 判定，否则图标步也去掉强制选择。
- **验证方式**：未选颜色/图标分别进入下一步，行为与设计一致。

#### B-25　P2　专注段时长固定 25 分钟，设置不可配

- **证据**
  - `TimerController.kt:52`：`PhaseDef("focus", 25)` 硬编码；`SettingsParts.kt:89-107` 的 SessionSheet 只配目标、短休、长休、周起始，无专注时长。
- **影响**：用户无法调整专注段时长（对照历史 E7 遗留项：短/长休已可配，focus 仍固定）。
- **修复建议**：按产品要求开放专注时长配置并持久化；`phases()` 读取该偏好。
- **验证方式**：设置页调整专注时长后，计时 focus 段总时长随之变化并重启保持。

#### B-26　P2　活动页选中日期 `actSelectedMs` 不随路由切换复位

- **证据**
  - `UiBridge.kt:42`：`val actSelectedMs: MutableState<Long?> = mutableStateOf(null)`。
  - `UiBridge.reset():158-176`：复位清单未包含 `actSelectedMs`。
- **影响**：从活动页切走再返回，可能残留上次选中的历史日期，而非回到今天。
- **修复建议**：`reset()` 中补 `actSelectedMs.value = null`。
- **验证方式**：选中昨日 → 切到其他 Tab 再回活动页，应回到今天。

#### B-27　P2　仪表板第三列复用「休息」标签；本地顺序/显隐镜像 `remember` 无键

- **证据**
  - `Dashboard.kt:356` 与 `360`：短休列、长休列都用 `R.string.dash_label_break`。
  - `Dashboard.kt:113-114`：`val order = remember { mutableStateListOf(*st.dashOrder...) }`、`hidden` 同构，`remember` 未带 `st.dashOrder/dashHidden` 键；外部若改持久化，本地镜像可能滞后。
- **影响**：长休/短休文案不可区分；镜像在持久化被外部更新时存在滞后窗口。
- **修复建议**：长休使用独立标签资源；镜像 `remember` 加键或直接读仓库派生。
- **验证方式**：核对仪表板三列标签文案；仓库顺序被改后仪表板镜像同步。

#### B-28　P2　时段分配弹层「时间（小时/分钟）」模式选择不落库

- **证据**
  - `TaskSheetsAllocParts.kt:45-53`：`mode` 切换两模式；`hrs`/`mins` 仅本地状态；确认只 `onPick(segs)`：
    ```kotlin
    onConfirm = { onPick(segs); onDismiss() },
    ```
    小时/分钟值未进入草稿。
- **影响**：切到时间模式后调整的 hrs/mins 确认即丢弃，属半实现死分支。
- **修复建议**：时间模式确认时把 hrs/mins 换算为草稿字段落库，或移除该模式入口。
- **验证方式**：分配 Sheet 切时间模式调小时/分钟 → 确认，草稿应保留对应时长。

---

## 3. 已核实无问题清单（带证据）

| # | 结论 | 证据定位 |
|---|---|---|
| N1 | 单一数据源：业务态只经 `AppState` 门面；UI 临时态只落在 `UiBridge`，core 不反向依赖 ui | `State.kt:74-94`（门面组装四仓库/控制器）；`UiBridge.kt:30-32`（注释明确「纯界面态，不进 core、不落库」） |
| N2 | 仓库变更方法均持久化：任务增/改/完成/删/恢复/彻底删/清空；活动记录；设置项 | `TaskRepository.kt:205-250`（各方法末 `persistTasks()/persistDeleted()`）；`ActivityRepository.kt:157-186`；`SettingsRepository.kt:142-194` |
| N3 | 任务增/完成/删除/恢复/彻底删/清空回收站均接仓库方法，UI 无旁路写状态 | `State.kt:196-209`；`TaskListScreens.kt:144/163/171` |
| N4 | 列表计数/过滤/排序与仓库同源，selector 不另拼口径 | `AppSelectors.kt:29-48` 委托 `Repo.count/filter/summarize/rangeStats`；`TasksOverview` 经 `st.count/filter` |
| N5 | 计时时间戳模型闭环：暂停累计、继续按锚点校准、结束/跳过按实际已过秒落库 | `TimerController.kt:94-98`（elapsedMs）、`125-136`（暂停/继续）、`112-142`（finishEarly/next 记账）、`249-273`（recordCurrentPhase） |
| N6 | 分享 4 页上屏与离屏导出同源：同一 `ShareCardPage` + 同一 `ShareCardSpec` | `ActivityExtrasParts.kt:88-106`（spec 与渲染入口）；屏幕 pager `141`、离屏 `192`；`ShareImageRenderer.kt:54-64` 复用同一 Composable |
| N7 | 分享位图资源回收 + 历史图 12 张上限清理 | `ActivityExtrasShareParts.kt:292`（`MAX_SHARE_IMAGES = 12`）、`312-320`（删除下标计算）；`ShareImageRenderer.kt:67-74`（releaseView disposeComposition + removeView） |
| N8 | 引导完成态持久化，重启不再进引导 | `State.kt:345`（`markOnboarded` 写 `onboarded`）；`State.kt:280`（路由读 `onboarded`） |
| N9 | 前台服务/通知权限声明与启动口径：manifest 三权限；运行时申请一次；服务仅在计时运行时启动 | `AndroidManifest.xml`（`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`）；`MainActivity.kt:118-123`；`ServiceDecision.kt`（running 判定）；`MainActivity.kt:103-106` |
| N10 | 活动卡片增/删/排序/比较开关真实落库并被卡片消费 | `ActivityAddCardSheet.kt:118-130`；`SettingsRepository.kt:171-194`；`ActivityExtraCards.kt:96/169/170-171/240-242`（比较开关消费） |
| N11 | 跨天/月末/跨年与周起始核心口径用 ZoneId + weekStart 对齐 | `Data.kt` `shiftDay/recordDate/alignedWeekBars/alignedWeekMinuteBars`；测试 `R23DstTimezoneTest.kt`、`R23WeekStartTest.kt` |
| N12 | 语言在 Compose 树内即时切换、文件口径重启保持 | `AppShell.kt:140/162`（wrap `st.lang`）；`SettingsRepository.setLang` 落盘；测试 `R21LocaleSettingsTest.kt`、`R23LocaleContextTest.kt` |
| N13 | 生产路径无残留假数据/演示 seed；首启 0 任务 0 记录 | 全仓 grep 无 demo/mock/seed 生产种子；`State.kt:88-92`（empty 首启空态） |
| N14 | 文件原子写：tmp→fsync→rename→bak 备份；退后台/ViewModel 清理排空队列 | `Store.kt:119-150`（writeTo）、`174-184`（flush）；`MainActivity.kt:112-116`；`AppStateViewModel.kt:30-34` |
| N15 | JSON 行级容错：单行损坏跳过不回退整包；仓库读盘 `runCatching` 回退 | `Store.kt:203-219`（`decodeLinesLenient`）；各仓库读取处 `runCatching { ... }.getOrNull(...)` |
| N16 | 既有联动单测库存覆盖任务/活动/计时/分享/主题/语言链路 | `app/src/test/java/` 63 个测试文件，含 `R27CrossPageLinkageTest`、`R27TasksFabTest`、`R27ThemeTest`、`R27DashboardMetricsTest`、`R27TimelineLayoutTest`、`R27ShareCardSpecTest`、`R27ActivityCardPersistenceTest`、`TimerResumeTest`、`R23RecordGateTest` 等 |
| N17 | 通知构造为纯模型、相位文案/标志位与相位索引解耦；完成通知高优先级告警类 | `NotifyBuilder.kt:43-101` |
| N18 | 卡片编辑态（长按拖拽/红 −/上下移）与持久化顺序联动 | `ActivityScreenListParts.kt:144-224`；`State.kt:167-180` |
| N19 | 旧 v1/v2 计时快照（`|` 文本）与旧 prefs 迁移有兜底 | `TimerController.kt:333-345`（`decodeLegacyTimer`）；`Store.kt:77-79`（prefs 一次性迁移来源） |
| N20 | 主题/强调色/防休眠/图标切换均接仓库并持久化 | `ThemeScreens.kt:89-104/148/181/269`；`SettingsRepository` 对应 setter；`R27ThemeTest`、`R28ThemeTest` |

---

## 4. 本维度 P0 / P1 统计

| 级别 | 数量 | 编号 |
|---|---|---|
| P0 | 0 | — |
| P1 | 3 | B-01、B-02、B-03 |
| P2 | 25 | B-04 … B-28 |

**重点结论**

1. **最需优先修复 B-01（添加活动脏态保存断裂）**：改动类型/时间后唯一可见的 ✓ 与「放弃更改」等价，手动补录记录静默丢失，是核心补录流程在非默认态不可用的链路级缺陷。
2. **B-02、B-03 同属功能「假可用/不可达」**：提醒开关无消费方且两行重复；搜索截断 20 条，超出任务全局不可达。两者都应在本轮闭环前要么接真实后端能力，要么撤下不可用入口。
3. **数据层主干是健康的**：单一数据源、仓库即落库、计时时间戳模型、分享上下屏同源、原子写与容错、引导/主题/语言持久化均经代码核实闭环（见 §3）；问题集中在个别 UI 链路断点、口径分叉与低版本/边界场景，未发现 P0 级崩溃或存量数据丢失。

> 附注：Issue #1 / #4 原文因 `gh` 不可用未能逐条核对；本轮条款对照以 `INTERACTION_GUIDE.md` 与 `r27_plan.md` 为准。既有 63 个单测文件本轮未在本机复跑（JDK/Gradle 版本约束），测试覆盖方向已在 §3 N16 标注。

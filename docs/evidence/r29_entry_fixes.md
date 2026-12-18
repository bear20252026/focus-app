# R29 线 C「入口与假设置修复」落地说明

基线：`r29/integrate` 8f2fb6c；分支：`r29/entry-fixes`。对应审计：R28 audit P1-02 / P1-03 / P1-04、B-22 / B-24。

## 逐项结论

### P1-02 紧凑态计时胶囊入口 — DONE

- 紧凑（滚动收起）态下，胶囊主体（时间 / 标题区）成为独立可点击热区，点击调用 `st.openTimer()` 打开全屏 `TimerSheet`；展开态保留原三点钮入口。
- 热区与左侧圆环内层（`toggleMode`）、右侧播放钮（`toggleTimer`）分区不重叠；补 `contentDescription` 语义标签与点击触觉反馈；胶囊几何 / 字号未改。
- 改动：`ui/shell/BottomCluster.kt`（主体热区修饰挂在时间 `Column` 上，紧凑态才挂载 clickable）。

### P1-03 通知 / 提醒假生效 — 部分真实落地（通知真实闭环；智能提醒调度撤下，见下）

**最终选择的路线：通知走真实能力；智能提醒（定时 / 重复提醒）本轮不做，撤下无消费的假开关行与假字段。**

#### 已落地的真实部分（通知）

- 设置仓拆出独立持久化键 `notifications`（旧键 `reminders` 在首次读取时迁移：旧值迁入新键）。
- 对外 API：`AppState.notifications` / `AppState.setNotifications(b)`；`SettingsRepository.notifications` / `setNotifications(b)`。
- 权限：`MainActivity` 启动时请求 `POST_NOTIFICATIONS`（API 33+）；被拒后可由设置页「实时活动」行跳转系统通知设置页（`ACTION_APP_NOTIFICATION_SETTINGS`）。
- 真实消费方：`TimerService.postFinishNotification()` 读取 `st.notifications`，关闭时不再发相位完成提醒弹窗。
- 常驻状态通知属前台服务前台化必需（系统要求 startForeground 5 秒内带通知），保留；它不是可被开关关闭的「提醒」。

#### 撤下的部分（智能提醒，诚实说明）

- 真实提醒调度（AlarmManager / WorkManager 定时或重复提醒）本轮未闭环：缺少可验证的调度—触发—点击回跳链路，JVM 单测也无法覆盖 Android 闹钟 / 后台任务行为。
- 因此撤下设置页「智能提醒」假开关行（原 Bulb 行），删除无消费的 `reminders` 持久化字段与对应对外 API；不保留假按钮 / 假开关 / 假重复行。
- 旧数据迁移仅保留 `reminders → notifications` 这一步；没有遗留任何读取旧键的生产消费方。

#### 消费方位置

- 通知键读取：`TimerService.kt#postFinishNotification`（相位完成通知）。
- 通知键写入：`SettingsScreen.kt#NotificationSwitch`（设置页 Bell 行开关 / 整行点击）。

### P1-04 搜索全量 — DONE

- 去掉 `st.tasks.take(20)`，纯过滤逻辑下沉 `core/SearchFilter.kt`，对全量任务过滤 / 计数，保持原顺序。
- 结果列表改 `LazyColumn` 懒加载渲染（`items` 按任务 id 做 key）。
- 改动：`ui/screens/SearchScreen.kt`、`core/SearchFilter.kt`。

### B-22 搜索过滤钮 / SYSTEM 语言 — DONE

- 空查询（含纯空白）时左侧过滤钮禁用：不切换过滤态、视觉置灰；分段 chips 仍仅在有查询时显示。
- `SYSTEM` 不再直接按中文处理：新增 `LocaleHelper.isZh(lang, systemLanguage)`，先解析系统实际语言代码再判中 / 英；到期日文案走该判定。

### B-24 引导颜色步门禁 — DONE

- 颜色步与图标步统一门禁口径：共用 `onbNextEnabled(chosen)`，未在本步主动选中任一色时「下一步」禁用；选中后才启用。

## 测试

- `core/SettingsNotificationTest`：通知键默认开、往返持久化、旧 `reminders` 键迁移（true / false）、新键覆盖旧值。
- `core/SearchFilterTest`：全量过滤（第 25 条唯一样例命中）、完成态过滤、忽略大小写、空查询禁用、空查询不过滤完成态。
- `core/LocaleHelperIsZhTest`：显式语言固定判定；SYSTEM 按注入系统语言解析。
- `ui/screens/OnboardingGateTest`：两步共用门禁函数，未选禁用、选中启用。
- 未引入 Robolectric；全部为纯 JVM 单测。

## 未做 / 限制

- 智能提醒调度（AlarmManager / WorkManager）未实现；如后续接入，需新增调度器、触发回跳 PendingIntent 与对应单测 / 真机走查。
- 常驻 FGS 通知不能被通知开关关闭（系统前台服务约束）；开关只控制相位完成提醒弹窗。
- 本机未运行 gradle；编译与单测以 CI（`build.yml`）为准。

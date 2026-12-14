# CORE_V2 契约（core owner 实现，其余屏幕按此接数）

目标：消灭"四个 0"，让休息/读书也有真实记录；任务与设置全量持久化并兼容旧存储。

## 1. Record

```kotlin
data class Record(
    val id: String,
    val kind: String,        // "focus" | "short" | "long" | "reading"（非专注活动，label 存名称）
    val label: String? = null,   // kind=reading 时为用户输入的活动名（如"读书"），其余为 null
    val taskId: String? = null,  // kind=focus 时关联任务；休息/读书为 null
    val startMs: Long,
    val endMs: Long,
    val sec: Int,
)
```

- 计时器**每个相位结束都写记录**：focus → kind="focus" + taskId；short → "short"；long → "long"（无论是否中途跳过，写实际已过秒数；sec<1 不写）。
- 「添加活动」写 kind="reading" + label。
- 旧存储迁移：读到无 `kind` 字段的记录一律 `kind="focus"`（v1→v2 迁移，不丢数据）。

## 2. 汇总 API（屏幕只准调这些，不准自己 filter 拼数）

```kotlin
data class KindStat(val count: Int, val sec: Int)

class AppState {
    fun summaryOf(day: DayInfo): Summary          // 单日
    fun rangeSummary(range: DateRange): Summary   // 本周/过去10天/本月
}
data class Summary(
    val focus: KindStat, val short: KindStat, val long: KindStat, val reading: KindStat,
)
```

映射关系（屏幕侧禁止改口径）：
- 仪表板「休息」= summary.short，另加 reading 的独立展示（如有该栏位则用 reading）。
- 活动页「短暂休息 / 长时间休息」= summary.short / summary.long。
- 活动页「任务活动」列表、时间线：按 kind 分组，休息/读书也出现在时间线里（label 用本地化串）。
- 年度概览：12 个月 focus 计数（`yearMonths` 现有 API 保持）。

## 3. 任务 CRUD（必须真实改持久化数据并刷新统计）

create(title, note, dueMs?, slot?, estMin) / complete(id) / uncomplete(id) / softDelete(id) /
restore(id) / purge(id) / updateTitle / move 排序（今日/即将到期/全部/已完成/已删除筛选由 kind 决定）。

## 4. 设置持久化

`Settings`（语言、主题色、每日目标、周起始日、提醒开关、休息时长 short/long…）全部进 `Store`，冷启动读回；键名见 docs/HARDCODE_FIX.md 键表，新增键追加。

## 5. 空态数据

`Fixtures.state()` 之外的 `AppState.empty(store, clock)` 就是生产首启状态：0 任务、0 记录、默认设置。屏幕必须渲染原型对应空状态样式（不许白屏、不许写死示例数字）。

# 写死数据审计（HARDCODE AUDIT）

> 基准规则（用户本轮硬约束，优先级高于像素复刻）：这是**能真正用的计时/计划 App**。
> 设计稿里的 `19:57`、`05:00`、`星期日`、`2026年12月13日`、`1 个 Focus 时段 / 1 分钟` 全部是**示例数据**，不是常量。
> 本文件是**清理前的原始清单**；逐条修复状态以 `docs/HARDCODE_FIX.md` 为准。

扫描命令：
```bash
grep -rn "2026\|Repo.TODAY\|currentTimeMillis()\|Date()" app/src/main/java
grep -rn '">[^<]*[0-9][^<]*<' app/src/main/res/values/strings_*.xml
```

## A. 时间源被写死（最高危）

| # | 位置 | 写死内容 | 后果 | 目标 |
|---|---|---|---|---|
| A1 | `core/Data.kt:41-42` | `const val TODAY = "2026-12-13"`，注释"不跟随系统时钟" | 全 App 的"今天"永远是 2026-12-13 | 删除；`today` 由 `Clock` 实时推导 |
| A2 | `core/Data.kt:50` | 种子任务 `due = TODAY` | 到期日永远是那天 | 种子移出生产 |
| A3 | `core/Data.kt:60` | 种子记录 `Record("t1", 719, 721, 105, TODAY)` | 活动/时间轴/统计永远是这条假记录 | 种子移出生产 |
| A4 | `core/State.kt:36` | `val today = Repo.TODAY`（构造时求值一次） | 跨天不刷新 | 每次读都从 Clock 算 |
| A5 | `core/State.kt:121,124` | `System.currentTimeMillis()` 直调 | 无法注入、无法测 | 走 `Clock` |
| A6 | `core/State.kt:152` | 同上（tick 内） | 无法按真实流逝校准 | 走 `Clock` |
| A7 | `core/State.kt:160` | `Date().hours*60 + minutes` | 时间轴起点写死当天当前分钟 | 走 `Clock` |
| A8 | `ui/screens/Dashboard.kt:59-65` | 把 `Repo.TODAY` 解析成日历 | "星期日"永远是那天 | `st.weekdayIndex` |
| A9 | `ui/screens/TaskListScreens.kt:101` | `LocaleHelper.isoDate(Date())` | 屏幕绕过 Clock | `st.today` |
| A10 | `ui/screens/ActivityScreen.kt:57,118-119` | `remember { Date() }` + 近 7 天窗口 | 区间不随日期走 | `st.now` / core 区间函数 |
| A11 | `ui/screens/ActivityParts.kt:65,145` | `Calendar.getInstance()` 按 now 反推 | 同上 | 参数由 core 传入 |

## B. 统计/计数被写死

| # | 位置 | 写死内容 | 目标 |
|---|---|---|---|
| B1 | `ui/screens/ActivityParts.kt:122-123` | 短休/长休两栏固定 `"0"` | 由 records 汇总 |
| B2 | `core/Data.kt:68` | `seedWeek() = [1,0,0,0,0,0,0]` 七日柱图写死 | 由 records 按日聚合 |
| B3 | `core/Data.kt:44` | `GOAL = 3`（每日目标） | 保留为**可配置**项并持久化，不作为统计结果 |
| B4 | `core/Data.kt:70-73` | `seedDeleted()` 假的回收站条目 | 由真实删除产生 |

## C. 文案模板

| # | 位置 | 情况 | 处理 |
|---|---|---|---|
| C1 | `strings_act.xml:25` `act_range_label` | `%1$s至 %2$d`（"至" 与 `%2$d` 之间缺空格，且区间下界用字符串、上界用数字，口径不一） | 统一两个占位符类型与间距 |
| C2 | `strings_act.xml:43` | `%1$d 个 Focus 时段` ✅ 已是占位符 | 保持，数值必须来自 records |
| C3 | `strings_dash.xml:24` `dash_date_full` | `%1$d年%2$d月%3$d日` ✅ 占位符 | 保持，由 Clock 传入 |
| C4 | 其余 `strings_*.xml` | 抽查未发现裸数字字面量（如"3 个"） | 每新增文案必须带占位符 |

## D. 逻辑缺口（不是写死，但属于"假实现"）

| # | 现状 | 目标 |
|---|---|---|
| D1 | 暂停/继续只改 `running` 标志，相位切换不重置、不自动 | 完整状态机：暂停/继续/上下一段/延长/自定义时长；相位结束自动进下一段 |
| D2 | 剩余时间靠每秒自减 | 用 `runningSince + elapsedBeforePause + totalSec` 重算，后台回来按真实时间校准 |
| D3 | 进度环比例与胶囊时间各自算 | 统一 `progress = 1 - left/total` |
| D4 | 生产首启带示例任务 | 首启为空（引导页之后就是空状态） |
| D5 | 冷启动只恢复部分字段 | tasks/records/deleted/theme/lang/appIcon/**计时状态**全量恢复 |

## E. 清理后必须成立的验收（写进 VISUAL_SPEC §9）

1. 注入时钟拨到 `2026-12-31 23:59` 与 `2027-01-01 00:01`：`today`、星期、月份、年度概览、任务分组、活动页四个区间全部跟着变。
2. 新建 → 统计 +1 且列表出现；勾完成 → 未完成 -1 / 完成 +1；删除 → 已删除 +1 且可恢复。
3. 计时器跑完一个相位 → 自动进下一相位；模拟后台 10 分钟回来 → 剩余少 10 分钟、进度环同比例。
4. 冷启动后任务、主题、语言、计时状态全在。
5. `grep` 上述三条命令在生产代码里零命中（Clock 实现内部除外）。

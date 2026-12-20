package com.focus.app.core

import androidx.compose.runtime.mutableStateListOf
import com.focus.app.domain.repository.ActivityRepository as DomainActivityRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 活动记录内存持有者（UI / 计时引擎的同步读侧）。
 *
 * WO-3 起不再持有文件存储 / JSON 编解码；本地闸门（区间 / 时长 / 重叠）与统计口径
 * 保持不变。生产路径绑定领域仓库：记录先乐观进入本地列表，再在后台转发到领域仓库；
 * 领域流回灌后以持久化侧为准刷新。纯 JVM / 测试路径不传领域仓库，列表驻留内存。
 */
class ActivityRepository(
    private val clock: Clock = SystemClock,
    private val settings: SettingsRepository? = null,
    private val initial: Persisted? = null,
    private val scope: CoroutineScope? = null,
    private val domain: DomainActivityRepository? = null,
) {
    /** 内部可变列表；对外只读视图见 [records]，写操作一律走本仓库方法。 */
    private val _records = mutableStateListOf<Record>()

    /**
     * 记录变更版本号：每次写入自增。UI 侧 `remember(st.recordsVersion, ...)` 以此为键失效，
     * 避免只读包装对象实例稳定导致派生结果永久陈旧。
     */
    private var _recordsVersion = 0
    val recordsVersion: Int get() = _recordsVersion

    /** 对外暴露同一份可变列表的只读视图；句柄身份稳定，写入经仓库方法。 */
    val records: List<Record> get() = _records

    init {
        if (initial != null) {
            _records.addAll(initial.records)
        }
        bindDomain()
    }

    /** 订阅领域流：宽区间回灌全部记录。 */
    private fun bindDomain() {
        val repo = domain ?: return
        val s = scope ?: return
        s.launch {
            repo.observeRecords(0L, Long.MAX_VALUE).collect { list ->
                _records.clear()
                _records.addAll(list.map { it.toCore() })
            }
        }
    }

    // ---------- 变更 ----------
    /**
     * 新增记录并即时入本地列表。写入闸门（产品口径，定版于 R23-P2）：
     * - 区间倒挂（`endMs <= startMs`）、空时长（`sec <= 0`）、时长 > 24h：拒绝入库并 WarnLog；
     * - 与既有记录区间相交：**拒绝新记录**，保留先写入的前者。选择「写入拒绝」而非「统计去重」，
     *   重叠时段不会在任意聚合口径里被重复计数；相邻相切（既有 end == 新 start）不算重叠，放行。
     *
     * @return [RecordResult.Accepted] 已入本地列表；[RecordResult.Rejected] 未入库，
     *   [RecordResult.Rejected.reason] 为稳定提示键。
     */
    fun addRecord(r: Record): RecordResult {
        recordValid(r)?.let { return it }
        if (overlapsExisting(r)) {
            WarnLog.w(TAG, "拒绝重叠记录 id=${r.id}")
            return RecordResult.Rejected(RecordGateReason.OVERLAP)
        }
        _records.add(r)
        _recordsVersion++
        forward { addValidated(r.toDomain()) }
        return RecordResult.Accepted
    }

    /**
     * 区间 / 时长合法性：end>start、sec ∈ [1, 24h]、墙钟区间不超过 24h。
     * @return null 表示合法；否则为拒绝结果（携带原因键）。
     */
    private fun recordValid(r: Record): RecordResult? {
        if (r.endMs <= r.startMs) {
            WarnLog.w(TAG, "拒绝倒挂记录 end<=start id=${r.id}")
            return RecordResult.Rejected(RecordGateReason.INVALID)
        }
        if (r.sec !in 1..Repo.RECORD_MAX_SEC) {
            WarnLog.w(TAG, "拒绝非法时长记录 sec=${r.sec} id=${r.id}")
            return RecordResult.Rejected(RecordGateReason.INVALID)
        }
        if (r.endMs - r.startMs > Repo.RECORD_MAX_SEC * 1000L) {
            WarnLog.w(TAG, "拒绝超 24h 区间记录 id=${r.id}")
            return RecordResult.Rejected(RecordGateReason.OVERLONG)
        }
        return null
    }

    /** 半开区间相交：[startMs, endMs) 与既有任一记录相交即视为重叠；相切不算相交。 */
    private fun overlapsExisting(r: Record): Boolean =
        _records.any { it.startMs < r.endMs && r.startMs < it.endMs }

    /**
     * 添加非专注活动（读书等）：落库为 kind="reading"，label 为用户输入的活动名；
     * 时长按分钟换算成 sec，起止时间由当前时钟推导。分钟钳制 1..180 防 Int 溢出。
     * @return [RecordResult.Accepted] 已落库；[RecordResult.Rejected] 未入库并携带原因键。
     */
    fun addReadingActivity(label: String, minutes: Int): RecordResult {
        val name = label.trim()
        if (name.isEmpty()) return RecordResult.Rejected(RecordGateReason.INVALID)
        val mins = minutes.coerceIn(1, 180)
        val end = clock.nowMs()
        val start = end - mins * 60_000L
        return addRecord(Record(
            id = newRecordId(),
            kind = Record.KIND_READING,
            label = name,
            taskId = null,
            startMs = start,
            endMs = end,
            sec = mins * 60,
        ))
    }

    /**
     * 手动添加活动记录（「添加活动」页保存）：按所选 kind 与起止毫秒落库并即时持久化。
     * - [kind]：focus / short / long；
     * - [taskId]：仅 focus 可关联任务，休息类一律写 null（core 兜底过滤）；
     * - [detail]：「工作内容」多行文本（行间换行分隔），空白归一为 null；
     * - 合法性 / 重叠校验统一走 [addRecord] 闸门：倒挂、空时长、超 24h、与既有记录重叠均拒绝入库。
     *
     * @return [RecordResult.Accepted] 已落库；[RecordResult.Rejected] 未入库并携带原因键。
     */
    fun addManualRecord(
        kind: String,
        startMs: Long,
        endMs: Long,
        taskId: String? = null,
        detail: String? = null,
    ): RecordResult {
        val clampedEnd = maxOf(startMs, endMs)
        val sec = ((clampedEnd - startMs) / 1000).toInt().coerceAtLeast(1)
        val cleanDetail = detail?.trim().orEmpty().ifEmpty { null }
        return addRecord(Record(
            id = newRecordId(),
            kind = kind,
            label = null,
            taskId = taskId?.takeIf { kind == Record.KIND_FOCUS },
            startMs = startMs,
            endMs = clampedEnd,
            sec = sec,
            detail = cleanDetail,
        ))
    }

    // ---------- 统计查询（全部由 records 现算，无写死计数） ----------
    val stats: Stats get() = Repo.rangeStats(_records, DateRange.ALL, today, clock.zone())

    /** 今日时段数。 */
    fun segmentsToday(): Int = Repo.sessions(_records, DateRange.TODAY, today, clock.zone())

    /** 指定区间的专注分钟。 */
    fun minutes(range: DateRange): Int = Repo.minutes(_records, range, today, clock.zone())

    /** 近 7 天时段数，下标 0 = 今天；供柱图读取（滚动窗口口径）。 */
    fun weekBars(): List<Int> = Repo.weekBars(_records, today, clock.zone())

    /**
     * 按周起始日对齐的本周 7 根柱：周起始日取自设置仓库同一偏好（0=周日 … 6=周六）。
     * 现有活动页柱图仍走滚动口径 [weekBars]；本入口供周起始偏好接线使用。
     */
    fun alignedWeekBars(): List<DayBucket> =
        Repo.alignedWeekBars(_records, today, clock.zone(), weekStart)

    /** 今日时间轴胶囊。 */
    fun timelineToday(): List<TimelineSegment> = Repo.timelineToday(_records, today, clock.zone())

    /** 指定年度 12 个月的专注分钟合计。 */
    fun yearMonths(year: Int): List<Int> = Repo.yearMonths(_records, year, clock.zone())

    /** 月度补充统计：每月 focus 时段数 + 活跃天数；分钟数仍由 [yearMonths] 聚合。 */
    fun monthExtras(year: Int): List<MonthExtra> =
        Repo.monthExtras(_records, year, clock.zone())

    /** 指定区间汇总（focus / short / long / reading 分类）。 */
    fun rangeSummary(range: DateRange): Summary =
        Repo.summarize(_records) { Repo.inRange(it, range, today, clock.zone()) }

    /** 指定单日汇总。 */
    fun summaryOf(day: DayInfo): Summary =
        Repo.summarize(_records) { Repo.recordDate(it, clock.zone()) == day.iso }

    /** 指定区间统计（仅 focus，兼容旧入口）。 */
    fun rangeStats(range: DateRange): Stats = Repo.rangeStats(_records, range, today, clock.zone())

    /** R25 柱图分钟桶：按周起始偏好对齐的本周 7 天专注分钟（与 alignedWeekStats 同窗口）。 */
    fun alignedWeekMinuteBars(): List<DayBucket> =
        Repo.alignedWeekMinutes(_records, today, clock.zone(), weekStart)

    /** R25 柱图分钟桶：WEEK 滚动 7 天 / LAST_10 10 天 / MONTH 当月每天专注分钟。 */
    fun dailyMinuteBuckets(range: DateRange): List<DayBucket> =
        Repo.dailyBucketMinutes(_records, range, today, clock.zone())

    /** R25 本周统计（与 alignedWeekMinuteBars 同窗口同口径；本周段汇总文案用）。 */
    fun alignedWeekStats(): Stats =
        Repo.alignedWeekStats(_records, today, clock.zone(), weekStart)

    /** 区间按日聚合桶（WEEK 7 / LAST_10 10 / MONTH 当月天数），供柱图读取。 */
    fun dailyBuckets(range: DateRange): List<DayBucket> =
        Repo.dailyBuckets(_records, range, today, clock.zone())

    /** 区间起始 ISO 日期（区间文案用）。 */
    fun rangeStartIso(range: DateRange): String =
        Repo.rangeStartIso(range, today, clock.zone())

    /** 周起始日（0=周日 … 6=周六）：优先读设置仓库，无设置注入时默认周日。 */
    private val weekStart: Int get() = settings?.weekStart ?: 0

    private val today: String get() = localDateIso(clock.nowMs(), clock.zone())

    private fun forward(action: suspend DomainActivityRepository.() -> Unit) {
        val repo = domain ?: return
        val s = scope ?: return
        s.launch { action(repo) }
    }

    private fun newRecordId(): String = UUID.randomUUID().toString()

    private companion object {
        private const val TAG = "ActivityRepository"
    }
}

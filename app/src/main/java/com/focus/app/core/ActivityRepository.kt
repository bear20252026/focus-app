package com.focus.app.core

import androidx.compose.runtime.mutableStateListOf
import java.util.UUID

/**
 * 活动记录仓库：持有全部专注 / 休息 / 读书记录，负责落库与区间聚合查询。
 *
 * 持久化格式（C2）：
 * - v3：JSON 数组对象（[JsonCodec]）；
 * - v1：`taskId|startMin|endMin|sec|date`（无 kind）；v2：`id|kind|label|taskId|startMs|endMs|sec`；
 * - 单条解析失败：跳过该条并记日志，整包不崩。
 */
class ActivityRepository(
    private val store: Store,
    private val codec: JsonCodec = KotlinJsonCodec,
    private val clock: Clock = SystemClock,
    initial: Persisted? = null,
) {
    val records = mutableStateListOf<Record>()

    init {
        if (initial != null) {
            records.addAll(initial.records)
        } else {
            restoreRecords()
        }
    }

    private fun recordToObj(r: Record): JsonObj = mapOf(
        "id" to r.id,
        "kind" to r.kind,
        "label" to r.label,
        "taskId" to r.taskId,
        "startMs" to r.startMs,
        "endMs" to r.endMs,
        "sec" to r.sec,
    )

    private fun num(o: JsonObj, key: String, def: Long): Long =
        (o[key] as? Number)?.toLong() ?: def

    private fun objToRecord(o: JsonObj, index: Int): Record? {
        val id = (o["id"] as? String).orEmpty().ifEmpty { "r$index" }
        return Record(
            id = id,
            kind = (o["kind"] as? String)?.ifEmpty { Record.KIND_FOCUS } ?: Record.KIND_FOCUS,
            label = o["label"] as? String,
            taskId = o["taskId"] as? String,
            startMs = num(o, "startMs", 0L),
            endMs = num(o, "endMs", 0L),
            sec = (o["sec"] as? Number)?.toInt() ?: 0,
        )
    }

    private fun persistRecords() {
        store.putString("records", codec.encodeArray(records.map(::recordToObj)))
        store.putString("schema", Repo.SCHEMA_VERSION)
    }

    private fun restoreRecords() {
        val raw = store.getString("records") ?: return
        val v3 = runCatching { codec.decodeArray(raw) }.getOrNull()
        if (v3 != null) {
            v3.forEachIndexed { i, obj -> objToRecord(obj, i)?.let { records.add(it) } }
            return
        }
        // 旧 v1/v2：逐行 `|` 分隔迁移；坏行跳过并记日志。
        val zone = clock.zone()
        raw.split("\n").filter { it.isNotEmpty() }.forEachIndexed { i, line ->
            decodeLegacyRecord(line, zone, i)?.let { records.add(it) }
                ?: WarnLog.w(TAG, "跳过损坏记录: $line")
        }
        persistRecords()
        store.putString("schema", Repo.SCHEMA_VERSION)
    }

    /** v1：taskId|startMin|endMin|sec|date；v2：7 字段。缺字段给默认值。 */
    private fun decodeLegacyRecord(line: String, zone: java.time.ZoneId, index: Int): Record? {
        val f = line.split("|", limit = 8)
        if (f.size == 5) {
            val taskId = f[0].ifEmpty { null }
            val startMin = f[1].toIntOrNull() ?: 0
            val endMin = f[2].toIntOrNull() ?: 0
            val sec = f[3].toIntOrNull() ?: 0
            val date = f[4].ifEmpty { today }
            val startMs = isoToMs(date, zone) + startMin * 60_000L
            val endMs = isoToMs(date, zone) + endMin * 60_000L
            return Record(
                id = "v1-$index", kind = Record.KIND_FOCUS, label = null, taskId = taskId,
                startMs = startMs, endMs = endMs, sec = sec,
            )
        }
        if (f.size < 7) return null
        return Record(
            id = f[0].ifEmpty { "r$index" },
            kind = f[1].ifEmpty { Record.KIND_FOCUS },
            label = f[2].ifEmpty { null },
            taskId = f[3].ifEmpty { null },
            startMs = f[4].toLongOrNull() ?: 0L,
            endMs = f[5].toLongOrNull() ?: 0L,
            sec = f[6].toIntOrNull() ?: 0,
        )
    }

    // ---------- 变更 ----------
    /** 新增专注记录并即时持久化；统计由记录列表现算。 */
    fun addRecord(r: Record) {
        records.add(r)
        persistRecords()
    }

    /**
     * 添加非专注活动（读书等）：落库为 kind="reading"，label 为用户输入的活动名；
     * 时长按分钟换算成 sec，起止时间由当前时钟推导。
     */
    fun addReadingActivity(label: String, minutes: Int) {
        val name = label.trim()
        if (name.isEmpty()) return
        val mins = minutes.coerceAtLeast(1)
        val end = clock.nowMs()
        val start = end - mins * 60_000L
        addRecord(Record(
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
     * - [sec] 按起止差换算；起止倒挂时钳制为 1 秒，不写空记录。
     */
    fun addManualRecord(kind: String, startMs: Long, endMs: Long, taskId: String? = null) {
        val clampedEnd = maxOf(startMs, endMs)
        val sec = ((clampedEnd - startMs) / 1000).toInt().coerceAtLeast(1)
        addRecord(Record(
            id = newRecordId(),
            kind = kind,
            label = null,
            taskId = taskId?.takeIf { kind == Record.KIND_FOCUS },
            startMs = startMs,
            endMs = clampedEnd,
            sec = sec,
        ))
    }

    // ---------- 统计查询（全部由 records 现算，无写死计数） ----------
    val stats: Stats get() = Repo.rangeStats(records, DateRange.ALL, today, clock.zone())

    /** 今日时段数。 */
    fun segmentsToday(): Int = Repo.sessions(records, DateRange.TODAY, today, clock.zone())

    /** 指定区间的专注分钟。 */
    fun minutes(range: DateRange): Int = Repo.minutes(records, range, today, clock.zone())

    /** 近 7 天时段数，下标 0 = 今天；供柱图读取。 */
    fun weekBars(): List<Int> = Repo.weekBars(records, today, clock.zone())
    val week: List<Int> get() = weekBars()

    /** 今日时间轴胶囊。 */
    fun timelineToday(): List<TimelineSegment> = Repo.timelineToday(records, today, clock.zone())

    /** 指定年度 12 个月的专注分钟合计。 */
    fun yearMonths(year: Int): List<Int> = Repo.yearMonths(records, year, clock.zone())

    /** 指定区间汇总（focus / short / long / reading 分类）。 */
    fun rangeSummary(range: DateRange): Summary =
        Repo.summarize(records) { Repo.inRange(it, range, today, clock.zone()) }

    /** 指定单日汇总。 */
    fun summaryOf(day: DayInfo): Summary =
        Repo.summarize(records) { Repo.recordDate(it, clock.zone()) == day.iso }

    /** 指定区间统计（仅 focus，兼容旧入口）。 */
    fun rangeStats(range: DateRange): Stats = Repo.rangeStats(records, range, today, clock.zone())

    /** 区间按日聚合桶（WEEK 7 / LAST_10 10 / MONTH 当月天数），供柱图读取。 */
    fun dailyBuckets(range: DateRange): List<DayBucket> =
        Repo.dailyBuckets(records, range, today, clock.zone())

    /** 区间起始 ISO 日期（区间文案用）。 */
    fun rangeStartIso(range: DateRange): String =
        Repo.rangeStartIso(range, today, clock.zone())

    private val today: String get() = isoDate(calendarOf(clock.nowMs(), clock.zone()))

    private fun newRecordId(): String = UUID.randomUUID().toString()

    companion object {
        private const val TAG = "FocusApp.ActivityRepo"
    }
}

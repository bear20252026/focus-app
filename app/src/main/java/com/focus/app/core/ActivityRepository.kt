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
    private val settings: SettingsRepository? = null,
    initial: Persisted? = null,
) {
    /** 内部可变列表；对外只读视图见 [records]，写操作一律走本仓库方法。 */
    private val _records = mutableStateListOf<Record>()

    /**
     * 记录变更版本号：每次写入自增。UI 侧 `remember(st.recordsVersion, ...)` 以此为键失效，
     * 避免只读包装对象实例稳定导致派生结果永久陈旧。
     */
    private var _recordsVersion = 0
    val recordsVersion: Int get() = _recordsVersion

    /** 对外只读视图：稳定包装对象，读操作转发到源状态列表（保留 Compose 订阅）；运行期不可经此句柄 add/remove，强转 MutableList 被拒。 */
    private val recordsView: List<Record> by lazy { readOnlyView(_records) { _recordsVersion } }

    val records: List<Record> get() = recordsView

    init {
        if (initial != null) {
            _records.addAll(initial.records)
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
        "detail" to r.detail,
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
            detail = (o["detail"] as? String)?.ifEmpty { null },
        )
    }

    private fun persistRecords() {
        store.putString("records", codec.encodeArray(_records.map(::recordToObj)))
        store.putString("schema", Repo.SCHEMA_VERSION)
    }

    private fun restoreRecords() {
        val raw = store.getString("records") ?: return
        val v3 = runCatching { codec.decodeArray(raw) }.getOrNull()
        if (v3 != null) {
            v3.forEachIndexed { i, obj -> objToRecord(obj, i)?.let { _records.add(it) } }
            return
        }
        if (looksLikeJson(raw)) {
            // JSON 载荷解析失败：绝不落回 legacy `|` 解析器（会把整包读空并覆写为 []）。
            // 先回退 .bak；主备都坏则隔离损坏文件，保留现场供排查，不用空列表覆盖。
            val backup = store.getBackupString("records")
            val bakParsed = backup?.let { runCatching { codec.decodeArray(it) }.getOrNull() }
            if (bakParsed != null) {
                bakParsed.forEachIndexed { i, obj -> objToRecord(obj, i)?.let { _records.add(it) } }
                return
            }
            store.quarantine("records")
            WarnLog.w(TAG, "records JSON 主备均损坏，已隔离损坏文件")
            return
        }
        // 旧 v1/v2：逐行 `|` 分隔迁移；坏行跳过并记日志，好行保留，整包不清空。
        val zone = clock.zone()
        _records.addAll(decodeLinesLenient(raw) { line, i -> decodeLegacyRecord(line, zone, i) })
        persistRecords()
        store.putString("schema", Repo.SCHEMA_VERSION)
    }

    /** v1：taskId|startMin|endMin|sec|date；v2：7 字段。缺字段给默认值；多余字段 / 坏日期拒绝该行。 */
    private fun decodeLegacyRecord(line: String, zone: java.time.ZoneId, index: Int): Record? {
        val f = line.split("|", limit = 8)
        if (f.size == 5) {
            val taskId = f[0].ifEmpty { null }
            val startMin = f[1].toIntOrNull() ?: 0
            val endMin = f[2].toIntOrNull() ?: 0
            val sec = f[3].toIntOrNull() ?: 0
            val date = f[4].ifEmpty { today }
            val startMs = runCatching { isoToMs(date, zone) }.getOrNull() ?: return null
            val endMs = runCatching { isoToMs(date, zone) }.getOrNull() ?: return null
            return Record(
                id = "v1-$index", kind = Record.KIND_FOCUS, label = null, taskId = taskId,
                startMs = startMs, endMs = endMs, sec = sec,
            )
        }
        if (f.size != 7) return null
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

    /** 周起始日（0=周日 … 6=周六）：优先读设置仓库，直读 Store 仅为无设置注入的测试兜底。 */
    private val weekStart: Int
        get() = settings?.weekStart ?: store.getInt("weekStart", 0)

    // ---------- 变更 ----------
    /**
     * 新增记录并即时持久化。写入闸门（产品口径，定版于 R23-P2）：
     * - 区间倒挂（`endMs <= startMs`）、空时长（`sec <= 0`）、时长 > 24h：拒绝入库并 WarnLog；
     * - 与既有记录区间相交：**拒绝新记录**，保留先写入的前者。选择「写入拒绝」而非「统计去重」，
     *   重叠时段不会在任意聚合口径里被重复计数；相邻相切（既有 end == 新 start）不算重叠，放行。
     *
     * @return [RecordResult.Accepted] 已落库；[RecordResult.Rejected] 未入库，[RecordResult.Rejected.reason]
     *   为稳定提示键，调用方应留在页内经 `showHint` 反馈原因。
     */
    fun addRecord(r: Record): RecordResult {
        recordValid(r)?.let { return it }
        if (overlapsExisting(r)) {
            WarnLog.w(TAG, "拒绝重叠记录 id=${r.id}")
            return RecordResult.Rejected(RecordGateReason.OVERLAP)
        }
        _records.add(r)
        _recordsVersion++
        persistRecords()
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
    val week: List<Int> get() = weekBars()

    /**
     * 按周起始日对齐的本周 7 根柱：周起始日取自设置仓库同一 Store 键 `weekStart`（0=周日 … 6=周六）。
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

    private val today: String get() = localDateIso(clock.nowMs(), clock.zone())

    private fun newRecordId(): String = UUID.randomUUID().toString()

    private companion object {
        private const val TAG = "ActivityRepository"
    }
}

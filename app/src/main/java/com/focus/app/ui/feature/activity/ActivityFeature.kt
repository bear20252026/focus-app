package com.focus.app.ui.feature.activity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.core.DateRange
import com.focus.app.core.DayBucket
import com.focus.app.core.KindStat
import com.focus.app.core.MonthExtra
import com.focus.app.core.Record
import com.focus.app.core.Repo
import com.focus.app.core.Stats
import com.focus.app.core.Summary
import com.focus.app.core.Task
import com.focus.app.core.TimelineSegment
import com.focus.app.core.isoWeekdayIndex
import com.focus.app.core.localDateIso
import com.focus.app.core.shiftDay
import com.focus.app.core.toCore
import com.focus.app.domain.model.ActivityCompareFlags
import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.RecordResult
import com.focus.app.domain.model.ThemeMode
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.UUID

/**
 * 添加活动草稿（#13 §4.4 / §4.5）：经 `SavedStateHandle` 持久化，配置变更 / 进程死亡后回填；
 * 草稿不进浮层栈。多行「工作内容」按行保存为字符串列表，落库时以换行拼接为 detail。
 */
@Immutable
data class AddActivityDraft(
    val kind: String = ActivityRecord.KIND_FOCUS,
    val label: String? = null,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val taskId: String? = null,
    val detailRows: List<String> = listOf(""),
)

/** 草稿 ↔ [SavedStateHandle] 存取器；只存可序列化基本类型与字符串列表。 */
class AddActivityDraftStore(private val handle: SavedStateHandle) {

    val draft: AddActivityDraft
        get() = AddActivityDraft(
            kind = handle.get<String>(KEY_KIND) ?: ActivityRecord.KIND_FOCUS,
            label = handle.get<String>(KEY_LABEL),
            startMs = handle.get<Long>(KEY_START) ?: 0L,
            endMs = handle.get<Long>(KEY_END) ?: 0L,
            taskId = handle.get<String>(KEY_TASK),
            detailRows = handle.get<ArrayList<String>>(KEY_ROWS) ?: arrayListOf(""),
        )

    fun setDraft(draft: AddActivityDraft) {
        handle[KEY_KIND] = draft.kind
        handle[KEY_LABEL] = draft.label
        handle[KEY_START] = draft.startMs
        handle[KEY_END] = draft.endMs
        handle[KEY_TASK] = draft.taskId
        handle[KEY_ROWS] = ArrayList(draft.detailRows)
    }

    fun clear() {
        KEYS.forEach { handle.remove<Any?>(it) }
    }

    /** 导出当前草稿键值对；模拟进程死亡后据此重建 `SavedStateHandle` 恢复草稿。 */
    fun snapshot(): Map<String, Any?> = KEYS.associateWith { handle.get<Any?>(it) }

    companion object {
        private const val KEY_KIND = "draft_kind"
        private const val KEY_LABEL = "draft_label"
        private const val KEY_START = "draft_start"
        private const val KEY_END = "draft_end"
        private const val KEY_TASK = "draft_task"
        private const val KEY_ROWS = "draft_rows"
        val KEYS: List<String> = listOf(KEY_KIND, KEY_LABEL, KEY_START, KEY_END, KEY_TASK, KEY_ROWS)
    }
}

/** 添加活动页浮层形态：无 / 类型菜单 / 开始滚轮 / 结束滚轮 / 关联任务选择。 */
enum class AddOverlay { NONE, KIND_MENU, WHEEL_START, WHEEL_END, TASK_MENU }

/** 活动页不可变快照。纯数据、无 Compose / Android 框架引用；统计由核心纯函数在观察到的记录上现算。 */
@Immutable
data class ActivityUiState(
    val records: List<ActivityRecord> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val goal: Int = Repo.GOAL_DEFAULT,
    val actOrder: List<String> = emptyList(),
    val compareFlags: ActivityCompareFlags = ActivityCompareFlags(),
    val selectedMs: Long? = null,
    val nowMs: Long = 0L,
    val nowIso: String = "",
    val weekdayIndex: Int = 0,
    val lang: Lang = Lang.SYSTEM,
    val zone: ZoneId = ZoneId.systemDefault(),
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val weekStart: Int = 0,
    val editing: Boolean = false,
    val draft: AddActivityDraft = AddActivityDraft(),
    val hint: String? = null,
    val summary: Summary = emptySummary(),
    val prevSummary: Summary = emptySummary(),
    val timeline: List<TimelineSegment> = emptyList(),
    val weekBuckets: List<DayBucket> = emptyList(),
    val monthExtras: List<MonthExtra> = emptyList(),
    val recentRange: DateRange = DateRange.WEEK,
    val recentStats: Stats = Stats(0, 0, 0),
    val recentBuckets: List<DayBucket> = emptyList(),
    val allSummary: Summary = emptySummary(),
    val lastFocusTaskId: String? = null,
    val overlay: AddOverlay = AddOverlay.NONE,
    val dirty: Boolean = false,
    val discardAsked: Boolean = false,
    val menuOpen: Boolean = false,
    val addCardOpen: Boolean = false,
    /** 最近一次草稿落库是否被闸门放行；外壳据此在成功后退出添加路由。 */
    val saveSucceeded: Boolean = false,
) {
    companion object {
        fun emptySummary(): Summary = Summary(
            focus = KindStat(0, 0),
            short = KindStat(0, 0),
            long = KindStat(0, 0),
            reading = KindStat(0, 0),
        )
    }
}

/** 活动页动作；UI 只上送意图，VM 经领域仓库执行。 */
sealed interface ActivityAction {
    data class DeleteRecord(val id: String) : ActivityAction
    data class SelectDate(val ms: Long?) : ActivityAction
    data class SetCompareFlags(val flags: ActivityCompareFlags) : ActivityAction
    data class AddCard(val key: String) : ActivityAction
    data class RemoveCard(val key: String) : ActivityAction
    data class ReorderCards(val order: List<String>) : ActivityAction
    data class MoveCard(val key: String, val dir: Int) : ActivityAction
    data class UpdateDraft(val draft: AddActivityDraft) : ActivityAction
    data object SaveDraft : ActivityAction
    data object DiscardDraft : ActivityAction
    data object EnterEdit : ActivityAction
    data object ExitEdit : ActivityAction
    data class SelectRecentRange(val range: DateRange) : ActivityAction
    data class SetOverlay(val overlay: AddOverlay) : ActivityAction
    data class PickKind(val kind: String) : ActivityAction
    data class SetStart(val ms: Long) : ActivityAction
    data class SetEnd(val ms: Long) : ActivityAction
    data class SetTaskId(val taskId: String?) : ActivityAction
    data object AddWorkRow : ActivityAction
    data class RemoveWorkRow(val index: Int) : ActivityAction
    data class ShiftTime(val minutes: Int) : ActivityAction
    data object OpenAdd : ActivityAction
    data object OpenShare : ActivityAction
    data class OpenTask(val id: String) : ActivityAction
    data object OpenYearOverview : ActivityAction
    data class ShowHint(val text: String) : ActivityAction
    data class AddReadingActivity(val name: String, val minutes: Int) : ActivityAction
    data object OpenMenu : ActivityAction
    data object CloseMenu : ActivityAction
    data object OpenAddCardSheet : ActivityAction
    data object CloseAddCardSheet : ActivityAction
    /** 请求展开「放弃更改」确认态（脏草稿关闭前二次确认）。 */
    data object AskDiscard : ActivityAction
    /** 清除「落库成功」一次性标记（外壳退出添加路由后回收）。 */
    data object ClearSaveSucceeded : ActivityAction
}

/**
 * 活动 / 记录 ViewModel（#13 §4.5）。
 *
 * 读侧组合活动记录流、活动任务流与设置流；聚合复用核心纯函数（[Repo]）在映射后的核心记录上现算；
 * 写侧在协程内调领域仓库挂起方法；添加活动草稿由 [AddActivityDraftStore] 绑定 SavedStateHandle。
 */
class ActivityViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val activityRepo = container.activityRepository
    private val taskRepo = container.taskRepository
    private val settingsRepo = container.settingsRepository
    private val clock = container.clock
    private val draftStore = AddActivityDraftStore(savedStateHandle)

    init {
        // 首入表单：开始=当前时钟，结束=开始+类型默认时长；已回填草稿（startMs>0）不重置。
        if (draftStore.draft.startMs == 0L) {
            val now = clock.nowMs()
            val settings = settingsRepo.settings.value
            val mins = defaultMinutes(Record.KIND_FOCUS, settings.shortBreakMin, settings.longBreakMin)
            draftStore.setDraft(draftStore.draft.copy(startMs = now, endMs = now + mins * 60_000L))
        }
    }

    /** 会话内临时态（选中日期 / 编辑态 / 区间 / 浮层 / 脏标记）合并为单一流，避免超出 combine 类型 arity。 */
    private data class TransientState(
        val selectedMs: Long? = null,
        val editing: Boolean = false,
        val recentRange: DateRange = DateRange.WEEK,
        val overlay: AddOverlay = AddOverlay.NONE,
        val dirty: Boolean = false,
        val discardAsked: Boolean = false,
        val menuOpen: Boolean = false,
        val addCardOpen: Boolean = false,
        val saveSucceeded: Boolean = false,
    )

    private val transient = MutableStateFlow(TransientState())
    private val _hint = MutableStateFlow<String?>(null)

    private fun updateTransient(block: TransientState.() -> TransientState) {
        transient.value = transient.value.block()
    }

    val uiState: StateFlow<ActivityUiState> = combine(
        activityRepo.observeRecords(0L, Long.MAX_VALUE),
        taskRepo.observeActiveTasks(),
        settingsRepo.settings,
        transient,
    ) { records, tasks, settings, t ->
        val zone = clock.zone()
        val nowMs = clock.nowMs()
        val today = localDateIso(nowMs, zone)
        val coreRecords = records.map { it.toCore() }
        val selectedIso = t.selectedMs?.let { localDateIso(it, zone) } ?: today
        val prevIso = shiftDay(selectedIso, -1, zone)

        val summary = Repo.summarize(coreRecords) {
            Repo.inRange(it, DateRange.TODAY, selectedIso, zone)
        }
        val prevSummary = Repo.summarize(coreRecords) {
            Repo.inRange(it, DateRange.TODAY, prevIso, zone)
        }
        val timeline = Repo.timelineToday(coreRecords, selectedIso, zone)
        val weekBuckets = Repo.alignedWeekMinutes(coreRecords, today, zone, settings.weekStart)
        val monthExtras = Repo.monthExtras(coreRecords, today.substring(0, 4).toIntOrNull() ?: 0, zone)
        val recentStats = if (t.recentRange == DateRange.WEEK) {
            Repo.alignedWeekStats(coreRecords, today, zone, settings.weekStart)
        } else {
            Repo.rangeStats(coreRecords, t.recentRange, today, zone)
        }
        val recentBuckets = if (t.recentRange == DateRange.WEEK) {
            Repo.alignedWeekMinutes(coreRecords, today, zone, settings.weekStart)
        } else {
            Repo.dailyBucketMinutes(coreRecords, t.recentRange, today, zone)
        }
        val allSummary = Repo.summarize(coreRecords) {
            Repo.inRange(it, DateRange.ALL, today, zone)
        }
        val lastFocusTaskId = coreRecords.lastOrNull {
            it.kind == Record.KIND_FOCUS && Repo.plausible(it)
        }?.taskId

        ActivityUiState(
            records = records,
            tasks = tasks.map { it.toCore() },
            goal = settings.dailyGoal.coerceAtLeast(1),
            actOrder = settings.actOrder,
            compareFlags = settings.compareFlags,
            selectedMs = t.selectedMs,
            nowMs = nowMs,
            nowIso = today,
            weekdayIndex = isoWeekdayIndex(selectedIso),
            lang = settings.lang,
            zone = zone,
            themeMode = settings.themeMode,
            weekStart = settings.weekStart,
            editing = t.editing,
            draft = draftStore.draft,
            hint = _hint.value,
            summary = summary,
            prevSummary = prevSummary,
            timeline = timeline,
            weekBuckets = weekBuckets,
            monthExtras = monthExtras,
            recentRange = t.recentRange,
            recentStats = recentStats,
            recentBuckets = recentBuckets,
            allSummary = allSummary,
            lastFocusTaskId = lastFocusTaskId,
            overlay = t.overlay,
            dirty = t.dirty,
            discardAsked = t.discardAsked,
            menuOpen = t.menuOpen,
            addCardOpen = t.addCardOpen,
            saveSucceeded = t.saveSucceeded,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ActivityUiState(),
    )

    fun onAction(action: ActivityAction) {
        viewModelScope.launch {
            when (action) {
                is ActivityAction.DeleteRecord -> activityRepo.delete(action.id)
                is ActivityAction.SelectDate -> updateTransient { copy(selectedMs = action.ms) }
                is ActivityAction.SetCompareFlags ->
                    settingsRepo.updateActivityCards(settingsRepo.settings.value.actOrder, action.flags)
                is ActivityAction.AddCard -> {
                    val current = settingsRepo.settings.value
                    if (action.key !in current.actOrder) {
                        settingsRepo.updateActivityCards(current.actOrder + action.key, current.compareFlags)
                    }
                }
                is ActivityAction.RemoveCard -> {
                    val current = settingsRepo.settings.value
                    settingsRepo.updateActivityCards(
                        current.actOrder.filter { it != action.key },
                        current.compareFlags,
                    )
                }
                is ActivityAction.ReorderCards -> {
                    val current = settingsRepo.settings.value
                    settingsRepo.updateActivityCards(action.order, current.compareFlags)
                }
                is ActivityAction.MoveCard -> {
                    val current = settingsRepo.settings.value
                    val index = current.actOrder.indexOf(action.key)
                    if (index < 0) return@launch
                    val swapped = actMove(current.actOrder, index, action.dir)
                    settingsRepo.updateActivityCards(swapped, current.compareFlags)
                }
                is ActivityAction.UpdateDraft -> draftStore.setDraft(action.draft)
                ActivityAction.SaveDraft -> saveDraft()
                ActivityAction.DiscardDraft -> {
                    draftStore.clear()
                    updateTransient { copy(dirty = false, discardAsked = false, saveSucceeded = false) }
                }
                ActivityAction.EnterEdit -> updateTransient { copy(editing = true) }
                ActivityAction.ExitEdit -> updateTransient { copy(editing = false) }
                is ActivityAction.SelectRecentRange -> updateTransient { copy(recentRange = action.range) }
                is ActivityAction.SetOverlay -> updateTransient { copy(overlay = action.overlay) }
                is ActivityAction.PickKind -> {
                    val base = draftStore.draft
                    val next = base.copy(kind = action.kind)
                    // 休息类不允许关联任务：切换出 Focus 时清掉已选任务，避免脏 taskId 残留。
                    draftStore.setDraft(
                        if (action.kind != Record.KIND_FOCUS) next.copy(taskId = null) else next,
                    )
                    updateTransient { copy(overlay = AddOverlay.NONE, dirty = true) }
                }
                is ActivityAction.SetStart -> {
                    val base = draftStore.draft
                    var end = base.endMs
                    if (end <= action.ms) end = action.ms + 60_000L
                    draftStore.setDraft(base.copy(startMs = action.ms, endMs = end))
                    updateTransient { copy(dirty = true) }
                }
                is ActivityAction.SetEnd -> {
                    val base = draftStore.draft
                    var end = action.ms
                    if (end <= base.startMs) end = base.startMs + 60_000L
                    draftStore.setDraft(base.copy(endMs = end))
                    updateTransient { copy(dirty = true) }
                }
                is ActivityAction.ShiftTime -> {
                    val base = draftStore.draft
                    val delta = action.minutes * 60_000L
                    draftStore.setDraft(base.copy(startMs = base.startMs + delta, endMs = base.endMs + delta))
                    updateTransient { copy(dirty = true) }
                }
                is ActivityAction.SetTaskId -> {
                    draftStore.setDraft(draftStore.draft.copy(taskId = action.taskId))
                    updateTransient { copy(dirty = true) }
                }
                ActivityAction.AddWorkRow -> {
                    val rows = draftStore.draft.detailRows.toMutableList()
                    rows.add("")
                    draftStore.setDraft(draftStore.draft.copy(detailRows = rows))
                    updateTransient { copy(dirty = true) }
                }
                is ActivityAction.RemoveWorkRow -> {
                    val rows = draftStore.draft.detailRows.toMutableList()
                    if (rows.size > 1 && action.index in rows.indices) {
                        rows.removeAt(action.index)
                        draftStore.setDraft(draftStore.draft.copy(detailRows = rows))
                        updateTransient { copy(dirty = true) }
                    }
                }
                ActivityAction.OpenMenu -> updateTransient { copy(menuOpen = true) }
                ActivityAction.CloseMenu -> updateTransient { copy(menuOpen = false) }
                ActivityAction.AskDiscard -> updateTransient { copy(discardAsked = true) }
                ActivityAction.ClearSaveSucceeded -> updateTransient { copy(saveSucceeded = false) }
                ActivityAction.OpenAddCardSheet ->
                    updateTransient { copy(addCardOpen = true, editing = true) }
                ActivityAction.CloseAddCardSheet -> updateTransient { copy(addCardOpen = false) }
                is ActivityAction.ShowHint -> _hint.value = action.text
                is ActivityAction.AddReadingActivity -> saveReadingActivity(action.name, action.minutes)
                ActivityAction.OpenAdd,
                ActivityAction.OpenShare,
                is ActivityAction.OpenTask,
                ActivityAction.OpenYearOverview -> Unit // 导航 / 跳转由外壳 onNavigate 兑现
            }
        }
    }

    /** 落库当前草稿：闸门放行清空草稿，拒绝则保留页内提示原因。 */
    private suspend fun saveDraft() {
        val draft = draftStore.draft
        val detail = draft.detailRows.map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString("\n")
        val record = ActivityRecord(
            id = UUID.randomUUID().toString(),
            kind = draft.kind,
            label = draft.label,
            taskId = draft.taskId,
            startMs = draft.startMs,
            endMs = draft.endMs,
            sec = ((draft.endMs - draft.startMs).coerceAtLeast(0) / 1000).toInt(),
            detail = detail.ifEmpty { null },
        )
        when (val result = activityRepo.addValidated(record)) {
            is RecordResult.Accepted -> {
                draftStore.clear()
                updateTransient { copy(dirty = false, discardAsked = false, saveSucceeded = true) }
            }
            is RecordResult.Rejected -> {
                _hint.value = result.reason
                updateTransient { copy(saveSucceeded = false) }
            }
        }
    }

    /** 落库一条 reading（阅读 / 手动活动）记录；闸门拒绝经提示条反馈原因，不关弹层。 */
    private suspend fun saveReadingActivity(name: String, minutes: Int) {
        val now = clock.nowMs()
        val mins = minutes.coerceAtLeast(1)
        val record = ActivityRecord(
            id = UUID.randomUUID().toString(),
            kind = ActivityRecord.KIND_READING,
            label = name.trim().ifEmpty { null },
            startMs = now,
            endMs = now + mins * 60_000L,
            sec = mins * 60,
            detail = null,
        )
        when (val result = activityRepo.addValidated(record)) {
            is RecordResult.Accepted -> Unit
            is RecordResult.Rejected -> _hint.value = result.reason
        }
    }
}



package com.focus.app.ui.feature.dashboard

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.core.DateRange
import com.focus.app.core.QuoteRotation
import com.focus.app.core.Repo
import com.focus.app.core.Summary
import com.focus.app.core.TimelineSegment
import com.focus.app.core.localDateIso
import com.focus.app.core.toCore
import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.Quote
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * 仪表板不可变快照（#13 §4.5）。纯数据、无 Compose / Android 框架引用，可直接预览与截图。
 * 统计 / 时间线由核心纯函数在观察到的记录上现算；卡片编排顺序 / 显隐来自设置仓。
 */
@Immutable
data class DashboardUiState(
    val goal: Int = 3,
    val nowMs: Long = 0L,
    val nowIso: String = "",
    val weekdayIndex: Int = 0,
    val lang: Lang = Lang.SYSTEM,
    val zone: ZoneId = ZoneId.systemDefault(),
    val dashOrder: List<String> = emptyList(),
    val dashHidden: Set<String> = emptySet(),
    val quote: Quote = Quote("", ""),
    val editing: Boolean = false,
    val segmentsToday: Int = 0,
    val minutesToday: Int = 0,
    val summary: Summary = Summary(
        focus = com.focus.app.core.KindStat(0, 0),
        short = com.focus.app.core.KindStat(0, 0),
        long = com.focus.app.core.KindStat(0, 0),
        reading = com.focus.app.core.KindStat(0, 0),
    ),
    val timeline: List<TimelineSegment> = emptyList(),
)

/** 仪表板动作；UI 只上送意图，VM 经领域仓库执行。 */
sealed interface DashboardAction {
    data class ToggleCardVisibility(val key: String) : DashboardAction
    data class MoveCard(val key: String, val dir: Int) : DashboardAction
    data object EnterEdit : DashboardAction
    data object ExitEdit : DashboardAction
    data object OpenTimer : DashboardAction
    data class OpenTask(val id: String) : DashboardAction
    data object OpenSearch : DashboardAction
    data object AddTask : DashboardAction
}

/**
 * 仪表板 ViewModel（#13 §4.5）。
 *
 * 读侧组合活动记录流与设置流；聚合复用核心纯函数（[Repo]）在映射后的核心记录上现算；
 * 写侧在协程内调设置仓持久化卡片编排，不经旧全局门面。
 */
class DashboardViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val activityRepo = container.activityRepository
    private val settingsRepo = container.settingsRepository
    private val clock = container.clock

    private val _editing = MutableStateFlow(false)
    private val quoteRotation = QuoteRotation(langProvider = { settingsRepo.settings.value.lang })

    val uiState: StateFlow<DashboardUiState> = combine(
        activityRepo.observeRecords(0L, Long.MAX_VALUE),
        settingsRepo.settings,
        _editing,
    ) { records, settings, editing ->
        val zone = clock.zone()
        val today = localDateIso(clock.nowMs(), zone)
        val coreRecords = records.map { it.toCore() }
        val summary = Repo.summarize(coreRecords) { Repo.inRange(it, DateRange.TODAY, today, zone) }
        DashboardUiState(
            goal = settings.dailyGoal.coerceAtLeast(1),
            nowMs = clock.nowMs(),
            nowIso = today,
            weekdayIndex = weekdayIndexOf(today),
            lang = settings.lang,
            zone = zone,
            dashOrder = settings.dashOrder,
            dashHidden = settings.dashHidden,
            quote = quoteRotation.current(),
            editing = editing,
            segmentsToday = Repo.sessions(coreRecords, DateRange.TODAY, today, zone),
            minutesToday = Repo.minutes(coreRecords, DateRange.TODAY, today, zone),
            summary = summary,
            timeline = Repo.timelineToday(coreRecords, today, zone),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(),
    )

    fun onAction(action: DashboardAction) {
        viewModelScope.launch {
            when (action) {
                is DashboardAction.ToggleCardVisibility -> {
                    val current = settingsRepo.settings.value
                    val hidden = if (action.key in current.dashHidden) {
                        current.dashHidden - action.key
                    } else {
                        current.dashHidden + action.key
                    }
                    settingsRepo.updateDashboardLayout(current.dashOrder, hidden)
                }
                is DashboardAction.MoveCard -> {
                    val current = settingsRepo.settings.value
                    val order = current.dashOrder.toMutableList()
                    val i = order.indexOf(action.key)
                    if (i < 0) return@launch
                    val j = (i + action.dir).coerceIn(0, order.lastIndex)
                    if (i != j) {
                        val moved = order.removeAt(i)
                        order.add(j, moved)
                        settingsRepo.updateDashboardLayout(order, current.dashHidden)
                    }
                }
                DashboardAction.EnterEdit -> _editing.value = true
                DashboardAction.ExitEdit -> _editing.value = false
                DashboardAction.OpenTimer,
                is DashboardAction.OpenTask,
                DashboardAction.OpenSearch,
                DashboardAction.AddTask -> Unit // 导航 / 跳转由外壳 onNavigate 兑现
            }
        }
    }

    /** 由 ISO 日期折算星期下标：周日=0 … 周六=6（纯日历推算，不读时区实例）。 */
    private fun weekdayIndexOf(iso: String): Int =
        com.focus.app.core.isoWeekdayIndex(iso)
}

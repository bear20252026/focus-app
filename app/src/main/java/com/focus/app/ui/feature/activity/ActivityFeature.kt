package com.focus.app.ui.feature.activity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.domain.model.ActivityCompareFlags
import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.RecordResult
import com.focus.app.ui.navigation.FocusRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

/** 活动页不可变快照。 */
@Immutable
data class ActivityUiState(
    val records: List<ActivityRecord> = emptyList(),
    val cardOrder: List<String> = emptyList(),
    val compareFlags: ActivityCompareFlags = ActivityCompareFlags(),
    val selectedMs: Long? = null,
    val draft: AddActivityDraft = AddActivityDraft(),
    val hint: String? = null,
)

/** 活动页动作。 */
sealed interface ActivityAction {
    data class DeleteRecord(val id: String) : ActivityAction
    data class SelectDate(val ms: Long?) : ActivityAction
    data class SetCompareFlags(val flags: ActivityCompareFlags) : ActivityAction
    data class AddCard(val key: String) : ActivityAction
    data class RemoveCard(val key: String) : ActivityAction
    data class ReorderCards(val order: List<String>) : ActivityAction
    data class UpdateDraft(val draft: AddActivityDraft) : ActivityAction
    data object SaveDraft : ActivityAction
    data object DiscardDraft : ActivityAction
}

/**
 * 活动 / 记录 ViewModel（#13 §4.5）。读侧组合记录流与设置卡片编排；
 * 写侧经领域仓库挂起方法；添加活动草稿由 [AddActivityDraftStore] 绑定 SavedStateHandle。
 */
class ActivityViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val activityRepo = container.activityRepository
    private val settingsRepo = container.settingsRepository
    private val draftStore = AddActivityDraftStore(savedStateHandle)

    private val _selectedMs = MutableStateFlow<Long?>(null)
    private val _hint = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ActivityUiState> = combine(
        activityRepo.observeRecords(0L, Long.MAX_VALUE),
        settingsRepo.settings,
        _selectedMs,
        _hint,
    ) { records, settings, selectedMs, hint ->
        ActivityUiState(
            records = records,
            cardOrder = settings.actOrder,
            compareFlags = settings.compareFlags,
            selectedMs = selectedMs,
            draft = draftStore.draft,
            hint = hint,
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
                is ActivityAction.SelectDate -> _selectedMs.value = action.ms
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
                is ActivityAction.UpdateDraft -> draftStore.setDraft(action.draft)
                ActivityAction.SaveDraft -> {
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
                        is RecordResult.Accepted -> draftStore.clear()
                        is RecordResult.Rejected -> _hint.value = result.reason
                    }
                }
                ActivityAction.DiscardDraft -> draftStore.clear()
            }
        }
    }
}

/** 活动页无状态屏；真实渲染由后续切片从 `ui/screens/ActivityScreen.kt` / `AddActivity.kt` 迁入。 */
@Composable
fun ActivityScreen(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onNavigate: (FocusRoute) -> Unit,
) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)
}

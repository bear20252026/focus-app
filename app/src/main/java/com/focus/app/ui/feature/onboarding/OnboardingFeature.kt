package com.focus.app.ui.feature.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.app.AppContainer
import com.focus.app.core.LauncherIcon
import com.focus.app.domain.model.FocusSettings
import com.focus.app.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 引导页不可变快照。 */
@Immutable
data class OnboardingUiState(
    val step: Int = 0,
    val onboarded: Boolean = false,
    val accentHex: String = "",
    val appIcon: Int = 0,
)

/** 引导动作。 */
sealed interface OnboardingAction {
    data object Next : OnboardingAction
    data object Back : OnboardingAction
    data object Finish : OnboardingAction
    data class UpdateAccentHex(val hex: String) : OnboardingAction
    data class UpdateAppIcon(val index: Int) : OnboardingAction
}

private const val KEY_STEP = "onboard_step"
private const val KEY_ICON = "onboard_latest_icon"
private const val MAX_STEP = 2

/**
 * 引导 ViewModel（#13 §4.5）。步序与最近预览图标存 `SavedStateHandle`（配置变更 / 进程重建存活）；
 * Finish 由 [OnboardingSession] 串行完成落盘与桌面 alias 切换后发出 `finishCompleted`，外壳才跳转。
 */
class OnboardingViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val settingsRepo = container.settingsRepository
    private val _step = MutableStateFlow(savedStateHandle.get<Int>(KEY_STEP) ?: 0)

    private val iconSession = OnboardingSession(
        settingsRepo = settingsRepo,
        scope = viewModelScope,
        applyAlias = { icon -> LauncherIcon.applyNow(container.appContext, icon) },
        initialLatestIcon = savedStateHandle.get<Int>(KEY_ICON),
        onLatestIconSaved = { icon -> savedStateHandle[KEY_ICON] = icon },
    )
    private val finishEvents = Channel<Boolean>(Channel.BUFFERED)

    /** Finish 完成事件：载荷为是否发生了桌面 alias 切换（决定原地 navTab 还是显式 MainActivity 重启）。 */
    val finishCompleted: Flow<Boolean> = finishEvents.receiveAsFlow()

    // 高频连点保护：颜色进入 CONFLATED 通道，单一协程串行写 DataStore。
    // 一万次快速切换只保留最新待落盘值，避免堆积一万个写协程导致卡顿 / ANR。
    private val pendingAccent = Channel<String>(Channel.CONFLATED)

    init {
        viewModelScope.launch {
            for (hex in pendingAccent) settingsRepo.updateAccentHex(hex)
        }
    }

    val uiState: StateFlow<OnboardingUiState> = combine(
        settingsRepo.settings,
        _step,
    ) { settings, step ->
        OnboardingUiState(
            step = step,
            onboarded = settings.onboarded,
            accentHex = settings.accentHex,
            appIcon = settings.appIcon,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OnboardingUiState(),
    )

    fun onAction(action: OnboardingAction) {
        when (action) {
            OnboardingAction.Next -> {
                val next = (_step.value + 1).coerceAtMost(MAX_STEP)
                _step.value = next
                savedStateHandle[KEY_STEP] = next
            }
            OnboardingAction.Back -> {
                val prev = (_step.value - 1).coerceAtLeast(0)
                _step.value = prev
                savedStateHandle[KEY_STEP] = prev
            }
            OnboardingAction.Finish -> viewModelScope.launch {
                val result = iconSession.finish(settingsRepo.settings.value.appIcon)
                if (result.executed) {
                    _step.value = 0
                    savedStateHandle[KEY_STEP] = 0
                    finishEvents.send(result.aliasChanged)
                }
            }
            is OnboardingAction.UpdateAccentHex -> pendingAccent.trySend(action.hex)
            is OnboardingAction.UpdateAppIcon -> iconSession.previewIcon(action.index)
        }
    }
}

/** Finish 结果：本次调用是否真正执行了 Finish；执行时是否切换了桌面 alias。 */
internal data class OnboardingFinishResult(
    val executed: Boolean,
    val aliasChanged: Boolean,
)

/**
 * 引导图标预览写入与 Finish 落盘的纯 Kotlin 会话（不依赖 Android Context，供 JVM 单测直接驱动）。
 *
 * 不变量：
 *  - Finish 一旦开始即屏蔽后续预览动作，并取消且 `cancelAndJoin` 预览写入协程，杜绝双写者；
 *  - `appIcon` 与 `onboarded=true` 先于 alias 切换原子落盘（切 alias 杀 Activity / 杀进程也不回引导页）；
 *  - 并发 / 连点 Finish 只有一个执行者，其余返回 `executed = false`（不重复发完成事件）。
 */
internal class OnboardingSession(
    private val settingsRepo: SettingsRepository,
    scope: CoroutineScope,
    private val applyAlias: suspend (Int) -> Boolean,
    initialLatestIcon: Int? = null,
    private val onLatestIconSaved: (Int) -> Unit = {},
) {
    private val pendingIcon = Channel<Int>(Channel.CONFLATED)
    private val iconWorker: Job
    private var latestIcon: Int? = initialLatestIcon?.let(FocusSettings::clampAppIcon)

    @Volatile
    private var finishing = false

    private val finishMutex = Mutex()
    private var finished = false

    init {
        iconWorker = scope.launch {
            for (index in pendingIcon) settingsRepo.updateAppIcon(index)
        }
    }

    fun previewIcon(index: Int) {
        if (finishing) return
        val indexClamped = FocusSettings.clampAppIcon(index)
        latestIcon = indexClamped
        onLatestIconSaved(indexClamped)
        pendingIcon.trySend(indexClamped)
    }

    suspend fun finish(fallbackIcon: Int): OnboardingFinishResult = finishMutex.withLock {
        if (finished) return@withLock OnboardingFinishResult(executed = false, aliasChanged = false)
        finishing = true
        pendingIcon.cancel()
        iconWorker.cancelAndJoin()

        val icon = FocusSettings.clampAppIcon(latestIcon ?: fallbackIcon)
        // 不可取消落盘：保证即便随后 alias 切换结束当前 Activity，onboarded/appIcon 也已写入磁盘。
        withContext(NonCancellable) {
            settingsRepo.updateAppIcon(icon)
            settingsRepo.markOnboarded()
        }
        val aliasChanged = applyAlias(icon)
        finished = true
        OnboardingFinishResult(executed = true, aliasChanged = aliasChanged)
    }
}

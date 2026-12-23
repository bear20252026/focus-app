package com.focus.app.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.focus.app.ui.feature.activity.ActivityAction
import com.focus.app.ui.feature.activity.ActivityUiState
import com.focus.app.ui.feature.activity.AddCardSheet
import com.focus.app.ui.feature.activity.ActivityDiscardPillOverlay
import com.focus.app.ui.feature.activity.ActivityMoreMenuOverlay
import com.focus.app.ui.feature.settings.SettingsAction
import com.focus.app.ui.feature.settings.SettingsUiState
import com.focus.app.ui.feature.settings.AboutSheet
import com.focus.app.ui.feature.settings.SessionSheet
import com.focus.app.ui.feature.settings.ThemeSheet
import com.focus.app.ui.feature.tasks.ConfirmClearTrashOverlay
import com.focus.app.ui.feature.tasks.DeletedTaskSheetOverlay
import com.focus.app.ui.feature.tasks.TaskSortMenuOverlay
import com.focus.app.ui.feature.tasks.TasksAction
import com.focus.app.ui.feature.tasks.TasksUiState
import com.focus.app.ui.feature.timer.TimerAction
import com.focus.app.ui.feature.timer.TimerUiState
import com.focus.app.ui.feature.timer.TimerScreen
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.focus.app.R
import androidx.lifecycle.viewmodel.compose.viewModel
import com.focus.app.AppContainer
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.navigation.NavTab
import com.focus.app.ui.navigation.isTab
import com.focus.app.ui.navigation.tab
import com.focus.app.core.SortMode
import com.focus.app.domain.model.TaskKind
import com.focus.app.core.TasksFab
import com.focus.app.core.TasksFabAction
import com.focus.app.ui.navigation.ActSheet
import androidx.compose.ui.unit.Dp
import com.focus.app.ui.theme.FocusSpacing
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.FocusFab
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.components.HintBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.focus.app.ui.feature.activity.AddActivityPopups
import com.focus.app.ui.feature.activity.ActivityViewModel
import com.focus.app.ui.feature.activity.AddReadingSheet
import com.focus.app.ui.feature.activity.ActivityShareScreen
import com.focus.app.ui.feature.settings.SettingsViewModel
import com.focus.app.ui.feature.timer.TimerViewModel
import com.focus.app.ui.feature.tasks.TasksViewModel
import com.focus.app.ui.feature.dashboard.DashboardViewModel
import com.focus.app.ui.feature.dashboard.DashboardAction
import com.focus.app.ui.feature.activity.ActivityHeaderBand

/**
 * 浮层关闭回调（#13 §4.4 / §4.5）。浮层内的选择 / 确认等业务动作由 [OverlaySlot]
 * 直接派发给 [OverlayHost] 中对应特性 VM 的 onAction；关闭请求经 [onDismiss] 收控制器栈项。
 */
interface GlassOverlayCallbacks {
    /** 请求关闭指定浮层；控制器据此弹出对应栈项。 */
    fun onDismiss(overlay: GlassOverlay)
}

/**
 * 浮层宿主数据：把各特性 VM 的不可变快照与动作派发器汇总成一份，供浮层槽位组合读取。
 * 未接入特性的字段为 null；对应槽位在宿主就绪后再挂载真实渲染。
 */
internal data class OverlayHost(
    val timerState: TimerUiState? = null,
    val onTimerAction: (TimerAction) -> Unit = {},
    val settingsState: SettingsUiState? = null,
    val onSettingsAction: (SettingsAction) -> Unit = {},
    val activityState: ActivityUiState? = null,
    val onActivityAction: (ActivityAction) -> Unit = {},
    /** 活动草稿放弃：丢弃并退出添加路由（外壳级导航）。 */
    val onActivityDiscard: () -> Unit = {},
    val tasksState: TasksUiState? = null,
    val onTasksAction: (TasksAction) -> Unit = {},
    val onNavigate: (FocusRoute) -> Unit = {},
)

/**
 * 玻璃浮层层（#13 §4.4）：与内容层兄弟节点，订阅 [OverlayController.stack] 按栈序渲染。
 *
 * 层级序即返回键优先级：栈顶浮层先收，依次向内；浮层全关后才回退 sheet / 路由 / 标签页。
 * 本层只负责浮层采样与回调分发；具体玻璃 sheet / 气泡 / 确认胶囊的渲染由各特性屏提供。
 */
@Composable
internal fun GlassOverlayLayer(
    controller: OverlayController,
    host: OverlayHost,
    callbacks: GlassOverlayCallbacks,
    modifier: Modifier = Modifier,
) {
    val stack by controller.stack.collectAsStateWithLifecycle()

    Box(modifier.fillMaxSize()) {
        stack.forEach { overlay ->
            OverlaySlot(overlay, host, callbacks)
        }
    }
}

/**
 * 单个浮层槽位：按浮层类型把激活 / 关闭事件回调给所属 VM，并组合对应特性屏渲染器。
 * 已接入特性：计时面板、任务排序 / 清空回收站确认 / 回收站条目操作、设置弹层（时段 / 主题 / 关于）、
 * 活动「更多」菜单、「添加卡片」二级 Sheet 与放弃更改胶囊，动作均上送对应特性 VM。
 */
@Composable
private fun OverlaySlot(
    overlay: GlassOverlay,
    host: OverlayHost,
    callbacks: GlassOverlayCallbacks,
) {
    when (overlay) {
        is GlassOverlay.TimerSheet -> {
            val state = host.timerState
            if (state != null) {
                TimerScreen(state, host.onTimerAction, host.onNavigate)
            } else {
                PlaceholderSlot()
            }
        }

        is GlassOverlay.TaskSortMenu -> {
            TaskSortMenuOverlay(
                kind = overlay.kind,
                current = overlay.current,
                onPick = { mode -> host.onTasksAction(TasksAction.PickSort(overlay.kind, mode)) },
                onDismiss = { host.onTasksAction(TasksAction.CloseSortMenu) },
            )
        }

        is GlassOverlay.ConfirmClearTrash -> {
            ConfirmClearTrashOverlay(
                count = overlay.count,
                onConfirm = { host.onTasksAction(TasksAction.ConfirmClearTrash) },
                onDismiss = { host.onTasksAction(TasksAction.CloseClearTrashConfirm) },
            )
        }

        is GlassOverlay.DeletedTaskSheet -> {
            DeletedTaskSheetOverlay(
                taskId = overlay.taskId,
                title = overlay.title,
                onRestore = { host.onTasksAction(TasksAction.Restore(overlay.taskId)) },
                onPurge = { host.onTasksAction(TasksAction.Purge(overlay.taskId)) },
                onDismiss = { host.onTasksAction(TasksAction.CloseDeletedTask) },
            )
        }

        GlassOverlay.ActivityMoreMenu -> {
            ActivityMoreMenuOverlay(
                onEdit = {
                    host.onActivityAction(ActivityAction.CloseMenu)
                    host.onActivityAction(ActivityAction.EnterEdit)
                    host.onActivityAction(ActivityAction.OpenAddCardSheet)
                },
                onDismiss = { host.onActivityAction(ActivityAction.CloseMenu) },
            )
        }

        GlassOverlay.ActivityAddCardSheet -> {
            val state = host.activityState
            if (state != null) {
                AddCardSheet(state, host.onActivityAction) {
                    host.onActivityAction(ActivityAction.CloseAddCardSheet)
                    callbacks.onDismiss(overlay)
                }
            } else {
                PlaceholderSlot()
            }
        }

        is GlassOverlay.DiscardChangesPill -> {
            ActivityDiscardPillOverlay(
                onSave = { host.onActivityAction(ActivityAction.SaveDraft) },
                onDiscard = host.onActivityDiscard,
            )
        }

        is GlassOverlay.SettingsModal -> {
            val state = host.settingsState
            if (state != null) {
                val close: () -> Unit = { callbacks.onDismiss(overlay) }
                when (overlay.sheet) {
                    SettingsSheetKind.SESSION -> SessionSheet(state, host.onSettingsAction, close)
                    SettingsSheetKind.THEME -> ThemeSheet(state, host.onSettingsAction, close)
                    SettingsSheetKind.ABOUT -> AboutSheet(state, close)
                }
            } else {
                PlaceholderSlot()
            }
        }
    }
}

/** 未接入特性槽位的占位容器：保持层级占位，不拦截触摸。 */
@Composable
private fun PlaceholderSlot() {
    Box(Modifier.fillMaxSize())
}



/**
 * 浮层容器（自 [AppShell.kt] 拆出，行为不变）：所有不随内容滚动的控件集中在此，
 * 顶栏钮 / 吸顶栏见 [TopBars.kt]，底栏簇见 [BottomCluster.kt]。
 */

/** 浮层层：所有不随内容滚动的控件集中在此，本轮仍是纯色 / 白底（Glass.kt 编译桩）。 */
@Composable
internal fun GlassOverlayLayer(
    container: AppContainer,
    route: FocusRoute,
    timerOpen: Boolean,
    actSheet: ActSheet,
    hint: String?,
    onClearHint: () -> Unit,
    scroll: ScrollState,
    captureMode: Boolean,
    hideCluster: Boolean,
    controller: OverlayController,
    onPush: (FocusRoute) -> Unit,
    onPop: () -> Unit,
    onSelectTab: (FocusRoute) -> Unit,
    onCloseActSheet: () -> Unit,
    onAddSave: () -> Unit,
    onActivityHeaderHeight: (Dp) -> Unit,
    onActAction: (ActivityAction) -> Unit,
    onTasksAction: (TasksAction) -> Unit,
    onOpenTimer: () -> Unit,
    onCloseTimer: () -> Unit,
) {
    val settingsVm: SettingsViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()
    val onSettingsAction: (SettingsAction) -> Unit = { action ->
        when (action) {
            SettingsAction.OpenSessionSheet ->
                controller.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.SESSION))
            SettingsAction.OpenThemeSheet ->
                controller.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.THEME))
            SettingsAction.OpenAboutSheet ->
                controller.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.ABOUT))
            SettingsAction.NavigateBack -> onPop()
            else -> settingsVm.onAction(action)
        }
    }

    // 计时域特性 VM（#18）：状态流来自协调器，动作转发协调器方法。
    val timerVm: TimerViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val timerState by timerVm.uiState.collectAsStateWithLifecycle()
    // 计时面板显隐单一出口：OpenSheet / CloseSheet 同步外壳 timerSheetOpen 与协调器 isOpen，
    // 保证底部计时胶囊点开面板、面板关闭钮 / 遮罩关面板都即时生效。
    val onTimerAction: (TimerAction) -> Unit = { action ->
        timerVm.onAction(action)
        when (action) {
            TimerAction.OpenSheet -> onOpenTimer()
            TimerAction.CloseSheet -> onCloseTimer()
            else -> Unit
        }
    }

    // 活动域特性 VM（#18）：添加活动表单 / 气泡菜单状态与动作。
    val actVm: ActivityViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val actState by actVm.uiState.collectAsStateWithLifecycle()

    // 任务域：与 AppShell 共享同一 Activity ViewModelStore 下的 tasksVm；onTasksAction 用外壳统一派发器。
    val tasksVm: TasksViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val tasksState by tasksVm.uiState.collectAsStateWithLifecycle()

    // 仪表板域特性 VM（#18）：顶栏编辑态读 VM，写侧经 EnterEdit / ExitEdit。
    val dashVm: DashboardViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val dashState by dashVm.uiState.collectAsStateWithLifecycle()

    // 浮层统一跳转：根 tab 走 onSelectTab，其余子页走 onPush；供计时面板 / 活动顶栏 / 添加气泡共用。
    val navigateFromOverlay: (FocusRoute) -> Unit = { target ->
        if (target.isTab()) onSelectTab(target) else onPush(target)
    }
    val onTimerNavigate: (FocusRoute) -> Unit = navigateFromOverlay
    val onActNavigate: (FocusRoute) -> Unit = navigateFromOverlay
    val onToggleDashEditing: () -> Unit = {
        if (dashState.editing) dashVm.onAction(DashboardAction.ExitEdit)
        else dashVm.onAction(DashboardAction.EnterEdit)
    }
    // 计时胶囊标题：按绑定任务 id 在活动 / 各任务子页列表中查标题。
    val taskTitleFor: (String) -> String? = { id ->
        tasksState.active.firstOrNull { it.id == id }?.title
            ?: tasksState.lists.values.flatten().firstOrNull { it.id == id }?.title
    }

    // 计时面板：核心 coordinator 态驱动控制器栈，控制器槽位挂载 feature TimerScreen。
    LaunchedEffect(timerOpen, captureMode) {
        if (timerOpen && !captureMode) {
            controller.replaceTop(GlassOverlay.TimerSheet)
        } else {
            controller.dismiss { it is GlassOverlay.TimerSheet }
        }
    }

    // 活动「添加卡片」二级 Sheet：编辑态 + addCardOpen 入控制器栈；否则收起。
    LaunchedEffect(actState.editing, actState.addCardOpen, route) {
        if (route is FocusRoute.Activity && actState.editing && actState.addCardOpen) {
            controller.replaceTop(GlassOverlay.ActivityAddCardSheet)
        } else {
            controller.dismiss { it is GlassOverlay.ActivityAddCardSheet }
        }
    }

    // 离开设置路由：收起控制器内的设置弹层。
    LaunchedEffect(route) {
        if (route !is FocusRoute.Settings) {
            controller.dismiss { it is GlassOverlay.SettingsModal }
        }
    }

    // 任务排序气泡：VM 排序菜单打开时入栈，关闭时收起。
    LaunchedEffect(tasksState.sortMenu) {
        tasksState.sortMenu?.let {
            controller.replaceTop(GlassOverlay.TaskSortMenu(it.kind, it.current))
        } ?: controller.dismiss { it is GlassOverlay.TaskSortMenu }
    }

    // 清空回收站二次确认：确认计数取回收站条目数；关闭时收起。
    LaunchedEffect(tasksState.confirmClearTrash) {
        if (tasksState.confirmClearTrash) {
            controller.replaceTop(GlassOverlay.ConfirmClearTrash(tasksState.deleted.size))
        } else {
            controller.dismiss { it is GlassOverlay.ConfirmClearTrash }
        }
    }

    // 回收站条目恢复 / 彻底删除弹层：VM actionFor 打开时入栈。
    LaunchedEffect(tasksState.actionFor) {
        tasksState.actionFor?.let {
            controller.replaceTop(GlassOverlay.DeletedTaskSheet(it.taskId, it.title))
        } ?: controller.dismiss { it is GlassOverlay.DeletedTaskSheet }
    }

    // 添加活动草稿「放弃更改」胶囊：脏标记 / 放弃询问态入栈；离开添加路由或收起。
    LaunchedEffect(actState.dirty, actState.discardAsked, route) {
        if (route is FocusRoute.ActivityAdd && (actState.dirty || actState.discardAsked)) {
            controller.replaceTop(GlassOverlay.DiscardChangesPill)
        } else {
            controller.dismiss { it is GlassOverlay.DiscardChangesPill }
        }
    }

    // 活动顶栏「更多」入口态：菜单打开且未进编辑态时入栈；否则收起。
    LaunchedEffect(actState.menuOpen, actState.editing) {
        if (actState.menuOpen && !actState.editing) {
            controller.replaceTop(GlassOverlay.ActivityMoreMenu)
        } else {
            controller.dismiss { it is GlassOverlay.ActivityMoreMenu }
        }
    }

    val overlayHost = OverlayHost(
        timerState = timerState,
        onTimerAction = onTimerAction,
        settingsState = settingsState,
        onSettingsAction = onSettingsAction,
        activityState = actState,
        onActivityAction = onActAction,
        onActivityDiscard = { actVm.onAction(ActivityAction.DiscardDraft); onPop() },
        tasksState = tasksState,
        onTasksAction = onTasksAction,
        onNavigate = onTimerNavigate,
    )
    val overlayCallbacks = object : GlassOverlayCallbacks {
        override fun onDismiss(overlay: GlassOverlay) { controller.dismiss { it == overlay } }
    }

    Box(Modifier.fillMaxSize()) {
        // 系统状态栏由 MainActivity 的 enableEdgeToEdge 保留可见；浮层顶部控件各自用 statusBarsPadding() 避让。

        // 活动页固定 Header 浮层（R23 #5）：顶栏 / 大标题 / 日期条 / 渐变羽化；外壳兄弟子树
        // 直接采样外壳录制层，屏内不再自建录制层。仅 Activity 路由显示。
        if (route is FocusRoute.Activity) {
            ActivityHeaderBand(actState, onActAction, onActNavigate, onHeight = onActivityHeaderHeight)
        }

        // 顶栏操作圆钮（R18）：提升到浮层，与活动页固定 Header 同层，真实采样玻璃（消除白罩）。
        TopActionsOverlay(
            route = route,
            scroll = scroll,
            onPush = onPush,
            onPop = onPop,
            dashEditing = dashState.editing,
            onToggleDashEditing = onToggleDashEditing,
            addDirty = actState.dirty,
            discardAsked = actState.discardAsked,
            onRequestDiscardAsk = { actVm.onAction(ActivityAction.AskDiscard) },
            onAddSave = onAddSave,
            onTasksAction = onTasksAction,
            sortModeFor = { tasksState.sortByKind[it] ?: SortMode.MANUAL },
        )

        // 吸顶顶栏：浮层内落地，背景透明，内容从其下方穿过。
        StickyTopBar(
            route = route,
            scroll = scroll,
            onPush = onPush,
            onPop = onPop,
            dashEditing = dashState.editing,
            onToggleDashEditing = onToggleDashEditing,
            onTasksAction = onTasksAction,
            sortModeFor = { tasksState.sortByKind[it] ?: SortMode.MANUAL },
        )

        if (!hideCluster && !captureMode) {
            BottomCluster(
                selectedTab = route.tab() ?: NavTab.DASHBOARD,
                lang = timerState.lang,
                timerState = timerState,
                onTimerAction = onTimerAction,
                taskTitleFor = taskTitleFor,
                onSelectTab = onSelectTab,
                onOpenSearch = { onPush(FocusRoute.Search) },
                scroll = scroll,
            )
            // R27 悬浮新建钮：任务总览 + 全部任务子页共用同一个双态 FAB（收起=蓝圆白加号，
            // 展开=灰圆 × + 三枚白色圆钮交错绽放）。设置/添加等其它路由不渲染。
            if (route is FocusRoute.Tasks || route is FocusRoute.TaskList) {
                TaskFabCluster(route, onPush)
            }
        }

        // 控制器栈浮层（计时面板 / 设置弹层 / 活动添加卡片 Sheet 等已接入特性）：按栈序渲染，
        // 回调路由所属 VM / 控制器。
        GlassOverlayLayer(controller, overlayHost, overlayCallbacks)

        // 活动扩展弹层：添加活动 / 分享活动（出图快照下同样可见，便于整页对比）。
        when (actSheet) {
            ActSheet.ADD -> AddReadingSheet(actState, onActAction, onCloseActSheet)
            ActSheet.SHARE -> ActivityShareScreen(actState, onActAction, onActNavigate, onCloseActSheet)
            ActSheet.NONE -> Unit
        }

        // 气泡菜单（浮层子树）：任务子页排序 / 删除确认 / 恢复·彻底删除；
        // 详情底部弹层；添加活动类型菜单 / 时间滚轮 / 放弃胶囊；设置偏好弹层。
        when (route) {
            FocusRoute.ActivityAdd -> AddActivityPopups(
                actState,
                onSave = { actVm.onAction(ActivityAction.SaveDraft) },
                onClose = { actVm.onAction(ActivityAction.DiscardDraft); onPop() },
                onAction = actVm::onAction,
                onNavigate = navigateFromOverlay,
            )
            else -> Unit
        }

        // 未接入入口的可见提示行（最上层）。
        HintBar(hint, onClearHint)
    }
}

/** R27 花朵 FAB 几何/时序常量（相对 62dp FAB 圆心；对照设计稿 1170×2532 展开态）。 */
internal object TaskFabMetrics {
    const val FAB_SIZE_DP = FocusSpacing.FAB_DP
    const val ITEM_SIZE_DP = 54f
    const val ITEM_ICON_DP = 26f
    const val TODAY_DX = -120f
    const val TODAY_DY = 0f
    const val DUE_DX = -86f
    const val DUE_DY = -72f
    const val ALL_DX = 0f
    const val ALL_DY = -124f
    const val STAGGER_MS = 55L
    const val COLLAPSE_STAGGER_MS = 28L
    const val SCALE_FROM = 0.35f
    const val SPRING_DAMPING = 0.62f
    const val SPRING_STIFFNESS = 260f
    const val ALL_ICON_ARGB = 0xFFF0A35AL
    const val DUE_ICON_ARGB = 0xFFC24DE0L
    const val TODAY_ICON_ARGB = 0xFFF1C04CL
}

/**
 * R27 右下新建 FAB 双态（任务总览 + 所有任务子页共用）：
 * - 收起：蓝色实心 62dp 圆 + 白色粗加号（[FocusFab]），与搜索圆钮同轴；
 * - 展开：原位换浅灰圆 + 灰色 ×，三枚 54dp 白色圆钮从圆心向 今日(左) / 即将到期(左上) / 全部(上)
 *   以交错 spring 绽放（scale+alpha+位移全部走 graphicsLayer 读取 Animatable，不触发整屏重组）；
 * - 点外部/返回键收起；点任一项进入对应 TaskList 并自动收起；展开层透明不压暗、不遮底栏计时胶囊。
 */
@Composable
internal fun TaskFabCluster(route: FocusRoute, onPush: (FocusRoute) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    // 路由切换（例如选中项 push 到子页、或点任务卡进子页）立即收起。
    LaunchedEffect(route) { expanded = false }
    BackHandler(enabled = expanded) { expanded = false }

    val progresses = remember { List(3) { Animatable(0f) } }
    LaunchedEffect(expanded) {
        if (expanded) {
            progresses.forEachIndexed { i, a ->
                launch {
                    delay(i * TaskFabMetrics.STAGGER_MS)
                    a.animateTo(1f, spring(
                        dampingRatio = TaskFabMetrics.SPRING_DAMPING,
                        stiffness = TaskFabMetrics.SPRING_STIFFNESS,
                    ))
                }
            }
        } else {
            progresses.reversed().forEachIndexed { i, a ->
                launch {
                    delay(i * TaskFabMetrics.COLLAPSE_STAGGER_MS)
                    a.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 520f))
                }
            }
        }
    }

    val clusterHaptics = rememberHaptics()
    val fabDensity = androidx.compose.ui.platform.LocalDensity.current
    val itemInteractions = remember { List(3) { MutableInteractionSource() } }
    val toggleInteraction = remember { MutableInteractionSource() }
    val items = listOf(
        Triple(
            TaskKind.TODAY,
            Pair(TaskFabMetrics.TODAY_DX, TaskFabMetrics.TODAY_DY),
            R.string.tasks_fab_item_today,
        ),
        Triple(
            TaskKind.DUE,
            Pair(TaskFabMetrics.DUE_DX, TaskFabMetrics.DUE_DY),
            R.string.tasks_fab_item_due,
        ),
        Triple(
            TaskKind.ALL,
            Pair(TaskFabMetrics.ALL_DX, TaskFabMetrics.ALL_DY),
            R.string.tasks_fab_item_all,
        ),
    )
    val icons: List<(@Composable () -> Unit)> = listOf(
        { Ico.Star(size = TaskFabMetrics.ITEM_ICON_DP.dp, tint = Color(TaskFabMetrics.TODAY_ICON_ARGB)) },
        { Ico.CalDots(size = TaskFabMetrics.ITEM_ICON_DP.dp, tint = Color(TaskFabMetrics.DUE_ICON_ARGB)) },
        { Ico.Tray(size = TaskFabMetrics.ITEM_ICON_DP.dp, tint = Color(TaskFabMetrics.ALL_ICON_ARGB)) },
    )

    Box(Modifier.fillMaxSize()) {
        // 透明触点层：点击菜单外任意空白只收起（不压暗、不改变原页面）。
        if (expanded) {
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectTapGestures { expanded = false }
                    },
            )
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
            Box(
                Modifier
                    .navigationBarsPadding()
                    // 与搜索圆钮同右边距 22dp；竖直悬在展开态计时胶囊上方 16dp（底栏不遮挡）。
                    .padding(
                        end = 22.dp,
                        bottom = focusTokens.capExpandedBottom + focusTokens.capExpandedHeight + 16.dp,
                    )
                    .size(TaskFabMetrics.FAB_SIZE_DP.dp),
            ) {
                items.forEachIndexed { i, (kind, dxy, descRes) ->
                    val a = progresses[i]
                    val desc = stringResource(descRes)
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(TaskFabMetrics.ITEM_SIZE_DP.dp)
                            .graphicsLayer {
                                val t = a.value
                                translationX = with(fabDensity) { dxy.first.dp.toPx() } * t
                                translationY = with(fabDensity) { dxy.second.dp.toPx() } * t
                                scaleX = TaskFabMetrics.SCALE_FROM + (1f - TaskFabMetrics.SCALE_FROM) * t
                                scaleY = scaleX
                                alpha = t.coerceIn(0f, 1f)
                            }
                            .shadow(5.dp, CircleShape)
                            .clip(CircleShape)
                            .background(focusTokens.card)
                            .border(1.dp, focusTokens.hair, CircleShape)
                            .semantics {
                                if (expanded) contentDescription = desc
                            }
                            .then(
                                if (expanded) Modifier.clickable(
                                    interactionSource = itemInteractions[i],
                                    indication = null,
                                ) {
                                    clusterHaptics.click()
                                    expanded = false
                                    onPush(FocusRoute.TaskList(kind))
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center,
                    ) { icons[i]() }
                }

                if (!expanded) {
                    FocusFab(
                        onClick = {
                            when (val act = TasksFab.tap(route)) {
                                TasksFabAction.ExpandFlower -> expanded = true
                                is TasksFabAction.NewTask -> onPush(FocusRoute.TaskDetail(null, true, act.dueSeed))
                                TasksFabAction.Ignore -> Unit
                            }
                        },
                        mod = Modifier.align(Alignment.Center),
                        size = TaskFabMetrics.FAB_SIZE_DP.dp,
                        desc = stringResource(R.string.tasks_fab_desc),
                    )
                } else {
                    val collapseDesc = stringResource(R.string.tasks_fab_collapse)
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(TaskFabMetrics.FAB_SIZE_DP.dp)
                            .shadow(5.dp, CircleShape)
                            .clip(CircleShape)
                            .background(focusTokens.panel)
                            .border(1.dp, focusTokens.hair, CircleShape)
                            .semantics { contentDescription = collapseDesc }
                            .clickable(
                                interactionSource = toggleInteraction,
                                indication = null,
                            ) {
                                clusterHaptics.click()
                                expanded = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Ico.X(size = 30.dp, tint = focusTokens.sub)
                    }
                }
            }
        }
    }
}

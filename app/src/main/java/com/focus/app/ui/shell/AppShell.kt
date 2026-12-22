package com.focus.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import com.focus.app.core.AppState
import com.focus.app.AppContainer
import com.focus.app.core.ActSheet
import com.focus.app.core.RecordResult
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Route
import com.focus.app.core.NavDirection
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.theme.LocalFocusColors
import com.focus.app.ui.components.ExitDecision
import com.focus.app.ui.components.ScrimDark
import com.focus.app.ui.components.UiMotion
import com.focus.app.ui.glass.GlassConfig
import com.focus.app.ui.glass.LocalBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.focus.app.ui.feature.onboarding.OnboardingScreen as FeatureOnboardingScreen
import com.focus.app.ui.feature.onboarding.OnboardingViewModel
import com.focus.app.ui.feature.onboarding.OnboardingAction
import com.focus.app.ui.feature.dashboard.DashboardViewModel
import com.focus.app.ui.feature.dashboard.DashboardAction
import com.focus.app.ui.feature.dashboard.DashboardScreen
import com.focus.app.ui.feature.activity.ActivityViewModel
import com.focus.app.ui.feature.activity.ActivityAction
import com.focus.app.ui.feature.activity.ActivityScreen
import com.focus.app.ui.feature.settings.SettingsScreen as FeatureSettingsScreen
import com.focus.app.ui.feature.settings.AppearanceScreen as FeatureAppearanceScreen
import com.focus.app.ui.feature.settings.AccentScreen as FeatureAccentScreen
import com.focus.app.ui.feature.settings.SettingsViewModel
import com.focus.app.ui.feature.settings.SettingsAction
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.feature.search.SearchScreen as FeatureSearchScreen
import com.focus.app.ui.feature.search.SearchViewModel
import com.focus.app.ui.feature.search.SearchAction
import com.focus.app.ui.feature.tasks.TasksScreen as FeatureTasksScreen
import com.focus.app.ui.feature.tasks.TasksListScreen
import com.focus.app.ui.feature.tasks.TasksDetailScreen
import com.focus.app.ui.feature.tasks.TasksViewModel
import com.focus.app.ui.feature.tasks.TasksAction
import com.focus.app.ui.feature.activity.AddActivityScreen
import com.focus.app.ui.feature.activity.YearOverviewScreen
import com.focus.app.ui.feature.activity.ActivityShareScreen

/**
 * 唯一屏幕容器（双层架构）：
 * - [ScreenContentLayer]：内容层，只做路由分发 + 转场，滚动由各屏幕自己持有；
 * - [GlassOverlayLayer]：浮层，状态栏 / 吸顶顶栏 / 底部簇 / FAB / 气泡菜单 / 计时面板 / 提示行。
 *
 * 滚动状态按路由注册：路由切换后各自保留，回退时位置不丢；浮层（底栏合并态、吸顶顶栏）
 * 直接读 [ScrollState.value] 驱动。
 */
@Composable
internal fun AppShell(
    container: AppContainer,
    shell: FocusShell,
    legacy: AppState,
    /** 出图专用：内容起始滚动偏移（px），仅测试入口传值，生产恒为 0。 */
    startScroll: Int = 0,
    /** 出图专用：隐藏底部簇与计时面板，便于整页长截图拼接。 */
    captureMode: Boolean = false,
    /** 出图专用：滚动探针回调（A-16）；默认 no-op，不在主代码保留静态调试探针状态。 */
    onScrollProbe: (Int) -> Unit = {},
) {
    // 本切片尚未迁出的遗留门面：导航栈方向 / 计时面板 / 活动弹层 / 提示 / 手工记录闸门。
    // 收口到 Feature VM / shell 后即删除。
    val st = legacy

    // 每个路由一份滚动状态；路由切换后各自保留，回退时位置不丢。
    val scrollRegistry = remember { mutableMapOf<Route, ScrollState>() }
    val scroll = scrollRegistry.getOrPut(st.route) { ScrollState(startScroll) }

    // 浮层临时 UI 态桥接：气泡菜单由外壳持有，触发控件（内容层）与弹层（浮层）同读一份。
    val bridge = remember { UiBridge() }
    // 玻璃浮层栈控制器：一次性弹起容器（sheet / 气泡 / 确认胶囊 / 详情弹层）入栈管理；
    // 草稿态仍归各特性 VM，不进栈。随外壳收尾逐步替换 bridge 上的等价开关。
    val overlayController = remember { OverlayController() }
    // 注册桥接浮层钩子：core `canGoBack()` 经此接口读 shell 浮层态（core 不反向依赖 shell）。
    st.overlayBridge = bridge

    val route = st.route
    // 外壳导航 / 瞬态持有者：先与 `st` 镜像双写，后续 turns 逐步把路由读取切到本持有者。
    val navPush: (Route) -> Unit = { st.push(it); shell.push(it) }
    val navPop: () -> Unit = { st.pop(); shell.pop() }
    val navTab: (Route) -> Unit = { st.setTab(it); shell.selectTab(it) }

    // 路由切换后清空残留弹层态（本地 remember 原本随出屏销毁）。
    // 滚动状态的回收不在此处做：转场中出屏槽位仍在组合/布局，提前清掉其 ScrollState
    // 会让再次切回时新建状态与仍在出屏旧槽位脱节；改为槽位销毁时回收（见 ScreenContentLayer）。
    LaunchedEffect(route) { bridge.reset() }

    // 拦截只看真栈与浮层：栈非空或计时面板 / 活动弹层 / 外壳桥接浮层打开时由应用收掉；
    // 不再逐路由枚举，Detail / Search / YearOverview / ActivityAdd / ActivityShare 由栈态统一覆盖。
    // 收浮层优先于弹栈：计时面板 → 活动弹层 → 外壳桥接浮层（气泡 / sheet / 滚轮 / 丢弃确认）→ 路由弹栈。
    BackHandler(enabled = st.canGoBack()) {
        when {
            st.timerOpen -> st.closeTimer()
            st.actSheet != ActSheet.NONE -> st.closeActSheet()
            overlayController.dismissTop() -> Unit
            bridge.dismissTopmost() -> Unit
            // 添加活动草稿有改动：与页内关闭钮一致，先弹「放弃更改」确认，不直接丢稿。
            st.route is Route.ActivityAdd && bridge.addDirty.value -> bridge.discardAsked.value = true
            else -> navPop()
        }
    }

    // 引导 / 设置 / 搜索 / 详情 / 年度概览：原型隐藏导航与计时胶囊（vApp render 同步逻辑）。
    val hideCluster = route is Route.Onboarding || route is Route.Settings ||
        route is Route.Search || route is Route.Detail || route is Route.YearOverview ||
        route is Route.Appearance || route is Route.Accent ||
        route is Route.ActivityAdd || route is Route.ActivityShare

    // 按当前语言包装 Context，供屏幕层日期/星期本地化读取（默认中文，见 LocaleHelper）。
    val ctx = LocalContext.current
    val localCtx = remember(ctx, st.lang) { LocaleHelper.wrap(ctx, st.lang) }

    // 计时面板打开时，内容层由 1.0 微缩到 backdropScaleClosed（纯视觉层，不改架构）；关闭反向。
    val backdropScale by animateFloatAsState(
        targetValue = if (st.timerOpen) UiMotion.backdropScaleClosed else 1f,
        animationSpec = spring(
            dampingRatio = UiMotion.sheetReboundDamping,
            stiffness = UiMotion.sheetReboundStiffness,
        ),
        label = "contentBackdropScale",
    )

    // 采样源：录制内容层最终画面（含计时面板展开时的微缩变换），供浮层玻璃表面真实采样。
    // backdropDisabled 为 true 时：不创建采样层、LocalBackdrop 传 null、不挂 layerBackdrop；
    // 其余布局 / 转场 / 缩放原样保留，生产路径仍为真采样。
    val backdropDisabled = GlassConfig.backdropDisabled
    val backdrop = if (!backdropDisabled) rememberLayerBackdrop() else null

    // 活动页固定 Header 浮层（R23 #5 由屏内提升到浮层）：测量整带高度回传内容列顶部占位。
    val activityHeaderHeight = remember { mutableStateOf(0.dp) }

    // 「添加活动」唯一保存入口：默认草稿顶栏保存钮与脏态顶栏 ✓ 共用这一条链路——
    // 闸门放行才落库并退出；被拒（倒挂 / 非法时长 / 超 24h / 重叠）留在页内并经 showHint 反馈原因。
    val addSave: () -> Unit = {
        val detail = bridge.addWorkRows.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        val result = st.addManualRecord(
            bridge.addKind.value,
            bridge.addStartMs.value,
            bridge.addEndMs.value,
            bridge.addTaskId.value,
            detail,
        )
        when (result) {
            is RecordResult.Accepted -> navPop()
            is RecordResult.Rejected -> st.showHint(result.reason)
        }
    }

    // 采样源只下发给浮层兄弟子树；内容子树不再回读同一个录制层（见下）。
    val themeBg = LocalFocusColors.current.bg
    CompositionLocalProvider(LocalContext provides localCtx) {
        Box(Modifier.fillMaxSize().background(themeBg)) {
            // 第一层：内容（路由分发 + 转场 + 屏幕自有滚动）；layerBackdrop 包住被缩放层，
            // 保证录进采样层的是缩放后的最终画面，而不是缩放前的原始尺寸。
            // 关键结构：录制子树内不挂任何 `drawBackdrop` 消费者——内容侧玻璃走
            // `Glass.kt` 的 source==null 兜底白罩，不再回读本层录制画面，切断
            // 「录制层 ↔ 消费层」自引用边（H1 成环点）。
            val contentBox: @Composable () -> Unit = {
                Box(Modifier.graphicsLayer {
                    scaleX = backdropScale
                    scaleY = backdropScale
                }) {
                    ScreenContentLayer(container, shell, legacy, scrollRegistry, captureMode, startScroll, bridge, overlayController, activityHeaderHeight.value, addSave, onScrollProbe, navPush, navTab, navPop)
                }
            }
            if (backdrop != null) {
                Box(Modifier.layerBackdrop(backdrop)) { contentBox() }
            } else {
                contentBox()
            }
            // 第二层：浮层（状态栏 / 吸顶顶栏 / 底部簇 / FAB / 弹层 / 提示行）；
            // 采样源仅在此兄弟子树内提供，浮层玻璃保持真采样。
            CompositionLocalProvider(LocalBackdrop provides backdrop) {
                GlassOverlayLayer(
                    container = container,
                    route = route,
                    timerOpen = st.timerOpen,
                    actSheet = st.actSheet,
                    hint = st.hint,
                    onClearHint = st::clearHint,
                    scroll = scroll,
                    captureMode = captureMode,
                    hideCluster = hideCluster,
                    controller = overlayController,
                    onPush = navPush,
                    onPop = navPop,
                    onSelectTab = navTab,
                    onCloseActSheet = st::closeActSheet,
                    onAddSave = addSave,
                ) {
                    activityHeaderHeight.value = it
                }
            }
            // R25 时序压力取证探针（仅 debuggable 构建渲染，release 无影响）：一个 2dp 语义节点，
            // 把「当前路由 / 该路由 ScrollState 的 value/maxValue/isScrollInProgress / 返回栈深度 /
            // 编辑态与弹层可见态」写进 content-desc，uiautomator dump 可逐轮读取，定位谁被锁死。
            val dbgCtx = LocalContext.current
            val debuggable = remember(dbgCtx) {
                (dbgCtx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            }
            if (debuggable) {
                val cur = scrollRegistry[st.route]
                val dbg = "dbgstate route=${st.route} scroll=${cur?.value ?: -1}/${cur?.maxValue ?: -1}/${cur?.isScrollInProgress == true} stack=${st.backStackList.size} dashEdit=${bridge.dashEditing.value} actEdit=${bridge.actEditing.value} actMenu=${bridge.actMenuOpen.value} addOverlay=${bridge.addOverlay.value} discard=${bridge.discardAsked.value}"
                Box(Modifier.width(2.dp).fillMaxHeight(0.01f)
                    // 取证探针保留供 debuggable 构建的 uiautomator dump 读取；从正常无障碍树
                    // 移除（disabled 节点 TalkBack 不聚焦、不播报），不进用户可读语义。
                    .clearAndSetSemantics { contentDescription = dbg; disabled() })
            }
        }
    }
}

/** 内容层：按路由分发屏幕，并挂 push 推入转场 + 左缘跟手返回；不再注入外层 verticalScroll。 */
@Composable
private fun ScreenContentLayer(
    container: AppContainer,
    shell: FocusShell,
    legacy: AppState,
    scrollRegistry: MutableMap<Route, ScrollState>,
    captureMode: Boolean,
    startScroll: Int,
    bridge: UiBridge,
    controller: OverlayController,
    activityHeaderHeight: Dp,
    onAddSave: () -> Unit,
    onScrollProbe: (Int) -> Unit,
    navPush: (Route) -> Unit,
    navTab: (Route) -> Unit,
    navPop: () -> Unit,
) {
    // 遗留门面：本切片尚未迁出的导航 / 计时 / 活动弹层读取入口（收口后删除）。
    val st = legacy
    val route = st.route
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // 设置域特性 VM（#18）：读侧来自领域仓库，写侧经 VM 持久化；外壳只兑现导航 / 浮层意图。
    val settingsVm: SettingsViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val settingsState by settingsVm.uiState.collectAsState()
    val onSettingsAction: (SettingsAction) -> Unit = { action ->
        when (action) {
            SettingsAction.OpenAppearance -> navPush(Route.Appearance)
            SettingsAction.OpenAccent -> navPush(Route.Accent)
            SettingsAction.OpenActivity -> navTab(Route.Activity)
            SettingsAction.OpenSessionSheet ->
                controller.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.SESSION))
            SettingsAction.OpenThemeSheet ->
                controller.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.THEME))
            SettingsAction.OpenAboutSheet ->
                controller.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.ABOUT))
            SettingsAction.NavigateBack -> navPop()
            else -> settingsVm.onAction(action)
        }
    }
    val onSettingsNavigate: (FocusRoute) -> Unit = { target ->
        when (target) {
            FocusRoute.Activity -> navTab(Route.Activity)
            FocusRoute.Appearance -> navPush(Route.Appearance)
            FocusRoute.Accent -> navPush(Route.Accent)
            else -> Unit
        }
    }

    // 搜索域特性 VM（#18）。
    val searchVm: SearchViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val searchState by searchVm.uiState.collectAsState()
    val onSearchAction: (SearchAction) -> Unit = { action ->
        when (action) {
            is SearchAction.OpenTask -> navPush(Route.Detail(action.id, false))
            SearchAction.NavigateBack -> navPop()
            else -> searchVm.onAction(action)
        }
    }

    // 引导域特性 VM（#18）。
    val onboardingVm: OnboardingViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val onboardingState by onboardingVm.uiState.collectAsState()
    val onOnboardingAction: (OnboardingAction) -> Unit = { action ->
        when (action) {
            OnboardingAction.Finish -> {
                onboardingVm.onAction(action)
                navTab(Route.Dashboard)
            }
            else -> onboardingVm.onAction(action)
        }
    }

    // 冷启动对账：设置晚到 emission 已标记完成引导、且仍在 Onboarding 根页、栈为空时，回 Dashboard；
    // 与 core State.kt 内收集器同口径，后续 turns 随 State.kt 退役一并收口到本外壳。
    LaunchedEffect(onboardingState.onboarded) {
        if (onboardingState.onboarded && st.route is Route.Onboarding && st.backStackList.isEmpty()) {
            navTab(Route.Dashboard)
        }
    }

    // 任务域特性 VM（#18）。
    val tasksVm: TasksViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val tasksState by tasksVm.uiState.collectAsState()
    val onTasksAction: (TasksAction) -> Unit = { action ->
        when (action) {
            is TasksAction.OpenList -> navPush(Route.TaskList(action.kind))
            is TasksAction.OpenDetail -> navPush(Route.Detail(action.id, false))
            else -> tasksVm.onAction(action)
        }
    }

    // 仪表板域特性 VM（#18）。
    val dashVm: DashboardViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val dashState by dashVm.uiState.collectAsState()
    val onDashAction: (DashboardAction) -> Unit = { action ->
        when (action) {
            DashboardAction.OpenTimer -> st.openTimer()
            is DashboardAction.OpenTask -> navPush(Route.Detail(action.id, false))
            DashboardAction.OpenSearch -> navPush(Route.Search)
            DashboardAction.AddTask -> navPush(Route.Detail(null, true))
            else -> dashVm.onAction(action)
        }
    }
    val onDashNavigate: (FocusRoute) -> Unit = { _ -> Unit }

    // 活动域特性 VM（#18）。
    val actVm: ActivityViewModel = viewModel(
        factory = FeatureViewModelFactory(container)
    )
    val actState by actVm.uiState.collectAsState()
    val onActAction: (ActivityAction) -> Unit = { action ->
        when (action) {
            is ActivityAction.OpenTask -> navPush(Route.Detail(action.id, false))
            ActivityAction.OpenShare -> st.openActSheet(com.focus.app.core.ActSheet.SHARE)
            ActivityAction.OpenAdd -> bridge.actMenuOpen.value = true
            ActivityAction.OpenYearOverview -> navPush(Route.YearOverview)
            else -> actVm.onAction(action)
        }
    }
    val onActNavigate: (FocusRoute) -> Unit = { target ->
        when (target) {
            FocusRoute.Activity -> navPop()
            else -> Unit
        }
    }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val edgePx = with(density) { UiMotion.edgeZone.toPx() }
    var widthPx by remember { mutableStateOf(1) }

    // 跟手位移：dragOffset 由拖拽事件同步累积（非每事件 launch 竞态）；rebound 只在
    // 松手回弹 / 复位时驱动 Animatable 弹簧动画。
    val dragOffset = remember { mutableFloatStateOf(0f) }
    val rebound = remember { Animatable(0f) }

    LaunchedEffect(route) {
        dragOffset.floatValue = 0f
        rebound.snapTo(0f)
    }

    // 路由 → 任务 VM：同步当前子页分类；进入详情回填草稿 / 新建草稿。
    LaunchedEffect(route) {
        when (route) {
            is Route.TaskList -> tasksVm.onAction(TasksAction.SelectListKind(route.kind))
            is Route.Detail -> if (route.isNew) {
                tasksVm.onAction(TasksAction.StartNewTask(route.dueSeed))
            } else {
                tasksVm.onAction(TasksAction.OpenDetail(route.taskId))
            }
            else -> Unit
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { widthPx = it.size.width },
    ) {
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                when (st.navDirection) {
                    // PUSH：新进 +100%→0，旧页 0→-25% + 轻微 scrim。
                    NavDirection.PUSH -> slideInHorizontally(
                        spring(dampingRatio = UiMotion.pushDampingRatio, stiffness = UiMotion.pushStiffness), { widthPx },
                    ) + fadeIn(tween(0)) togetherWith
                        slideOutHorizontally(
                            spring(dampingRatio = UiMotion.pushDampingRatio, stiffness = UiMotion.pushStiffness), { -widthPx / 4 },
                        ) + fadeOut(tween(0))
                    // POP：旧页 0→+100% 退出，父层 -25%→0 归位。
                    NavDirection.POP -> slideInHorizontally(
                        spring(dampingRatio = UiMotion.popDampingRatio, stiffness = UiMotion.popStiffness), { -widthPx / 4 },
                    ) + fadeIn(tween(0)) togetherWith
                        slideOutHorizontally(
                            spring(dampingRatio = UiMotion.popDampingRatio, stiffness = UiMotion.popStiffness), { widthPx },
                        ) + fadeOut(tween(0))
                    // TAB：180–220ms 利落 cross-fade + 微缩放。
                    NavDirection.TAB -> fadeIn(tween(Motion.tabInMs)) +
                        scaleIn(initialScale = 0.98f, animationSpec = tween(Motion.tabInMs)) togetherWith
                        fadeOut(tween(Motion.tabInMs)) +
                        scaleOut(targetScale = 0.98f, animationSpec = tween(Motion.tabInMs))
                }
            },
            label = "route-transition",
        ) { current ->
            // 每个转场槽位绑定本槽位路由自己的 ScrollState：转场期间新旧两屏同时组合时，
            // 不再共用同一个 ScrollState，避免两端 maxValue 互相覆盖 / 滚动值越界卡住。
            val slotScroll = scrollRegistry.getOrPut(current) { ScrollState(startScroll) }
            // 槽位销毁即回收：该路由已不在当前屏也不在返回栈 → 它连同 ScrollState 一并丢弃，
            // 下次进入从顶部新开（切 tab 归零）；返回栈内的路由（push/pop）保留位置。
            // 必须等槽位真正 dispose 才移除：转场被快速切换打断时旧槽位仍在用旧状态。
            DisposableEffect(current) {
                onDispose {
                    if (current != st.route && current !in st.backStackList) {
                        scrollRegistry.remove(current)
                    }
                }
            }
            if (startScroll != 0) {
                LaunchedEffect(startScroll) { slotScroll.scrollTo(startScroll) }
            }
            // 旧页（出屏层）压暗 0.08；新页（入屏层）不挂遮罩。判定：本槽位状态 != 当前路由（转场目标态）。
            val isOutgoing = current != st.route
            val scrimAlpha by animateFloatAsState(
                targetValue = if (isOutgoing) 0.08f else 0f,
                animationSpec = spring(0.92f, 360f),
                label = "oldPageScrim",
            )
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .then(
                            if (captureMode) Modifier.onGloballyPositioned {
                                onScrollProbe(slotScroll.value)
                            } else Modifier,
                        )
                        .graphicsLayer {
                            translationX = if (rebound.isRunning) rebound.value else dragOffset.floatValue
                        },
                ) {
                    when (current) {
                        Route.Onboarding -> FeatureOnboardingScreen(onboardingState, onOnboardingAction, onSettingsNavigate, scroll = slotScroll)
                        Route.Dashboard -> DashboardScreen(dashState, onDashAction, onDashNavigate, scroll = slotScroll)
                        Route.Tasks -> FeatureTasksScreen(tasksState, onTasksAction, onSettingsNavigate)
                        Route.Activity -> ActivityScreen(actState, onActAction, onActNavigate, scroll = slotScroll, headerHeight = activityHeaderHeight)
                        is Route.TaskList -> TasksListScreen(tasksState, onTasksAction, onSettingsNavigate, scroll = slotScroll)
                        Route.Settings -> FeatureSettingsScreen(settingsState, onSettingsAction, onSettingsNavigate, scroll = slotScroll)
                        Route.Appearance -> FeatureAppearanceScreen(settingsState, onSettingsAction, onSettingsNavigate)
                        Route.Accent -> FeatureAccentScreen(settingsState, onSettingsAction, onSettingsNavigate)
                        Route.Search -> FeatureSearchScreen(searchState, onSearchAction, onSettingsNavigate)
                        is Route.Detail -> TasksDetailScreen(tasksState, onTasksAction, onSettingsNavigate, scroll = slotScroll)
                        Route.YearOverview -> YearOverviewScreen(actState, onActAction, onActNavigate, scroll = slotScroll)
                        Route.ActivityAdd -> AddActivityScreen(actState, onActAction, onActNavigate, scroll = slotScroll)
                        Route.ActivityShare -> ActivityShareScreen(actState, onActAction, onActNavigate) { navPop() }
                    }
                }
                // 旧页暗幕：仅压暗本槽位，不挂全局遮罩，不拦截入屏层手势。
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(ScrimDark.copy(alpha = scrimAlpha)),
                )
            }
        }

        // 左缘跟手返回：手势罩收窄为左缘 24dp 窄条（UiMotion.edgeZone），仅窄条内起手；
        // 窄条之外的区域不再被水平手势拦截。水平位移 1:1 跟手，只平移顶层屏幕露出父层；
        // 松手判定：位移 > 屏宽 30% 或速度 > 800dp/s 关闭，未达阈值 spring 回弹。
        // 位移在拖拽事件里同步累积到 dragOffset（不再每事件 scope.launch 写 Animatable 竞态）；
        // 提交 / 取消两条路径都用弹簧复位 dragOffset——即使本次手势只是关闭 overlay（路由未变，
        // LaunchedEffect(route) 不触发），屏幕也不会永久偏移。
        // 速度取自 draggable 的 onDragStopped(velocity: Float)，单位 px/s；
        // velocityDp = velocityPx / density.density（px/dp）换算成 dp/s，与 closeVelocityDp 比较。
        // 收栈动作经 OnBackPressedDispatcher 派发：由 BackHandler 按 canGoBack 决定收栈，
        // 手势层不直接改路由；dispatcher 缺失（纯预览 / 测试）时回退直接 pop。
        if (st.canGoBack()) {
            var inEdge by remember { mutableStateOf(false) }
            val edgeDragState = rememberDraggableState { delta ->
                if (!inEdge) return@rememberDraggableState
                dragOffset.floatValue = (dragOffset.floatValue + delta)
                    .coerceIn(0f, widthPx.toFloat())
            }
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(UiMotion.edgeZone)
                    .draggable(
                        state = edgeDragState,
                        orientation = Orientation.Horizontal,
                        onDragStarted = { start -> inEdge = start.x <= edgePx },
                        onDragStopped = { velocityPx ->
                            if (!inEdge) return@draggable
                            val velocityDp = velocityPx / density.density
                            val commit = ExitDecision.commitHorizontal(
                                dragOffset.floatValue, widthPx.toFloat(), UiMotion.closeWidthFraction,
                                velocityDp, UiMotion.closeVelocityDp,
                            )
                            if (commit) {
                                dragOffset.floatValue = 0f
                                scope.launch { rebound.snapTo(0f) }
                                backDispatcher?.onBackPressed() ?: navPop()
                            } else {
                                scope.launch {
                                    rebound.snapTo(dragOffset.floatValue)
                                    rebound.animateTo(0f, UiMotion.navPush)
                                }
                            }
                        },
                    ),
            )
        }
    }
}

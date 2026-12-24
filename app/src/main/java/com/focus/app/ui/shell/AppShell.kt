package com.focus.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.focus.app.AppContainer
import com.focus.app.ui.components.UiMotion
import com.focus.app.ui.glass.GlassConfig
import com.focus.app.ui.glass.LocalBackdrop
import com.focus.app.ui.navigation.ActSheet
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.navigation.isTab
import com.focus.app.ui.theme.LocalFocusColors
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
import com.focus.app.ui.feature.activity.AddOverlay
import com.focus.app.ui.feature.settings.SettingsScreen as FeatureSettingsScreen
import com.focus.app.ui.feature.settings.AppearanceScreen as FeatureAppearanceScreen
import com.focus.app.ui.feature.settings.AccentScreen as FeatureAccentScreen
import com.focus.app.ui.feature.settings.SettingsViewModel
import com.focus.app.ui.feature.settings.SettingsAction
import com.focus.app.ui.feature.search.SearchScreen as FeatureSearchScreen
import com.focus.app.ui.feature.search.SearchViewModel
import com.focus.app.ui.feature.search.SearchAction
import com.focus.app.ui.feature.tasks.TasksScreen as FeatureTasksScreen
import com.focus.app.ui.feature.tasks.TasksListScreen
import com.focus.app.ui.feature.tasks.TasksDetailScreen
import com.focus.app.ui.feature.tasks.TasksViewModel
import com.focus.app.ui.feature.tasks.TasksAction
import com.focus.app.ui.feature.timer.TimerViewModel
import com.focus.app.ui.feature.timer.TimerAction
import com.focus.app.ui.feature.activity.AddActivityScreen
import com.focus.app.ui.feature.activity.YearOverviewScreen
import com.focus.app.ui.feature.activity.ActivityShareScreen

/**
 * 唯一屏幕容器（双层架构，WO-6 接入 Navigation Compose）：
 * - 内容层：[NavHost] 按类型安全 [FocusRoute] 注册全部屏幕，转场由导航框架驱动，
 *   原生 Predictive Back 在 API 34+ 生效；
 * - 浮层层 [GlassOverlayLayer]：状态栏 / 吸顶顶栏 / 底部簇 / FAB / 气泡菜单 / 计时面板 / 提示行。
 *
 * 起始路由只在本入口挂载（settingsLoaded 已为 true）后由 `remember` 计算一次并固定，
 * 绝不把可变的 `shell.route` 传给 `startDestination`（否则切页 / 重定向会重建整个 NavGraph）。
 * 真实返回栈由 [NavHostController] 管理，shell 经显式路由匹配镜像当前栈顶供浮层与探针读取。
 */
@Composable
internal fun AppShell(
    container: AppContainer,
    shell: FocusShell,
    /** 引导 Finish 发生桌面 alias 切换后的收尾：由 Activity 用显式 MainActivity 重启到干净 Dashboard。 */
    onOnboardingRelaunch: () -> Unit = {},
    /** 出图专用：内容起始滚动偏移（px），仅测试入口传值，生产恒为 0。 */
    startScroll: Int = 0,
    /** 出图专用：隐藏底部簇与计时面板，便于整页长截图拼接。 */
    captureMode: Boolean = false,
    /** 出图专用：滚动探针回调（A-16）；默认空实现，不在主代码保留静态调试探针状态。 */
    onScrollProbe: (Int) -> Unit = {},
) {
    // 设置域：语言 / 主题等外壳读取入口；liveSettings 用于首帧固定起始路由。
    val settingsVm: SettingsViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()
    val liveSettings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    // 计时域：面板开关经协调器，外壳态镜像到 shell。
    val timerVm: TimerViewModel = viewModel(factory = FeatureViewModelFactory(container))
    // 活动域：草稿 / 脏态 / 丢弃确认 / 落库结果归活动 VM。
    val actVm: ActivityViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val actState by actVm.uiState.collectAsStateWithLifecycle()
    // 仪表板域：编辑态供调试探针读取。
    val dashVm: DashboardViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val dashState by dashVm.uiState.collectAsStateWithLifecycle()
    // 任务 / 搜索 / 引导特性 VM（与浮层层共享同一 Activity ViewModelStore 实例）。
    val tasksVm: TasksViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val tasksState by tasksVm.uiState.collectAsStateWithLifecycle()
    val searchVm: SearchViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val searchState by searchVm.uiState.collectAsStateWithLifecycle()
    val onboardingVm: OnboardingViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val onboardingState by onboardingVm.uiState.collectAsStateWithLifecycle()

    // 导航框架：类型安全路由的真正返回栈持有者。startDestination 固定一次，不随 shell.route 变化。
    val navController = rememberNavController()
    val startDestination: FocusRoute = remember {
        if (liveSettings.onboarded) FocusRoute.Dashboard else FocusRoute.Onboarding
    }

    // 显式按具体路由类匹配栈顶条目（sealed interface 基类多态反序列化会抛异常，禁用）。
    val navEntry by navController.currentBackStackEntryAsState()
    val navRoute: FocusRoute? = navEntry?.toFocusRouteOrNull()
    LaunchedEffect(navRoute) {
        if (navRoute != null) shell.syncFromNav(navRoute)
    }

    val route: FocusRoute = navRoute ?: shell.route

    // 每个路由一份滚动状态；路由切换后各自保留，回退时位置不丢。
    val scrollRegistry = remember { mutableMapOf<FocusRoute, ScrollState>() }
    val scroll = scrollRegistry.getOrPut(route) { ScrollState(startScroll) }

    // 玻璃浮层栈控制器：一次性弹起容器（sheet / 气泡 / 确认胶囊 / 详情弹层）入栈管理。
    val overlayController = remember { OverlayController() }

    val navPush: (FocusRoute) -> Unit = { r ->
        shell.push(r)
        navController.navigate(r)
    }
    val navTab: (FocusRoute) -> Unit = { r ->
        shell.selectTab(r)
        navController.navigate(r) {
            popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
            launchSingleTop = true
        }
    }
    val navPop: () -> Unit = {
        shell.pop()
        navController.popBackStack()
    }

    // 通用路由跳转：根 tab 走 tab 语义，其余走推入；杜绝任何空 onNavigate 回调。
    val navigateRoute: (FocusRoute) -> Unit = { target ->
        if (target.isTab()) navTab(target) else navPush(target)
    }

    // 活动导航 / 弹层意图：分享走外壳 actSheet，添加进活动 VM 菜单；其余落库动作转 VM。
    val onActAction: (ActivityAction) -> Unit = { action ->
        when (action) {
            is ActivityAction.OpenTask -> navPush(FocusRoute.TaskDetail(action.id, false))
            ActivityAction.OpenShare -> shell.openActSheet(ActSheet.SHARE)
            ActivityAction.OpenAdd -> actVm.onAction(ActivityAction.OpenMenu)
            ActivityAction.OpenYearOverview -> navPush(FocusRoute.YearOverview)
            else -> actVm.onAction(action)
        }
    }

    // 路由切换后清空残留瞬态弹层（含控制器栈浮层）。
    LaunchedEffect(route) {
        shell.resetTransient()
        overlayController.clear()
    }

    // 返回优先级（#13 §4.4）：计时面板 → 活动弹层 → 气泡 / 任务浮层（同步关 VM 状态）→ 控制器栈顶 → 导航栈。
    BackHandler(
        enabled = shell.timerSheetOpen || shell.actSheet != ActSheet.NONE ||
            actState.overlay != AddOverlay.NONE || overlayController.hasOverlay(),
    ) {
        when {
            shell.timerSheetOpen -> {
                timerVm.onAction(TimerAction.CloseSheet)
                shell.closeTimer()
            }
            shell.actSheet != ActSheet.NONE -> shell.closeActSheet()
            actState.overlay != AddOverlay.NONE -> actVm.onAction(ActivityAction.SetOverlay(AddOverlay.NONE))
            tasksState.sortMenu != null -> tasksVm.onAction(TasksAction.CloseSortMenu)
            tasksState.confirmClearTrash -> tasksVm.onAction(TasksAction.CloseClearTrashConfirm)
            tasksState.actionFor != null -> tasksVm.onAction(TasksAction.CloseDeletedTask)
            actState.menuOpen -> actVm.onAction(ActivityAction.CloseMenu)
            actState.addCardOpen -> actVm.onAction(ActivityAction.CloseAddCardSheet)
            else -> overlayController.dismissTop()
        }
    }

    val onSearchAction: (SearchAction) -> Unit = { action ->
        when (action) {
            is SearchAction.OpenTask -> navPush(FocusRoute.TaskDetail(action.id, false))
            SearchAction.NavigateBack -> navPop()
            else -> searchVm.onAction(action)
        }
    }

    // Finish 等持久化（onboarded/appIcon）与 alias 切换完成后再跳转：避免未落盘跳 Dashboard 后被切 alias 杀回桌面。
    LaunchedEffect(onboardingVm) {
        onboardingVm.finishCompleted.collect { aliasChanged ->
            if (aliasChanged) onOnboardingRelaunch() else navTab(FocusRoute.Dashboard)
        }
    }

    val onOnboardingAction: (OnboardingAction) -> Unit = { action ->
        onboardingVm.onAction(action)
    }

    val onTasksAction: (TasksAction) -> Unit = { action ->
        when (action) {
            is TasksAction.OpenList -> navPush(FocusRoute.TaskList(action.kind))
            is TasksAction.OpenDetail -> navPush(FocusRoute.TaskDetail(action.id, false))
            TasksAction.CloseDetail -> {
                tasksVm.onAction(action)
                navPop()
            }
            is TasksAction.StartFocus -> {
                tasksVm.onAction(action)
                shell.openTimer()
            }
            else -> tasksVm.onAction(action)
        }
    }

    val onDashAction: (DashboardAction) -> Unit = { action ->
        when (action) {
            DashboardAction.OpenTimer -> {
                timerVm.onAction(TimerAction.OpenSheet)
                shell.openTimer()
            }
            is DashboardAction.OpenTask -> navPush(FocusRoute.TaskDetail(action.id, false))
            DashboardAction.OpenSearch -> navPush(FocusRoute.Search)
            DashboardAction.AddTask -> navPush(FocusRoute.TaskDetail(null, true))
            else -> dashVm.onAction(action)
        }
    }
    val onDashNavigate: (FocusRoute) -> Unit = navigateRoute

    val onSettingsAction: (SettingsAction) -> Unit = { action ->
        when (action) {
            SettingsAction.OpenAppearance -> navPush(FocusRoute.Appearance)
            SettingsAction.OpenAccent -> navPush(FocusRoute.Accent)
            SettingsAction.OpenActivity -> navTab(FocusRoute.Activity)
            SettingsAction.OpenSessionSheet ->
                overlayController.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.SESSION))
            SettingsAction.OpenThemeSheet ->
                overlayController.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.THEME))
            SettingsAction.OpenAboutSheet ->
                overlayController.replaceTop(GlassOverlay.SettingsModal(SettingsSheetKind.ABOUT))
            SettingsAction.NavigateBack -> navPop()
            else -> settingsVm.onAction(action)
        }
    }
    val onSettingsNavigate: (FocusRoute) -> Unit = navigateRoute

    val onActNavigate: (FocusRoute) -> Unit = { target ->
        when (target) {
            FocusRoute.Activity -> navPop()
            else -> navigateRoute(target)
        }
    }

    // 路由 → 任务 VM：同步当前子页分类；进入详情回填草稿 / 新建草稿。
    LaunchedEffect(route) {
        when (route) {
            is FocusRoute.TaskList -> tasksVm.onAction(TasksAction.SelectListKind(route.kind))
            is FocusRoute.TaskDetail -> if (route.isNew) {
                tasksVm.onAction(TasksAction.StartNewTask(route.dueSeed))
            } else {
                tasksVm.onAction(TasksAction.OpenDetail(route.taskId))
            }
            else -> Unit
        }
    }

    // 引导 / 设置 / 搜索 / 详情 / 年度概览：原型隐藏导航与计时胶囊（vApp render 同步逻辑）。
    val hideCluster = route is FocusRoute.Onboarding || route is FocusRoute.Settings ||
        route is FocusRoute.Search || route is FocusRoute.TaskDetail || route is FocusRoute.YearOverview ||
        route is FocusRoute.Appearance || route is FocusRoute.Accent ||
        route is FocusRoute.ActivityAdd || route is FocusRoute.ActivityShare

    // 计时面板打开时，内容层由 1.0 微缩到 backdropScaleClosed（纯视觉层，不改架构）；关闭反向。
    val backdropScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (shell.timerSheetOpen) UiMotion.backdropScaleClosed else 1f,
        animationSpec = spring(
            dampingRatio = UiMotion.sheetReboundDamping,
            stiffness = UiMotion.sheetReboundStiffness,
        ),
        label = "contentBackdropScale",
    )

    val backdropDisabled = GlassConfig.backdropDisabled || GlassConfig.panicDisabled
    val backdrop = if (!backdropDisabled) rememberLayerBackdrop() else null

    val activityHeaderHeight = remember { mutableStateOf(0.dp) }

    val addSave: () -> Unit = { actVm.onAction(ActivityAction.SaveDraft) }

    LaunchedEffect(actState.saveSucceeded) {
        if (actState.saveSucceeded) {
            actVm.onAction(ActivityAction.ClearSaveSucceeded)
            navPop()
        }
    }

    val themeBg = LocalFocusColors.current.bg
    Box(Modifier.fillMaxSize().background(themeBg)) {
        val contentBox: @Composable () -> Unit = {
            Box(Modifier.graphicsLayer {
                scaleX = backdropScale
                scaleY = backdropScale
            }) {
                FocusNavHost(
                    navController = navController,
                    startDestination = startDestination,
                    scrollRegistry = scrollRegistry,
                    startScroll = startScroll,
                    activityHeaderHeight = activityHeaderHeight.value,
                    onSettingsAction = onSettingsAction,
                    onSettingsNavigate = onSettingsNavigate,
                    onSearchAction = onSearchAction,
                    onOnboardingAction = onOnboardingAction,
                    onTasksAction = onTasksAction,
                    onDashAction = onDashAction,
                    onDashNavigate = onDashNavigate,
                    onActAction = onActAction,
                    onActNavigate = onActNavigate,
                    navPush = navPush,
                    navPop = navPop,
                    settingsState = settingsState,
                    searchState = searchState,
                    onboardingState = onboardingState,
                    tasksState = tasksState,
                    dashState = dashState,
                    actState = actState,
                )
            }
        }
        if (backdrop != null) {
            Box(Modifier.layerBackdrop(backdrop)) { contentBox() }
        } else {
            contentBox()
        }
        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            GlassOverlayLayer(
                container = container,
                route = route,
                timerOpen = shell.timerSheetOpen,
                actSheet = shell.actSheet,
                hint = actState.hint ?: shell.hint,
                onClearHint = shell::clearHint,
                scroll = scroll,
                captureMode = captureMode,
                hideCluster = hideCluster,
                controller = overlayController,
                onPush = navPush,
                onPop = navPop,
                onSelectTab = navTab,
                onCloseActSheet = shell::closeActSheet,
                onAddSave = addSave,
                onActivityHeaderHeight = { activityHeaderHeight.value = it },
                onActAction = onActAction,
                onTasksAction = onTasksAction,
                onOpenTimer = { shell.openTimer() },
                onCloseTimer = { shell.closeTimer() },
            )
        }
        val dbgCtx = LocalContext.current
        val debuggable = remember(dbgCtx) {
            (dbgCtx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        }
        if (debuggable) {
            val cur = scrollRegistry[route]
            val dbg = "dbgstate route=${shell.route} scroll=${cur?.value ?: -1}/${cur?.maxValue ?: -1}/${cur?.isScrollInProgress == true} stack=${shell.backStack.size} dashEdit=${dashState.editing} actEdit=${actState.editing} actMenu=${actState.menuOpen} addOverlay=${actState.overlay} discard=${actState.discardAsked}"
            Box(Modifier.width(2.dp).fillMaxHeight(0.01f)
                .clearAndSetSemantics { contentDescription = dbg; disabled() })
        }
    }
}

/** 从 NavBackStackEntry 显式还原具体 FocusRoute：仅用具体类 hasRoute / toRoute，不做多态基类序列化。 */
private fun NavBackStackEntry.toFocusRouteOrNull(): FocusRoute? {
    val dest = destination
    return when {
        dest.hasRoute<FocusRoute.Onboarding>() -> FocusRoute.Onboarding
        dest.hasRoute<FocusRoute.Dashboard>() -> FocusRoute.Dashboard
        dest.hasRoute<FocusRoute.Tasks>() -> FocusRoute.Tasks
        dest.hasRoute<FocusRoute.Activity>() -> FocusRoute.Activity
        dest.hasRoute<FocusRoute.TaskList>() -> toRoute<FocusRoute.TaskList>()
        dest.hasRoute<FocusRoute.TaskDetail>() -> toRoute<FocusRoute.TaskDetail>()
        dest.hasRoute<FocusRoute.Settings>() -> FocusRoute.Settings
        dest.hasRoute<FocusRoute.Appearance>() -> FocusRoute.Appearance
        dest.hasRoute<FocusRoute.Accent>() -> FocusRoute.Accent
        dest.hasRoute<FocusRoute.Search>() -> FocusRoute.Search
        dest.hasRoute<FocusRoute.ActivityAdd>() -> FocusRoute.ActivityAdd
        dest.hasRoute<FocusRoute.ActivityShare>() -> FocusRoute.ActivityShare
        dest.hasRoute<FocusRoute.YearOverview>() -> FocusRoute.YearOverview
        else -> null
    }
}

/**
 * Navigation Compose 内容宿主：每个 [FocusRoute] 条目注册一个屏幕。
 * 转场：推入 / 退回走水平滑动（推入 + 淡入，退回反向），底部根 tab 走 cross-fade + 微缩放。
 */
@Composable
private fun FocusNavHost(
    navController: NavHostController,
    startDestination: FocusRoute,
    scrollRegistry: MutableMap<FocusRoute, ScrollState>,
    startScroll: Int,
    activityHeaderHeight: Dp,
    onSettingsAction: (SettingsAction) -> Unit,
    onSettingsNavigate: (FocusRoute) -> Unit,
    onSearchAction: (SearchAction) -> Unit,
    onOnboardingAction: (OnboardingAction) -> Unit,
    onTasksAction: (TasksAction) -> Unit,
    onDashAction: (DashboardAction) -> Unit,
    onDashNavigate: (FocusRoute) -> Unit,
    onActAction: (ActivityAction) -> Unit,
    onActNavigate: (FocusRoute) -> Unit,
    navPush: (FocusRoute) -> Unit,
    navPop: () -> Unit,
    settingsState: com.focus.app.ui.feature.settings.SettingsUiState,
    searchState: com.focus.app.ui.feature.search.SearchUiState,
    onboardingState: com.focus.app.ui.feature.onboarding.OnboardingUiState,
    tasksState: com.focus.app.ui.feature.tasks.TasksUiState,
    dashState: com.focus.app.ui.feature.dashboard.DashboardUiState,
    actState: com.focus.app.ui.feature.activity.ActivityUiState,
) {
    fun slotScroll(route: FocusRoute): ScrollState =
        scrollRegistry.getOrPut(route) { ScrollState(startScroll) }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
            slideInHorizontally(
                spring(dampingRatio = UiMotion.pushDampingRatio, stiffness = UiMotion.pushStiffness),
            ) { it } + fadeIn(tween(0))
        },
        exitTransition = {
            slideOutHorizontally(
                spring(dampingRatio = UiMotion.pushDampingRatio, stiffness = UiMotion.pushStiffness),
            ) { -it / 4 } + fadeOut(tween(0))
        },
        popEnterTransition = {
            slideInHorizontally(
                spring(dampingRatio = UiMotion.popDampingRatio, stiffness = UiMotion.popStiffness),
            ) { -it / 4 } + fadeIn(tween(0))
        },
        popExitTransition = {
            slideOutHorizontally(
                spring(dampingRatio = UiMotion.popDampingRatio, stiffness = UiMotion.popStiffness),
            ) { it } + fadeOut(tween(0))
        },
    ) {
        composable<FocusRoute.Onboarding> {
            FeatureOnboardingScreen(onboardingState, onOnboardingAction, onSettingsNavigate, scroll = slotScroll(FocusRoute.Onboarding))
        }
        composable<FocusRoute.Dashboard> {
            DashboardScreen(dashState, onDashAction, onDashNavigate, scroll = slotScroll(FocusRoute.Dashboard))
        }
        composable<FocusRoute.Tasks> {
            FeatureTasksScreen(tasksState, onTasksAction, onSettingsNavigate)
        }
        composable<FocusRoute.Activity> {
            ActivityScreen(actState, onActAction, onActNavigate, scroll = slotScroll(FocusRoute.Activity), headerHeight = activityHeaderHeight)
        }
        composable<FocusRoute.TaskList> { entry ->
            val route = entry.toRoute<FocusRoute.TaskList>()
            TasksListScreen(tasksState, onTasksAction, onSettingsNavigate, scroll = slotScroll(route))
        }
        composable<FocusRoute.Settings> {
            FeatureSettingsScreen(settingsState, onSettingsAction, onSettingsNavigate, scroll = slotScroll(FocusRoute.Settings))
        }
        composable<FocusRoute.Appearance> {
            FeatureAppearanceScreen(settingsState, onSettingsAction, onSettingsNavigate)
        }
        composable<FocusRoute.Accent> {
            FeatureAccentScreen(settingsState, onSettingsAction, onSettingsNavigate)
        }
        composable<FocusRoute.Search> {
            FeatureSearchScreen(searchState, onSearchAction, onSettingsNavigate)
        }
        composable<FocusRoute.TaskDetail> { entry ->
            val route = entry.toRoute<FocusRoute.TaskDetail>()
            TasksDetailScreen(tasksState, onTasksAction, onSettingsNavigate, scroll = slotScroll(route))
        }
        composable<FocusRoute.YearOverview> {
            YearOverviewScreen(actState, onActAction, onActNavigate, scroll = slotScroll(FocusRoute.YearOverview))
        }
        composable<FocusRoute.ActivityAdd> {
            AddActivityScreen(actState, onActAction, onActNavigate, scroll = slotScroll(FocusRoute.ActivityAdd))
        }
        composable<FocusRoute.ActivityShare> {
            ActivityShareScreen(actState, onActAction, onActNavigate) { navPop() }
        }
    }
}

package com.focus.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.focus.app.AppContainer
import com.focus.app.ui.navigation.ActSheet
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.LocalFocusColors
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
 * 导航 / 弹层 / 提示等外壳瞬态由 [FocusShell] 持有（供返回优先级与纯 JVM 单测锁定）；
 * 真正的返回栈由 [NavHostController] 管理，shell 镜像当前路由供浮层层与探针读取。
 * 领域状态归各特性 ViewModel 与 `AppContainer` 仓库。
 */
@Composable
internal fun AppShell(
    container: AppContainer,
    shell: FocusShell,
    /** 出图专用：内容起始滚动偏移（px），仅测试入口传值，生产恒为 0。 */
    startScroll: Int = 0,
    /** 出图专用：隐藏底部簇与计时面板，便于整页长截图拼接。 */
    captureMode: Boolean = false,
    /** 出图专用：滚动探针回调（A-16）；默认 no-op，不在主代码保留静态调试探针状态。 */
    onScrollProbe: (Int) -> Unit = {},
) {
    // 设置域：语言 / 主题等外壳读取入口。
    val settingsVm: SettingsViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val settingsState by settingsVm.uiState.collectAsState()
    // 计时域：面板开关经协调器，外壳态镜像到 shell。
    val timerVm: TimerViewModel = viewModel(factory = FeatureViewModelFactory(container))
    // 活动域：草稿 / 脏态 / 丢弃确认 / 落库结果归活动 VM。
    val actVm: ActivityViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val actState by actVm.uiState.collectAsState()
    // 仪表板域：编辑态供调试探针读取。
    val dashVm: DashboardViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val dashState by dashVm.uiState.collectAsState()

    // 导航框架：类型安全路由的真正返回栈持有者；shell 同步镜像当前路由供浮层层读取。
    val navController = rememberNavController()

    // 每个路由一份滚动状态；路由切换后各自保留，回退时位置不丢。
    val scrollRegistry = remember { mutableMapOf<FocusRoute, ScrollState>() }
    val route = shell.route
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

    // 活动导航 / 弹层意图：分享走外壳 actSheet，更多菜单进活动 VM；其余落库动作转 VM。
    val onActAction: (ActivityAction) -> Unit = { action ->
        when (action) {
            is ActivityAction.OpenTask -> navPush(FocusRoute.TaskDetail(action.id, false))
            ActivityAction.OpenShare -> shell.openActSheet(ActSheet.SHARE)
            ActivityAction.OpenAdd -> actVm.onAction(ActivityAction.OpenMenu)
            ActivityAction.OpenYearOverview -> navPush(FocusRoute.YearOverview)
            else -> actVm.onAction(action)
        }
    }

    // 路由切换后清空残留瞬态弹层 / 编辑态（本地 remember 原本随出屏销毁）。
    LaunchedEffect(route) { shell.resetTransient() }

    // 系统返回 / Predictive Back / 进程恢复由 NavController 弹栈时，把真实栈顶回写镜像 shell。
    val navEntry by navController.currentBackStackEntryAsState()
    val navRoute = navEntry?.let { runCatching { it.toRoute<FocusRoute>() }.getOrNull() }
    LaunchedEffect(navRoute) {
        if (navRoute != null && navRoute != shell.route) shell.syncFromNav(navRoute)
    }

    // 返回优先级（#13 §4.4）：计时面板 → 活动弹层 → 控制器栈浮层 → 导航栈 / 系统返回。
    // 仅在有浮层 / sheet 打开时拦截；导航栈回退交给 NavController 与系统 Predictive Back，
    // 不再自写边缘拖拽手势或自定义 BackHandler 阻断返回。
    BackHandler(enabled = shell.timerSheetOpen || shell.actSheet != ActSheet.NONE || overlayController.hasOverlay()) {
        when {
            shell.timerSheetOpen -> {
                timerVm.onAction(TimerAction.CloseSheet)
                shell.closeTimer()
            }
            shell.actSheet != ActSheet.NONE -> shell.closeActSheet()
            else -> overlayController.dismissTop()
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

    // 采样源：录制内容层最终画面（含计时面板展开时的微缩变换），供浮层玻璃表面真实采样。
    // backdropDisabled 为 true 时：不创建采样层、LocalBackdrop 传 null、不挂 layerBackdrop；
    // 其余布局 / 转场 / 缩放原样保留，生产路径仍为真采样。
    val backdropDisabled = GlassConfig.backdropDisabled
    val backdrop = if (!backdropDisabled) rememberLayerBackdrop() else null

    // 活动页固定 Header 浮层（R23 #5 由屏内提升到浮层）：测量整带高度回传内容列顶部占位。
    val activityHeaderHeight = remember { mutableStateOf(0.dp) }

    // 「添加活动」唯一保存入口：草稿闸门由活动 VM 兑现（放行落库 / 拒绝留页并提示原因）；
    // 落库成功后由 [saveSucceeded] 一次性信号驱动退出添加路由。
    val addSave: () -> Unit = { actVm.onAction(ActivityAction.SaveDraft) }

    // 落库成功：回收一次性标记并退回活动页；被拒留在页内，原因经活动 VM 提示条展示。
    LaunchedEffect(actState.saveSucceeded) {
        if (actState.saveSucceeded) {
            actVm.onAction(ActivityAction.ClearSaveSucceeded)
            navPop()
        }
    }

    // 搜索 / 引导 / 任务 / 仪表板 / 活动特性 VM（与旧 ScreenContentLayer 同构，外壳只兑现导航 / 浮层意图）。
    val searchVm: SearchViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val searchState by searchVm.uiState.collectAsState()
    val onSearchAction: (SearchAction) -> Unit = { action ->
        when (action) {
            is SearchAction.OpenTask -> navPush(FocusRoute.TaskDetail(action.id, false))
            SearchAction.NavigateBack -> navPop()
            else -> searchVm.onAction(action)
        }
    }

    val onboardingVm: OnboardingViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val onboardingState by onboardingVm.uiState.collectAsState()
    val onOnboardingAction: (OnboardingAction) -> Unit = { action ->
        when (action) {
            OnboardingAction.Finish -> {
                onboardingVm.onAction(action)
                navTab(FocusRoute.Dashboard)
            }
            else -> onboardingVm.onAction(action)
        }
    }

    // 冷启动对账：设置晚到 emission 已标记完成引导、且仍在 Onboarding 根页、栈为空时，回 Dashboard。
    LaunchedEffect(onboardingState.onboarded) {
        if (onboardingState.onboarded && route is FocusRoute.Onboarding && shell.backStack.isEmpty()) {
            navTab(FocusRoute.Dashboard)
        }
    }

    val tasksVm: TasksViewModel = viewModel(factory = FeatureViewModelFactory(container))
    val tasksState by tasksVm.uiState.collectAsState()
    val onTasksAction: (TasksAction) -> Unit = { action ->
        when (action) {
            is TasksAction.OpenList -> navPush(FocusRoute.TaskList(action.kind))
            is TasksAction.OpenDetail -> navPush(FocusRoute.TaskDetail(action.id, false))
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
    val onDashNavigate: (FocusRoute) -> Unit = { _ -> Unit }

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
    val onSettingsNavigate: (FocusRoute) -> Unit = { target ->
        when (target) {
            FocusRoute.Activity -> navTab(FocusRoute.Activity)
            FocusRoute.Appearance -> navPush(FocusRoute.Appearance)
            FocusRoute.Accent -> navPush(FocusRoute.Accent)
            else -> Unit
        }
    }

    val onActNavigate: (FocusRoute) -> Unit = { target ->
        when (target) {
            FocusRoute.Activity -> navPop()
            FocusRoute.Settings -> navPush(FocusRoute.Settings)
            else -> Unit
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

    // 采样源只下发给浮层兄弟子树；内容子树不再回读同一个录制层（见下）。
    val themeBg = LocalFocusColors.current.bg
    Box(Modifier.fillMaxSize().background(themeBg)) {
        // 第一层：内容（NavHost 路由分发 + 转场 + 屏幕自有滚动）；layerBackdrop 包住被缩放层，
        // 保证录进采样层的缩放后的最终画面，而不是缩放前的原始尺寸。
        val contentBox: @Composable () -> Unit = {
            Box(Modifier.graphicsLayer {
                scaleX = backdropScale
                scaleY = backdropScale
            }) {
                FocusNavHost(
                    navController = navController,
                    startRoute = shell.route,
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
        // 第二层：浮层（状态栏 / 吸顶顶栏 / 底部簇 / FAB / 弹层 / 提示行）；
        // 采样源仅在此兄弟子树内提供，浮层玻璃保持真采样。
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
            )
        }
        // R25 时序压力取证探针（仅 debuggable 构建渲染，release 无影响）：一个 2dp 语义节点，
        // 把「当前路由 / 该路由 ScrollState 的 value/maxValue/isScrollInProgress / 返回栈深度 /
        // 编辑态与弹层可见态」写进 content-desc，uiautomator dump 可逐轮读取，定位谁被锁死。
        val dbgCtx = LocalContext.current
        val debuggable = remember(dbgCtx) {
            (dbgCtx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        }
        if (debuggable) {
            val cur = scrollRegistry[route]
            val dbg = "dbgstate route=${shell.route} scroll=${cur?.value ?: -1}/${cur?.maxValue ?: -1}/${cur?.isScrollInProgress == true} stack=${shell.backStack.size} dashEdit=${dashState.editing} actEdit=${actState.editing} actMenu=${actState.menuOpen} addOverlay=${actState.overlay} discard=${actState.discardAsked}"
            Box(Modifier.width(2.dp).fillMaxHeight(0.01f)
                // 取证探针保留供 debuggable 构建的 uiautomator dump 读取；从正常无障碍树
                // 移除（disabled 节点 TalkBack 不聚焦、不播报），不进用户可读语义。
                .clearAndSetSemantics { contentDescription = dbg; disabled() })
        }
    }
}

/**
 * Navigation Compose 内容宿主：每个 [FocusRoute] 条目注册一个屏幕。
 * 转场：推入 / 退回走水平滑动（推入 + 淡入，退回反向），底部根 tab 走 cross-fade + 微缩放。
 */
@Composable
private fun FocusNavHost(
    navController: NavHostController,
    startRoute: FocusRoute,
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
        startDestination = startRoute,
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

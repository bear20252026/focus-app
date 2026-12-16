package com.focus.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.focus.app.core.AppState
import com.focus.app.core.ActSheet
import com.focus.app.core.LsRole
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Route
import com.focus.app.core.Motion
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.SquareBtn
import com.focus.app.ui.common.ExitDecision
import com.focus.app.ui.common.UiMotion
import com.focus.app.ui.common.ScrimDark
import com.focus.app.ui.common.enterDp
import com.focus.app.ui.common.enterFloat
import com.focus.app.ui.common.FocusFab
import com.focus.app.ui.common.GlassConfig
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.LocalBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.focus.app.ui.common.HintBar
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.a11y
import com.focus.app.R
import com.focus.app.ui.screens.AddActivityPopups
import com.focus.app.ui.screens.DashboardScreen
import com.focus.app.ui.screens.DetailPopups
import com.focus.app.ui.screens.ActivityAddScreen
import com.focus.app.ui.screens.ActivityAddSheet
import com.focus.app.ui.screens.ActivityScreen
import com.focus.app.ui.screens.ActivityHeaderBand
import com.focus.app.ui.screens.ActivityShareSheet
import com.focus.app.ui.screens.OnboardingScreen
import com.focus.app.ui.screens.SaveCheckBtn
import com.focus.app.ui.screens.SearchScreen
import com.focus.app.ui.screens.SettingsPopups
import com.focus.app.ui.screens.SettingsScreen
import com.focus.app.ui.screens.TaskDetail
import com.focus.app.ui.screens.TaskListPopups
import com.focus.app.ui.screens.TaskListScreen
import com.focus.app.ui.screens.TasksOverviewScreen
import com.focus.app.ui.screens.YearOverviewScreen
import com.focus.app.ui.screens.stickyBarConfig

/** 出图专用探针：captureMode 下把内容的真实最大滚动量回传给截图测试，避免靠猜做拼接。 */
object CaptureProbe {
    @Volatile var maxScroll: Int = 0
}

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
    st: AppState,
    /** 出图专用：内容起始滚动偏移（px），仅测试入口传值，生产恒为 0。 */
    startScroll: Int = 0,
    /** 出图专用：隐藏底部簇与计时面板，便于整页长截图拼接。 */
    captureMode: Boolean = false,
) {
    // 每个路由一份滚动状态；路由切换后各自保留，回退时位置不丢。
    val scrollRegistry = remember { mutableMapOf<Route, ScrollState>() }
    val scroll = scrollRegistry.getOrPut(st.route) { ScrollState(startScroll) }

    // 浮层临时 UI 态桥接：气泡菜单由外壳持有，触发控件（内容层）与弹层（浮层）同读一份。
    val bridge = remember { UiBridge() }
    // 注册桥接浮层钩子：core `canGoBack()` 经此接口读 shell 浮层态（core 不反向依赖 shell）。
    st.overlayBridge = bridge

    val route = st.route
    // 路由切换后清空残留弹层态（本地 remember 原本随出屏销毁）。
    LaunchedEffect(route) { bridge.reset() }

    // 拦截只看真栈与浮层：栈非空或计时面板 / 活动弹层 / 外壳桥接浮层打开时由应用收掉；
    // 不再逐路由枚举，Detail / Search / YearOverview / ActivityAdd / ActivityShare 由栈态统一覆盖。
    // 收浮层优先于弹栈：计时面板 → 活动弹层 → 外壳桥接浮层（气泡 / sheet / 滚轮 / 丢弃确认）→ 路由弹栈。
    BackHandler(enabled = st.canGoBack()) {
        when {
            st.timerOpen -> st.closeTimer()
            st.actSheet != ActSheet.NONE -> st.closeActSheet()
            bridge.dismissTopmost() -> Unit
            // 添加活动草稿有改动：与页内关闭钮一致，先弹「放弃更改」确认，不直接丢稿。
            st.route is Route.ActivityAdd && bridge.addDirty.value -> bridge.discardAsked.value = true
            else -> st.pop()
        }
    }

    // 引导 / 设置 / 搜索 / 详情 / 年度概览：原型隐藏导航与计时胶囊（vApp render 同步逻辑）。
    val hideCluster = route is Route.Onboarding || route is Route.Settings ||
        route is Route.Search || route is Route.Detail || route is Route.YearOverview ||
        route is Route.ActivityAdd

    // 按当前语言包装 Context，供屏幕层日期/星期本地化读取（默认中文，见 LocaleHelper）。
    val ctx = LocalContext.current
    // 出图通道：启动 Intent extra `glass_tier`（agsl/blur/static）强制玻璃档位；未带 extra 不动。
    // 采样摘除通道：`glass_backdrop=off` extra / `focus.glass.backdrop=off` 系统属性；
    // 该开关只影响 backdrop 录制 / 采样与玻璃绘制，不改尺寸、间距、动画、颜色与布局。
    remember {
        val extras = (ctx as? android.app.Activity)?.intent?.extras
        GlassConfig.applyTierFromIntent(extras)
        GlassConfig.applyBackdropFromIntent(extras)
        GlassConfig.applyBackdropFromSystemProperty()
    }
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

    // 采样源只下发给浮层兄弟子树；内容子树不再回读同一个录制层（见下）。
    CompositionLocalProvider(LocalContext provides localCtx) {
        Box(Modifier.fillMaxSize().background(Tok.bg)) {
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
                    ScreenContentLayer(st, scroll, captureMode, startScroll, bridge, activityHeaderHeight.value)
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
                GlassOverlayLayer(st, scroll, captureMode, hideCluster, bridge) {
                    activityHeaderHeight.value = it
                }
            }
        }
    }
}

/** 内容层：按路由分发屏幕，并挂 push 推入转场 + 左缘跟手返回；不再注入外层 verticalScroll。 */
@Composable
private fun ScreenContentLayer(
    st: AppState,
    scroll: ScrollState,
    captureMode: Boolean,
    startScroll: Int,
    bridge: UiBridge,
    activityHeaderHeight: Dp,
) {
    val route = st.route
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val edgePx = with(density) { UiMotion.edgeZone.toPx() }
    var widthPx by remember { mutableStateOf(1) }
    val dragX = remember { Animatable(0f) }

    // B1 推入弹簧：新页 100%→0%，旧页 0→-25%；damping 0.92 / stiffness 360。
    val pushSpec = spring<Float>(
        dampingRatio = UiMotion.pushDampingRatio,
        stiffness = UiMotion.pushStiffness,
    )

    LaunchedEffect(route) { dragX.snapTo(0f) }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { widthPx = it.size.width },
    ) {
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                if (st.prevRoute != null) {
                    slideInHorizontally(
                        spring(
                            dampingRatio = UiMotion.pushDampingRatio,
                            stiffness = UiMotion.pushStiffness,
                        ),
                        { widthPx },
                    ) + fadeIn(tween(0)) togetherWith
                        slideOutHorizontally(
                            spring(
                                dampingRatio = UiMotion.pushDampingRatio,
                                stiffness = UiMotion.pushStiffness,
                            ),
                            { -widthPx / 4 },
                        ) + fadeOut(tween(0))
                } else {
                    fadeIn(tween(Motion.tabInMs)) togetherWith fadeOut(tween(Motion.tabInMs))
                }
            },
            label = "route-transition",
        ) { current ->
            if (startScroll != 0) {
                LaunchedEffect(startScroll) { scroll.scrollTo(startScroll) }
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
                                CaptureProbe.maxScroll = scroll.value
                            } else Modifier,
                        )
                        .graphicsLayer {
                            translationX = dragX.value
                        },
                ) {
                    when (current) {
                        Route.Onboarding -> OnboardingScreen(st, scroll = scroll)
                        Route.Dashboard -> DashboardScreen(st, bridge, scroll = scroll)
                        Route.Tasks -> TasksOverviewScreen(st, scroll = scroll)
                        Route.Activity -> ActivityScreen(st, scroll = scroll, headerHeight = activityHeaderHeight)
                        is Route.TaskList -> TaskListScreen(st, current.kind, bridge, scroll = scroll)
                        Route.Settings -> SettingsScreen(st, bridge, scroll = scroll)
                        Route.Search -> SearchScreen(st, scroll = scroll)
                        is Route.Detail -> TaskDetail(st, current, bridge, scroll = scroll)
                        Route.YearOverview -> YearOverviewScreen(st, scroll = scroll)
                        Route.ActivityAdd -> ActivityAddScreen(st, onClose = { st.pop() }, bridge = bridge)
                        Route.ActivityShare -> ActivityShareSheet(st) { st.pop() }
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

        // 左缘跟手返回：仅左缘 24dp 起手区内起手，水平位移 1:1 跟手；
        // 松手判定：位移 > 屏宽 30% 或速度 > 800dp/s 关闭，未达阈值 spring 回弹。
        // 速度取自 draggable 的 onDragStopped(velocity: Float)，单位 px/s；
        // velocityDp = velocityPx / density.density（px/dp）换算成 dp/s，与 closeVelocityDp 比较。
        // 收栈动作经 OnBackPressedDispatcher 派发：由 BackHandler 按 canGoBack 决定收栈，
        // 手势层不直接改路由；dispatcher 缺失（纯预览 / 测试）时回退直接 pop。
        if (st.canGoBack()) {
            var inEdge by remember { mutableStateOf(false) }
            val edgeDragState = rememberDraggableState { delta ->
                if (!inEdge) return@rememberDraggableState
                scope.launch {
                    dragX.snapTo((dragX.value + delta).coerceIn(0f, widthPx.toFloat()))
                }
            }
            Box(
                Modifier
                    .matchParentSize()
                    .draggable(
                        state = edgeDragState,
                        orientation = Orientation.Horizontal,
                        onDragStarted = { start -> inEdge = start.x <= edgePx },
                        onDragStopped = { velocityPx ->
                            if (!inEdge) return@draggable
                            val velocityDp = velocityPx / density.density
                            val commit = ExitDecision.commitHorizontal(
                                dragX.value, widthPx.toFloat(), UiMotion.closeWidthFraction,
                                velocityDp, UiMotion.closeVelocityDp,
                            )
                            if (commit) {
                                backDispatcher?.onBackPressed() ?: st.pop()
                            } else {
                                scope.launch { dragX.animateTo(0f, pushSpec) }
                            }
                        },
                    ),
            )
        }
    }
}

/** 浮层层：所有不随内容滚动的控件集中在此，本轮仍是纯色 / 白底（Glass.kt 编译桩）。 */
@Composable
private fun GlassOverlayLayer(
    st: AppState,
    scroll: ScrollState,
    captureMode: Boolean,
    hideCluster: Boolean,
    bridge: UiBridge,
    onActivityHeaderHeight: (Dp) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        // 系统状态栏由 MainActivity 的 enableEdgeToEdge 保留可见；浮层顶部控件各自用 statusBarsPadding() 避让。

        // 活动页固定 Header 浮层（R23 #5）：顶栏 / 大标题 / 日期条 / 渐变羽化；外壳兄弟子树
        // 直接采样外壳录制层，屏内不再自建录制层。仅 Activity 路由显示。
        if (st.route is Route.Activity) {
            ActivityHeaderBand(st, onHeight = onActivityHeaderHeight)
        }

        // 顶栏操作圆钮（R18）：提升到浮层，与活动页固定 Header 同层，真实采样玻璃（消除白罩）。
        TopActionsOverlay(st, bridge, scroll)

        // 吸顶顶栏：浮层内落地，背景透明，内容从其下方穿过。
        StickyTopBar(st, bridge, scroll)

        if (!hideCluster && !captureMode) {
            BottomCluster(st, scroll)
            // 悬浮新建钮：只在任务总览页出现，钉在浮层右下角，滚动时不随内容移动。
            if (st.route is Route.Tasks) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        // 悬浮钮悬在展开态计时胶囊之上：胶囊底距 + 胶囊高 + 间隙，取值自 Tok，不写死小数坐标。
                        .padding(
                            end = 16.dp,
                            bottom = Tok.capExpandedBottom + Tok.capExpandedHeight + 16.dp,
                        ),
                ) {
                    FocusFab(
                        onClick = { st.push(Route.Detail(null, true)) },
                        desc = stringResource(R.string.tasks_fab_desc),
                    )
                }
            }
        }

        if (st.timerOpen && !captureMode) TimerSheet(st)

        // 活动扩展弹层：添加活动 / 分享活动（出图快照下同样可见，便于整页对比）。
        when (st.actSheet) {
            ActSheet.ADD -> ActivityAddSheet(st) { st.closeActSheet() }
            ActSheet.SHARE -> ActivityShareSheet(st) { st.closeActSheet() }
            ActSheet.NONE -> Unit
        }

        // 气泡菜单（浮层子树）：任务子页排序 / 删除确认 / 恢复·彻底删除；
        // 详情底部弹层；添加活动类型菜单 / 时间滚轮 / 放弃胶囊；设置偏好弹层。
        when (val route = st.route) {
            is Route.TaskList -> TaskListPopups(st, route.kind, bridge)
            is Route.Detail -> DetailPopups(st, bridge)
            Route.ActivityAdd -> AddActivityPopups(st, { st.pop() }, bridge)
            Route.Settings -> SettingsPopups(st, bridge)
            else -> Unit
        }

        // 未接入入口的可见提示行（最上层）。
        HintBar(st)
    }
}

/**
 * 顶栏操作钮浮层（R18）：Dashboard / TaskList / TaskDetail / Settings / YearOverview 的顶栏圆钮
 * 原先留在 `ScreenContentLayer`（layerBackdrop 采样层内部），无法采样自身 → 退化为白罩。
 * 统一提升到本浮层（GlassOverlayLayer，LocalBackdrop 可用）后享有真实玻璃折射；
 * 各屏内容列顶部已留出 `Tok.btnSize + 12dp` 对应内边距，内容从圆钮下方穿过。
 * Dashboard / TaskList 在滚动进入吸顶态后由 [StickyTopBar] 接管，二者按同一阈值互斥。
 */
@Composable
private fun TopActionsOverlay(st: AppState, bridge: UiBridge, scroll: ScrollState) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { Motion.mergeThreshold.toPx() }
    val compact = scroll.value > thresholdPx
    val route = st.route
    val rowMod = Modifier.fillMaxWidth().statusBarsPadding()
        .padding(start = Tok.screenPadH, end = Tok.screenPadH, top = Tok.topActionInset)
    when (route) {
        Route.Dashboard -> if (!compact) {
            Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.dash_desc_settings),
                ) { Ico.User(tint = Tok.ink) }
                val editing = bridge.dashEditing.value
                SquareBtn(
                    onClick = { bridge.dashEditing.value = !editing },
                    mod = Modifier.a11y(if (editing) R.string.dash_edit_done else R.string.dash_desc_edit),
                ) { if (editing) Ico.X(tint = Tok.ink) else Ico.Grid(tint = Tok.ink) }
            }
        }
        is Route.TaskList -> if (!compact) {
            val cfg = stickyBarConfig(route.kind)
            Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = { st.pop() },
                    mod = Modifier.a11y(R.string.tasks_back_desc),
                ) { Ico.Prev() }
                when {
                    cfg.trash -> CircleBtn(
                        onClick = { bridge.showDeleteConfirm.value = true },
                        mod = Modifier.a11y(R.string.tasks_trash_desc),
                    ) { Ico.Trash() }
                    cfg.sortable -> CircleBtn(
                        onClick = { bridge.showSort.value = true },
                        mod = Modifier.a11y(R.string.tasks_sort_desc),
                    ) { Ico.Sort() }
                    else -> Spacer(Modifier.size(Tok.btnSize))
                }
            }
        }
        is Route.Detail -> Row(rowMod, verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(
                onClick = { st.pop() },
                mod = Modifier.a11y(R.string.tasks_back_desc),
            ) { Ico.Prev(tint = Tok.ink) }
        }
        Route.Settings -> Row(rowMod, verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(
                onClick = { st.pop() },
                mod = Modifier.a11y(R.string.common_close),
            ) { Ico.X(tint = Tok.ink) }
        }
        Route.YearOverview -> Row(rowMod.padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(onClick = { st.pop() }, size = 44.dp) { Ico.X(tint = Tok.ink) }
        }
        // 任务总览：设置钮随 R18 模式提升到浮层（吸顶态由 StickyTopBar 接管，二者按同一阈值互斥）。
        Route.Tasks -> if (!compact) {
            Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(Tok.btnSize))
                CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.tasks_settings_desc),
                ) { Ico.User() }
            }
        }
        // 添加活动：关闭钮 / 标题 / 保存钮提升到浮层（R21-C），采样外壳录制层，不再需要屏内录制层。
        Route.ActivityAdd -> Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(top = Tok.screenPadTop, start = Tok.screenPadH, end = Tok.screenPadH),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleBtn(
                onClick = { if (bridge.addDirty.value) bridge.discardAsked.value = true else st.pop() },
                desc = stringResource(R.string.common_close),
            ) { Ico.X(tint = Tok.ink) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.act_add_page_title),
                    fontSize = Tok.h2,
                    fontWeight = Tok.w700,
                    color = Tok.ink,
                )
            }
            SaveCheckBtn(onClick = {
                st.addManualRecord(bridge.addKind.value, bridge.addStartMs.value, bridge.addEndMs.value)
                st.pop()
            })
        }
        else -> Unit
    }
}

/**
 * 吸顶顶栏（浮层落地版）。
 *
 * 滚动量超过 [Motion.mergeThreshold]（56dp，与底栏合并态同源阈值）后，紧凑顶栏浮现：
 * 居中标题 + 左右两侧圆钮 / 胶囊；未超阈值时大标题仍留在内容列里滚动，顶栏不占位、不拦截。
 * 背板为本组合内的中档真玻璃面板（见 [GlassSurface]），底部圆角羽化；不再使用渐变Brush。
 *
 * 仅挂载到可滚动的主列表 / 总览屏：仪表板 / 任务总览与任务子页；活动页自带永久固定的
 * Header（大标题 + 日期条不折叠成居中标题），不挂吸顶栏；详情 / 设置 / 添加活动 / 搜索 /
 * 年度概览 / 引导为全屏页，原型不挂吸顶栏，保持内容列原样。
 */
@Composable
private fun StickyTopBar(st: AppState, bridge: UiBridge, scroll: ScrollState) {
    val route = st.route
    val eligible = when (route) {
        Route.Dashboard, Route.Tasks, is Route.TaskList -> true
        else -> false
    }
    if (!eligible) return

    val density = LocalDensity.current
    val thresholdPx = with(density) { Motion.mergeThreshold.toPx() }
    val compact = scroll.value > thresholdPx

    // 过渡：spring（已吸收的动效建议），透明度 + 上移 12dp 滑入，对齐原型 translateY(-12px)。
    val alpha by animateFloatAsState(
        targetValue = if (compact) 1f else 0f,
        animationSpec = spring(),
        label = "stickyBarAlpha",
    )
    if (alpha <= 0.01f) return
    val slidePx = with(density) { 12.dp.toPx() * (1f - alpha) }

    val title = when (route) {
        Route.Dashboard -> stringResource(R.string.dash_title)
        Route.Tasks -> stringResource(R.string.tasks_title)
        is Route.TaskList -> stringResource(stickyBarConfig(route.kind).title)
        else -> ""
    }

    // 背板：中档玻璃铺满吸顶栏后方（顶栏档），底部 24dp 圆角羽化；半透明底色压住上滑内容，
    // 防止与居中标题文字打架。活动页不挂吸顶栏（固定前景 Header 自带羽化），本背板不生效。

    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(46.dp)
            .graphicsLayer {
                this.alpha = alpha
                translationY = slidePx
            },
    ) {
        // 背板层（最底）：真玻璃面板，向下延伸 88dp 羽化范围。
        GlassSurface(
            mod = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .align(Alignment.TopStart),
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            role = GlassRole.Bar,
            base = Tok.bg.copy(alpha = 0.25f),
        ) {}

        // 左侧圆钮
        Box(Modifier.align(Alignment.CenterStart).padding(start = Tok.screenPadH)) {
            when (route) {
                Route.Dashboard -> CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.dash_desc_settings),
                ) { Ico.User(tint = Tok.ink) }
                is Route.TaskList -> CircleBtn(
                    onClick = { st.pop() },
                    mod = Modifier.a11y(R.string.tasks_back_desc),
                ) { Ico.Prev(tint = Tok.ink) }
                else -> Spacer(Modifier.size(Tok.btnSize))
            }
        }

        // 居中紧凑标题（20sp w700，对齐 dHeadTitle / 原型 .hdr h1 收缩态）
        Text(
            title,
            Modifier.align(Alignment.Center),
            fontSize = Tok.dHeadTitle,
            fontWeight = Tok.w700,
            letterSpacing = Type.spacing(LsRole.CardTitle),
            color = Tok.ink,
            maxLines = 1,
        )

        // 右侧圆钮 / 胶囊
        Box(Modifier.align(Alignment.CenterEnd).padding(end = Tok.screenPadH)) {
            when (route) {
                // Dashboard 页内右上钮是「编辑仪表板」切换（页内自有状态）；吸顶态不再复刻，
                // 且不保留「网格跳设置」这一误导入口，右侧留空。
                Route.Dashboard -> Spacer(Modifier.size(Tok.btnSize))
                Route.Tasks -> CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.tasks_settings_desc),
                ) { Ico.User(tint = Tok.ink) }
                is Route.TaskList -> {
                    val cfg = stickyBarConfig(route.kind)
                    when {
                        cfg.trash -> CircleBtn(
                            onClick = { bridge.showDeleteConfirm.value = true },
                            mod = Modifier.a11y(R.string.tasks_trash_desc),
                        ) { Ico.Trash() }
                        cfg.sortable -> CircleBtn(
                            onClick = { bridge.showSort.value = true },
                            mod = Modifier.a11y(R.string.tasks_sort_desc),
                        ) { Ico.Sort() }
                        else -> Spacer(Modifier.size(Tok.btnSize))
                    }
                }
                else -> Spacer(Modifier.size(Tok.btnSize))
            }
        }
    }
}

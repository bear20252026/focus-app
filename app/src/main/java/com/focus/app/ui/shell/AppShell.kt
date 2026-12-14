package com.focus.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.focus.app.core.AppState
import com.focus.app.core.ActSheet
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Route
import com.focus.app.core.Motion
import com.focus.app.core.Tok
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.enterDp
import com.focus.app.ui.common.enterFloat
import com.focus.app.ui.common.FocusFab
import com.focus.app.ui.common.HintBar
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.SquareBtn
import com.focus.app.ui.common.a11y
import com.focus.app.R
import com.focus.app.ui.screens.AddActivityPopups
import com.focus.app.ui.screens.DashboardScreen
import com.focus.app.ui.screens.DetailPopups
import com.focus.app.ui.screens.ActivityAddScreen
import com.focus.app.ui.screens.ActivityAddSheet
import com.focus.app.ui.screens.ActivityScreen
import com.focus.app.ui.screens.ActivityShareSheet
import com.focus.app.ui.screens.OnboardingScreen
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

internal val PushInEasing: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
internal const val PushInMs = 340
internal val PushOutEasing: Easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)
internal const val PushOutMs = 260
internal val TabInEasing: Easing = CubicBezierEasing(0.25f, 0.8f, 0.35f, 1f)
internal const val TabInMs = 220
internal val NavWidthEasing: Easing = CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)
internal const val NavWidthMs = 340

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

    val route = st.route
    // 路由切换后清空残留弹层态（本地 remember 原本随出屏销毁）。
    LaunchedEffect(route) { bridge.reset() }

    // 计时面板打开时返回键先关面板；tab 页有上一页才回退，否则放行系统退出；
    // 任务子页 / 设置 / 引导一律回退（对齐 Nav.kt backTarget / backPrev）。
    val intercept = st.timerOpen || st.actSheet != ActSheet.NONE ||
        route is Route.TaskList || route is Route.Settings || route is Route.Onboarding ||
        st.prevRoute != null
    BackHandler(enabled = intercept) {
        when {
            st.timerOpen -> st.closeTimer()
            st.actSheet != ActSheet.NONE -> st.closeActSheet()
            else -> st.pop()
        }
    }

    // 引导 / 设置 / 搜索 / 详情 / 年度概览：原型隐藏导航与计时胶囊（vApp render 同步逻辑）。
    val hideCluster = route is Route.Onboarding || route is Route.Settings ||
        route is Route.Search || route is Route.Detail || route is Route.YearOverview ||
        route is Route.ActivityAdd

    // 按当前语言包装 Context，供屏幕层日期/星期本地化读取（默认中文，见 LocaleHelper）。
    val ctx = LocalContext.current
    val localCtx = remember(ctx, st.lang) { LocaleHelper.wrap(ctx, st.lang) }

    CompositionLocalProvider(LocalContext provides localCtx) {
        Box(Modifier.fillMaxSize().background(Tok.bg)) {
            // 第一层：内容（路由分发 + 转场 + 屏幕自有滚动）
            ScreenContentLayer(st, scroll, captureMode, startScroll, bridge)
            // 第二层：浮层（状态栏 / 吸顶顶栏 / 底部簇 / FAB / 弹层 / 提示行）
            GlassOverlayLayer(st, scroll, captureMode, hideCluster, bridge)
        }
    }
}

/** 内容层：按路由分发屏幕，并挂 tab / push 入场转场；不再注入外层 verticalScroll。 */
@Composable
private fun ScreenContentLayer(
    st: AppState,
    scroll: ScrollState,
    captureMode: Boolean,
    startScroll: Int,
    bridge: UiBridge,
) {
    val route = st.route
    val push = st.prevRoute != null
    val easing = if (push) PushInEasing else TabInEasing
    val duration = if (push) PushInMs else TabInMs

    // key(route)：路由一变即重建该组 remember 状态，animate*AsState 从 initialValue 重新起播；
    // 否则动画状态被同一 slot 记住，target 恒为终值，切换路由不会重播入场。
    key(route) {
        // tab-in：opacity .35→1 + translateY 8dp；push-in：横向推入（透明度保持 1）。
        val alpha = enterFloat(if (push) 1f else 0.35f, 1f, durationMs = duration, easing = easing)
        val shiftY = enterDp(if (push) 0.dp else 8.dp, 0.dp, durationMs = duration, easing = easing)
        val shiftX = enterDp(if (push) 60.dp else 0.dp, 0.dp, durationMs = duration, easing = easing)

        if (startScroll != 0) {
            LaunchedEffect(startScroll) { scroll.scrollTo(startScroll) }
        }

        Box(
            Modifier
                .fillMaxSize()
                // 统一注入系统状态栏 inset：所有路由的内容列从真状态栏下方开始；
                // 浮层（吸顶栏 / 计时面板 / 提示行）各自再按自身层级避让。
                .statusBarsPadding()
                // 出图：布局完成后记录“真正生效”的滚动量（越界会被 clamp），供拼接精确裁边
                .then(if (captureMode) Modifier.onGloballyPositioned { CaptureProbe.maxScroll = scroll.value } else Modifier)
                .graphicsLayer {
                    this.alpha = alpha
                    translationY = shiftY.toPx()
                    translationX = shiftX.toPx()
                },
        ) {
            when (route) {
                Route.Onboarding -> OnboardingScreen(st, scroll = scroll)
                Route.Dashboard -> DashboardScreen(st, scroll = scroll)
                Route.Tasks -> TasksOverviewScreen(st, scroll = scroll)
                Route.Activity -> ActivityScreen(st, scroll = scroll)
                is Route.TaskList -> TaskListScreen(st, route.kind, bridge, scroll = scroll)
                Route.Settings -> SettingsScreen(st, bridge, scroll = scroll)
                Route.Search -> SearchScreen(st, scroll = scroll)
                is Route.Detail -> TaskDetail(st, route, bridge, scroll = scroll)
                Route.YearOverview -> YearOverviewScreen(st, scroll = scroll)
                Route.ActivityAdd -> ActivityAddScreen(st, onClose = { st.pop() }, bridge = bridge)
                Route.ActivityShare -> ActivityShareSheet(st) { st.pop() }
            }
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
) {
    Box(Modifier.fillMaxSize()) {
        // 系统状态栏由 MainActivity 的 enableEdgeToEdge 保留可见；浮层顶部控件各自用 statusBarsPadding() 避让。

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
 * 吸顶顶栏（浮层落地版）。
 *
 * 滚动量超过 [Motion.mergeThreshold]（56dp，与底栏合并态同源阈值）后，紧凑顶栏浮现：
 * 居中标题 + 左右两侧圆钮 / 胶囊；未超阈值时大标题仍留在内容列里滚动，顶栏不占位、不拦截。
 * 本轮背景透明（未接玻璃 / backdrop），内容从栏下方穿过时可见；后续接玻璃只在本组合内替换背景。
 *
 * 仅挂载到可滚动的主列表 / 总览屏：三个 tab 与任务子页；详情 / 设置 / 添加活动 / 搜索 /
 * 年度概览 / 引导为全屏页，原型不挂吸顶栏，保持内容列原样。
 */
@Composable
private fun StickyTopBar(st: AppState, bridge: UiBridge, scroll: ScrollState) {
    val route = st.route
    val eligible = when (route) {
        Route.Dashboard, Route.Tasks, Route.Activity, is Route.TaskList -> true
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
        Route.Activity -> stringResource(R.string.act_title)
        is Route.TaskList -> stringResource(stickyBarConfig(route.kind).title)
        else -> ""
    }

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
        // 左侧圆钮
        Box(Modifier.align(Alignment.CenterStart).padding(start = Tok.screenPadH)) {
            when (route) {
                Route.Dashboard -> CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.dash_desc_settings),
                ) { Ico.User(tint = Tok.ink) }
                Route.Activity -> CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.act_desc_settings),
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
            letterSpacing = Tok.lsCardTitle,
            color = Tok.ink,
            maxLines = 1,
        )

        // 右侧圆钮 / 胶囊
        Box(Modifier.align(Alignment.CenterEnd).padding(end = Tok.screenPadH)) {
            when (route) {
                Route.Dashboard -> SquareBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.dash_desc_settings),
                ) { Ico.Grid() }
                Route.Tasks -> CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.tasks_settings_desc),
                ) { Ico.User(tint = Tok.ink) }
                Route.Activity -> ActivityToolCapsule(st)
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

/** 活动屏右侧工具胶囊（日历 / 分享 / 添加 / 更多），与内容列顶栏同一形态，浮层吸顶态复用。 */
@Composable
private fun ActivityToolCapsule(st: AppState) {
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .shadow(1.dp, RoundedCornerShape(999.dp))
            .background(Tok.card)
            .border(1.dp, Tok.stroke, RoundedCornerShape(999.dp))
            .padding(4.dp),
    ) {
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
            StickyToolBtn(stringResource(R.string.act_desc_calendar), { st.setTab(Route.Dashboard) }) {
                Ico.Calendar(tint = Tok.ink)
            }
            StickyToolBtn(stringResource(R.string.act_desc_share), { st.openActSheet(ActSheet.SHARE) }) {
                Ico.Share(tint = Tok.ink)
            }
            StickyToolBtn(stringResource(R.string.act_desc_add), { st.push(Route.ActivityAdd) }) {
                Ico.Plus(tint = Tok.ink)
            }
            StickyToolBtn(stringResource(R.string.act_desc_more), { st.showHint("activity_more") }) {
                Ico.Dots(tint = Tok.ink)
            }
        }
    }
}

/** 胶囊内工具钮：44×38，按压浅底，无障碍标签由语义层挂载；几何与 ActivityScreen.ToolBtn 对齐。 */
@Composable
private fun StickyToolBtn(desc: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .size(width = 44.dp, height = 38.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (pressed) Tok.chipBg else androidx.compose.ui.graphics.Color.Transparent)
            .semantics { contentDescription = desc }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

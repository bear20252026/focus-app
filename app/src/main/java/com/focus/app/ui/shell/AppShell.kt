package com.focus.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.focus.app.core.AppState
import com.focus.app.core.ActSheet
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Route
import com.focus.app.ui.common.enterDp
import com.focus.app.ui.common.enterFloat
import com.focus.app.ui.common.FocusFab
import com.focus.app.ui.common.HintBar
import com.focus.app.ui.common.StatusBar
import com.focus.app.R
import com.focus.app.core.Motion
import com.focus.app.ui.screens.ActivityAddScreen
import com.focus.app.ui.screens.ActivityAddSheet
import com.focus.app.ui.screens.ActivityScreen
import com.focus.app.ui.screens.ActivityShareSheet
import com.focus.app.ui.screens.DashboardScreen
import com.focus.app.ui.screens.OnboardingScreen
import com.focus.app.ui.screens.SearchScreen
import com.focus.app.ui.screens.SettingsScreen
import com.focus.app.ui.screens.TaskDetail
import com.focus.app.ui.screens.TaskListScreen
import com.focus.app.ui.screens.TasksOverviewScreen
import com.focus.app.ui.screens.YearOverviewScreen

/**
 * 转场曲线（照抄原型 CSS cubic-bezier，禁止 Material 默认曲线）：
 * - push-in  cubic-bezier(.32,.72,0,1) 340ms  页面右推入
 * - push-out cubic-bezier(.4,0,.6,1)   260ms  页面右推出
 * - tab-in   cubic-bezier(.25,.8,.35,1) 220ms 透明度 .35→1 + 上移 8dp
 * - navitem  cubic-bezier(.3,.9,.3,1)   340ms  底部项宽度
 */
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

    val route = st.route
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
        Box(Modifier.fillMaxSize().background(com.focus.app.core.Tok.bg)) {
            // 第一层：内容（路由分发 + 转场 + 屏幕自有滚动）
            ScreenContentLayer(st, scroll, captureMode, startScroll)
            // 第二层：浮层（状态栏 / 吸顶顶栏 / 底部簇 / FAB / 弹层 / 提示行）
            GlassOverlayLayer(st, scroll, captureMode, hideCluster)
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
            androidx.compose.runtime.LaunchedEffect(startScroll) { scroll.scrollTo(startScroll) }
        }

        Box(
            Modifier
                .fillMaxSize()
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
                is Route.TaskList -> TaskListScreen(st, route.kind, scroll = scroll)
                Route.Settings -> SettingsScreen(st, scroll = scroll)
                Route.Search -> SearchScreen(st, scroll = scroll)
                is Route.Detail -> TaskDetail(st, route, scroll = scroll)
                Route.YearOverview -> YearOverviewScreen(st, scroll = scroll)
                Route.ActivityAdd -> ActivityAddScreen(st, onClose = { st.pop() })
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
) {
    Box(Modifier.fillMaxSize()) {
        // 自绘状态栏：所有屏幕共享，覆盖在内容顶部；系统状态栏已在 MainActivity 隐藏。
        StatusBar(st)

        // 吸顶顶栏：浮层预留挂载点；滚动超阈值后的紧凑标题 / 圆钮在玻璃接入阶段再落地。
        StickyTopBar(st, scroll)

        if (!hideCluster && !captureMode) {
            BottomCluster(st, scroll)
            // 悬浮新建钮：只在任务总览页出现，钉在浮层右下角，滚动时不随内容移动。
            if (st.route is Route.Tasks) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 154.7.dp),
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

        // 未接入入口的可见提示行（最上层）。
        HintBar(st)
    }
}

/**
 * 吸顶顶栏（浮层预留挂载点）。
 *
 * 现状：各屏顶部的圆钮 / 胶囊仍随内容列一起滚动（属本轮未迁出项，见 ARCH_REFACTOR.md）。
 * 浮层在此预留与底栏合并态同阈值（[Motion.mergeThreshold]）的位置：滚动量经由
 * [ScrollState] 直接回传，后续接玻璃时只在本组合内替换为紧凑标题 + 两侧圆钮/胶囊，
 * 不再改动屏幕层。
 */
@Composable
private fun StickyTopBar(st: AppState, scroll: ScrollState) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val thresholdPx = with(density) { Motion.mergeThreshold.toPx() }
    // 占位：当前不绘制任何控件；保留滚动阈值通道，供后续紧凑顶栏浮现判定。
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        // 读取一次以确保滚动状态订阅到浮层重组（BottomCluster 合并态同源驱动）。
        @Suppress("UNUSED_EXPRESSION") scroll.value > thresholdPx
    }
}

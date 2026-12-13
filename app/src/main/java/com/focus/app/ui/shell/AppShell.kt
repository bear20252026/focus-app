package com.focus.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.focus.app.core.AppState
import com.focus.app.core.Motion
import com.focus.app.core.Route
import com.focus.app.ui.screens.ActivityScreen
import com.focus.app.ui.screens.DashboardScreen
import com.focus.app.ui.screens.OnboardingScreen
import com.focus.app.ui.screens.SettingsScreen
import com.focus.app.ui.screens.TaskListScreen
import com.focus.app.ui.screens.TasksOverviewScreen

/**
 * 唯一屏幕容器：路由分发、滚动状态分发、转场、返回键、底部簇与计时面板挂载。
 * 滚动状态由外壳持有（§10），屏幕根节点只接收带滚动的 [Modifier]，自身不滚动。
 */
@Composable
internal fun AppShell(st: AppState) {
    // 每个路由一份滚动状态；路由切换后各自保留，回退时位置不丢。
    val scrollRegistry = remember { mutableMapOf<Route, ScrollState>() }
    val scroll = scrollRegistry.getOrPut(st.route) { ScrollState(0) }

    val route = st.route
    // 计时面板打开时返回键先关面板；tab 页有上一页才回退，否则放行系统退出；
    // 任务子页 / 设置 / 引导一律回退（对齐 Nav.kt backTarget / backPrev）。
    val intercept = st.timerOpen ||
        route is Route.TaskList || route is Route.Settings || route is Route.Onboarding ||
        st.prevRoute != null
    BackHandler(enabled = intercept) {
        if (st.timerOpen) st.closeTimer() else st.pop()
    }

    Box(Modifier.fillMaxSize()) {
        ScreenHost(st, scroll)
        // 引导与设置不显示底栏与计时胶囊（原型 nav.display=none 且胶囊 hidden）。
        if (route !is Route.Onboarding && route !is Route.Settings) {
            BottomCluster(st, scroll)
        }
        if (st.timerOpen) TimerSheet(st)
    }
}

/** 按路由分发屏幕，并挂 tab / push 入场转场。 */
@Composable
private fun ScreenHost(st: AppState, scroll: ScrollState) {
    val route = st.route
    val push = st.prevRoute != null
    val duration = if (push) Motion.morphMs else Motion.tabInMs
    val easing = if (push) Motion.morph else Motion.tabIn

    // key(route)：路由一变即重建该组 remember 状态，animate*AsState 从 initialValue 重新起播；
    // 否则动画状态被同一 slot 记住，target 恒为终值，切换路由不会重播入场。
    key(route) {
        val alpha by animateFloatAsState(
            targetValue = 1f,
            animationSpec = TweenSpec(durationMillis = duration, easing = easing),
            initialValue = if (push) 0.6f else 0.35f,
        )
        val shift by animateDpAsState(
            targetValue = 0.dp,
            animationSpec = TweenSpec(durationMillis = duration, easing = easing),
            initialValue = if (push) 28.dp else 8.dp,
        )

        val screenMod = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .graphicsLayer(alpha = alpha, translationY = shift)

        when (route) {
            Route.Onboarding -> OnboardingScreen(st, screenMod)
            Route.Dashboard -> DashboardScreen(st, screenMod)
            Route.Tasks -> TasksOverviewScreen(st, screenMod)
            Route.Activity -> ActivityScreen(st, screenMod)
            is Route.TaskList -> TaskListScreen(st, route.kind, screenMod)
            Route.Settings -> SettingsScreen(st, screenMod)
            // §8.2：任务详情本轮不渲染，不注册任何跳转；此处仅保留分支说明。
            is Route.Detail -> Unit
        }
    }
}

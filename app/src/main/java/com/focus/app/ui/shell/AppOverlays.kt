package com.focus.app.ui.shell

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.focus.app.R
import com.focus.app.core.ActSheet
import com.focus.app.core.AppState
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.ui.common.FocusFab
import com.focus.app.ui.common.HintBar
import com.focus.app.ui.screens.AddActivityPopups
import com.focus.app.ui.screens.ActivityAddSheet
import com.focus.app.ui.screens.ActivityMoreMenu
import com.focus.app.ui.screens.ActivityShareSheet
import com.focus.app.ui.screens.DetailPopups
import com.focus.app.ui.screens.SettingsPopups
import com.focus.app.ui.screens.TaskListPopups

/**
 * 浮层容器（自 [AppShell.kt] 拆出，行为不变）：所有不随内容滚动的控件集中在此，
 * 顶栏钮 / 吸顶栏见 [TopBars.kt]，底栏簇见 [BottomCluster.kt]。
 */

/** 浮层层：所有不随内容滚动的控件集中在此，本轮仍是纯色 / 白底（Glass.kt 编译桩）。 */
@Composable
internal fun GlassOverlayLayer(
    st: AppState,
    scroll: ScrollState,
    captureMode: Boolean,
    hideCluster: Boolean,
    bridge: UiBridge,
    onActivityHeaderHeight: (androidx.compose.ui.unit.Dp) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        // 系统状态栏由 MainActivity 的 enableEdgeToEdge 保留可见；浮层顶部控件各自用 statusBarsPadding() 避让。

        // 活动页固定 Header 浮层（R23 #5）：顶栏 / 大标题 / 日期条 / 渐变羽化；外壳兄弟子树
        // 直接采样外壳录制层，屏内不再自建录制层。仅 Activity 路由显示。
        if (st.route is Route.Activity) {
            com.focus.app.ui.screens.ActivityHeaderBand(st, bridge, onHeight = onActivityHeaderHeight)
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
            Route.Activity -> ActivityMoreMenu(bridge)
            Route.ActivityAdd -> AddActivityPopups(st, { st.pop() }, bridge)
            Route.Settings -> SettingsPopups(st, bridge)
            else -> Unit
        }

        // 未接入入口的可见提示行（最上层）。
        HintBar(st)
    }
}

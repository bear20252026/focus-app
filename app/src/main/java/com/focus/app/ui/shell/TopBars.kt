package com.focus.app.ui.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import com.focus.app.R
import com.focus.app.core.SortMode
import com.focus.app.domain.model.TaskKind
import com.focus.app.ui.feature.tasks.TasksAction
import com.focus.app.ui.theme.LsRole
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.theme.Type
import com.focus.app.ui.components.CircleBtn
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassState
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.a11y
import com.focus.app.ui.feature.activity.SaveCheckBtn
import com.focus.app.ui.feature.tasks.stickyBarConfig

/**
 * 顶栏浮层（自 [AppShell.kt] 拆出，行为不变）：
 * - [TopActionsOverlay]：各屏顶栏操作圆钮，提升到浮层享有真实玻璃采样；
 * - [StickyTopBar]：滚动超过阈值后浮现的紧凑吸顶栏。
 */

/**
 * 顶栏操作钮浮层（R18）：Dashboard / TaskList / TaskDetail / Settings / YearOverview 的顶栏圆钮
 * 原先留在 `ScreenContentLayer`（layerBackdrop 采样层内部），无法采样自身 → 退化为白罩。
 * 统一提升到本浮层（GlassOverlayLayer，LocalBackdrop 可用）后享有真实玻璃折射；
 * 各屏内容列顶部已留出 `focusTokens.btnSize + 12dp` 对应内边距，内容从圆钮下方穿过。
 * Dashboard / TaskList 在滚动进入吸顶态后由 [StickyTopBar] 接管，二者按同一阈值互斥。
 */
@Composable
internal fun TopActionsOverlay(
    route: FocusRoute,
    scroll: ScrollState,
    onPush: (FocusRoute) -> Unit,
    onPop: () -> Unit,
    dashEditing: Boolean,
    onToggleDashEditing: () -> Unit,
    addDirty: Boolean,
    discardAsked: Boolean,
    onRequestDiscardAsk: () -> Unit,
    onAddSave: () -> Unit,
    onTasksAction: (TasksAction) -> Unit,
    sortModeFor: (TaskKind) -> SortMode,
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { Motion.mergeThreshold.toPx() }
    // R25：滚过阈值只在布尔翻转那一刻重组（原先每帧滚动都整块重组 → 掉帧发涩）。
    val compact: Boolean by remember(scroll) {
        derivedStateOf { stickyVisible(scroll.value, thresholdPx.toInt()) }
    }
    // R30：与 StickyTopBar 在同一阈值平滑 crossfade——浮层随 compact 淡出、吸顶栏淡入，
    // 不再硬切留空隙 / 闪烁；过渡期间两侧都保持挂载。
    val overlayAlpha by animateFloatAsState(
        targetValue = if (compact) 0f else 1f,
        animationSpec = spring(),
        label = "topOverlayAlpha",
    )
    val rowMod = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(start = focusTokens.screenPadH, end = focusTokens.screenPadH, top = focusTokens.topActionInset)
        .graphicsLayer { alpha = overlayAlpha }
        .semantics { testTag = "top_actions" }
    when (route) {
        FocusRoute.Dashboard -> if (overlayAlpha > 0.01f) {
            Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = { onPush(FocusRoute.Settings) },
                    mod = Modifier.a11y(R.string.dash_desc_settings).semantics { testTag = "top_user" },
                ) { Ico.User(size = 24.dp, tint = focusTokens.ink) }
                // R27 设计稿：右上四格图标同样放在白色圆形按钮里（不是圆角方形），图标放大到 24dp。
                CircleBtn(
                    onClick = onToggleDashEditing,
                    mod = Modifier.a11y(if (dashEditing) R.string.dash_edit_done else R.string.dash_desc_edit)
                        .semantics { testTag = "top_edit" },
                ) { if (dashEditing) Ico.X(size = 24.dp, tint = focusTokens.ink) else Ico.Grid(size = 24.dp, tint = focusTokens.ink) }
            }
        }
        is FocusRoute.TaskList -> if (overlayAlpha > 0.01f) {
            val cfg = stickyBarConfig(route.kind)
            Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = onPop,
                    mod = Modifier.a11y(R.string.tasks_back_desc).semantics { testTag = "top_back" },
                ) { Ico.Prev() }
                when {
                    cfg.trash -> CircleBtn(
                        onClick = { onTasksAction(TasksAction.OpenClearTrashConfirm) },
                        mod = Modifier.a11y(R.string.tasks_trash_desc).semantics { testTag = "top_trash" },
                    ) { Ico.Trash() }
                    cfg.sortable -> CircleBtn(
                        onClick = { onTasksAction(TasksAction.OpenSortMenu(route.kind, sortModeFor(route.kind))) },
                        mod = Modifier.a11y(R.string.tasks_sort_desc).semantics { testTag = "top_sort" },
                    ) { Ico.Sort() }
                    else -> Spacer(Modifier.size(48.dp))
                }
            }
        }
        is FocusRoute.TaskDetail -> if (!route.isNew) {
            Row(rowMod, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = onPop,
                    mod = Modifier.a11y(R.string.tasks_back_desc).semantics { testTag = "top_back" },
                ) { Ico.Prev(tint = focusTokens.ink) }
            }
        }
        FocusRoute.Settings -> Unit // R27：关闭 × 已收进设置 Sheet 自身头部。
        FocusRoute.Appearance, FocusRoute.Accent -> Unit // 外观/强调色页自带返回圆钮与标题。
        FocusRoute.YearOverview -> Row(rowMod.padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(
                onClick = onPop,
                mod = Modifier.a11y(R.string.common_close).semantics { testTag = "top_close" },
                size = 48.dp,
            ) { Ico.X(tint = focusTokens.ink) }
        }
        // 任务总览：设置钮随 R18 模式提升到浮层（吸顶态由 StickyTopBar 接管，二者按同一阈值互斥）。
        // R27：设置入口（小人头像）在仪表板 / 任务 / 活动三个主 NavTab 统一左上角白圆钮、同坐标同尺寸。
        FocusRoute.Tasks -> if (overlayAlpha > 0.01f) {
            Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = { onPush(FocusRoute.Settings) },
                    mod = Modifier.a11y(R.string.tasks_settings_desc).semantics { testTag = "top_user" },
                ) { Ico.User(size = 24.dp, tint = focusTokens.ink) }
                Spacer(Modifier.size(48.dp))
            }
        }
        // 添加活动：关闭钮 / 标题 / 保存钮提升到浮层（R21-C），采样外壳录制层，不再需要屏内录制层。
        // R25：添加/编辑活动页「有未保存更改」态（addDirty）与默认顶栏严格互斥——
        // 脏态改由 AddActivityPopups 的白色圆角条（灰底红字「放弃更改」药丸 + 蓝圆 ✓）独自承担，
        // 这里不再渲染标题「添加」/ × / 第二个 ✓，避免两套顶栏叠在一起互相遮盖。
        // R30：单一 topActionInset，不再叠加 screenPadTop 造成 ~90dp 双重顶间隙。
        FocusRoute.ActivityAdd -> if (addDirty || discardAsked) Unit else Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = focusTokens.screenPadH, end = focusTokens.screenPadH, top = focusTokens.topActionInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleBtn(
                onClick = { if (addDirty) onRequestDiscardAsk() else onPop() },
                desc = stringResource(R.string.common_close),
            ) { Ico.X(tint = focusTokens.ink) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.act_add_page_title),
                    fontSize = focusTokens.h2,
                    fontWeight = focusTokens.w700,
                    color = focusTokens.ink,
                )
            }
            GlassSurface(
                shape = RoundedCornerShape(999.dp),
                role = GlassRole.SmallButton,
                base = LocalPalette.current.accent,
                state = GlassState.Selected,
            ) {
                SaveCheckBtn(onClick = onAddSave)
            }
        }
        else -> Unit
    }
}

/**
 * 吸顶顶栏（浮层落地版）。
 *
 * 滚动量超过 [Motion.mergeThreshold]（56dp，与底栏合并态同源阈值）后，紧凑顶栏浮现：
 * 居中标题 + 左右两侧圆钮 / 胶囊；未超阈值时大标题仍留在内容列里滚动，顶栏不占位、不拦截。
 * 背板为全宽 edge-to-edge 渐进羽化：Bar 档真玻璃模糊层 + 垂直渐变 bg 0.85 → 0.0，
 * 滚动内容在状态栏与浮动胶囊下方优雅溶解（R30 替换原 88dp 圆角底半透明板）。
 *
 * 仅挂载到可滚动的主列表 / 总览屏：仪表板 / 任务总览与任务子页；活动页自带永久固定的
 * Header（大标题 + 日期条不折叠成居中标题），不挂吸顶栏；详情 / 设置 / 添加活动 / 搜索 /
 * 年度概览 / 引导为全屏页，原型不挂吸顶栏，保持内容列原样。
 */
@Composable
internal fun StickyTopBar(
    route: FocusRoute,
    scroll: ScrollState,
    onPush: (FocusRoute) -> Unit,
    onPop: () -> Unit,
    dashEditing: Boolean,
    onToggleDashEditing: () -> Unit,
    onTasksAction: (TasksAction) -> Unit,
    sortModeFor: (TaskKind) -> SortMode,
) {
    val eligible = when (route) {
        FocusRoute.Dashboard, FocusRoute.Tasks, is FocusRoute.TaskList -> true
        else -> false
    }
    if (!eligible) return

    val density = LocalDensity.current
    val thresholdPx = with(density) { Motion.mergeThreshold.toPx() }
    // R25：滚过阈值只在布尔翻转那一刻重组（原先每帧滚动都整块重组 → 掉帧发涩）。
    val compact: Boolean by remember(scroll) {
        derivedStateOf { stickyVisible(scroll.value, thresholdPx.toInt()) }
    }

    // 过渡：spring（已吸收的动效建议），透明度 + 上移 12dp 滑入，对齐原型 translateY(-12px)。
    val alpha by animateFloatAsState(
        targetValue = if (compact) 1f else 0f,
        animationSpec = spring(),
        label = "stickyBarAlpha",
    )
    if (alpha <= 0.01f) return
    val slidePx = with(density) { 12.dp.toPx() * (1f - alpha) }

    val title = when (route) {
        FocusRoute.Dashboard -> stringResource(R.string.dash_title)
        FocusRoute.Tasks -> stringResource(R.string.tasks_title)
        is FocusRoute.TaskList -> stringResource(stickyBarConfig(route.kind).title)
        else -> ""
    }

    // 背板：全宽 edge-to-edge 渐进羽化——Bar 档真玻璃模糊层 + 垂直渐变（bg 0.85 → 0.0），
    // 滚动内容在状态栏与浮动胶囊下方优雅溶解；不再用 88dp 圆角底半透明板溢出 46dp 盒。
    val featherDp = 46.dp + 44.dp

    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(46.dp)
            .semantics { testTag = "top_actions" }
            .graphicsLayer {
                this.alpha = alpha
                translationY = slidePx
            },
    ) {
        // 背板层（最底）：真玻璃模糊铺满顶栏后方，向下延伸 44dp 羽化范围。
        GlassSurface(
            mod = Modifier
                .fillMaxWidth()
                .height(featherDp)
                .align(Alignment.TopStart),
            shape = RoundedCornerShape(0.dp),
            role = GlassRole.Bar,
            base = focusTokens.bg.copy(alpha = 0.25f),
        ) {}
        // 渐变羽化层：自上而下 0.85 → 0.0，压住上滑内容、向边缘透明溶解。
        Box(
            Modifier
                .fillMaxWidth()
                .height(featherDp)
                .align(Alignment.TopStart)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(focusTokens.bg.copy(alpha = 0.85f), focusTokens.bg.copy(alpha = 0f)),
                    ),
                ),
        )

        // 左侧圆钮
        Box(Modifier.align(Alignment.CenterStart).padding(start = focusTokens.screenPadH)) {
            when (route) {
                FocusRoute.Dashboard -> CircleBtn(
                    onClick = { onPush(FocusRoute.Settings) },
                    mod = Modifier.a11y(R.string.dash_desc_settings).semantics { testTag = "top_user" },
                ) { Ico.User(size = 24.dp, tint = focusTokens.ink) }
                FocusRoute.Tasks -> CircleBtn(
                    onClick = { onPush(FocusRoute.Settings) },
                    mod = Modifier.a11y(R.string.tasks_settings_desc).semantics { testTag = "top_user" },
                ) { Ico.User(size = 24.dp, tint = focusTokens.ink) }
                is FocusRoute.TaskList -> CircleBtn(
                    onClick = onPop,
                    mod = Modifier.a11y(R.string.tasks_back_desc).semantics { testTag = "top_back" },
                ) { Ico.Prev(tint = focusTokens.ink) }
                else -> Spacer(Modifier.size(48.dp))
            }
        }

        // 居中紧凑标题（20sp w700，对齐 dHeadTitle / 原型 .hdr h1 收缩态）
        Text(
            title,
            Modifier.align(Alignment.Center),
            fontSize = focusTokens.dHeadTitle,
            fontWeight = focusTokens.w700,
            letterSpacing = Type.spacing(LsRole.CardTitle),
            color = focusTokens.ink,
            maxLines = 1,
        )

        // 右侧圆钮 / 胶囊
        Box(Modifier.align(Alignment.CenterEnd).padding(end = focusTokens.screenPadH)) {
            when (route) {
                // Dashboard 编辑入口在吸顶态仍可访问（切换页内编辑态），与浮层同一动作。
                FocusRoute.Dashboard -> {
                    CircleBtn(
                        onClick = onToggleDashEditing,
                        mod = Modifier.a11y(if (dashEditing) R.string.dash_edit_done else R.string.dash_desc_edit)
                            .semantics { testTag = "top_edit" },
                    ) { if (dashEditing) Ico.X(size = 24.dp, tint = focusTokens.ink) else Ico.Grid(size = 24.dp, tint = focusTokens.ink) }
                }
                FocusRoute.Tasks -> Spacer(Modifier.size(48.dp))
                is FocusRoute.TaskList -> {
                    val cfg = stickyBarConfig(route.kind)
                    when {
                        cfg.trash -> CircleBtn(
                            onClick = { onTasksAction(TasksAction.OpenClearTrashConfirm) },
                            mod = Modifier.a11y(R.string.tasks_trash_desc).semantics { testTag = "top_trash" },
                        ) { Ico.Trash() }
                        cfg.sortable -> CircleBtn(
                            onClick = { onTasksAction(TasksAction.OpenSortMenu(route.kind, sortModeFor(route.kind))) },
                            mod = Modifier.a11y(R.string.tasks_sort_desc).semantics { testTag = "top_sort" },
                        ) { Ico.Sort() }
                        else -> Spacer(Modifier.size(48.dp))
                    }
                }
                else -> Spacer(Modifier.size(48.dp))
            }
        }
    }
}

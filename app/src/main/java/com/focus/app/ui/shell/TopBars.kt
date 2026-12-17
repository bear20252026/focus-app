package com.focus.app.ui.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LsRole
import com.focus.app.core.Motion
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.a11y
import com.focus.app.ui.screens.SaveCheckBtn
import com.focus.app.ui.screens.stickyBarConfig

/**
 * 顶栏浮层（自 [AppShell.kt] 拆出，行为不变）：
 * - [TopActionsOverlay]：各屏顶栏操作圆钮，提升到浮层享有真实玻璃采样；
 * - [StickyTopBar]：滚动超过阈值后浮现的紧凑吸顶栏。
 */

/**
 * 顶栏操作钮浮层（R18）：Dashboard / TaskList / TaskDetail / Settings / YearOverview 的顶栏圆钮
 * 原先留在 `ScreenContentLayer`（layerBackdrop 采样层内部），无法采样自身 → 退化为白罩。
 * 统一提升到本浮层（GlassOverlayLayer，LocalBackdrop 可用）后享有真实玻璃折射；
 * 各屏内容列顶部已留出 `Tok.btnSize + 12dp` 对应内边距，内容从圆钮下方穿过。
 * Dashboard / TaskList 在滚动进入吸顶态后由 [StickyTopBar] 接管，二者按同一阈值互斥。
 */
@Composable
internal fun TopActionsOverlay(st: AppState, bridge: UiBridge, scroll: ScrollState) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { Motion.mergeThreshold.toPx() }
    // R25：滚过阈值只在布尔翻转那一刻重组（原先每帧滚动都整块重组 → 掉帧发涩）。
    val compact: Boolean by remember(scroll) {
        derivedStateOf { scroll.value > thresholdPx }
    }
    val route = st.route
    val rowMod = Modifier.fillMaxWidth().statusBarsPadding()
        .padding(start = Tok.screenPadH, end = Tok.screenPadH, top = Tok.topActionInset)
    when (route) {
        Route.Dashboard -> if (!compact) {
            Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.dash_desc_settings),
                ) { Ico.User(size = 24.dp, tint = Tok.ink) }
                val editing = bridge.dashEditing.value
                // R27 设计稿：右上四格图标同样放在白色圆形按钮里（不是圆角方形），图标放大到 24dp。
                CircleBtn(
                    onClick = { bridge.dashEditing.value = !editing },
                    mod = Modifier.a11y(if (editing) R.string.dash_edit_done else R.string.dash_desc_edit),
                ) { if (editing) Ico.X(size = 24.dp, tint = Tok.ink) else Ico.Grid(size = 24.dp, tint = Tok.ink) }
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
        is Route.Detail -> if (!route.isNew) {
            Row(rowMod, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = { st.pop() },
                    mod = Modifier.a11y(R.string.tasks_back_desc),
                ) { Ico.Prev(tint = Tok.ink) }
            }
        }
        Route.Settings -> Row(rowMod, verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(
                onClick = { st.pop() },
                mod = Modifier.a11y(R.string.common_close),
            ) { Ico.X(tint = Tok.ink) }
        }
        Route.YearOverview -> Row(rowMod.padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleBtn(
                onClick = { st.pop() },
                mod = Modifier.a11y(R.string.common_close),
                size = 44.dp,
            ) { Ico.X(tint = Tok.ink) }
        }
        // 任务总览：设置钮随 R18 模式提升到浮层（吸顶态由 StickyTopBar 接管，二者按同一阈值互斥）。
        // R27：设置入口（小人头像）在仪表板 / 任务 / 活动三个主 Tab 统一左上角白圆钮、同坐标同尺寸。
        Route.Tasks -> if (!compact) {
            Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.tasks_settings_desc),
                ) { Ico.User(size = 24.dp, tint = Tok.ink) }
                Spacer(Modifier.size(Tok.btnSize))
            }
        }
        // 添加活动：关闭钮 / 标题 / 保存钮提升到浮层（R21-C），采样外壳录制层，不再需要屏内录制层。
        // R25：添加/编辑活动页「有未保存更改」态（addDirty）与默认顶栏严格互斥——
        // 脏态改由 AddActivityPopups 的白色圆角条（灰底红字「放弃更改」药丸 + 蓝圆 ✓）独自承担，
        // 这里不再渲染标题「添加」/ × / 第二个 ✓，避免两套顶栏叠在一起互相遮盖。
        Route.ActivityAdd -> if (bridge.addDirty.value || bridge.discardAsked.value) Unit else Row(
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
internal fun StickyTopBar(st: AppState, bridge: UiBridge, scroll: ScrollState) {
    val route = st.route
    val eligible = when (route) {
        Route.Dashboard, Route.Tasks, is Route.TaskList -> true
        else -> false
    }
    if (!eligible) return

    val density = LocalDensity.current
    val thresholdPx = with(density) { Motion.mergeThreshold.toPx() }
    // R25：滚过阈值只在布尔翻转那一刻重组（原先每帧滚动都整块重组 → 掉帧发涩）。
    val compact: Boolean by remember(scroll) {
        derivedStateOf { scroll.value > thresholdPx }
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
                ) { Ico.User(size = 24.dp, tint = Tok.ink) }
                Route.Tasks -> CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.tasks_settings_desc),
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
                Route.Tasks -> Spacer(Modifier.size(Tok.btnSize))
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

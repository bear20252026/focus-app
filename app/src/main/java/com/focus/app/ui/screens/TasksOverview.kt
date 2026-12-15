package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LsRole
import com.focus.app.core.Route
import com.focus.app.core.TaskKind
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.ui.common.Chevron
import com.focus.app.ui.common.CircleBtn
import com.focus.app.ui.common.GlassConfig
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.LocalBackdrop
import com.focus.app.ui.common.a11y
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** 统计卡按压：scale .972 + brightness .96（§4 statcard）。 */
private const val StatCardPress = 0.972f

/** 任务总览：顶栏人像钮、2×2 统计卡、已删除入口；FAB 由外壳浮层统一挂载。 */
@Composable
internal fun TasksOverviewScreen(
    st: AppState,
    mod: Modifier = Modifier,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.ScrollState(0),
) {
    // 本屏自建采样源：录制滚动内容，供顶栏兄弟节点真采样；内容子树内不回读本源。
    val screenBackdrop = if (!GlassConfig.backdropDisabled && !GlassConfig.panicDisabled) {
        rememberLayerBackdrop()
    } else {
        null
    }

    Box(mod.fillMaxSize()) {
        // 被录制子树：滚动列表（统计卡 / 已删除入口）。
        Box(if (screenBackdrop != null) Modifier.layerBackdrop(screenBackdrop) else Modifier) {
            Column(
                Modifier
                    .verticalScroll(scroll)
                    .fillMaxWidth()
                    .padding(
                        // 让出悬浮顶栏（12dp 上留白 + 46dp 钮高），标题位置与改版前一致。
                        top = 12.dp + Tok.btnSize,
                        start = 20.dp,
                        end = 20.dp,
                        bottom = Tok.screenPadBottom,
                    ),
            ) {
                Text(
                stringResource(R.string.tasks_title),
                fontSize = Tok.h1,
                lineHeight = 43.2.sp,
                fontWeight = Tok.w900,
                letterSpacing = Type.spacing(LsRole.H1),
                color = Tok.ink,
                // 标题与卡片纵向间距取整：上 8dp、下 20dp（旧稿 7.6 / 19.9 已归一为整数）。
                modifier = Modifier.offset(x = (-3).dp).padding(start = 0.dp, top = 8.dp, bottom = 20.dp),
            )
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                StatCard(
                    count = st.count(TaskKind.TODAY),
                    bg = cardBrush(Tok.cardTodayTop, Tok.cardTodayBottom),
                    icon = { Ico.Star(size = 27.dp, tint = Color.White) },
                    label = stringResource(R.string.tasks_card_today),
                    onClick = { st.push(Route.TaskList(TaskKind.TODAY)) },
                    mod = Modifier.weight(1f),
                )
                StatCard(
                    count = st.count(TaskKind.DUE),
                    bg = cardBrush(Tok.cardDueTop, Tok.cardDueBottom),
                    icon = { Ico.CalDots(size = 27.dp, tint = Color.White) },
                    label = stringResource(R.string.tasks_card_due),
                    onClick = { st.push(Route.TaskList(TaskKind.DUE)) },
                    mod = Modifier.weight(1f),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                StatCard(
                    count = st.count(TaskKind.ALL),
                    bg = cardBrush(Tok.cardAllTop, Tok.cardAllBottom),
                    // 四卡图标统一 27dp（26–28 区间），锚点左上；与底部标签垂直间距 ≥ 4dp，不压字。
                    icon = { Ico.Tray(size = 27.dp, tint = Color.White) },
                    label = stringResource(R.string.tasks_card_all),
                    onClick = { st.push(Route.TaskList(TaskKind.ALL)) },
                    mod = Modifier.weight(1f),
                )
                StatCard(
                    count = st.count(TaskKind.DONE),
                    bg = cardBrush(Tok.cardDoneTop, Tok.cardDoneBottom),
                    icon = { Ico.CheckCircle(size = 27.dp) },
                    label = stringResource(R.string.tasks_card_done),
                    onClick = { st.push(Route.TaskList(TaskKind.DONE)) },
                    mod = Modifier.weight(1f),
                )
            }
                DeletedRow(
                    onClick = { st.push(Route.TaskList(TaskKind.DELETED)) },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 49.dp),
                )
            }
        }

        // 顶栏兄弟：设置钮，仅在这一支消费本屏采样源。
        CompositionLocalProvider(LocalBackdrop provides screenBackdrop) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, end = 20.dp), Arrangement.End) {
                CircleBtn(
                    onClick = { st.push(Route.Settings) },
                    mod = Modifier.a11y(R.string.tasks_settings_desc),
                ) { Ico.User() }
            }
        }
    }
}

/** 已删除入口：整行白色圆角卡（高 52dp，圆角 24）。 */
@Composable
private fun DeletedRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Tok.card)
            .a11y(R.string.tasks_trash_desc)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
            // 右侧为 FAB（62dp 直径、右缘留 16dp）让位：箭头右缘需落在 FAB 左缘之外，
            // 端内边距取 62 + 16 + 2 = 80dp（2dp 呼吸缝），箭头完整露出，不去箭头。
            .padding(start = 16.dp, end = 80.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Ico.TrashFill(size = 26.dp)
        Text(
            stringResource(R.string.tasks_deleted),
            Modifier.weight(1f),
            fontSize = 15.sp,
            fontWeight = Tok.w600,
            color = Tok.ink,
        )
        Chevron()
    }
}

/**
 * 彩色统计卡：171×98、圆角 26、无边框；三段锚点布局——
 * 图标左上（左 19 / 上 18.6）、数字右上（右 14 / 上 19.7，26sp w700 纯白）、
 * 标签左下（左 19 / 底 15，17sp w500 纯白 95%）。
 */
/** 135° 极轻渐变：左上→右下，色停 0f/1f，无中间色（§3c）。 */
private fun cardBrush(top: Color, bottom: Color): Brush = Brush.linearGradient(
    colors = listOf(top, bottom),
    start = Offset(0f, 0f),
    end = Offset.Infinite,
)

@Composable
private fun StatCard(
    count: Int,
    bg: Brush,
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    mod: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        mod.height(98.dp)
            .graphicsLayer {
                val s = if (pressed) StatCardPress else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(26.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 13.dp),
    ) {
        Box(Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 6.dp)) {
            icon()
        }
        Text(
            count.toString(),
            Modifier.align(Alignment.TopEnd).padding(end = 16.dp, top = 8.dp),
            fontSize = 30.sp,
            fontWeight = FontWeight(700),
            letterSpacing = Type.spacing(LsRole.StatNum),
            color = Color.White,
        )
        Text(
            label,
            Modifier.align(Alignment.BottomStart).padding(start = 2.dp, bottom = 16.dp),
            fontSize = 17.sp,
            fontWeight = Tok.w500,
            color = Color.White.copy(alpha = 0.95f),
        )
    }
}

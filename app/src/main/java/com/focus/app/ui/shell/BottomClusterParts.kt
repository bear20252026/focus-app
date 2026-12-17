package com.focus.app.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.Lang
import com.focus.app.core.LsRole
import com.focus.app.core.LocalPalette
import com.focus.app.core.Motion
import com.focus.app.core.Route
import com.focus.app.core.Tab
import com.focus.app.core.Tok
import com.focus.app.core.Type
import com.focus.app.core.LocaleHelper
import com.focus.app.core.tab
import com.focus.app.ui.common.GlassRole
import com.focus.app.ui.common.GlassState
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.Ico
import com.focus.app.ui.common.rememberHaptics
import com.focus.app.ui.common.tnumStyle

/** 底栏未选中态灰（§3b 实测 #6B7280；Tok 灰阶未覆盖此明度，待 Tok 补对应令牌后回收）。 */
private val NavInactiveTint = Color(0xFF6B7280)

/** 胶囊时间文字（最小叶子）：只有这里读取 st.timerLeftSec；整秒跳动仅重组本节点。 */
@Composable
internal fun CapsuleClockText(st: AppState, compact: Boolean = false) {
    Text(
        text = LocaleHelper.clock(st.timerLeftSec),
        style = tnumStyle,
        // R25 收起态时间文字缩小一档（24sp → 18sp），整体更轻。
        fontSize = if (compact) 18.sp else Tok.capsuleTime,
        fontWeight = Tok.w700,
        letterSpacing = Type.spacing(LsRole.Clock),
        color = Tok.ink,
        maxLines = 1,
        softWrap = false,
    )
}

/** 胶囊任务名 / Focus 标签（仅此处读 timerMode / timerTaskId）。 */
@Composable
internal fun CapsuleTitle(st: AppState) {
    if (st.timerMode == "focus") {
        val title = st.taskById(st.timerTaskId)?.title.orEmpty()
        Text(
            text = if (title.isBlank()) stringResource(R.string.timer_focus) else title,
            fontSize = Tok.navItemLabel,
            color = Tok.sub,
            maxLines = 1,
        )
    }
}

/** 胶囊播放/暂停图标（最小叶子）：只读 timerRunning。 */
@Composable
internal fun CapsulePlayIcon(st: AppState) {
    if (st.timerRunning) Ico.Pause(tint = Tok.ink) else Ico.Play(tint = Tok.ink)
}

/** 胶囊左侧进度圆环 + 白圆（最小叶子）：只在此读取 timerLeftSec / timerMode。 */
@Composable
internal fun CapsuleRing(st: AppState, iconSize: Dp, innerSize: Dp, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val total = st.timerTotalSec.coerceAtLeast(1)
    val progress = minOf(1f, (total - st.timerLeftSec).toFloat() / total)
    val isFocus = st.timerMode == "focus"
    Box(modifier.size(iconSize), contentAlignment = Alignment.Center) {
        // R25 收起态圆环更小（40dp），描边随尺寸减细（6→4dp），不糊边。
        val strokeDp = if (iconSize < 44.dp) 4.dp else 6.dp
        Canvas(Modifier.size(iconSize)) {
            val stroke = strokeDp.toPx()
            val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
            val topLeft = Offset(
                (size.width - arcSize.width) / 2f,
                (size.height - arcSize.height) / 2f,
            )
            drawArc(
                color = palette.accentRing,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            if (progress > 0f) {
                drawArc(
                    color = palette.accent,
                    startAngle = -90f,
                    sweepAngle = progress * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Box(
            Modifier.size(innerSize).clip(CircleShape)
                .clickable { st.toggleMode() },
            contentAlignment = Alignment.Center,
        ) {
            GlassSurface(
                shape = RoundedCornerShape(999.dp),
                role = GlassRole.SmallButton,
                base = Color.Transparent,
            ) {
                if (isFocus) Ico.Lamp(tint = Tok.ink) else Ico.Coffee(tint = Tok.ink)
            }
        }
    }
}

/** 62 圆搜索钮：中档玻璃 + 同胶囊大阴影，按压 0.96。 */
@Composable
internal fun NavCircleBtn(
    onClick: () -> Unit,
    size: Dp,
    shadow: Color,
    border: Color,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = Animatable(1f)
    LaunchedEffect(pressed) {
        scale.animateTo(if (pressed) Motion.pressScale else 1f, tween(Motion.pressMs))
    }
    Box(
        Modifier.size(size).scale(scale.value)
            .shadow(8.dp, CircleShape, ambientColor = shadow, spotColor = shadow)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (size < 50.dp) {
            // R25 收起态小圆钮（42dp）：实底白圆 + 发丝描边（不再走玻璃采样），彻底消除毛玻璃
            // 拖影 / 发虚糊边；圆角 clip 到自身 CircleShape，边缘干净。
            Box(Modifier.fillMaxSize().clip(CircleShape).background(Tok.card)
                .border(1.dp, border, CircleShape), contentAlignment = Alignment.Center) { content() }
        } else {
            // 搜索圆钮（62dp 小圆钮档）：SmallButton 档玻璃 + 白底。
            // R27：乳白玻璃（白色 95% 底 + SmallButton 档 1dp 高光边），与导航 pill 同一材质语言。
            GlassSurface(
                shape = RoundedCornerShape(999.dp),
                role = GlassRole.SmallButton,
                base = Color(com.focus.app.ui.common.TabJelly.MILK_BASE_ARGB),
                state = if (pressed) GlassState.Pressed else GlassState.Idle,
            ) { content() }
        }
    }
}

/** 合并态单圆钮：只画当前 tab 图标，不画标签、不画其余 tab。 */
@Composable
internal fun CompactNavButton(st: AppState, selectedIdx: Int) {
    val activeTab = Tab.values().getOrElse(selectedIdx) { Tab.DASHBOARD }
    val palette = LocalPalette.current
    val iconTint = palette.accent
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (activeTab) {
            Tab.DASHBOARD -> Ico.Home(tint = iconTint)
            Tab.TASKS -> Ico.Tasks(tint = iconTint)
            Tab.ACTIVITY -> Ico.Bars(tint = iconTint)
        }
    }
}

/** 展开态单个底部 tab：图标 + 标签；选中图标取 accent，未选中 #6B7280；选中底由 GlassTabIndicator 统一绘制。 */
@Composable
internal fun NavItem(
    st: AppState,
    tab: Tab,
    target: Route,
    labelRes: Int,
) {
    val palette = LocalPalette.current
    val active = st.route.tab() == tab
    val navHaptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = Animatable(1f)
    LaunchedEffect(pressed) {
        // navitem 按压 0.94（原型 .navitem:active）。
        scale.animateTo(if (pressed) 0.94f else 1f, tween(Motion.pressMs))
    }

    // 选中图标取 accent；未选中 #6B7280；选中底由 GlassTabIndicator 统一绘制。
    val iconTint = if (active) palette.accent else NavInactiveTint
    val gap = if (st.lang == Lang.EN) Tok.navItemGapEn else Tok.navItemGap

    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = {
                navHaptics.tick()
                st.setTab(target)
            })
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.padding(bottom = gap)) {
                when (tab) {
                    Tab.DASHBOARD -> Ico.Home(tint = iconTint)
                    Tab.TASKS -> Ico.Tasks(tint = iconTint)
                    Tab.ACTIVITY -> Ico.Bars(tint = iconTint)
                }
            }
            Text(
                text = stringResource(labelRes),
                fontSize = Tok.navItemLabel,
                color = if (active) Tok.ink else NavInactiveTint,
                fontWeight = if (active) Tok.w600 else Tok.w400,
                maxLines = 1,
            )
        }
    }
}

package com.focus.app.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import com.focus.app.R
import com.focus.app.domain.model.Lang
import com.focus.app.domain.timer.PhaseKind
import com.focus.app.ui.feature.timer.TimerUiState
import com.focus.app.ui.feature.timer.TimerAction
import com.focus.app.ui.theme.Motion
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.navigation.NavTab
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.glass.GlassRole
import com.focus.app.ui.glass.GlassSurface
import com.focus.app.ui.glass.GlassTabIndicator
import com.focus.app.ui.components.BubbleOverlay
import com.focus.app.ui.glass.TabJelly
import com.focus.app.ui.components.Ico
import com.focus.app.ui.components.UiMotion
import com.focus.app.ui.components.rememberHaptics
import com.focus.app.ui.components.hair
import com.focus.app.ui.components.a11y
import kotlinx.coroutines.launch

/**
 * 底部导航 + 计时胶囊合并簇（唯一实现处）。叶子子组件见 [BottomClusterParts.kt]。
 *
 * 几何取自 VISUAL_SPEC §3b 实测值（设计稿 1170×2532 = 390×844dp@3x，PIL 逐像素量出）：
 * - 胶囊：左右 22、bottom 92、高 47；左侧 58 圆环 + 内 48 白圆；时间 24sp w700 tabular；
 *   省略号 34×40；播放 44×44。
 * - 导航 pill：左右 22、bottom 21、高 62、展开态 weight(1f) 弹性让位；3 tab 各约 92；选中底 #EEF0F3 / 文字 #111 w600 / 图标 accent。
 * - 搜索圆钮：62×62、right 22、与 pill 间隙 8、同阴影。
 * 滚动超过 [Motion.mergeThreshold] 进入合并态（.compactbar）。
 */

/**
 * 底栏两态互斥决策（纯函数，不依赖 Compose 运行时，供 JVM 单测锁定）：
 * - [compact] = 滚动超过 [Motion.mergeThreshold] 的合并态；
 * - 合并态：单圆钮（当前 tab）+ 计时胶囊 + 搜索钮；
 * - 展开态：导航 pill（三 tab + 选中片）+ 计时胶囊 + 搜索钮。
 * 任一帧导航 pill 与合并圆钮只允许出现一个，不允许两套几何同时绘制。
 */
/** R27 底栏几何锁定（设计稿 390×844：导航 pill 高 62 / 搜索圆钮 62 / 底缘距屏底 ≈26dp）。 */
internal object BottomClusterMetrics {
    const val NAV_HEIGHT_DP = 62f
    const val SEARCH_SIZE_DP = 62f
    const val NAV_BOTTOM_DP = 26f
    const val NAV_BOTTOM_COMPACT_DP = 14f
    const val CAPSULE_BOTTOM_DP = 92f
    /** 展开态计时胶囊高（R30：47 → 55，给 24sp 时钟 + 11sp 副文案留出呼吸空间）。 */
    const val CAPSULE_HEIGHT_DP = 55f
    const val CAPSULE_HEIGHT_COMPACT_DP = 56f
}

internal fun clusterNavPillVisible(compact: Boolean): Boolean = !compact

internal fun clusterCompactButtonVisible(compact: Boolean): Boolean = compact

/** 第 [slot] 个等宽槽位的中心 x（px）：count 等分 containerWidthPx，指示器与 tab 中心锁定同一坐标系。 */
internal fun tabSlotCenter(slot: Int, count: Int, containerWidthPx: Float): Float =
    if (count <= 0 || containerWidthPx <= 0f) 0f
    else (slot.coerceIn(0, count - 1) + 0.5f) * containerWidthPx / count

/** 第 [slot] 个等宽槽位的左缘 x（px）。 */
internal fun tabSlotLeft(slot: Int, count: Int, containerWidthPx: Float): Float =
    if (count <= 0 || containerWidthPx <= 0f) 0f
    else slot.coerceIn(0, count - 1) * containerWidthPx / count

/**
 * 底栏选中片过渡快照（纯函数，不依赖 Compose 运行时，供 JVM 单测锁定）：
 * - [from] 为过渡起点槽位，[selected] 为目标槽位；动画进行中二者不等（[sliding]）；
 * - morph 落位后起点对齐到目标，二者相等（静止态）。
 */
internal data class TabSlideState(val from: Int, val selected: Int) {
    val sliding: Boolean get() = from != selected
}

/** 选中槽位变化时的过渡起点：保持旧槽位作为 from，不在动画开始前对齐到新槽位。 */
internal fun tabSlideOnChange(prev: Int, next: Int): TabSlideState =
    if (next == prev) TabSlideState(prev, prev) else TabSlideState(prev, next)

/** morph 落位完成后调用：把起点槽位对齐到目标槽位，进入静止态。 */
internal fun tabSlideAfterMorph(state: TabSlideState): TabSlideState =
    state.copy(from = state.selected)

/** 选中片水平位移（px）：from→selected 按 eased 进度插值；from == selected 时位移为 0。 */
internal fun tabSlideOffset(from: Int, selected: Int, slotWidthPx: Float, eased: Float): Float =
    (selected - from) * slotWidthPx * eased.coerceIn(0f, 1f)

/**
 * 胶囊 / 底栏距屏底：取设计间距与「手势栏 inset + 安全间隙」的较大值，
 * 三键导航机上不压系统栏，手势栏机上不额外抬高 2–8dp。
 */
internal fun chromeBottomEff(baseDp: Float, navBarInsetDp: Float, gapDp: Float): Float =
    maxOf(baseDp, navBarInsetDp + gapDp)

/** 吸顶态判定：滚动越过 threshold（px）即进入紧凑顶栏；与顶栏浮层按同一阈值互斥。 */
internal fun stickyVisible(scrollPx: Int, thresholdPx: Int): Boolean = scrollPx > thresholdPx

/**
 * 收起 / 展开滞回决策（纯函数，不依赖 Compose 运行时，供 JVM 单测锁定）。
 *
 * - 展开态 → 收起：滚动越过 [threshold] 才翻转；
 * - 收起态 → 展开：滚动必须落到 [threshold] - [hysteresis] 以下才翻转；
 *   阈值带内保持当前态，临界点不再来回抖动。两态仍严格互斥。
 *
 * @param scroll 当前滚动偏移（px）
 * @param threshold 进入收起的阈值（px）
 * @param hysteresis 滞回带宽（px）；退回展开阈值为 threshold - hysteresis
 * @param wasCompact 当前帧之前是否处于收起态
 */
internal fun clusterStateFor(scroll: Int, threshold: Int, hysteresis: Int, wasCompact: Boolean): Boolean =
    if (wasCompact) scroll > threshold - hysteresis else scroll > threshold

@Composable
internal fun BottomCluster(
    selectedTab: NavTab,
    lang: Lang,
    timerState: TimerUiState,
    onTimerAction: (TimerAction) -> Unit,
    taskTitleFor: (String) -> String?,
    onSelectTab: (FocusRoute) -> Unit,
    onOpenSearch: () -> Unit,
    scroll: ScrollState,
) {
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    // 滞回阈值锁：进入收起越过 threshold；退回展开需落到 threshold - hysteresis 以下，
    // 阈值带内保持当前态，消除临界点来回抖动。状态跨帧记忆，纯函数决策可单测。
    val thresholdPx = with(density) { Motion.mergeThreshold.toPx() }
    val thresholdInt = thresholdPx.toInt()
    val hysteresisPx = (thresholdPx / 3f).toInt()
    // R25：只在「展开 ↔ 收起」翻转时通知重组（原先在组合期每帧写 compact 并在滚动时
    // 整簇重组 → 滑动发涩/掉帧）；remember 绑定当前 ScrollState 实例：换屏（含切 tab 新开）
    // 时滞回从展开态重算，不继承上一屏的 compact 残留。
    val compact: Boolean by remember(scroll) {
        var last = false
        derivedStateOf { clusterStateFor(scroll.value, thresholdInt, hysteresisPx, last).also { last = it } }
    }

    // 计时快照：整段会话进行中 / 暂停中才展开胶囊；空闲态不再在底栏上方堆叠第二颗悬浮胶囊。
    val snap = timerState.snapshot
    val leftSec = snap.leftSec
    val totalSec = snap.totalSec
    val running = snap.running
    val linkedTaskId = snap.linkedTaskId
    val isFocus = snap.phaseKind == PhaseKind.FOCUS
    val sessionActive = running || leftSec < totalSec || linkedTaskId != null

    // 液态选中片：morph 0=旧 tab → 1=落新 tab，spring(damping 0.76 / stiffness 350) 平滑滑入，
    // 位置插值 + 中段拉伸 + 落位回弹，禁止淡入淡出跨位。
    val selectedIdx = selectedTab.ordinal
    var fromIdx by remember { mutableStateOf(selectedIdx) }
    val morphAnim = remember { Animatable(1f) }
    // R27 水光脉冲：切换瞬间 1→0（约 360ms 回落）；与 morphAnim 并行、共用同一个 LaunchedEffect。
    // 两个 Animatable 都只在 graphicsLayer lambda 里读取 → 动画帧不重组整条底栏。
    // 再次切 NavTab / 离开底栏时 LaunchedEffect 取消会同时停掉两条动画（结构化并发）。
    val pulseAnim = remember { Animatable(0f) }
    LaunchedEffect(selectedIdx) {
        if (selectedIdx != fromIdx) {
            // §5.2：动画期间 fromIdx 保持旧槽位（from），选中片才从旧位滑到新位；
            // 仅在 morphAnim.animateTo(1f) 落位完成之后，再把起点槽位对齐到选中槽位。
            // 脉冲与位移动画并行（结构化并发）。
            morphAnim.snapTo(0f)
            pulseAnim.snapTo(1f)
            launch {
                pulseAnim.animateTo(0f, tween(TabJelly.PULSE_MS, easing = LinearEasing))
            }
            morphAnim.animateTo(
                1f,
                spring(
                    dampingRatio = UiMotion.tabDampingRatio,
                    stiffness = UiMotion.tabStiffness,
                ),
            )
            fromIdx = selectedIdx
        }
    }

    // 展开 ↔ 合并态几何：弹簧插值（不用默认线性 tween）。
    val compactSpring = androidx.compose.animation.core.spring<Dp>(
        dampingRatio = UiMotion.tabDampingRatio,
        stiffness = UiMotion.tabStiffness,
    )

    // ---- 胶囊几何（展开 / 合并） ----
    // R25 收起态做小做轻（设计稿）：导航行 62→48 高、单圆钮 62→42、搜索钮 62→42；
    // 计时胶囊高 64→56、圆环 52→40、时钟字 24→18sp、左右 gap 收紧（左钮 42 + 8 gap → 72）。
    val navH by animateDpAsState(if (compact) 48.dp else BottomClusterMetrics.NAV_HEIGHT_DP.dp, compactSpring)
    // R27 追加：底栏按设计稿贴近屏底（底缘距屏底 ≈26dp，390×844 设计稿 2445/2532 ≈ 3.4%）。
    // 不再把 navigationBars inset 叠加在 21dp 之上（真机上会额外抬高几十 dp）；改为
    // max(设计间距, inset + 安全间隙)，既落在设计比例位置，又不在三键导航机上压系统栏。
    val navBottom by animateDpAsState(
        if (compact) BottomClusterMetrics.NAV_BOTTOM_COMPACT_DP.dp else BottomClusterMetrics.NAV_BOTTOM_DP.dp,
        compactSpring,
    )
    val smallBtn by animateDpAsState(
        if (compact) 42.dp else BottomClusterMetrics.SEARCH_SIZE_DP.dp, compactSpring,
    )
    val capStart by animateDpAsState(if (compact) 72.dp else 22.dp, compactSpring)
    val capEnd by animateDpAsState(if (compact) 72.dp else 22.dp, compactSpring)
    val capBottom by animateDpAsState(
        if (compact) 12.dp else BottomClusterMetrics.CAPSULE_BOTTOM_DP.dp, compactSpring,
    )
    val capHeight by animateDpAsState(
        if (compact) BottomClusterMetrics.CAPSULE_HEIGHT_COMPACT_DP.dp
        else BottomClusterMetrics.CAPSULE_HEIGHT_DP.dp,
        compactSpring,
    )
    val padH by animateDpAsState(if (compact) 8.dp else 14.dp, compactSpring)
    val padV by animateDpAsState(if (compact) 3.dp else 7.dp, compactSpring)
    val iconSize by animateDpAsState(if (compact) 40.dp else focusTokens.capRing, compactSpring)
    val innerSize by animateDpAsState(if (compact) 34.dp else focusTokens.capInner, compactSpring)
    val playSize by animateDpAsState(if (compact) 34.dp else 44.dp, compactSpring)

    val barsBottom = WindowInsets.navigationBars.getBottom(density)
    val barsBottomDp = with(density) { barsBottom.toDp() }
    val navBottomEff = maxOf(navBottom, barsBottomDp + 4.dp)
    val capBottomEff = maxOf(capBottom, barsBottomDp + 8.dp)

    val clusterShadow = hair(0.1f)
    val clusterBorder = hair(0.03f)

    // R30：合并态单圆钮点击弹出 tab 切换面板（popover）；状态跨帧记忆，关闭后回到当前 tab。
    var tabMenuOpen by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        // ---- 导航条：bottom 21、左右 22、gap 8、高 62 ----
        // 两态互斥：合并态只画单圆钮，展开态只画导航 pill，不在同一帧叠加两套几何。
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = 22.dp,
                    end = 22.dp,
                    bottom = navBottomEff,
                )
                .height(navH)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (compact) {
                // 合并态（R25 做小做轻）：当前 tab 单圆钮 42dp，实底白圆 + 发丝描边（不走玻璃采样，
                // 消除圆钮被裁 / 毛玻璃拖影糊边）+ 弹性空隙把搜索钮推到右缘。
                val activeTab = NavTab.values().getOrElse(selectedIdx) { NavTab.DASHBOARD }
                val activeLabel = when (activeTab) {
                    NavTab.DASHBOARD -> R.string.nav_dashboard
                    NavTab.TASKS -> R.string.nav_tasks
                    NavTab.ACTIVITY -> R.string.nav_activity
                }
                Box(
                    Modifier.size(smallBtn),
                ) {
                    CompactNavButton(
                        activeTab = activeTab,
                        labelRes = activeLabel,
                        testTag = "compact_nav",
                        onClick = { haptics.click(); tabMenuOpen = true },
                    )
                }
                Spacer(Modifier.weight(1f))
            } else {
                // 展开态：导航 pill 外壳 + 液态选中片 + 三个 tab。
                Box(
                    Modifier
                        .weight(1f)
                        .shadow(8.dp, RoundedCornerShape(50), ambientColor = clusterShadow, spotColor = clusterShadow)
                        .clip(RoundedCornerShape(50)),
                ) {
                    // 导航 pill 外壳：Bar 档（blur 8 / lens 24）+ 乳白玻璃底（R27）。
                    // R27：乳白玻璃底（白色 95% 不透明度 + 既有 Bar 档模糊 / 透镜 / 1dp 高光边 +
                    // 外层 8dp 柔和投影），立体浮起；采样参数体系不变。
                    GlassSurface(
                        Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(999.dp),
                        role = GlassRole.Bar,
                        base = focusTokens.glassBase,
                    ) {}
                    GlassTabIndicator(
                        count = 3,
                        selected = selectedIdx,
                        morph = { morphAnim.value },
                        from = fromIdx,
                        pulse = { pulseAnim.value },
                        mod = Modifier.fillMaxSize(),
                        running = { morphAnim.isRunning || pulseAnim.isRunning },
                    )
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // R30：每个 tab 槽位 weight(1f) 等分宽度，指示器与 tab 中心在 ZH/EN 下锁定同一坐标系；
                        // 整槽可点（不再只点内部图标/文字）。
                        NavItem(
                            NavTab.DASHBOARD, FocusRoute.Dashboard, R.string.nav_dashboard,
                            testTag = "tab_dashboard",
                            active = selectedTab == NavTab.DASHBOARD,
                            lang = lang,
                            onClick = onSelectTab,
                            mod = Modifier.weight(1f),
                        )
                        NavItem(
                            NavTab.TASKS, FocusRoute.Tasks, R.string.nav_tasks,
                            testTag = "tab_tasks",
                            active = selectedTab == NavTab.TASKS,
                            lang = lang,
                            onClick = onSelectTab,
                            mod = Modifier.weight(1f),
                        )
                        NavItem(
                            NavTab.ACTIVITY, FocusRoute.Activity, R.string.nav_activity,
                            testTag = "tab_activity",
                            active = selectedTab == NavTab.ACTIVITY,
                            lang = lang,
                            onClick = onSelectTab,
                            mod = Modifier.weight(1f),
                        )
                    }
                }
            }
            // 搜索圆钮：62×62，与计时胶囊同一 Capsule 档玻璃配方，同阴影。
            val searchDesc = stringResource(R.string.search_placeholder)
            Box(Modifier.semantics {
                testTag = "fab_search"
                contentDescription = searchDesc
            }) {
                NavCircleBtn(
                    onClick = onOpenSearch,
                    size = smallBtn,
                    shadow = if (compact) hair(0.06f) else clusterShadow,
                    border = clusterBorder,
                    role = GlassRole.Capsule,
                    base = focusTokens.glassBase,
                ) {
                    Ico.Search(tint = focusTokens.ink)
                }
            }
        }

        // ---- 合并态 tab 切换面板：从左下锚点弹性展开，遮罩点按关闭 ----
        BubbleOverlay(
            visible = tabMenuOpen,
            onDismiss = { tabMenuOpen = false },
            anchor = Alignment.BottomStart,
        ) {
            Box(
                Modifier
                    .padding(start = 22.dp, bottom = capBottomEff + smallBtn + 8.dp),
            ) {
                GlassSurface(
                    Modifier.width(220.dp),
                    shape = RoundedCornerShape(24.dp),
                    role = GlassRole.Capsule,
                    base = focusTokens.glassBase,
                ) {
                    Column(Modifier.padding(vertical = 10.dp)) {
                        TabMenuRow(NavTab.DASHBOARD, FocusRoute.Dashboard, R.string.nav_dashboard, "tab_dashboard",
                            active = selectedTab == NavTab.DASHBOARD) {
                            onSelectTab(it); tabMenuOpen = false
                        }
                        TabMenuRow(NavTab.TASKS, FocusRoute.Tasks, R.string.nav_tasks, "tab_tasks",
                            active = selectedTab == NavTab.TASKS) {
                            onSelectTab(it); tabMenuOpen = false
                        }
                        TabMenuRow(NavTab.ACTIVITY, FocusRoute.Activity, R.string.nav_activity, "tab_activity",
                            active = selectedTab == NavTab.ACTIVITY) {
                            onSelectTab(it); tabMenuOpen = false
                        }
                    }
                }
            }
        }

        // ---- 计时胶囊：外层不裁剪，圆环可在胶囊上下溢出；仅会话进行中 / 暂停中展开（§5.2） ----
        if (sessionActive) {
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .semantics { testTag = "timer_capsule" }
                .padding(
                    start = capStart,
                    end = capEnd,
                    bottom = capBottomEff,
                )
                .height(capHeight),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .shadow(8.dp, RoundedCornerShape(50), ambientColor = clusterShadow, spotColor = clusterShadow)
                    .clip(RoundedCornerShape(50)),
            ) {
                GlassSurface(
                    Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(999.dp),
                    role = GlassRole.Capsule,
                    base = Color.Transparent,
                ) {}
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(start = if (compact) 4.dp else 6.dp, end = padH, top = padV, bottom = padV),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                // 左侧留出圆环宽度（圆环叠加在下层 Box）。
                Box(Modifier.width(iconSize))
                // R29 P1-02：胶囊主体（时间/标题区）独立热区，点击打开全屏 TimerSheet；
                // 与左侧圆环内层（toggleMode）、右侧播放钮（toggleTimer）分区不重叠。
                // R30：展开态主体同样可点（与紧凑态一致），补语义标签 + 触觉反馈，视觉尺寸不变。
                val capsuleBodyDesc = stringResource(R.string.timer_dots_desc)
                val bodyModifier = Modifier
                    .semantics { role = Role.Button; contentDescription = capsuleBodyDesc }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        haptics.click()
                        onTimerAction(TimerAction.OpenSheet)
                    }
                Column(
                    Modifier
                        .weight(1f)
                        .widthIn(min = 56.dp)
                        .padding(start = if (compact) 2.dp else 12.dp)
                        .then(bodyModifier),
                    horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    CapsuleClockText(leftSec, compact = compact)
                    if (!compact) CapsuleTitle(isFocus, taskTitleFor(linkedTaskId.orEmpty()))
                }

                if (!compact) {
                    Box(
                        Modifier.size(48.dp)
                            .a11y(R.string.timer_dots_desc)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                onTimerAction(TimerAction.OpenSheet)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.width(34.dp).height(40.dp), contentAlignment = Alignment.Center) {
                            Ico.Dots(tint = focusTokens.ink)
                        }
                    }
                }
                Box(
                    Modifier
                        .size(48.dp)
                        .semantics { testTag = "timer_play"; role = Role.Button }
                        .clip(CircleShape)
                        .clickable { haptics.click(); onTimerAction(TimerAction.ToggleStartPause) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(playSize), contentAlignment = Alignment.Center) {
                        CapsulePlayIcon(running)
                    }
                }
                }
            }

            // 圆环 + 白圆，垂直居中、上下溢出胶囊边界。
            CapsuleRing(
                leftSec = leftSec,
                totalSec = totalSec,
                isFocus = isFocus,
                iconSize = iconSize,
                innerSize = innerSize,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp),
                onToggleMode = { onTimerAction(TimerAction.ToggleMode) },
            )
        }
        }
    }
}

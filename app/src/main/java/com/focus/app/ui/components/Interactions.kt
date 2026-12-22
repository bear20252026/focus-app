package com.focus.app.ui.components


import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.focus.app.ui.theme.AppSans
import kotlinx.coroutines.launch

// -----------------------------------------------------------------------------
// 局部动效常量（B 线新增）。
// core/Motion 归另一条线在拆，本轮禁止改 core/；这些参数先在 ui 内落地，
// 收口后并入 core/Motion（已在注释标注归属）。
// -----------------------------------------------------------------------------
internal object UiMotion {
    // B1 推入转场：新页 100%→0%，旧页 0→-25%。
    const val pushDampingRatio = 0.92f
    const val pushStiffness = 360f
    /** 左缘起手区宽度（dp）。 */
    val edgeZone = 24.dp
    /** 关闭判定：水平位移 > 屏宽 30%。 */
    const val closeWidthFraction = 0.30f
    /** 关闭判定：横向速度 > 800 dp/s。 */
    const val closeVelocityDp = 800f

    // B2 气泡从右上锚点弹性展开。
    const val bubbleDampingRatio = 0.78f
    const val bubbleStiffness = 420f
    /** 收起态初始 / 缩回终点比例。 */
    const val bubbleFromScale = 0.6f

    // B3 Sheet 跟手 + fling 关闭 + 回弹。
    const val sheetCloseVelocityDp = 1200f
    /** 关闭判定：下拉位移 > 面板高度 40%。 */
    const val sheetCloseHeightFraction = 0.40f
    const val sheetReboundDamping = 0.85f
    const val sheetReboundStiffness = 320f
    /** 打开时下层内容微缩到该比例，关闭反向。 */
    const val backdropScaleClosed = 0.96f

    // B4 NavTab 液态滑块。
    const val tabDampingRatio = 0.76f
    const val tabStiffness = 350f

    // ---- 统一弹簧词汇（P1 #8 收口）----
    // 页面转场推入 / 退回；面板回弹；气泡从锚点绽放。core/Tokens.kt 的 Motion 归 E 线，
    // 本对象是 ui 层唯一弹簧规格出口，散落在各屏的 inline spring(...) 应改引用这里。
    /** 页面 PUSH 转场弹簧。 */
    val navPush: SpringSpec<Float> = spring(dampingRatio = pushDampingRatio, stiffness = pushStiffness)
    /** 页面 POP 转场弹簧（退回略柔和，避免回弹过冲）。 */
    const val popDampingRatio = 0.95f
    const val popStiffness = 340f
    val navPop: SpringSpec<Float> = spring(dampingRatio = popDampingRatio, stiffness = popStiffness)
    /** 底部面板 / 计时页回弹弹簧。 */
    val sheetSpring: SpringSpec<Float> = spring(dampingRatio = sheetReboundDamping, stiffness = sheetReboundStiffness)
    /** 气泡菜单绽放弹簧。 */
    val bubbleSpring: SpringSpec<Float> = spring(dampingRatio = bubbleDampingRatio, stiffness = bubbleStiffness)
}

// -----------------------------------------------------------------------------
// 触觉反馈（B5）
// -----------------------------------------------------------------------------

/**
 * 触觉反馈统一出口。
 *
 * Compose 平台 HapticFeedbackType 只暴露 `LongPress` / `TextHandleMove` 两个枚举，
 * 没有 `CLOCK_TICK` / `CONTEXT_CLICK` 常量；按最接近的原生类型映射（不伪造不存在的常量）：
 *  - [tick]（设计语义 CLOCK_TICK：切 tab / 切日期 / 分段 / 滚轮每格的轻 tick）
 *    → TextHandleMove（可用枚举中最轻、最接近连续触点反馈的一档）。
 *  - [click]（设计语义 CONTEXT_CLICK：播放暂停 / 勾选 / FAB 主操作）
 *    → LongPress（可用枚举中最接近 impact/确认点击的一档）。
 */
internal class Haptics(private val feedback: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    /** CLOCK_TICK 映射：轻量触点 tick。 */
    fun tick() = feedback.performHapticFeedback(
        androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove,
    )

    /** CONTEXT_CLICK 映射：主操作确认反馈。 */
    fun click() = feedback.performHapticFeedback(
        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
    )
}

@Composable
internal fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    return remember { Haptics(feedback) }
}

// -----------------------------------------------------------------------------
// 等宽数字（B6 tnum）
// -----------------------------------------------------------------------------

/**
 * 等宽数字文字样式：`fontFeatureSettings = "tnum"`，集中一处，全仓数字 Text 复用。
 * 显式传入的 fontSize / fontWeight / color 会在 Text 形参上覆盖本样式，这里只补字体族与数字特性。
 */
internal val tnumStyle: TextStyle = TextStyle(
    fontFamily = AppSans,
    fontFeatureSettings = "tnum",
)

// -----------------------------------------------------------------------------
// 退出手势提交判定（纯函数，可 JVM 单测）
// -----------------------------------------------------------------------------

/**
 * 退出手势的提交 / 回弹判定。手势本身绑在 composable 里，阈值判定抽成无状态纯函数，
 * 便于矩阵单测覆盖位移与速度的边界值；UI 层只负责把 px / dp 量纲换算后传入。
 */
internal object ExitDecision {

    /**
     * 水平边缘拖拽提交判定：位移超过屏宽 [closeFraction]，或横向速度超过 [closeVelocityDp]（dp/s）。
     * 未达任一条件即回弹（由调用方 spring 回 0）。
     */
    fun commitHorizontal(
        dragPx: Float,
        widthPx: Float,
        closeFraction: Float,
        velocityDp: Float,
        closeVelocityDp: Float,
    ): Boolean = dragPx > widthPx * closeFraction || velocityDp > closeVelocityDp

    /**
     * 竖直 sheet 拖拽提交判定：下拉位移超过面板高度 [closeFraction]，或竖向速度超过 [closeVelocityDp]（dp/s）。
     * 未达任一条件即回弹（由调用方 spring 回 0）。
     */
    fun commitSheet(
        offsetY: Float,
        panelHeightPx: Float,
        closeFraction: Float,
        velocityDp: Float,
        closeVelocityDp: Float,
    ): Boolean = offsetY > panelHeightPx * closeFraction || velocityDp > closeVelocityDp
}

// -----------------------------------------------------------------------------
// B2 气泡锚点弹性展开（四类菜单复用）
// -----------------------------------------------------------------------------

/**
 * 锚点气泡浮层：遮罩点按关闭 + 面板从右上锚点 [TransformOrigin(1f, 0f)] 弹性展开。
 *
 * 入场：scale [UiMotion.bubbleFromScale]→1、alpha 0→1，spring(damping 0.78, stiffness 420)；
 * 关闭：反向缩回锚点（scale→[UiMotion.bubbleFromScale]、alpha→0），不是直接淡出消失。
 *
 * @param anchor 面板在遮罩内的对齐锚点；菜单默认右上。
 */
@Composable
internal fun BubbleOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    anchor: Alignment = Alignment.TopEnd,
    scrim: Color = BubbleScrim,
    modifier: Modifier = Modifier,
    panel: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        // 遮罩只在面板可见时挂载：关闭态既不绘制灰罩，也不挂触点拦截；
        // 若遮罩常驻，不可见气泡仍会留一个全尺寸 matchParentSize 层吃掉下层点击。
        if (visible) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(scrim)
                    .pointerInput(Unit) {
                        detectTapGestures { onDismiss() }
                    },
            )
        }
        // 锚点原点随对齐方式：右上(1,0) / 上中(0.5,0) / 左上(0,0)，保证从触发侧展开。
        val origin = when (anchor) {
            Alignment.TopCenter -> TransformOrigin(0.5f, 0f)
            Alignment.TopStart -> TransformOrigin(0f, 0f)
            else -> TransformOrigin(1f, 0f)
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(anchor),
            // transformOrigin 挂在 scaleIn/scaleOut 上：缩放围绕锚点进行，
            // 菜单从触发图标处绽放，而不是从屏幕中心缩放。
            enter = fadeIn(UiMotion.bubbleSpring) + scaleIn(
                initialScale = UiMotion.bubbleFromScale,
                animationSpec = UiMotion.bubbleSpring,
                transformOrigin = origin,
            ),
            exit = fadeOut(UiMotion.bubbleSpring) + scaleOut(
                targetScale = UiMotion.bubbleFromScale,
                animationSpec = UiMotion.bubbleSpring,
                transformOrigin = origin,
            ),
        ) {
            Column(content = panel)
        }
    }
}

// -----------------------------------------------------------------------------
// B3 底部 Sheet 宿主：跟手 1:1 + fling 关闭 + spring 回弹 + 下层微缩
// -----------------------------------------------------------------------------

/**
 * 底部弹层宿主，分享 / 添加活动 / 任务设置 sheet 复用。
 *
 * - 竖直拖动 1:1 跟手（`offsetY` 同步累积，不等松手才动）；
 * - 松手判定：速度 > 1200 dp/s 或位移 > 面板高度 40% → 关闭；否则 spring 回弹到 0（禁止 `dragY = 0` 硬跳）；
 * - 入场面板从底部弹簧滑入；背景内容的压缩由外壳内容层负责（iOS 呈现：下层屏幕缩到
 *   0.94–0.96 + 顶部圆角），宿主自身不再缩放 sheet（避免两侧留缝）；
 * - 遮罩点按关闭；避让手势条与键盘。
 */
@Composable
internal fun BottomSheetHost(
    onClose: () -> Unit,
    scrim: Color = BubbleScrim,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // 跟手偏移同步累积；rebound 仅在松手回弹时驱动弹簧。
    val offsetY = remember { mutableFloatStateOf(0f) }
    val rebound = remember { Animatable(0f) }
    var panelHeightPx by remember { mutableStateOf(1f) }
    // 入场：面板从底部偏移一屏高度弹簧滑入。
    val enter = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        enter.snapTo(1f)
        enter.animateTo(0f, UiMotion.sheetSpring)
    }

    val sheetDragState = rememberDraggableState { delta ->
        offsetY.floatValue = (offsetY.floatValue + delta).coerceAtLeast(0f)
    }

    // R27 IME：底部 Sheet 统一抬到键盘上缘（imePadding）；navigationBarsPadding 避让手势条。
    Box(modifier.fillMaxSize().imePadding()) {
        // 遮罩：点按关闭。
        Box(
            Modifier
                .matchParentSize()
                .background(scrim)
                .pointerInput(Unit) {
                    detectTapGestures { onClose() }
                },
        )

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .navigationBarsPadding()
                .onGloballyPositioned { panelHeightPx = it.size.height.toFloat().coerceAtLeast(1f) }
                .graphicsLayer {
                    val dragY = if (rebound.isRunning) rebound.value else offsetY.floatValue
                    translationY = dragY + enter.value * panelHeightPx
                }
                .draggable(
                    state = sheetDragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocityPx ->
                        // onDragStopped 的 velocity 单位 px/s；除以 density（px/dp）得 dp/s，再比阈值。
                        val velocityDp = velocityPx / density.density
                        val commit = ExitDecision.commitSheet(
                            offsetY.floatValue, panelHeightPx, UiMotion.sheetCloseHeightFraction,
                            velocityDp, UiMotion.sheetCloseVelocityDp,
                        )
                        if (commit) {
                            offsetY.floatValue = 0f
                            scope.launch { rebound.snapTo(0f) }
                            onClose()
                        } else {
                            scope.launch {
                                rebound.snapTo(offsetY.floatValue)
                                rebound.animateTo(0f, UiMotion.sheetSpring)
                            }
                        }
                    },
                ),
            content = content,
        )
    }
}

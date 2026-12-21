package com.focus.app.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.focus.app.ui.theme.LocalFocusGlass
import com.focus.app.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * R27 底栏选中片「水滴 / 果冻」纯函数（无 Compose 依赖，JVM 单测直接锁定）。
 *
 * 运动分两层，均由 1 个 Animatable 驱动并在 graphicsLayer 里读取（布局/绘制阶段，不触发重组）：
 * - 位移：morph 0..1 由 spring 驱动，在旧/新槽位间滑动；
 * - 形变：行程中段横向拉伸（峰值 +14%）、纵向轻微压缩（-6%，体积守恒的果冻感），
 *   落位前 14% 做一次小幅回弹（-5%）；
 * - 水光脉冲：切换瞬间白色 overlay alpha 到峰值 [PULSE_PEAK_ALPHA]，约 [PULSE_MS]ms 回落 0，
 *   常态为灰白半透明药丸（底板不跟随变透明）。
 */
internal object TabJelly {
    const val STRETCH_X = 0.14f
    const val SQUASH_Y = 0.06f
    const val REBOUND = 0.05f
    const val PULSE_PEAK_ALPHA = 0.72f
    const val PULSE_MS = 360
    /** 常态灰白半透明药丸（叠在乳白玻璃底板上，约 #E8EAED）。 */
    const val INDICATOR_REST_ARGB: Long = 0xDCE4E6EA
    /** 底栏乳白玻璃底：白色 95% 不透明度（不是灰）。 */
    const val MILK_BASE_ARGB: Long = 0xF2FFFFFF

    fun scaleX(morph: Float): Float {
        val m = morph.coerceIn(0f, 1f)
        val stretch = sin(PI * m).toFloat() * STRETCH_X
        val rebound = if (m > 0.86f) -REBOUND * sin(PI * (m - 0.86f) / 0.14f).toFloat() else 0f
        return 1f + stretch + rebound
    }

    fun scaleY(morph: Float): Float {
        val m = morph.coerceIn(0f, 1f)
        return 1f - SQUASH_Y * sin(PI * m).toFloat()
    }

    /** 白色水光 overlay alpha：pulse 1→0 线性回落，峰值 [PULSE_PEAK_ALPHA]。 */
    fun pulseAlpha(pulse: Float): Float = PULSE_PEAK_ALPHA * pulse.coerceIn(0f, 1f)
}

/**
 * 底栏液态选中片（R30：接进 [GlassRole.TabIndicator] 真实折射配方）。
 *
 * - 位移 / 拉伸由 [morph] lambda 在 graphicsLayer 里读取（只触发绘制阶段，不重组调用方），
 *   旧槽位静态落位后，translationX 按 (selected-from)*slotW*eased 滑动，scaleX/scaleY 走 [TabJelly]；
 * - 折射透镜 + 仅在切换 / 拖拽（morph / pulse 非零）时开启轻微色散，常态不挂静态彩虹噪点；
 * - [pulse] lambda 读取切换瞬间 1→0 的水光脉冲，白色 overlay alpha = [TabJelly.pulseAlpha]；
 * - 只有容器宽度变化时才重组（onGloballyPositioned），动画帧不重组整条底栏。
 *
 * @param count tab 总数；[selected] 当前槽位；[from] 过渡起点槽位（静止时与 selected 相同）。
 * @param morph 0..1 过渡进度（读 lambda 值，勿在组合期直接读 Animatable.value）。
 * @param pulse 0..1 水光强度（1=刚切换峰值，0=常态）。
 * @param running 过渡 / 脉冲动画是否仍在运行（morphAnim.isRunning || pulseAnim.isRunning）；色散仅在此期间开启。
 */
@Composable
internal fun GlassTabIndicator(
    count: Int,
    selected: Int,
    morph: () -> Float,
    from: Int = selected,
    mod: Modifier = Modifier,
    pulse: () -> Float = { 0f },
    running: () -> Boolean = { false },
) {
    val density = LocalDensity.current
    var containerW by remember { mutableStateOf(0) }
    val glass = LocalFocusGlass.current

    val slotW = if (containerW > 0) containerW.toFloat() / count else 0f
    val padFrac = 0.07f
    val xFrom = from * slotW + slotW * padFrac
    val baseW = slotW * (1f - padFrac * 2f)
    val shape = RoundedCornerShape(999.dp)

    // 色散只在过渡 / 脉冲动画运行期间开启；静止态关闭，避免静态彩虹噪点。
    // §5.2：caActive 由 morphAnim.isRunning || pulseAnim.isRunning 经 derivedStateOf 派生，
    // 不在组合期读取 morph()/pulse() 的数值快照；动画帧只触发快照失效，不重组调用方。
    val caActive by remember {
        derivedStateOf { running() }
    }
    Box(mod.onGloballyPositioned { containerW = it.size.width }) {
        if (containerW > 0) {
            Box(
                Modifier
                    .offset { IntOffset(xFrom.roundToInt(), 0) }
                    .width(with(density) { baseW.toDp() })
                    .fillMaxHeight()
                    .graphicsLayer {
                        val m = morph().coerceIn(0f, 1f)
                        val eased = Motion.morph.transform(m)
                        // 槽位间滑动 + 果冻拉伸/压缩（中心为轴，左右对称撑开再回弹）。
                        translationX = (selected - from) * slotW * eased
                        scaleX = TabJelly.scaleX(m)
                        scaleY = TabJelly.scaleY(m)
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    },
            ) {
                GlassSurface(
                    mod = Modifier.fillMaxSize(),
                    shape = shape,
                    role = GlassRole.TabIndicator,
                    chromaticAberration = caActive,
                ) {}
                // 水光脉冲：切换瞬间白色 overlay 快速提亮，~360ms 回落；只改 alpha，无重组。
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = TabJelly.pulseAlpha(pulse()) }
                        .clip(shape)
                        .background(glass.pulseOverlay),
                )
            }
        }
    }
}

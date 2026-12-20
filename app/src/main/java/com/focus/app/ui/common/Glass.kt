package com.focus.app.ui.common

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.focus.app.core.Motion
import com.focus.app.core.LocalFocusGlass
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorFilter
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.roundToInt

/**
 * 全站唯一的「液态玻璃（Liquid Glass）」材质系统（Apple iOS 26 方向）。
 *
 * 实现链路（真实背景采样，不再自绘程序化渐变 / 自模糊自身）：
 * - 内容层在 [AppShell] 用 `rememberLayerBackdrop()` 建一个 [LayerBackdrop]，并以
 *   `Modifier.layerBackdrop(backdrop)` 挂到内容层 Box 上，内容最终画面被录进该采样层；
 * - 同一个实例通过 [LocalBackdrop] 下传给浮层与所有 [GlassSurface]；
 * - [GlassSurface] 内部用 `Modifier.drawBackdrop(...)` 对身后采样画面按 [shape] 裁剪后做
 *   effects：先低 alpha tint → 背景模糊 → 透镜折射。模糊 / 折射作用于**身后采样**，不是自己的子内容。
 *
 * 三档渐进降级（见 [GlassTier]），另加 [GlassConfig.forceTier] 供测试 / 出图强制降级。
 *
 * 拆分说明：配置 / 熔断 / 采样源状态见 [GlassBackdrop.kt]，效果计划与形状 / 颜色纯函数见 [GlassDraw.kt]。
 *
 * **R30 光学配方（替换旧 0.65–0.78 pre-blur 乳白 washout）：**
 * - 浅色：tint = White α 0.38–0.55（clear / regular 档区分），blur 10–16dp，边缘折射带宽
 *   ≤ 形状最小圆角；方向性高光（顶/左亮、底/右暗，非平环），柔和环境投影 α 0.08–0.12、半径 16–20dp、y 6dp。
 * - 深色：obsidian `#1C1C1E` α 0.50–0.64，rim White α 0.16–0.24（去掉旧 `glassRimAlpha=0.9f` 刺眼白边），
 *   更深的柔和接触阴影。
 * - 近实心中性 base（旧调用点误传的乳白 / 墨黑罩）在 [GlassSurface] 内部降级为 tint，不再盖住 blur；
 *   饱和强调色实心件保留。
 */

// ---------- 档位 / 状态 / 强度 ----------

/** 渲染档位：按系统版本自动选择，也可被 [GlassConfig.forceTier] 覆盖。 */
enum class GlassTier {
    /** API 33+：运行时着色器透镜 + 背景模糊。 */
    AGSL,

    /** API 31–32：RenderEffect 背景模糊 + 透镜。 */
    BLUR,

    /** API 24–30：无 RenderEffect / 运行时着色器，仅低 alpha tint + 高光 / 阴影，仍透出身后内容。 */
    STATIC,
}

/** 玻璃组件交互状态机：常态 / 按下 / 选中 / 拖拽。 */
enum class GlassState {
    Idle,
    /** 按下：缩放 0.96（由外层按钮统一处理）、高光增强、亮度补偿。 */
    Pressed,
    /** 选中：高光常驻。 */
    Selected,
    /** 拖拽：形变拉伸。 */
    Dragging,
}

/**
 * 按用途划分的玻璃参数档（数值来自设计规格，不按感性强度命名）。
 *
 * @param blurDp 背景模糊半径（dp；换算成 px 交给库的 backdrop blur）
 * @param lensWidth 折射透镜带宽 / 折射量（dp，px 交给 lens）
 * @param lensHeight 折射透镜带高度（dp）；渲染时强制 ≤ 形状最小圆角，防止折射破形
 * @param chromaticAberration 边缘色散开关（TabIndicator 仅在切换 / 拖拽时开启）
 * @param tintAlphaLight 浅色 tint 基准 alpha（0.38–0.55）
 * @param tintAlphaDark 深色 obsidian tint 基准 alpha（0.50–0.64）
 * @param rimHi 浅色顶/左亮边高光 alpha（0.75–0.90）
 * @param rimLo 浅色底/右低光边 alpha（0.25–0.35）
 */
internal enum class GlassRole(
    val blurDp: Dp,
    val lensWidth: Dp,
    val lensHeight: Dp,
    val chromaticAberration: Boolean,
    val tintAlphaLight: Float,
    val tintAlphaDark: Float,
    val rimHi: Float,
    val rimLo: Float,
) {
    /** ≤56dp 小圆钮（FAB / 搜索 / 头像 / 把手）：blur 10 / lens 10 / 浅色 tint 0.45。 */
    SmallButton(10.dp, 10.dp, 10.dp, false, 0.45f, 0.55f, 0.82f, 0.30f),

    /** 顶栏胶囊 / 底栏 pill：blur 14 / lens 20 / 浅色 tint 0.50。 */
    Bar(14.dp, 20.dp, 20.dp, false, 0.50f, 0.60f, 0.86f, 0.32f),

    /** 胶囊类（计时胶囊 / HintBar / 气泡底板 / Sheet 面板）：blur 12 / lens 16 / 浅色 tint 0.47。 */
    Capsule(12.dp, 16.dp, 16.dp, false, 0.47f, 0.58f, 0.84f, 0.30f),

    /** 底栏选中片：lens(10,14) + 切换/拖拽时色散；无背景模糊；clear 档浅色 tint 0.38。 */
    TabIndicator(0.dp, 10.dp, 14.dp, true, 0.38f, 0.50f, 0.78f, 0.28f),
}

/**
 * 兼容别名：旧调用点按强度命名，映射到 [GlassRole] 用途档。
 * 新代码请直接传 [GlassRole]；Capsule 档无别名，必须显式指定。
 */
internal enum class GlassIntensity(val role: GlassRole) {
    Light(GlassRole.SmallButton),
    Medium(GlassRole.Bar),
    Heavy(GlassRole.TabIndicator),
}

/**
 * 按系统版本解析档位；[GlassConfig.forceTier] 优先（测试 / 出图用）。
 *
 * 档位 / 采样摘除的 Intent extra 与系统属性解析已在 [MainActivity.onCreate] 完成，
 * 组合期不再 per-mount 读取系统属性。
 */
@Composable
internal fun rememberGlassTier(): GlassTier {
    return GlassConfig.forceTier ?: when {
        Build.VERSION.SDK_INT >= 33 -> GlassTier.AGSL
        Build.VERSION.SDK_INT >= 31 -> GlassTier.BLUR
        else -> GlassTier.STATIC
    }
}

/** 轮廓最小圆角半径（px）；无圆角 / 通用轮廓给 0。 */
private fun Outline.minCornerRadiusPx(): Float = when (this) {
    is Outline.Rounded -> with(roundRect) {
        minOf(
            topLeftCornerRadius.x, topLeftCornerRadius.y,
            topRightCornerRadius.x, topRightCornerRadius.y,
            bottomLeftCornerRadius.x, bottomLeftCornerRadius.y,
            bottomRightCornerRadius.x, bottomRightCornerRadius.y,
        )
    }
    is Outline.Rectangle -> 0f
    else -> 0f
}

// ---------- 表面组件 ----------

/**
 * 玻璃表面：对身后采样画面按 [shape] 裁剪后施加 effects，表层内容（图标 / 文字）画在其上。
 *
 * 尺寸约定：本组件不挂任何 `fillMaxSize()` 装饰子节点，尺寸由 [content]（或调用点显式传入的
 * `size()/height()/width()`）决定；纯装饰（`content` 为空）的调用点必须在 [mod] 上给显式尺寸，
 * 不允许靠装饰层撑开，避免再被裁成整屏巨型药丸。
 *
 * @param role 用途参数档（优先）；不传则按 [intensity] 别名映射。
 * @param tint 玻璃罩染色（默认白）；[base] 为实心基底，仅实心强调色 / FAB 保留。
 * @param base 实心基底：[Color.Transparent]（默认，真玻璃）或实心强调色；近实心中性底会被内部降级为 tint。
 * @param state 交互状态，驱动高光增强 / 常驻 / 亮度补偿。
 * @param chromaticAberration 覆盖角色默认色散开关（TabIndicator 切换 / 拖拽时传 true）。
 * @param content 表层内容（图标 / 文字）。
 */
@Composable
internal fun GlassSurface(
    mod: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(999.dp),
    intensity: GlassIntensity = GlassIntensity.Medium,
    role: GlassRole? = null,
    tint: Color = Color.White,
    base: Color = Color.Transparent,
    state: GlassState = GlassState.Idle,
    chromaticAberration: Boolean? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val spec = role ?: intensity.role
    val tier = rememberGlassTier()
    val density = LocalDensity.current
    val source = LocalBackdrop.current
    // 唯一收口：百分比 / 圆形状在组合期统一换算成绝对圆角；drawBackdrop 与轮廓半径两处都用它。
    val safeShape = shape.toBackdropSafe()
    val glass = LocalFocusGlass.current
    val dark = glass.dark

    // R30：tint alpha 由纯函数 [glassTintAlpha] 收口（浅 0.38–0.55 / 深 0.50–0.64）。
    val tintAlpha = glassTintAlpha(tier, state, spec, dark)
    val blurPx = with(density) { spec.blurDp.toPx() }
    val lensWidthPx = with(density) { spec.lensWidth.toPx() }
    val lensHeightPx = with(density) { spec.lensHeight.toPx() }
    val ops = glassOps(tier)

    // 采样链是否存活：源非空且未被 panic 熔断。任一不满足走兜底分支，不碰 drawBackdrop。
    val backdropLive = source != null && !GlassConfig.panicDisabled

    // base 解析：近实心中性底降级为 tint，不再画 95% 罩盖住 blur；饱和实心强调色保留。
    val demoted = glassDemoteBase(base)
    val effTintColor = when {
        tint != Color.White -> tint
        demoted -> base
        else -> glass.tint
    }
    val solidBase = when {
        demoted -> Color.Transparent
        base == Color.Transparent -> Color.Transparent
        backdropLive -> base
        else -> glassFallbackBase(base, effTintColor)
    }
    val ca = chromaticAberration ?: spec.chromaticAberration

    // 方向性高光：浅色顶/左取角色 rimHi，深色取玻璃快照 rimAlpha（0.16–0.24）。
    val rimAlpha = if (dark) glass.rimAlpha else spec.rimHi
    val sheenColor = if (dark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.White.copy(alpha = 0.16f)
    }

    val glassMod = if (backdropLive) {
        Modifier.drawBackdrop(
            backdrop = source,
            // 形状已在组合期过 [toBackdropSafe] 收口为绝对圆角，尺寸为 0 / 无限约束时不会再算 NaN。
            shape = { safeShape },
            effects = {
                // ① 低 alpha tint（R30 真玻璃；不再 pre-blur 乳白 washout）
                colorFilter(ColorFilter.tint(effTintColor.copy(alpha = tintAlpha), BlendMode.SrcOver))

                // ② 背景模糊（作用于身后采样；半径 px，Clamp 边缘）
                if (GlassOp.BLUR in ops && blurPx > 0f) {
                    blur(blurPx, TileMode.Clamp)
                }

                // ③ 透镜折射：高度压到 ≤ 形状最小圆角，防止破形；lens 参数一律 px。
                if (GlassOp.LENS in ops && size.width.isFinite() && size.height.isFinite() && size.minDimension > 0f) {
                    val outline = safeShape.createOutline(size, LayoutDirection.Ltr, this)
                    val minR = runCatching { outline.minCornerRadiusPx() }.getOrDefault(0f).coerceAtLeast(0f)
                    val h = lensHeightPx.coerceAtMost(minR)
                    // lens(refractionHeight, refractionAmount, depthEffect, chromaticAberration)
                    lens(h, lensWidthPx, false, ca)
                }
            },
            // 细高光描边（随形状圆角）；深色压到低透明白，不再是 0.9f 刺眼白环。
            highlight = {
                Highlight(width = 1.dp, blurRadius = 0.5.dp, alpha = rimAlpha, style = HighlightStyle.Default)
            },
            // 柔和环境 / 接触投影：半径 16–20dp、y 6dp、alpha 浅 0.08–0.12 / 深略深；不堆暗色内阴影。
            shadow = {
                Shadow(
                    radius = glass.shadowRadius,
                    offset = DpOffset(0.dp, glass.shadowY),
                    color = glass.shadow,
                    alpha = glass.shadowAlpha,
                )
            },
            innerShadow = null,
        )
    } else {
        // 无采样源（预览 / 单测兜底）：先裁到 safeShape 再铺低 alpha tint 罩，不模糊、不采样整屏。
        Modifier.clip(safeShape).background(effTintColor.copy(alpha = tintAlpha))
    }

    Box(mod.then(glassMod)) {
        // 实心基底（仅实心强调色 / FAB）；真玻璃 base 透明，跳过以露出身后采样。
        // 基底同样裁到 safeShape，实心件不露方角；无采样时用降级后的 [solidBase]。
        if (solidBase != Color.Transparent) {
            Box(Modifier.matchParentSize().clip(safeShape).background(solidBase))
        }
        // 方向性 sheen：顶/左 → 底/右渐变高光（非平环），压在实心基底之上、表层内容之下。
        Box(
            Modifier.matchParentSize().clip(safeShape).background(
                Brush.linearGradient(
                    colors = listOf(sheenColor, Color.Transparent),
                    start = Offset(0f, 0f),
                    end = Offset.Infinite,
                ),
            ),
        )
        content()
    }
}

// ---------- 底栏选中片 ----------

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
 * @param morph 0..1 过渡进度（读 lamba 值，勿在组合期直接读 Animatable.value）。
 * @param pulse 0..1 水光强度（1=刚切换峰值，0=常态）。
 */
@Composable
internal fun GlassTabIndicator(
    count: Int,
    selected: Int,
    morph: () -> Float,
    from: Int = selected,
    mod: Modifier = Modifier,
    pulse: () -> Float = { 0f },
) {
    val density = LocalDensity.current
    var containerW by remember { mutableStateOf(0) }
    val glass = LocalFocusGlass.current

    val slotW = if (containerW > 0) containerW.toFloat() / count else 0f
    val padFrac = 0.07f
    val xFrom = from * slotW + slotW * padFrac
    val baseW = slotW * (1f - padFrac * 2f)
    val shape = RoundedCornerShape(999.dp)

    // 色散只在过渡 / 脉冲期间开启；静止态关闭，避免静态彩虹噪点。
    // 经 derivedStateOf 派生：不在组合期直接读动画值，动画帧只触发快照失效，不重组调用方。
    val caActive by remember {
        derivedStateOf { morph() > 0.01f || pulse() > 0.01f }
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

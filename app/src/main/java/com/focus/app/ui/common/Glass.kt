package com.focus.app.ui.common

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.focus.app.core.Motion
import com.focus.app.core.Tok
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorFilter
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 全站唯一的「液态玻璃（Liquid Glass）」材质系统。
 *
 * 实现链路（真实背景采样，不再自绘程序化渐变 / 自模糊自身）：
 * - 内容层在 [AppShell] 用 `rememberLayerBackdrop()` 建一个 [LayerBackdrop]，并以
 *   `Modifier.layerBackdrop(backdrop)` 挂到内容层 Box 上，内容最终画面被录进该采样层；
 * - 同一个实例通过 [LocalBackdrop] 下传给浮层与所有 [GlassSurface]；
 * - [GlassSurface] 内部用 `Modifier.drawBackdrop(...)` 对身后采样画面按 [shape] 裁剪后做
 *   effects：先染色白罩 → 背景模糊 → 透镜折射。模糊 / 折射作用于**身后采样**，不是自己的子内容。
 *
 * 三档渐进降级（见 [GlassTier]），另加 [GlassConfig.forceTier] 供测试 / 出图强制降级。
 *
 * 拆分说明：配置 / 熔断 / 采样源状态见 [GlassBackdrop.kt]，效果计划与形状 / 颜色纯函数见 [GlassDraw.kt]。
 *
 * **R24 参数口径（去灰提白，解决「发灰发脏 + 底字透穿打架」）：**
 * - 白罩 veilAlpha 统一抬到 **0.65f ~ 0.78f**（各用途档基准见 [GlassRole.whiteAlpha]，
 *   STATIC 档 [STATIC_VEIL_ALPHA]，按压 +[PRESSED_VEIL_BONUS] 封顶 [VEIL_ALPHA_MAX]；
 *   取值由纯函数 [glassVeilAlpha] 收口，单测锁定区间）；底层色块柔和流动，底层黑字不再穿透糊在一起。
 * - **去掉重阴影 / 暗色内阴影**：不再用 `Shadow.Default`（24dp 黑 @10% 外投影）与
 *   `InnerShadow.Default`（24dp 黑 @15% 暗色内阴影，是边缘发灰发脏的主因）；内阴影直接摘除，
 *   外投影替换为极轻中性黑（alpha [Tok.glassShadowAlpha]，小半径 + 微偏移），柔和接地、无灰边。
 * - **细亮白高光描边**：[Highlight] 改为细线宽（随形状圆角的描边），白高 alpha，
 *   按压 / 选中再抬一档；描边色取 [Tok.glassRimWhite]。
 * - 模糊半径 / 透镜带宽沿用各用途档原值，只做柔和洁净度收敛，不改性能档位语义；
 *   主蓝 #55A5F8 与既有主题色一律不动。
 */

// ---------- 档位 / 状态 / 强度 ----------

/** 渲染档位：按系统版本自动选择，也可被 [GlassConfig.forceTier] 覆盖。 */
enum class GlassTier {
    /** API 33+：运行时着色器透镜 + 背景模糊。 */
    AGSL,

    /** API 31–32：RenderEffect 背景模糊 + 透镜。 */
    BLUR,

    /** API 24–30：无 RenderEffect / 运行时着色器，仅染色白罩 + 高光 / 内阴影，仍透出身后内容。 */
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
 * @param chromaticAberration 边缘色散开关
 * @param whiteAlpha 白罩基准 alpha（R24 口径 0.65–0.78；STATIC 档另取 [STATIC_VEIL_ALPHA]）
 * @param edgeAlpha 1dp 亮边强度（保留给高光 / 描边档位）
 * @param highlight 对角高光带强度
 */
internal enum class GlassRole(
    val blurDp: Dp,
    val lensWidth: Dp,
    val lensHeight: Dp,
    val chromaticAberration: Boolean,
    val whiteAlpha: Float,
    val edgeAlpha: Float,
    val highlight: Float,
) {
    /** ≤56dp 小圆钮（FAB / 搜索 / 头像 / 把手）：blur 6 / lens 10 / 白罩 0.76。 */
    SmallButton(6.dp, 10.dp, 10.dp, false, 0.76f, 0.28f, 0.18f),

    /** 顶栏胶囊 / 底栏 pill：blur 8 / lens 24 / 白罩 0.78。 */
    Bar(8.dp, 24.dp, 24.dp, false, 0.78f, 0.38f, 0.26f),

    /** 胶囊类（计时胶囊 / HintBar / 气泡底板 / Sheet 面板）：blur 6 / lens 16 / 白罩 0.78。 */
    Capsule(6.dp, 16.dp, 16.dp, false, 0.78f, 0.38f, 0.26f),

    /** 底栏选中片：lens(10,14) + 边缘色散；无背景模糊；白罩 0.78 压住底栏文字。 */
    TabIndicator(0.dp, 10.dp, 14.dp, true, 0.78f, 0.50f, 0.38f),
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

/** 按系统版本解析档位；[GlassConfig.forceTier] 优先（测试 / 出图用）。 */
@Composable
internal fun rememberGlassTier(): GlassTier {
    // 组合期一次性读取系统属性 / 环境变量覆盖；Intent extra 由外壳在进组合前灌入。
    remember { GlassConfig.applyTierFromSystemProperty() }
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
 * @param tint 玻璃罩染色（默认白）；[base] 为实心基底，仅主按钮 / FAB 等实心强调色保留。
 * @param base 实心基底：[Color.Transparent]（默认，真玻璃）或实心强调色；中性不透明底请传同色低 alpha。
 * @param state 交互状态，驱动高光增强 / 常驻 / 亮度补偿。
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
    content: @Composable BoxScope.() -> Unit,
) {
    val spec = role ?: intensity.role
    val tier = rememberGlassTier()
    val density = LocalDensity.current
    val source = LocalBackdrop.current
    // 唯一收口：百分比 / 圆形状在组合期统一换算成绝对圆角；drawBackdrop 与轮廓半径两处都用它。
    val safeShape = shape.toBackdropSafe()

    // R24：白罩口径由纯函数 [glassVeilAlpha] 收口（0.65–0.78；STATIC 抬档，按压补偿封顶）。
    val veilAlpha = glassVeilAlpha(tier, state, spec)
    val blurPx = with(density) { spec.blurDp.toPx() }
    val lensWidthPx = with(density) { spec.lensWidth.toPx() }
    val lensHeightPx = with(density) { spec.lensHeight.toPx() }
    val ops = glassOps(tier)

    // 采样链是否存活：源非空且未被 panic 熔断。任一不满足走兜底分支，不碰 drawBackdrop。
    val backdropLive = source != null && !GlassConfig.panicDisabled
    // 兜底基底：无采样时深色 base 降级为白罩（见 [glassFallbackBase]），绝不画黑。
    // 深色主题：默认白罩改为深灰罩（调用方显式传非白 tint 时尊重调用方）。
    val effTint = if (tint == Color.White) Tok.glassTint else tint
    val effectiveBase = if (backdropLive) base else glassFallbackBase(base, effTint)

    val glassMod = if (backdropLive) {
        Modifier.drawBackdrop(
            backdrop = source,
            // 形状已在组合期过 [toBackdropSafe] 收口为绝对圆角，尺寸为 0 / 无限约束时不会再算 NaN。
            shape = { safeShape },
            effects = {
                // ① 染色白罩（R24 提白到 0.65–0.78；罩住身后采样，底层黑字不再穿透打架）
                colorFilter(ColorFilter.tint(effTint.copy(alpha = veilAlpha), BlendMode.SrcOver))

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
                    lens(h, lensWidthPx, false, spec.chromaticAberration)
                }
            },
            // R24：细亮白描边（随形状圆角）；按压 / 选中换 Plain 并把 alpha 抬满。
            highlight = {
                if (state == GlassState.Pressed || state == GlassState.Selected) {
                    Highlight(width = 1.dp, blurRadius = 0.5.dp, alpha = 1f, style = HighlightStyle.Plain)
                } else {
                    Highlight(width = 1.dp, blurRadius = 0.5.dp, alpha = Tok.glassRimAlpha, style = HighlightStyle.Default)
                }
            },
            // R24：摘除 24dp 黑 @15% 暗色内阴影；外投影只留极轻中性黑，柔和接地、不堆灰边。
            shadow = {
                Shadow(
                    radius = 10.dp,
                    offset = DpOffset(0.dp, 1.dp),
                    color = Tok.glassShadow,
                    alpha = Tok.glassShadowAlpha,
                )
            },
            innerShadow = null,
        )
    } else {
        // 无采样源（预览 / 单测兜底）：按 R24 白罩 alpha 铺纯色罩，不模糊、不采样整屏。
        Modifier.background(effTint.copy(alpha = veilAlpha))
    }

    Box(mod.then(glassMod)) {
        // 实心基底（仅主按钮 / FAB 等实心强调色）；真玻璃 base 为透明，跳过以露出身后采样。
        // 基底同样裁到 safeShape，实心件不露方角；无采样时用降级后的 [effectiveBase]。
        if (effectiveBase != Color.Transparent) {
            Box(Modifier.matchParentSize().clip(safeShape).background(effectiveBase))
        }
        content()
    }
}

// ---------- 底栏选中片 ----------

/**
 * 底栏液态选中片（R27：水滴水光版）。
 *
 * - 位移 / 拉伸由 [morph] lambda 在 graphicsLayer 里读取（只触发绘制阶段，不重组调用方），
 *   旧槽位静态落位后，translationX 按 (selected-from)*slotW*eased 滑动，scaleX/scaleY 走 [TabJelly]；
 * - [pulse] lambda 读取切换瞬间 1→0 的水光脉冲，白色 overlay alpha = [TabJelly.pulseAlpha]；
 *   常态是灰白半透明药丸 + 1dp 白高光边，底栏底板不随切换变透明；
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

    val slotW = if (containerW > 0) containerW.toFloat() / count else 0f
    val padFrac = 0.07f
    val xFrom = from * slotW + slotW * padFrac
    val baseW = slotW * (1f - padFrac * 2f)
    val shape = RoundedCornerShape(999.dp)
    val restColor = Tok.glassIndicatorRest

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
                    }
                    .clip(shape)
                    .background(restColor)
                    .border(1.dp, Tok.glassIndicatorBorder, shape),
            ) {
                // 水光脉冲：切换瞬间白色 overlay 快速提亮，~360ms 回落；只改 alpha，无重组。
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = TabJelly.pulseAlpha(pulse()) }
                        .clip(shape)
                        .background(Tok.glassPulseOverlay),
                )
            }
        }
    }
}

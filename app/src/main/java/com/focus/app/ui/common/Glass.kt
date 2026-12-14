package com.focus.app.ui.common

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.focus.app.core.Motion
import com.focus.app.core.Tok
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 全站唯一的「液态玻璃（Liquid Glass）」材质系统。
 *
 * 设计原则：
 * - 全站只此一处实现，任何屏幕 / 按钮都不许自绘半透明白 + 高光；
 * - 四层材质：① 半透明白纵向渐变；② 1dp 亮边（上亮下暗，模拟折射）；
 *   ③ 内部对角镜面高光带（3.5s 缓慢流动，按下时 380ms 快速扫过一次）；
 *   ④ 背景模糊 12–20dp，**只裁剪在组件自身形状内，禁止整屏 blur**。
 * - 三档渐进降级（见 [GlassTier]），另加 [GlassConfig.forceTier] 供测试 / 出图强制降级。
 */

// ---------- 档位 / 状态 / 强度 ----------

/** 渲染档位：按系统版本自动选择，也可被 [GlassConfig.forceTier] 覆盖。 */
enum class GlassTier {
    /** API 33+：AGSL RuntimeShader，真实折射 / 边缘色散。 */
    AGSL,

    /** API 31–32：graphicsLayer 模糊 + 渐变高光。 */
    BLUR,

    /** API 24–30：静态半透明白 + 高光贴图，玻璃感不砍掉。 */
    STATIC,
}

/** 玻璃组件交互状态机：常态 / 按下 / 选中 / 拖拽。 */
enum class GlassState {
    Idle,
    /** 按下：缩放 0.96（由外层按钮统一处理）、高光增强、模糊加深、亮度 +6%。 */
    Pressed,
    /** 选中：高光常驻。 */
    Selected,
    /** 拖拽：形变拉伸。 */
    Dragging,
}

/**
 * 按用途划分的玻璃参数档（数值来自设计规格，不按感性强度命名）。
 *
 * @param blurDp 背景模糊半径（dp；BLUR 档作用于 graphicsLayer）
 * @param lensWidth 折射 / 高光透镜带宽（dp）
 * @param lensHeight 折射透镜带高度（dp）；渲染时强制 ≤ 形状最小圆角，防止折射破形
 * @param chromaticAberration AGSL 边缘色散开关
 * @param whiteAlpha 白罩基准 alpha（AGSL/BLUR 档；STATIC 档另抬到 0.35–0.5 区间）
 * @param edgeAlpha 1dp 亮边强度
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
    /** ≤56dp 小圆钮（FAB / 搜索 / 头像 / 把手）：blur 6 / lens 10。 */
    SmallButton(6.dp, 10.dp, 10.dp, false, 0.06f, 0.28f, 0.18f),

    /** 顶栏胶囊 / 底栏 pill：blur 8 / lens 24。 */
    Bar(8.dp, 24.dp, 24.dp, false, 0.10f, 0.38f, 0.26f),

    /** 胶囊类（计时胶囊 / HintBar / 气泡底板 / Sheet 面板）：blur 6 / lens 16。 */
    Capsule(6.dp, 16.dp, 16.dp, false, 0.10f, 0.38f, 0.26f),

    /** 底栏选中片：lens(10,14) + 边缘色散；无背景模糊。 */
    TabIndicator(0.dp, 10.dp, 14.dp, true, 0.14f, 0.50f, 0.38f),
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

/** 全局可覆盖配置：出图 / 测试强制指定档位；并记录 shader 创建次数供单测断言。 */
object GlassConfig {
    /** 非空时强制走该档位（生产为 null，按系统版本自选）。 */
    @Volatile
    var forceTier: GlassTier? = null

    /** AGSL shader 实际创建次数（同一段代码字符串全局复用一份）。 */
    @Volatile
    var shaderCreations: Int = 0

    /** 启动 Intent extra 键：`adb shell am start --es glass_tier static` 强制档位。 */
    const val EXTRA_TIER = "glass_tier"

    /** JVM 系统属性 / 环境变量键：`-Dfocus.glass.tier=static` 或环境变量同名。 */
    const val PROP_TIER_KEY = "focus.glass.tier"

    /**
     * 从 JVM 系统属性（回退环境变量）解析档位并覆盖 [forceTier]。
     * 取值 agsl / blur / static（大小写不敏感）；`auto` / 空 / `null` 解除强制；
     * 无法识别的值保持现状不动。返回解析后实际生效的强制档位（null = 按系统自选）。
     */
    fun applyTierFromSystemProperty(prop: String = PROP_TIER_KEY): GlassTier? {
        val raw = (System.getProperty(prop) ?: System.getenv(prop))?.trim()?.lowercase()
        forceTier = when (raw) {
            "agsl" -> GlassTier.AGSL
            "blur" -> GlassTier.BLUR
            "static" -> GlassTier.STATIC
            "auto", "", "null" -> null
            else -> forceTier
        }
        return forceTier
    }

    /**
     * 从启动 Intent extra 解析档位（CI 出图首选通道，同一个 APK 可跑多档对比）。
     * 未带 extra 时保持现状；取值规则同 [applyTierFromSystemProperty]。
     */
    fun applyTierFromIntent(extras: android.os.Bundle?) {
        val raw = extras?.getString(EXTRA_TIER)?.trim()?.lowercase() ?: return
        forceTier = when (raw) {
            "agsl" -> GlassTier.AGSL
            "blur" -> GlassTier.BLUR
            "static" -> GlassTier.STATIC
            "auto" -> null
            else -> forceTier
        }
    }

    fun resetShaderCount() {
        shaderCreations = 0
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



/** AGSL 代码缓存：同一段 shader 全局只创建一次，避免切换时重复编译。 */
internal object GlassShaders {
    private val cache = HashMap<String, RuntimeShader>()

    fun agsl(code: String): RuntimeShader? {
        cache[code]?.let { return it }
        if (Build.VERSION.SDK_INT < 33) return null
        return try {
            RuntimeShader(code).also {
                GlassConfig.shaderCreations++
                cache[code] = it
            }
        } catch (_: Throwable) {
            null
        }
    }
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

/** 把平台 [RuntimeShader] 桥接成 Compose [ShaderBrush]。 */
private class AgslShaderBrush(
    private val shader: RuntimeShader,
    private val aberration: Float,
) : ShaderBrush() {
    override fun createShader(size: Size): android.graphics.Shader {
        // 绑定组件尺寸到 AGSL 的 `size` uniform（wip 原缺此绑定，默认 0 会 UV 除零；本次补全，非新增需求）。
        shader.setFloatUniform("size", size.width, size.height)
        // 边缘色散开关：1 = 选中片色散，0 = 普通玻璃无色散。
        shader.setFloatUniform("aberration", aberration)
        return shader
    }
}

// ---------- 表面组件 ----------

/**
 * 玻璃表面：四层材质叠在 [shape] 裁剪内。
 *
 * @param role 用途参数档（优先）；不传则按 [intensity] 别名映射。
 * @param tint 玻璃罩染色（默认白）；[base] 为不透明底色，实心按钮（accent 主钮 / FAB）保留它。
 * @param state 交互状态，驱动高光增强 / 常驻 / 亮度补偿。
 * @param content 表层内容（图标 / 文字）。
 */
@Composable
internal fun GlassSurface(
    mod: Modifier = Modifier,
    shape: Shape = CircleShape,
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

    // 高光带缓慢漂移（3.5s 一周期）；测试固定档位下漂移静止，便于出帧比对。
    val drift = rememberInfiniteTransition(label = "glass-drift")
    val driftX by drift.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(tween(3500, easing = LinearEasing)),
        label = "glass-drift-x",
    )

    // 按下高光扫过一次（380ms）；松开复位。
    val sweepAnim = remember { Animatable(0f) }
    LaunchedEffect(state) {
        if (state == GlassState.Pressed) {
            sweepAnim.snapTo(0f)
            sweepAnim.animateTo(1f, tween(380, easing = Motion.morph))
        } else {
            sweepAnim.snapTo(0f)
        }
    }

    // AGSL shader（全局复用，只创建一次）。
    val shader = remember(tier) { if (tier == GlassTier.AGSL) GlassShaders.agsl(AGSL_GLASS) else null }

    // 选中态高光常驻；按下态高光 / 亮度补偿增强。
    val highlightAlpha = when (state) {
        GlassState.Selected -> spec.highlight * 1.15f
        GlassState.Pressed -> spec.highlight * 1.35f
        GlassState.Dragging -> spec.highlight * 1.25f
        GlassState.Idle -> spec.highlight
    }
    // STATIC（<31）自绘白罩抬到 0.35–0.5 区间；其余档位用规格白罩。
    val whiteAlpha = when {
        tier == GlassTier.STATIC -> 0.40f
        state == GlassState.Pressed -> (spec.whiteAlpha + 0.04f).coerceAtMost(0.20f)
        else -> spec.whiteAlpha
    }
    val blurPx = with(density) { spec.blurDp.toPx() }

    Box(
        mod
            .clip(shape)
            .then(
                // 背景模糊：半径按用途档，裁剪在组件自身形状内；绝不对整屏施加 blur。
                if (tier == GlassTier.BLUR && Build.VERSION.SDK_INT >= 31 && blurPx > 0f) {
                    Modifier.graphicsLayer {
                        renderEffect = RenderEffect.createBlurEffect(
                            blurPx, blurPx,
                            android.graphics.Shader.TileMode.CLAMP,
                        ).asComposeRenderEffect()
                    }
                } else Modifier,
            ),
    ) {
        // ① 实心底色（实心按钮保留 accent 等原色）
        if (base != Color.Transparent) {
            Box(Modifier.fillMaxSize().background(base))
        }
        // ① 半透明白纵向渐变（上亮下轻）
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colors = listOf(
                        tint.copy(alpha = whiteAlpha.coerceAtMost(1f)),
                        tint.copy(alpha = (whiteAlpha * 0.72f).coerceAtMost(1f)),
                    ),
                ),
            ),
        )
        // ④ AGSL 折射 / 色散层（API 33+；其余档位跳过）
        if (tier == GlassTier.AGSL && shader != null) {
            Box(Modifier.fillMaxSize().background(
                AgslShaderBrush(shader, if (spec.chromaticAberration) 1f else 0f),
            ))
        }
        // ② 1dp 亮边：上白亮、下暗（模拟折射边缘）；lens.height 压到 ≤ 最小圆角，防止破形。
        Canvas(Modifier.fillMaxSize()) {
            val outline = shape.createOutline(size, LayoutDirection.Ltr, density)
            val minR = outline.minCornerRadiusPx()
            val lensH = spec.lensHeight.toPx().coerceAtMost(minR.coerceAtLeast(0f))
            val edgeBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = spec.edgeAlpha),
                    Tok.hair.copy(alpha = spec.edgeAlpha * 0.55f),
                ),
            )
            drawOutline(
                outline = outline,
                brush = edgeBrush,
                alpha = 1f,
                style = Stroke(width = 1.dp.toPx()),
            )
            // 顶部透镜带：高度受 lensH 约束，落在圆角以内。
            if (lensH > 0f) {
                drawOutline(
                    outline = outline,
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = spec.edgeAlpha * 0.5f),
                        lensH / size.height.coerceAtLeast(1f) to Color.Transparent,
                    ),
                    style = Stroke(width = lensH),
                )
            }
        }
        // ②′ STATIC（<31）内部投影：上暗下亮的内描边，补足低版本层次，避免白块 / 灰块。
        if (tier == GlassTier.STATIC) {
            Canvas(Modifier.fillMaxSize()) {
                val outline = shape.createOutline(size, LayoutDirection.Ltr, density)
                val shadowBrush = Brush.verticalGradient(
                    0f to Tok.hair.copy(alpha = 0.30f),
                    0.5f to Color.Transparent,
                    1f to Color.White.copy(alpha = 0.22f),
                )
                drawOutline(
                    outline = outline,
                    brush = shadowBrush,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
        // ③ 对角镜面高光带：漂移 + 按下扫过一次；选中常驻；带宽取 lens.width。
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (highlightAlpha <= 0.01f) return@Canvas
            val bandW = spec.lensWidth.toPx().coerceAtMost(w * 0.5f)
            val progress = driftX + sweepAnim.value
            val bandX = -bandW + progress * (w + bandW * 2f)
            val bandBrush = Brush.horizontalGradient(
                0f to Color.White.copy(alpha = 0f),
                0.5f to Color.White.copy(alpha = highlightAlpha),
                1f to Color.White.copy(alpha = 0f),
                startX = bandX,
                endX = bandX + bandW,
            )
            val cx = w / 2f
            val cy = h / 2f
            drawContext.canvas.save()
            drawContext.canvas.translate(cx, cy)
            drawContext.canvas.rotate(24f)
            drawContext.canvas.translate(-cx, -cy)
            drawRect(
                brush = bandBrush,
                topLeft = Offset(bandX, -h * 0.2f),
                size = Size(bandW, h * 1.2f),
            )
            drawContext.canvas.restore()
        }
        // 按下亮度补偿 +6%（白色罩层）
        if (state == GlassState.Pressed) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)))
        }
        content()
    }
}

// ---------- 底栏选中片 ----------

/**
 * 底栏液态选中片。
 *
 * 液态过渡由外部给 [morph]（0=在旧 tab，1=落在新 tab）：
 * - 位置在旧 / 新槽位间按 [Motion.morph] 插值；
 * - 宽度随速度在行程中段短暂拉伸，落定前轻微回弹；
 * - **禁止淡入淡出跨位**：整段位移由同一条 420ms cubic-bezier 驱动。
 *
 * @param count tab 总数；[selected] 当前槽位；[from] 过渡起点槽位（静止时与 selected 相同）。
 * @param morph 0..1 过渡进度，生产由 animateFloatAsState 驱动，测试可给固定值出帧。
 */
@Composable
internal fun GlassTabIndicator(
    count: Int,
    selected: Int,
    morph: Float,
    from: Int = selected,
    mod: Modifier = Modifier,
    intensity: GlassIntensity = GlassIntensity.Heavy,
) {
    val density = LocalDensity.current
    var containerW by remember { mutableStateOf(0) }

    val slotW = if (containerW > 0) containerW.toFloat() / count else 0f
    val padFrac = 0.07f
    val eased = Motion.morph.transform(morph.coerceIn(0f, 1f))

    val xFrom = from * slotW + slotW * padFrac
    val xTo = selected * slotW + slotW * padFrac
    val x = androidx.compose.ui.util.lerp(xFrom, xTo, eased)
    val baseW = slotW * (1f - padFrac * 2f)

    // 速度代理：行程中段拉伸（sin π·morph），峰值 ×1.14（液态拉伸带 1.08~1.15）；末端回落并轻微回弹。
    val stretch = sin(PI * morph.coerceIn(0f, 1f)).toFloat() * 0.14f
    val rebound = if (morph > 0.86f) {
        -0.05f * sin(PI * (morph - 0.86f) / 0.14f).toFloat()
    } else 0f
    val widthFactor = 1f + stretch + rebound

    Box(mod.onGloballyPositioned { containerW = it.size.width }) {
        if (containerW > 0) {
            val pillW = baseW * widthFactor
            GlassSurface(
                mod = Modifier
                    .offset { IntOffset(x.roundToInt(), 0) }
                    .width(with(density) { pillW.toDp() })
                    .fillMaxHeight(),
                shape = RoundedCornerShape(50),
                role = GlassRole.TabIndicator,
                state = GlassState.Selected,
            ) {}
        }
    }
}

/**
 * AGSL 玻璃片：中心轻微提亮，边缘按 UV 距离做假折射与轻微色散。
 * 仅 API 33+ 由 [GlassShaders] 编译；字符串集中在此，便于缓存与单测复用。
 */
private const val AGSL_GLASS = """
uniform float2 size;
uniform float aberration;
float2 uv() { return gl_FragCoord.xy / size; }
float4 main() {
    float2 p = uv();
    float2 d = p - 0.5;
    float r = length(d);
    float edge = smoothstep(0.5, 0.32, r);
    float3 tint = mix(float3(0.96, 0.97, 0.99), float3(1.0), edge);
    float3 disp = float3(0.012, -0.006, -0.012) * aberration * (1.0 - edge);
    return float4(tint + disp, 0.14);
}
"""

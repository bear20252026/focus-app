package com.focus.app.ui.common

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.focus.app.core.FileStore
import com.focus.app.core.Motion
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorFilter
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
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
 * @param whiteAlpha 白罩基准 alpha（AGSL/BLUR 档；STATIC 档另抬到 0.35–0.5 区间）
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

    /** 着色器实际创建次数（同一段代码全局复用一份）。 */
    @Volatile
    var shaderCreations: Int = 0

    /**
     * 采样摘除开关（默认关闭）。**只影响 backdrop 录制 / 采样与玻璃绘制**：为 true 时
     * [AppShell] 不建 `rememberLayerBackdrop()`、`LocalBackdrop` 传 null、不挂 `layerBackdrop`；
     * 尺寸、间距、动画、颜色与布局一律原样保留。生产路径恒为真采样。
     *
     * 两个来源（任一命中即置位；未带值保持现状）：
     * - 启动 Intent extra `glass_backdrop=off`（CI 出图对照通道，见 [applyBackdropFromIntent]）；
     * - 系统属性 `focus.glass.backdrop=off`（见 [applyBackdropFromSystemProperty]，读不到就忽略）。
     */
    @Volatile
    var backdropDisabled: Boolean = false

    /** 启动 Intent extra 键：`adb shell am start --es glass_tier static` 强制档位。 */
    const val EXTRA_TIER = "glass_tier"

    /** JVM 系统属性 / 环境变量键：`-Dfocus.glass.tier=static` 或环境变量同名。 */
    const val PROP_TIER_KEY = "focus.glass.tier"

    /** 启动 Intent extra 键：`adb shell am start --es glass_backdrop off` 摘除采样链。 */
    const val EXTRA_BACKDROP = "glass_backdrop"

    /** 系统属性 / JVM 属性 / 环境变量键：`focus.glass.backdrop=off` 摘除采样链。 */
    const val PROP_BACKDROP_KEY = "focus.glass.backdrop"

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

    /** 反射读 Android 系统属性 `android.os.SystemProperties`；读不到回退 JVM 属性 / 环境变量。 */
    private fun readSystemProperty(prop: String): String? = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val get = cls.getMethod("get", String::class.java, String::class.java)
        get.invoke(null, prop, "") as? String
    }.getOrNull() ?: System.getProperty(prop) ?: System.getenv(prop)

    /**
     * 从系统属性（回退 JVM 属性 / 环境变量）解析采样摘除开关。
     * 取值 `off` 禁用采样；`on` / 空 / null 恢复；无法识别保持现状。返回解析后实际开关。
     */
    fun applyBackdropFromSystemProperty(prop: String = PROP_BACKDROP_KEY): Boolean {
        val raw = readSystemProperty(prop)?.trim()?.lowercase() ?: return backdropDisabled
        // 未设置（空 / null）不得覆盖 Intent 通道已置位的状态；只有显式 on 才恢复。
        backdropDisabled = when (raw) {
            "off" -> true
            "on" -> false
            else -> backdropDisabled
        }
        return backdropDisabled
    }

    /**
     * 从启动 Intent extra 解析采样摘除开关（CI 出图对照通道）。
     * 未带 extra 时保持现状；`off` 禁用，`on` 恢复，其余保持现状。
     */
    fun applyBackdropFromIntent(extras: android.os.Bundle?) {
        val raw = extras?.getString(EXTRA_BACKDROP)?.trim()?.lowercase() ?: return
        backdropDisabled = when (raw) {
            "off" -> true
            "on" -> false
            else -> backdropDisabled
        }
    }

    fun resetShaderCount() {
        shaderCreations = 0
    }

    /**
     * 熔断开关：一旦判定「玻璃绘制把进程打崩」，本次运行全程跳过 `drawBackdrop`，
     * 退化为纯色半透明底（不影响布局与可用性）。
     *
     * 只在 [checkPanic] 里置位；**不跨版本生效**——升级后自动重试，避免一次崩溃永久失去玻璃。
     */
    @Volatile
    var panicDisabled: Boolean = false
        private set

    private const val PANIC_KEY = "glass_panic_disabled"
    private const val PANIC_VERSION = "glass_panic_version"

    /**
     * 启动早期调用（早于 setContent）。
     *
     * 判定依据：上次崩溃栈里出现圆角 NaN（`Corner size in Px can't be negative`）或采样相关帧。
     * 命中则**当前版本**熔断并把崩溃文件清掉，防止「一开就崩 → 弹窗 → 再崩」的死循环；
     * 升级到别的 versionCode 后自动解除，给修复后的代码一次机会。
     *
     * 持久化走 core 的 [FileStore]（文件存储，core 所有），ui 层不直接碰平台偏好设置。
     * 版本号取已安装 APK 的 `longVersionCode`（清单 versionCode，来自 build.gradle.kts 的 versionCode；
     * 本工程未开启 BuildConfig 生成，packageManager 是当前可用的版本号来源）。
     */
    fun checkPanic(ctx: android.content.Context) {
        val version = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
        }.getOrDefault(0L)
        val store = FileStore(ctx)

        val disabled = store.getBoolean(PANIC_KEY, false)
        val disabledVersion = store.getInt(PANIC_VERSION, -1).toLong()
        if (disabled && disabledVersion == version) {
            panicDisabled = true
            android.util.Log.w(
                "Glass",
                "glass panic active for versionCode $version; backdrop disabled as last-resort fallback",
            )
            return
        }
        // 新版本：解除上一次的熔断，给修复后的代码一次机会。
        if (disabled && disabledVersion != version) {
            store.putBoolean(PANIC_KEY, false)
            store.putInt(PANIC_VERSION, -1)
        }

        val crashText = runCatching { com.focus.app.core.CrashLog.file(ctx).readText() }.getOrNull()
            ?: return
        val glassCrash = crashText.contains("Corner size in Px") ||
            crashText.contains("drawBackdrop") ||
            crashText.contains("GlassSurface") ||
            crashText.contains("Glass.kt")
        if (!glassCrash) return

        panicDisabled = true
        store.putBoolean(PANIC_KEY, true)
        store.putInt(PANIC_VERSION, version.toInt())
        android.util.Log.w(
            "Glass",
            "glass panic engaged: last crash matched glass signature; " +
                "backdrop disabled until version upgrade (root cause rounded off, panic is fallback only)",
        )
        runCatching { com.focus.app.core.CrashLog.file(ctx).delete() }
    }
}

// ---------- 采样源下传（CompositionLocal） ----------

/**
 * 内容层创建并录制的 [LayerBackdrop]；浮层 / 玻璃表面从这里取身后画面。
 * 为 null 表示当前子树不在采样源之内（预览 / 单测兜底），此时退化为低 alpha 白罩，不采样整屏。
 */
val LocalBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

// ---------- effects 计划（纯函数，便于单测与防回退） ----------

/** 玻璃表面按顺序施加到身后采样画面的效果算子。 */
internal enum class GlassOp { COLOR_FILTER, BLUR, LENS }

/**
 * 档位 → 效果序列（纯函数，不依赖 Compose 运行时，可在 JVM 单测中断言顺序）。
 *
 * - AGSL / BLUR：先染色（白罩 / 主题染色），再背景模糊，最后透镜折射；顺序固定。
 * - STATIC（<31，无 RenderEffect / 运行时着色器）：只做染色白罩，不含 BLUR / LENS；
 *   层次由高光 / 内阴影补足，基底透明仍透出身后内容。
 */
internal fun glassOps(tier: GlassTier): List<GlassOp> = when (tier) {
    GlassTier.AGSL, GlassTier.BLUR -> listOf(GlassOp.COLOR_FILTER, GlassOp.BLUR, GlassOp.LENS)
    GlassTier.STATIC -> listOf(GlassOp.COLOR_FILTER)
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

/**
 * 百分比角原型：`RoundedCornerShape(50)`（Int 实参走 percent 重载）的四角即百分比角。
 *
 * 当前 Compose 线（foundation 1.13.1）的百分比角实现为 internal（`PercentCornerSize`），
 * 外部包无法直接 `is` 引用；这里从公开工厂取一个原型角，后续按类身份（[Class] 同一性）比对，
 * 判断依据仍是真实类型，不按形状名 / 字符串猜测。
 */
private val percentCornerClass: Class<out CornerSize> =
    RoundedCornerShape(50).topStart.javaClass

/**
 * 全站唯一的形状安全转换点：把「按尺寸百分比换算」的圆角（[CircleShape] / 四角含百分比角的
 * [CornerBasedShape]）统一换成绝对圆角 999.dp。
 *
 * 背景：`CircleShape` 即 `RoundedCornerShape(percent = 50)`，半径 = 尺寸 × 百分比；在尺寸为 0 /
 * 无限约束的测量阶段（`Size.Unspecified` / `Size.Infinity`）换算会得到 NaN，Path / Shader 拿到
 * NaN 直接抛异常。传入 `drawBackdrop` 前必须在此收口，调用点不得各自重复判型。
 */
internal fun Shape.toBackdropSafe(): Shape = when {
    // CircleShape 是顶层单例 val（内部即 percent=50 的 RoundedCornerShape），用引用同一性判断。
    this === CircleShape -> RoundedCornerShape(999.dp)
    this is CornerBasedShape && listOf(topStart, topEnd, bottomEnd, bottomStart)
        .any { it.javaClass === percentCornerClass } -> RoundedCornerShape(999.dp)
    else -> this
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

/** 颜色相对亮度（0..1，Rec.601 加权；纯函数，不依赖 Compose 运行时，可在 JVM 单测中断言）。 */
internal fun colorLuminance(c: Color): Float =
    (0.299f * c.red + 0.587f * c.green + 0.114f * c.blue).coerceIn(0f, 1f)

/** 采样不可用时深色基底降级罩的 alpha（低 alpha 白罩，不压暗身后内容）。 */
internal const val FALLBACK_VEIL_ALPHA: Float = 0.18f

/**
 * 采样源不可用（[LocalBackdrop] 为 null / panic 熔断）时的兜底实心基底。
 *
 * 背景：真机 / 预览 / 单测下采样层缺失时，若仍把深色实心 base（如墨黑 [Tok.ink]）画上，
 * 无身后内容可透，整块就是一屏黑块。这里收口：**深色基底绝不画黑**，一律降级为低 alpha
 * 白罩；浅色 / 主题色基底保留但 alpha 压到 0.25 以内，避免实色块盖住身后内容。
 *
 * 纯函数：入参颜色、出参颜色均可在 JVM 单测中断言亮度 > 0.8。
 */
internal fun glassFallbackBase(base: Color, tint: Color): Color {
    if (base == Color.Transparent) return tint
    return if (colorLuminance(base) < 0.5f) {
        tint.copy(alpha = FALLBACK_VEIL_ALPHA)
    } else {
        base.copy(alpha = base.alpha.coerceAtMost(0.22f))
    }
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

    // STATIC（<31）自绘白罩抬到 0.35–0.5 区间；其余档位用规格白罩。
    val veilAlpha = when {
        tier == GlassTier.STATIC -> 0.40f
        state == GlassState.Pressed -> (spec.whiteAlpha + 0.04f).coerceAtMost(0.20f)
        else -> spec.whiteAlpha
    }
    val blurPx = with(density) { spec.blurDp.toPx() }
    val lensWidthPx = with(density) { spec.lensWidth.toPx() }
    val lensHeightPx = with(density) { spec.lensHeight.toPx() }
    val ops = glassOps(tier)

    // 采样链是否存活：源非空且未被 panic 熔断。任一不满足走兜底分支，不碰 drawBackdrop。
    val backdropLive = source != null && !GlassConfig.panicDisabled
    // 兜底基底：无采样时深色 base 降级为白罩（见 [glassFallbackBase]），绝不画黑。
    val effectiveBase = if (backdropLive) base else glassFallbackBase(base, tint)

    val glassMod = if (backdropLive) {
        Modifier.drawBackdrop(
            backdrop = source,
            // 形状已在组合期过 [toBackdropSafe] 收口为绝对圆角，尺寸为 0 / 无限约束时不会再算 NaN。
            shape = { safeShape },
            effects = {
                // ① 染色白罩（先染色，低 alpha；仍透出身后采样）
                colorFilter(ColorFilter.tint(tint.copy(alpha = veilAlpha), BlendMode.SrcOver))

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
            highlight = { if (state == GlassState.Pressed || state == GlassState.Selected) Highlight.Plain else Highlight.Default },
            shadow = { Shadow.Default },
            innerShadow = { InnerShadow.Default },
        )
    } else {
        // 无采样源（预览 / 单测兜底）：低 alpha 白罩，不模糊、不采样整屏。
        Modifier.background(tint.copy(alpha = veilAlpha))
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
    val x = lerp(xFrom, xTo, eased)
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
                shape = RoundedCornerShape(999.dp),
                role = GlassRole.TabIndicator,
                state = GlassState.Selected,
            ) {}
        }
    }
}

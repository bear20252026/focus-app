package com.focus.app.ui.glass


import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.pm.PackageInfoCompat
import com.focus.app.core.PanicFlags
import com.kyant.backdrop.backdrops.LayerBackdrop

/**
 * 玻璃采样源与全局熔断 / 配置状态（自 [Glass.kt] 拆出，行为不变）。
 *
 * - [GlassConfig]：档位强制覆盖、采样摘除开关、panic 熔断；
 * - [LocalBackdrop]：内容层录制的 [LayerBackdrop] 下传给浮层与玻璃表面。
 */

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
     * 纯函数：解析档位字符串。取值 agsl / blur / static（大小写不敏感）；
     * `auto` / 空 / `null` 解除强制（返回 null）；无法识别的值保持 [current] 不动。
     */
    fun parseTier(raw: String?, current: GlassTier?): GlassTier? = when (raw?.trim()?.lowercase()) {
        "agsl" -> GlassTier.AGSL
        "blur" -> GlassTier.BLUR
        "static" -> GlassTier.STATIC
        "auto", "", "null" -> null
        else -> current
    }

    /**
     * 纯函数：解析采样摘除字符串。`off` 禁用，`on` 恢复；其余保持 [current] 不动。
     */
    fun parseBackdrop(raw: String?, current: Boolean): Boolean = when (raw?.trim()?.lowercase()) {
        "off" -> true
        "on" -> false
        else -> current
    }

    /**
     * 从 JVM 系统属性（回退环境变量）解析档位并覆盖 [forceTier]。
     * 返回解析后实际生效的强制档位（null = 按系统自选）。
     */
    fun applyTierFromSystemProperty(prop: String = PROP_TIER_KEY): GlassTier? {
        val raw = System.getProperty(prop) ?: System.getenv(prop)
        forceTier = parseTier(raw, forceTier)
        return forceTier
    }

    /**
     * 从启动 Intent extra 解析档位（CI 出图首选通道，同一个 APK 可跑多档对比）。
     * 未带 extra 时保持现状；取值规则同 [applyTierFromSystemProperty]。
     */
    fun applyTierFromIntent(extras: android.os.Bundle?) {
        forceTier = parseTier(extras?.getString(EXTRA_TIER), forceTier)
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
        backdropDisabled = parseBackdrop(raw, backdropDisabled)
        return backdropDisabled
    }

    /**
     * 从启动 Intent extra 解析采样摘除开关（CI 出图对照通道）。
     * 未带 extra 时保持现状；`off` 禁用，`on` 恢复，其余保持现状。
     */
    fun applyBackdropFromIntent(extras: android.os.Bundle?) {
        backdropDisabled = parseBackdrop(extras?.getString(EXTRA_BACKDROP), backdropDisabled)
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

    /**
     * 启动早期调用（必须在玻璃组合挂载前完成，且在 IO 线程调用：会读取崩溃现场文件）。
     *
     * 判定依据：上次崩溃栈命中玻璃签名（圆角 NaN `Corner size in Px` / AGSL /
     * `com.kyant.backdrop` / `RenderEffect` / `RuntimeShader`）。
     * 命中则**当前版本**熔断；熔断态由 [PanicFlags] 按版本持久化记录，升级到别的 versionCode 后自动解除，
     * 给修复后的代码一次机会。不再删除崩溃现场文件，避免抢在 [CrashLog] 弹窗前清掉记录。
     *
     * 持久化走 core 的 [PanicFlags]（core 所有），ui 层不直接构造第二份持久化存储。
     * 版本号经 `PackageInfoCompat.getLongVersionCode` 读取（API 24–27 回退整型 versionCode；
     * 本工程未开启 BuildConfig 生成，packageManager 是当前可用的版本号来源）。
     */
    fun checkPanic(ctx: android.content.Context) {
        // PackageInfoCompat.getLongVersionCode 在 API 24–27 上回退 versionCode 整型，
        // 避免直读 longVersionCode（API 28 才加入）在旧设备上拿到 0 导致熔断永久不解除。
        val version = runCatching {
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            PackageInfoCompat.getLongVersionCode(info)
        }.getOrDefault(0L)
        val flags = PanicFlags.fromContext(ctx)

        if (flags.isActive(version)) {
            panicDisabled = true
            android.util.Log.w(
                "Glass",
                "glass panic active for versionCode $version; backdrop disabled as last-resort fallback",
            )
            return
        }
        // 新版本：解除上一次的熔断，给修复后的代码一次机会。
        if (flags.disabledForOtherVersion(version)) {
            flags.clear()
        }

        val crashText = runCatching { com.focus.app.core.CrashLog.file(ctx).readText() }.getOrNull()
            ?: return
        if (!isGlassPanicSignature(crashText)) return

        panicDisabled = true
        flags.engage(version)
        android.util.Log.w(
            "Glass",
            "glass panic engaged: last crash matched glass signature; " +
                "backdrop disabled until version upgrade (root cause rounded off, panic is fallback only)",
        )
        // 不删除 last.txt：熔断态已由 PanicFlags 按版本记录；提前删现场会抢在
        // CrashLog.showLastIfAny() 读取之前清掉记录，真实崩溃反而看不到弹窗。
    }

    /**
     * 玻璃熔断签名：覆盖背景自身的圆角 NaN、AGSL / RuntimeShader 着色器异常、
     * backdrop 渲染栈帧与 RenderEffect GPU 绘制崩溃。
     * 仍不匹配泛化的 `GlassSurface` / `Glass.kt` / `drawBackdrop` 子串——
     * [GlassSurface] 包裹任意子组合 lambda，子级无关崩溃（空指针、状态错误等）
     * 不应触发玻璃熔断。
     */
    internal fun isGlassPanicSignature(text: String): Boolean {
        return text.contains("Corner size in Px") ||
            text.contains("AGSL") ||
            text.contains("com.kyant.backdrop") ||
            text.contains("RenderEffect") ||
            text.contains("RuntimeShader")
    }
}

// ---------- 采样源下传（CompositionLocal） ----------

/**
 * 内容层创建并录制的 [LayerBackdrop]；浮层 / 玻璃表面从这里取身后画面。
 * 为 null 表示当前子树不在采样源之内（预览 / 单测兜底），此时退化为低 alpha 白罩，不采样整屏。
 */
val LocalBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

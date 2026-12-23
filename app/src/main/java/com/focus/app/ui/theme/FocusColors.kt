package com.focus.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.focus.app.domain.model.ThemeMode
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 主题色板（#13 §5.2 dark-aware Palette）：六项由 [Palette.of] 从主题色 + 明暗标志推导，
 * 界面不得自行算色。旧 `SettingsRepository.palette`（恒浅色混合）已移除；板只在 [FocusTheme]
 * 组合期按 `accentHex + dark` 构建。
 */
/** 安全解析 #RGB / #RRGGBB；损坏 / 越界返回 null（调用方回退默认色，绝不让 substring 崩溃）。 */
internal fun parseHexRgb(raw: String?): Triple<Int, Int, Int>? {
    val h = raw?.trim()?.removePrefix("#") ?: return null
    val full = when (h.length) {
        3 -> h.map { "$it$it" }.joinToString("")
        6 -> h
        else -> return null
    }
    if (!full.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    return Triple(
        full.substring(0, 2).toIntOrNull(16) ?: return null,
        full.substring(2, 4).toIntOrNull(16) ?: return null,
        full.substring(4, 6).toIntOrNull(16) ?: return null,
    )
}

data class Palette(
    val accent: Color,
    val accentDark: Color,
    val accentMid: Color,
    val accentRing: Color,
    val accentLight: Color,
    val onAccent: Color,
    val accentShadow: Color,
) {
    companion object {
        private const val DEFAULT_HEX = "#55A5F8"

        /** WCAG 相对亮度（sRGB → 线性空间）。 */
        fun relativeLuminance(r: Int, g: Int, b: Int): Double {
            fun lin(c: Int): Double {
                val v = c / 255.0
                return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
        }

        /** WCAG 对比度比值（两端相对亮度 + 0.05 归一化）。 */
        fun contrastRatio(l1: Double, l2: Double): Double {
            val hi = max(l1, l2)
            val lo = if (l1 > l2) l2 else l1
            return (hi + 0.05) / (lo + 0.05)
        }

        /**
         * 算法照原型 hex2rgb / mixHex / applyTheme：accentDark 混黑 0.18；
         * accentMid / Ring / Light 混向目标表面——浅色混白(255)，深色混向暗卡 #1C1C1E；
         * onAccent 用 WCAG 相对亮度在白墨 / 深墨(#141414) 间取对比度更高者。
         */
        fun of(hex: String, dark: Boolean = false): Palette {
            val (r, g, b) = parseHexRgb(hex) ?: parseHexRgb(DEFAULT_HEX) ?: Triple(0x55, 0xA5, 0xF8)
            // 深色暗卡表面 #1C1C1E；浅色白 255。
            val tr = if (dark) 0x1C else 255
            val tg = if (dark) 0x1C else 255
            val tb = if (dark) 0x1E else 255
            fun mix(v: Int, t: Double, target: Int) = (v + (target - v) * t).roundToInt()
            val lum = relativeLuminance(r, g, b)
            val whiteLum = 1.0
            val darkLum = relativeLuminance(0x14, 0x14, 0x14)
            val on = if (contrastRatio(lum, darkLum) >= contrastRatio(lum, whiteLum)) {
                Color(0xFF141414)
            } else {
                Color.White
            }
            return Palette(
                accent = Color(r, g, b),
                accentDark = Color(mix(r, 0.18, 0), mix(g, 0.18, 0), mix(b, 0.18, 0)),
                accentMid = Color(mix(r, 0.72, tr), mix(g, 0.72, tg), mix(b, 0.72, tb)),
                accentRing = Color(mix(r, 0.80, tr), mix(g, 0.80, tg), mix(b, 0.80, tb)),
                accentLight = Color(mix(r, 0.90, tr), mix(g, 0.90, tg), mix(b, 0.90, tb)),
                onAccent = on,
                accentShadow = Color(r, g, b).copy(alpha = 0.35f),
            )
        }
    }
}

/** 取色唯一入口；任何界面强调色必须走 LocalPalette.current。 */
val LocalPalette = staticCompositionLocalOf<Palette> { error("Palette not provided via FocusTheme") }

/** 强调色分组：季节性 3 / 默认 10（含石墨 / 银灰中性色）/ 柔和 7，共 20 色。 */
enum class AccentGroup { SEASONAL, DEFAULT, SOFT }

private fun hexToColor(hex: String): Color {
    val (r, g, b) = parseHexRgb(hex) ?: Triple(0x55, 0xA5, 0xF8)
    return Color(r, g, b)
}

data class AccentColor(val hex: String, val group: AccentGroup) {
    /** 按当前明暗标志重建板：深色下 accentMid/Ring/Light 混向暗卡 #1C1C1E。 */
    fun palette(dark: Boolean): Palette = Palette.of(hex, dark = dark)

    /** 原始 hex 对应纯色（swatch / 预览用；不经过明暗混合）。 */
    val accentColor: Color get() = hexToColor(hex)
}

object AccentColors {
    /**
     * 全量强调色表（唯一来源）。索引 3 固定为默认蓝 #55A5F8；旧 v1 色表中的
     * 纯黑 / 纯白在浅 / 深底上不可见，已分别替换为石墨与银灰中性色；#EC6865 已恢复。
     */
    val ALL: List<AccentColor> = listOf(
        AccentColor("#F2994A", AccentGroup.SEASONAL),
        AccentColor("#5BC0BE", AccentGroup.SEASONAL),
        AccentColor("#8BC34A", AccentGroup.SEASONAL),
        AccentColor("#55A5F8", AccentGroup.DEFAULT),
        AccentColor("#7E17ED", AccentGroup.DEFAULT),
        AccentColor("#BC36E2", AccentGroup.DEFAULT),
        AccentColor("#E0406A", AccentGroup.DEFAULT),
        AccentColor("#EC6865", AccentGroup.DEFAULT),
        AccentColor("#EC8E43", AccentGroup.DEFAULT),
        AccentColor("#F2BB4B", AccentGroup.DEFAULT),
        AccentColor("#78B855", AccentGroup.DEFAULT),
        AccentColor("#1F2430", AccentGroup.DEFAULT),
        AccentColor("#DDE1E7", AccentGroup.DEFAULT),
        AccentColor("#7FB5F2", AccentGroup.SOFT),
        AccentColor("#6B70F6", AccentGroup.SOFT),
        AccentColor("#E56196", AccentGroup.SOFT),
        AccentColor("#A78BFA", AccentGroup.SOFT),
        AccentColor("#F4978E", AccentGroup.SOFT),
        AccentColor("#86C7A8", AccentGroup.SOFT),
        AccentColor("#F5C27A", AccentGroup.SOFT),
    )

    /** 默认强调色（首启 / 未知 hex 回退）：#55A5F8，位于 [ALL] 索引 3。 */
    val DEFAULT: AccentColor get() = ALL[3]

    /** Onboarding / 设置页展示的精选 12 色：按 hex 从 [ALL] 派生，绝不按原始旧索引对位。 */
    val ONBOARDING_SWATCHES: List<AccentColor> get() = LEGACY_HEXES.mapNotNull { raw ->
        val hex = normalizeLegacyHex(raw) ?: raw
        ALL.firstOrNull { it.hex.equals(hex, true) }
    }

    /** 旧 v1 色表（12 色）顺序；仅用于旧 `theme` 整数索引迁移，不再作为 UI 取色源。 */
    internal val LEGACY_HEXES: List<String> = listOf(
        "#55A5F8", "#7E17ED", "#BC36E2", "#E0406A", "#EC6865", "#EC8E43",
        "#F2BB4B", "#78B855", "#000000", "#7FB5F2", "#6B70F6", "#E56196",
    )

    /** 旧裸色 → 新表归一化映射（不可见黑白替换为可见中性色）。 */
    private val LEGACY_HEX_FIXUPS: Map<String, String> = mapOf(
        "#FFFFFF" to "#DDE1E7",
        "#000000" to "#1F2430",
    )

    /** 旧存储 hex 归一化：大小写 + 黑白替换；未命中返回 null。 */
    fun normalizeLegacyHex(raw: String?): String? {
        val v = raw?.trim().orEmpty()
        if (v.isEmpty()) return null
        val upper = v.uppercase().let { if (it.startsWith("#")) it else "#$it" }
        val fixed = LEGACY_HEX_FIXUPS[upper] ?: upper
        val (r, g, b) = parseHexRgb(fixed) ?: return null
        return "#%02X%02X%02X".format(r, g, b)
    }

    /** hex → 全量表索引；未知 / 损坏回退默认色索引 3。 */
    fun ofHex(hex: String): Int = ALL.indexOfFirst { it.hex.equals(hex, true) }.let {
        if (it >= 0) it else 3
    }

    /** hex → [AccentColor]；未知回退 [DEFAULT]。 */
    fun forHex(hex: String): AccentColor = ALL[ofHex(hex)]
}

// ---------- 明 / 暗中性色板（唯一颜色字面量来源；feature/screens 不得再写 Color(0x…)） ----------

private val DBg = Color(0xFF000000)
private val DCard = Color(0xFF1C1C1E)
private val DInk = Color(0xFFF2F2F4)
private val DSub = Color(0xFFA0A2A8)
private val DLine = Color(0xFF2C2C2E)
private val DStroke = Color(0xFF3A3C40)
private val DChipBg = Color(0xFF2C2C2E)
private val DDanger = Color(0xFFFF6B63)
private val DNavCircle = Color(0xFF1C1C1E)
private val DFaint = Color(0xFF8A8E96)
private val DFaintStrong = Color(0xFF92969E)
private val DMuted = Color(0xFF6E727A)
private val DPanel = Color(0xFF2C2C2E)
private val DPanelDeep = Color(0xFF3A3C40)
private val DUp = Color(0xFF65C466)
private val DHair = Color(0xFF383A3E)
private val DQuoteMark = Color(0xFF6E727A)
private val DQuoteText = Color(0xFFC7C9CE)
private val DIconCheck = Color(0xFF7A7E86)
private val DTrashFill = Color(0xFFD95F5F)
private val DChev = Color(0xFF6E727A)
private val DGoalRing = Color(0xFFF5A83C)
private val DGoalTrack = Color(0xFF4A3A28)
private val DGoalInner = Color(0xFF2B2620)
private val DGoalArc = Color(0xFFE8823C)
private val DGoalFill = Color(0xFF3A2E22)
private val DGoalNum = Color(0xFFF0A35A)
private val DAddSheetBg = Color(0xFF2C2C2E)
private val DPreviewTagBg = Color(0xFF332A20)
private val DWeekPillPast = Color(0x26FFFFFF)
private val DShareSheetTint = Color(0xFF2E3034)
private val DSheetHandle = Color(0xFF323235)
private val DActCompareTrack = Color(0xFF3A3C40)

/** 主题令牌：ThemeTokens = f(mode, accent)。所有页面只读令牌快照，不直写颜色。 */
data class ThemeTokens(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val ink: Color,
    val sub: Color,
    val line: Color,
    val stroke: Color,
    val chipBg: Color,
    val danger: Color,
    val navCircle: Color,
    val faint: Color,
    val faintStrong: Color,
    val muted: Color,
    val panel: Color,
    val panelDeep: Color,
    val up: Color,
    val hair: Color,
    val quoteMark: Color,
    val quoteText: Color,
    val iconCheck: Color,
    val trashFill: Color,
    val chev: Color,
    val goalRing: Color,
    val goalTrack: Color,
    val goalInner: Color,
    val goalArc: Color,
    val goalFill: Color,
    val goalNum: Color,
    val addSheetBg: Color,
    val previewTagBg: Color,
    val weekPillPast: Color,
    val shareSheetTint: Color,
    val sheetHandle: Color,
    val actCompareTrack: Color,
) {
    companion object {
        fun light() = ThemeTokens(
            dark = false, bg = Color(0xFFF2F2F7), card = Color(0xFFFFFFFF), ink = Color(0xFF000000),
            // sub 加深到 ≥4.5:1（旧 #87878B 仅 3.58:1）；faintStrong 同步加深以满足 AA。
            sub = Color(0xFF5C5D61), line = Color(0xFFE7E7E8), stroke = Color(0xFFEDEFF2),
            chipBg = Color(0xFFEBEBEC), danger = Color(0xFFDF433D), navCircle = Color(0xFFFFFFFF),
            faint = Color(0xFF9AA0A6), faintStrong = Color(0xFF82868C), muted = Color(0xFFC4C8CE),
            panel = Color(0xFFF3F4F6), panelDeep = Color(0xFFF0F1F4), up = Color(0xFF65C466),
            hair = Color(0xFFE6E8EC), quoteMark = Color(0xFF8E9095), quoteText = Color(0xFF54585E),
            iconCheck = Color(0xFFADADAD), trashFill = Color(0xFFEE7B7B), chev = Color(0xFFC3C7CD),
            goalRing = Color(0xFFF5A83C), goalTrack = Color(0xFFFBE7CE), goalInner = Color(0xFFFDF8F1),
            goalArc = Color(0xFFE8823C), goalFill = Color(0xFFFBEADB), goalNum = Color(0xFFE8823C),
            addSheetBg = Color(0xFFF3F4F6), previewTagBg = Color(0xFFFFE7D1),
            weekPillPast = Color(0xD9FFFFFF), shareSheetTint = Color(0xFFF4F8FF),
            sheetHandle = Color(0xFFDDE1E7), actCompareTrack = Color(0xFFDDE3EA),
        )

        fun dark() = ThemeTokens(
            dark = true, bg = DBg, card = DCard, ink = DInk, sub = DSub, line = DLine, stroke = DStroke,
            chipBg = DChipBg, danger = DDanger, navCircle = DNavCircle, faint = DFaint,
            faintStrong = DFaintStrong, muted = DMuted, panel = DPanel, panelDeep = DPanelDeep,
            up = DUp, hair = DHair, quoteMark = DQuoteMark, quoteText = DQuoteText, iconCheck = DIconCheck,
            trashFill = DTrashFill, chev = DChev, goalRing = DGoalRing, goalTrack = DGoalTrack,
            goalInner = DGoalInner, goalArc = DGoalArc, goalFill = DGoalFill, goalNum = DGoalNum,
            addSheetBg = DAddSheetBg, previewTagBg = DPreviewTagBg, weekPillPast = DWeekPillPast,
            shareSheetTint = DShareSheetTint, sheetHandle = DSheetHandle, actCompareTrack = DActCompareTrack,
        )
    }
}

/** 纯函数解析：mode=light→浅；dark→深；auto 按系统暗色。不预分配接收者 light()。 */
fun resolveThemeTokens(mode: ThemeMode, systemDark: Boolean): ThemeTokens = when (mode) {
    ThemeMode.LIGHT -> ThemeTokens.light()
    ThemeMode.DARK -> ThemeTokens.dark()
    ThemeMode.AUTO -> if (systemDark) ThemeTokens.dark() else ThemeTokens.light()
}

fun ThemeMode.isDark(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.AUTO -> systemDark
}

/** 兼容扩展：按 mode 解析主题令牌（与 [resolveThemeTokens] 同一纯函数）。 */
fun ThemeTokens.resolve(mode: ThemeMode, systemDark: Boolean): ThemeTokens =
    resolveThemeTokens(mode, systemDark)

/** 主题相关中性 / 强调派生色快照（明暗解析后的不可变结果）。 */
internal data class FocusColorTokens(
    val bg: Color,
    val card: Color,
    val ink: Color,
    val sub: Color,
    val line: Color,
    val stroke: Color,
    val chipBg: Color,
    val danger: Color,
    val navCircle: Color,
    val faint: Color,
    val faintStrong: Color,
    val muted: Color,
    val panel: Color,
    val panelDeep: Color,
    val up: Color,
    val hair: Color,
    val quoteMark: Color,
    val quoteText: Color,
    val iconCheck: Color,
    val trashFill: Color,
    val chev: Color,
    val goalRing: Color,
    val goalTrack: Color,
    val goalInner: Color,
    val goalArc: Color,
    val goalFill: Color,
    val goalNum: Color,
    val addSheetBg: Color,
    val previewTagBg: Color,
    val weekPillPast: Color,
    val shareSheetTint: Color,
    val sheetHandle: Color,
    val actCompareTrack: Color,
)

/** [ThemeTokens] → 不可变色快照（只搬运字段，不写新的 hex 字面量）。 */
internal fun ThemeTokens.toFocusColors(): FocusColorTokens = FocusColorTokens(
    bg = bg, card = card, ink = ink, sub = sub, line = line, stroke = stroke,
    chipBg = chipBg, danger = danger, navCircle = navCircle, faint = faint,
    faintStrong = faintStrong, muted = muted, panel = panel, panelDeep = panelDeep,
    up = up, hair = hair, quoteMark = quoteMark, quoteText = quoteText,
    iconCheck = iconCheck, trashFill = trashFill, chev = chev,
    goalRing = goalRing, goalTrack = goalTrack, goalInner = goalInner, goalArc = goalArc,
    goalFill = goalFill, goalNum = goalNum,
    addSheetBg = addSheetBg, previewTagBg = previewTagBg, weekPillPast = weekPillPast,
    shareSheetTint = shareSheetTint, sheetHandle = sheetHandle, actCompareTrack = actCompareTrack,
)

/** 不随明暗变化的固定配色（任务卡渐变端点 / 分享卡渐变 / 固定图标色）。 */
internal data class FocusFixedTokens(
    val iconCheck: Color,
    val trashFill: Color,
    val cardToday: Color,
    val cardDue: Color,
    val cardAll: Color,
    val cardDone: Color,
    val cardTodayTop: Color,
    val cardTodayBottom: Color,
    val cardDueTop: Color,
    val cardDueBottom: Color,
    val cardAllTop: Color,
    val cardAllBottom: Color,
    val cardDoneTop: Color,
    val cardDoneBottom: Color,
    val shareCardTop: Color,
    val shareCardBottom: Color,
    val fabBlue: Color,
) {
    companion object {
        fun fromStatic(): FocusFixedTokens = FocusFixedTokens(
            iconCheck = Color(0xFFADADAD),
            trashFill = Color(0xFFEE7B7B),
            cardToday = Color(0xFFF6D27F),
            cardDue = Color(0xFFCE6BE9),
            cardAll = Color(0xFFF3B381),
            cardDone = Color(0xFFB2B2B2),
            cardTodayTop = Color(0xFFF5CE75),
            cardTodayBottom = Color(0xFFF7D589),
            cardDueTop = Color(0xFFCC6BE9),
            cardDueBottom = Color(0xFFD078EB),
            cardAllTop = Color(0xFFF0AD72),
            cardAllBottom = Color(0xFFF3BB88),
            cardDoneTop = Color(0xFFAEAEAE),
            cardDoneBottom = Color(0xFFB7B7B7),
            shareCardTop = Color(0xFF67B1F9),
            shareCardBottom = Color(0xFF84C1FA),
            fabBlue = Color(0xFF54A4F8),
        )
    }
}

/** 一次性品牌色（不进 Tok）：设置屏通知 / 关于图标底与设置弹层幕布。 */
internal val BrandRed = Color(0xFFE8474C)

internal val SettingsSheetScrim = Color(0x33121418)

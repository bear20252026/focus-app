package com.focus.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.focus.app.domain.model.Lang

/**
 * 排版令牌树（#13 §1.6 单一设计令牌树）：字体族 / 字重 / 字距 / Material Typography 角色。
 * 字号尺寸在 [FocusSpacing] 快照内聚合，本文件只放字体族、字重与字距。
 */

/** 应用正文字体族：系统 sans + 系统 CJK 回退（离线安全，不打包静态 TTF）。 */
val AppSans: FontFamily = FontFamily.Default

/** 引语卡专用：衬线斜体（原型 Georgia, serif, italic），不要套 AppSans。 */
val QuoteFamily: FontFamily = FontFamily.Serif

// ---- 字重档位（唯一来源） ----
val w900: FontWeight = FontWeight(900)
val w800: FontWeight = FontWeight(800)
val w700: FontWeight = FontWeight(700)
val w600: FontWeight = FontWeight(600)
val w500: FontWeight = FontWeight(500)
val w400: FontWeight = FontWeight(400)

/** 字距（letter-spacing）静态快照（原型 CSS letter-spacing，px=sp）。 */
internal data class FocusTypeTokens(
    val lsH1: TextUnit,
    val lsH2: TextUnit,
    val lsCardTitle: TextUnit,
    val lsDayTtl: TextUnit,
    val lsSetTtl: TextUnit,
    val lsTsTime: TextUnit,
    val lsScNum: TextUnit,
    val lsPromo: TextUnit,
    val lsTsTitle: TextUnit,
    val lsClock: TextUnit,
    val lsQuoteMark: TextUnit,
    val lsQuoteBody: TextUnit,
    val lsStatLabel: TextUnit,
) {
    companion object {
        fun fromStatic(): FocusTypeTokens = FocusTypeTokens(
            lsH1 = 0.sp,
            lsH2 = 0.sp,
            lsCardTitle = 0.sp,
            lsDayTtl = 0.sp,
            lsSetTtl = 0.sp,
            lsTsTime = (-0.5).sp,
            lsScNum = (-0.3).sp,
            lsPromo = 0.sp,
            lsTsTitle = 0.sp,
            lsClock = (-0.3).sp,
            lsQuoteMark = (-4).sp,
            lsQuoteBody = 0.1.sp,
            lsStatLabel = 0.4.sp,
        )
    }
}

/** 静态字距角色枚举：与 [Type.spacing] 一一对应。 */
enum class LsRole { H1, CardTitle, DayTitle, StatNum, Clock, QuoteMark, QuoteBody, StatLabel }

/** 排版字号/字距辅助；屏幕只准取这里的值，不得自写 letterSpacing。 */
object Type {
    /** 英文 -0.2sp，中文 0（DEV_SPEC §9.5）。 */
    fun letterSpacing(lang: Lang): TextUnit = if (lang == Lang.EN) (-0.2).sp else 0.sp

    /** 静态字距角色（原型 CSS letter-spacing）；屏幕经本入口取，不得直写字距字面量。 */
    fun spacing(role: LsRole): TextUnit = FocusTypeTokens.fromStatic().run {
        when (role) {
            LsRole.H1 -> lsH1
            LsRole.CardTitle -> lsCardTitle
            LsRole.DayTitle -> lsDayTtl
            LsRole.StatNum -> lsScNum
            LsRole.Clock -> lsClock
            LsRole.QuoteMark -> lsQuoteMark
            LsRole.QuoteBody -> lsQuoteBody
            LsRole.StatLabel -> lsStatLabel
        }
    }
}

/** 整套 Material 排版角色映射到原型 CSS 字号 / 字重 / 字距；字体族固定 [AppSans]。 */
internal fun focusTypography(): Typography {
    val d = FocusDimensTokens.fromStatic()
    val t = FocusTypeTokens.fromStatic()
    return Typography(
        displayLarge = TextStyle(fontFamily = AppSans, fontWeight = w800, fontSize = d.h1, lineHeight = 43.2.sp, letterSpacing = t.lsH1),
        displayMedium = TextStyle(fontFamily = AppSans, fontWeight = w800, fontSize = d.onbH1),
        displaySmall = TextStyle(fontFamily = AppSans, fontWeight = w700, fontSize = d.dayTtl, letterSpacing = t.lsDayTtl),
        headlineLarge = TextStyle(fontFamily = AppSans, fontWeight = w700, fontSize = d.tsTitle, letterSpacing = t.lsTsTitle),
        headlineMedium = TextStyle(fontFamily = AppSans, fontWeight = w700, fontSize = d.h2, letterSpacing = t.lsH2),
        headlineSmall = TextStyle(fontFamily = AppSans, fontWeight = w600, fontSize = d.dHeadTitle, letterSpacing = t.lsCardTitle),
        titleLarge = TextStyle(fontFamily = AppSans, fontWeight = w600, fontSize = d.cardTitle, letterSpacing = t.lsCardTitle),
        titleMedium = TextStyle(fontFamily = AppSans, fontWeight = w500, fontSize = 17.sp),
        titleSmall = TextStyle(fontFamily = AppSans, fontWeight = w600, fontSize = d.taskTtl),
        bodyLarge = TextStyle(fontFamily = AppSans, fontWeight = w400, fontSize = d.body),
        bodyMedium = TextStyle(fontFamily = AppSans, fontWeight = w400, fontSize = d.fsSub),
        bodySmall = TextStyle(fontFamily = AppSans, fontWeight = w400, fontSize = 12.sp),
        labelLarge = TextStyle(fontFamily = AppSans, fontWeight = w600, fontSize = 18.sp),
        labelMedium = TextStyle(fontFamily = AppSans, fontWeight = w500, fontSize = 14.5.sp),
        labelSmall = TextStyle(fontFamily = AppSans, fontWeight = w500, fontSize = 11.sp),
    )
}

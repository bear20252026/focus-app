package com.focus.app.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import com.focus.app.R
import com.focus.app.core.Tok

/** 单个绘制部件：填充路径或描边路径；alpha 映射原型 opacity。
 *  仅作为改造前的原始 path 对照基准保留，不再参与渲染。 */
internal sealed interface Part {
    val alpha: Float
    val d: String

    data class Fill(
        override val d: String,
        override val alpha: Float = 1f,
        val color: Color? = null,
    ) : Part

    data class Stroke(
        override val d: String,
        val w: Float = 2f,
        override val alpha: Float = 1f,
        val cap: StrokeCap = StrokeCap.Round,
        val join: StrokeJoin = StrokeJoin.Round,
        val color: Color? = null,
    ) : Part
}

/** 圆形转 path（24 视口坐标）。 */
internal fun circ(cx: Float, cy: Float, r: Float): String =
    "M${cx - r} $cy a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 ${-2 * r} 0 Z"

/** 圆角矩形转 path（24 视口坐标）。 */
internal fun rrect(x: Float, y: Float, w: Float, h: Float, rx: Float): String {
    val r = rx.coerceAtMost(w / 2).coerceAtMost(h / 2)
    // 右上 / 右下圆角控制点必须落在右边线 x+w 上；旧实现误写成 x，圆角被拉折。
    return "M${x + r} $y H${x + w - r} Q${x + w} $y ${x + w} ${y + r} V${y + h - r} " +
        "Q${x + w} ${y + h} ${x + w - r} ${y + h} H${x + r} Q$x ${y + h} $x ${y + h - r} V${y + r} " +
        "Q$x $y ${x + r} $y Z"
}

/** 一个图层：[res] 为 res/drawable 下的 Vector Drawable；[fixed] = true 表示颜色已烤进 XML，
 *  不再随调用方 tint 重绘（固定白 / 固定主题色）；false 表示运行时用 tint 上色。 */
internal data class GlyphLayer(val res: Int, val fixed: Boolean)

/** 图标由一到两个图层叠加（混合图标：动态主层 + 固定细节层）。 */
internal data class GlyphSpec(val layers: List<GlyphLayer>)

/** 统一渲染器：几何全部来自 res/drawable 的 Vector Drawable（24dp 视口），随 size 等比缩放；
 *  [desc] 为无障碍标签（null=装饰性）。动态图层用 [ColorFilter.tint] 上调用方颜色，固定图层保持 XML 原色。 */
@Composable
internal fun Glyph(size: Dp, tint: Color, spec: GlyphSpec, desc: String? = null) {
    val mod = if (desc != null) Modifier.semantics { contentDescription = desc } else Modifier
    Box(Modifier.size(size).then(mod)) {
        spec.layers.forEach { layer ->
            Image(
                painter = painterResource(layer.res),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                colorFilter = if (layer.fixed) null else ColorFilter.tint(tint),
            )
        }
    }
}

/** 图标名 → Vector Drawable 图层映射（几何见对应 res/drawable/ic_*.xml）。 */
internal object GlyphRes {

    /** 方向性图标：其 Vector Drawable 已声明 `autoMirrored="true"`，RTL 下由系统水平镜像。 */
    internal val rtlMirroredGlyphs: Set<String> = setOf("Prev", "Next", "SkipPrev", "SkipNext")

    /** 该图标名是否随布局方向镜像（供单测 / 审计对齐资源声明）。 */
    internal fun isRtlMirroredGlyph(name: String): Boolean = name in rtlMirroredGlyphs

    val map: Map<String, GlyphSpec> = mapOf(
        "User" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_user, false))),
        "Grid" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_grid, false))),
        "Bars" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_bars, false))),
        "Lamp" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_lamp, false))),
        "Coffee" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_coffee, false))),
        "Calendar" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_calendar, false))),
        "Share" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_share, false))),
        "Plus" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_plus, false))),
        "Dots" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_dots, false))),
        "Tray" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_tray, false))),
        "CalDots" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_cal_dots, false))),
        "CheckCircle" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_check_circle, false))),
        "Check" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_check, false))),
        "Trash" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_trash, false))),
        "TrashFill" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_trash_fill, false))),
        "Prev" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_prev, false))),
        "Next" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_next, false))),
        "SkipPrev" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_skip_prev, false))),
        "SkipNext" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_skip_next, false))),
        "HourglassPlus" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_hourglass_plus, false))),
        "Play" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_play, false))),
        "Pause" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_pause, false))),
        "Search" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_search, false))),
        "X" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_x, false))),
        "XCircle" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_x_circle, false))),
        "Home" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_home, false))),
        "Tasks" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_tasks, false), GlyphLayer(R.drawable.ic_tasks_fx, false))),
        "Sort" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_sort, false))),
        "Pie" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_pie, false))),
        "Clock" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_clock, false))),
        "Book" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_book, false), GlyphLayer(R.drawable.ic_book_fx, false))),
        "Hourglass" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_hourglass, false))),
        "Bell" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_bell, false))),
        "Speaker" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_speaker, false))),
        "Sun" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_sun, false))),
        "Realtime" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_realtime, false))),
        "Alarm" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_alarm, false))),
        "Lock" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_lock, false))),
        "Access" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_access, false))),
        "Heart" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_heart, false))),
        "Star" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_star, false))),
        "Cloud" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_cloud, false))),
        "Bulb" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_bulb, false))),
        "Inbox" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_inbox, false))),
        "Mic" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_mic, false))),
        "Timeline" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_timeline, false))),
        "Sofa" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_sofa, false))),
        "Clipboard" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_clipboard, false))),
        "ChevronsUp" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_chevrons_up, false))),
        "ChevronsDown" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_chevrons_down, false))),
        "TrendFlat" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_trend_flat, false))),
        "ChevronDown" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_chevron_down, false))),
        "EditPanel" to GlyphSpec(listOf(GlyphLayer(R.drawable.ic_edit_panel, false))),
    )
}

/** 41+1 个图标的原始 path 数据（改造前对照基准，保留以便像素比对，不再被渲染使用）。 */
internal object Glyphs {
    val parts: Map<String, List<Part>> = mapOf(
        "User" to listOf(
            Part.Fill(circ(12f, 8f, 4f)),
            Part.Fill("M4 20c0-3.6 3.6-6 8-6s8 2.4 8 6v1H4z"),
        ),
        "Grid" to listOf(
            Part.Fill(rrect(3f, 3f, 8f, 8f, 2f)),
            Part.Fill(rrect(13f, 3f, 8f, 8f, 2f), .45f),
            Part.Fill(rrect(3f, 13f, 8f, 8f, 2f), .45f),
            Part.Fill(rrect(13f, 13f, 8f, 8f, 2f)),
        ),
        "Bars" to listOf(
            Part.Fill(rrect(3f, 13f, 4.6f, 8f, 1.6f)),
            Part.Fill(rrect(9.7f, 9f, 4.6f, 12f, 1.6f)),
            Part.Fill(rrect(16.4f, 4f, 4.6f, 17f, 1.6f)),
        ),
        "Lamp" to listOf(
            Part.Fill("M13.7 3.9a3 3 0 0 1 4.2 0l2.2 2.2a3 3 0 0 1 0 4.2l-2.3 2.3-6.4-6.4z"),
            Part.Fill("M10.6 7.6 6.2 12a1 1 0 0 0 0 1.4l .7 .7 -1.4 1.4 1.4 1.4 1.4 -1.4 .7 .7a1 1 0 0 0 1.4 0l 4.4 -4.4z", .75f),
            Part.Fill(rrect(8f, 20f, 8f, 2f, 1f)),
            Part.Fill(rrect(10.6f, 17f, 2.8f, 3.2f, .6f), .6f),
        ),
        "Coffee" to listOf(
            Part.Fill("M3 8h12v6.5A4.5 4.5 0 0 1 10.5 19h-3A4.5 4.5 0 0 1 3 14.5z"),
            Part.Fill("M16 9h2.2a2.8 2.8 0 0 1 0 5.6H16V9z", .6f),
            Part.Fill("M6 21h10v1.4H6zM8 5.4c .9 -.9 .9 -1.6 0 -2.4l 1 -1c1.5 1.4 1.5 3 0 4.4zM12.4 5.4c .9 -.9 .9 -1.6 0 -2.4l 1 -1c1.5 1.4 1.5 3 0 4.4z", .75f),
        ),
        "Calendar" to listOf(
            Part.Stroke(rrect(3f, 5f, 18f, 16f, 4f), w = 2f),
            Part.Stroke("M8 3v4M16 3v4M3 10h18", w = 2f),
        ),
        "Share" to listOf(
            Part.Stroke("M12 15V3M8 7l4-4 4 4", w = 2f),
            Part.Stroke("M5 13v6a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-6", w = 2f),
        ),
        "Plus" to listOf(Part.Stroke("M12 5v14M5 12h14", w = 2.4f)),
        "Dots" to listOf(
            Part.Fill(circ(5f, 12f, 1.8f)),
            Part.Fill(circ(12f, 12f, 1.8f)),
            Part.Fill(circ(19f, 12f, 1.8f)),
        ),
        // 实心托盘（设计稿 tasks-design「全部」卡）：底托实心圆角、顶部中央半圆缺口，
        // 上沿为梯形描边托盘边，内部两条横线。24 视口。
        "Tray" to listOf(
            Part.Fill("M5 13.3 H10.1 A2.25 2.25 0 0 0 13.9 13.3 H19 V17.5 Q19 20.2 16.3 20.2 H7.7 Q5 20.2 5 17.5 Z"),
            Part.Stroke("M9.1 9 L14.9 9 L19 13.3 L5 13.3 Z", w = 1.7f),
            Part.Fill(rrect(7.8f, 10.3f, 6.4f, 0.95f, 0.45f)),
            Part.Fill(rrect(7.4f, 11.9f, 7.2f, 0.95f, 0.45f)),
        ),
        // 点阵日历（设计稿「即将到期」卡）：圆角方框内 3/4/3 交错 10 个白点。
        "CalDots" to listOf(
            Part.Stroke(rrect(3.6f, 5.4f, 16.8f, 15f, 4.4f), w = 1.9f),
            Part.Fill(circ(10.7f, 9.7f, 1.05f)), Part.Fill(circ(13.3f, 9.7f, 1.05f)), Part.Fill(circ(16.1f, 9.7f, 1.05f)),
            Part.Fill(circ(7.9f, 12.5f, 1.05f)), Part.Fill(circ(10.7f, 12.5f, 1.05f)), Part.Fill(circ(13.3f, 12.5f, 1.05f)), Part.Fill(circ(16.1f, 12.5f, 1.05f)),
            Part.Fill(circ(7.9f, 15.3f, 1.05f)), Part.Fill(circ(10.7f, 15.3f, 1.05f)), Part.Fill(circ(13.3f, 15.3f, 1.05f)),
        ),
        "CheckCircle" to listOf(
            Part.Fill(circ(12f, 12f, 9.4f), color = Color.White),
            Part.Stroke("M7.8 12.2l2.9 2.9 5.5-5.8", w = 2.4f, color = Tok.iconCheck),
        ),
        "Check" to listOf(Part.Stroke("M4 12.5l5.5 5.5L20 6.5", w = 3f)),
        "Trash" to listOf(
            Part.Stroke("M4 7h16M9 7V5h6v2M6.5 7l1 12.2h9L17.5 7", w = 2f),
            Part.Stroke("M10 11v5M14 11v5", w = 2f),
        ),
        "TrashFill" to listOf(
            Part.Fill("M4 7h16v1.4H4zM9 4h6a1 1 0 0 1 1 1v2H8V5a1 1 0 0 1 1-1z", color = Tok.trashFill),
            Part.Fill("M6.4 9.4h11.2l-1 10.1a1.6 1.6 0 0 1-1.6 1.5H9a1.6 1.6 0 0 1-1.6-1.5z", color = Tok.trashFill),
        ),
        "Prev" to listOf(Part.Stroke("M15 5l-7 7 7 7", w = 2.4f)),
        "Next" to listOf(Part.Stroke("M9 5l7 7-7 7", w = 2.4f)),
        "Play" to listOf(Part.Fill("M7 4.5v15l13-7.5z")),
        "Pause" to listOf(
            Part.Fill(rrect(6f, 4f, 4.4f, 16f, 1.4f)),
            Part.Fill(rrect(13.6f, 4f, 4.4f, 16f, 1.4f)),
        ),
        "Search" to listOf(
            Part.Stroke(circ(11f, 11f, 7f), w = 2.2f),
            Part.Stroke("M16.5 16.5l4 4", w = 2.2f),
        ),
        "X" to listOf(Part.Stroke("M6 6l12 12M18 6 6 18", w = 2.4f)),
        "XCircle" to listOf(
            Part.Stroke("M6 6l12 12M18 6 6 18", w = 2f),
        ),
        "Home" to listOf(Part.Fill("M4 10.6 12 4l8 6.6V20a1 1 0 0 1-1 1h-4.6v-6h-4.8v6H5a1 1 0 0 1-1-1z")),
        // 任务列表（设计稿底栏选中态）：实心勾圈 + 右侧两短横 + 下方两长横。
        "Tasks" to listOf(
            Part.Fill(circ(7f, 7.2f, 4.5f)),
            Part.Stroke("M4.6 7.4l1.7 1.7 3.1-3.3", w = 1.6f, color = Color.White),
            Part.Stroke("M13.2 6.4h6.4", w = 1.8f),
            Part.Stroke("M13.2 11.8h6.4", w = 1.8f),
            Part.Stroke("M3.5 16.8h17", w = 1.8f),
            Part.Stroke("M3.5 21.2h17", w = 1.8f),
        ),
        "Sort" to listOf(Part.Stroke("M8 4v16M8 4 5 7M8 4l3 3M16 20V4M16 20l3-3M16 20l-3-3", w = 2f)),
        "Pie" to listOf(
            Part.Fill("M12 2a10 10 0 1 0 10 10h-9.4z"),
            Part.Fill("M13.6 2.2V11H22a10 10 0 0 0-8.4-8.8z", .55f),
        ),
        "Clock" to listOf(
            Part.Stroke(circ(12f, 12f, 9f), w = 2.2f),
            Part.Stroke("M12 7.5V12l3.2 2", w = 2.2f),
        ),
        "Book" to listOf(
            Part.Fill("M3 6.5A2.5 2.5 0 0 1 5.5 4H11v16H5.5A2.5 2.5 0 0 1 3 17.5z"),
            Part.Fill("M21 6.5A2.5 2.5 0 0 0 18.5 4H13v16h5.5a2.5 2.5 0 0 0 2.5-2.5z", .45f),
            Part.Stroke("M5.6 6.4h4M5.6 9.4h4M14.4 6.4h4M14.4 9.4h4", w = 1.1f, color = Color.White, alpha = .9f),
        ),
        "Hourglass" to listOf(Part.Stroke("M7 3h10M7 21h10M8 3v3.6c 0 1.4 .7 2.4 2 3.4l 4 4c 1.3 1 2 2 2 3.4V21M16 3v3.6c0 1.4-.7 2.4-2 3.4l-4 4c-1.3 1-2 2-2 3.4V21", w = 2f)),
        "Bell" to listOf(
            Part.Fill("M12 3a6 6 0 0 0-6 6v4l-2 4h16l-2-4V9a6 6 0 0 0-6-6z"),
            Part.Fill("M9.6 19a2.6 2.6 0 0 0 4.8 0z"),
        ),
        "Speaker" to listOf(
            Part.Fill("M4 9.5h3.4L13 5v14L7.4 14.5H4z"),
            Part.Stroke("M16.4 8.4a5 5 0 0 1 0 7.2M19 5.8a9 9 0 0 1 0 12.4", w = 2f),
        ),
        "Sun" to listOf(
            Part.Fill(circ(12f, 12f, 4.6f)),
            Part.Stroke("M12 2v2.4M12 19.6V22M2 12h2.4M19.6 12H22M4.9 4.9l1.7 1.7M17.4 17.4l1.7 1.7M19.1 4.9l-1.7 1.7M6.6 17.4l-1.7 1.7", w = 1.8f),
        ),
        "Realtime" to listOf(
            Part.Fill("M12 3a9 9 0 1 0 9 9h-2.2A6.8 6.8 0 1 1 12 5.2z"),
            Part.Stroke("M12 8v5h4", w = 2f),
        ),
        "Alarm" to listOf(
            Part.Stroke(circ(12f, 13f, 7f), w = 2f),
            Part.Stroke("M12 10v3.4l2.2 1.4M5 3.6 2.6 6M19 3.6 21.4 6", w = 2f),
        ),
        "Lock" to listOf(
            Part.Fill(rrect(4f, 10f, 16f, 11f, 3f)),
            Part.Stroke("M8 10V7.5a4 4 0 0 1 8 0V10", w = 2f),
        ),
        "Access" to listOf(
            Part.Fill(circ(12f, 4.6f, 2.4f)),
            Part.Fill("M4 9.6h16v2.2H4zM10.9 9.6h2.2v6l3 5.4h-2.6L11 16.6 8.5 21H5.9l3.8-6.2z"),
        ),
        "Heart" to listOf(Part.Fill("M12 21s-8-5-8-10.5A4.5 4.5 0 0 1 12 7a4.5 4.5 0 0 1 8 3.5C20 16 12 21 12 21z")),
        "Star" to listOf(Part.Fill("M12 3l 2.8 5.8 6.2 .9 -4.5 4.4 1 6.3L12 17.5 6.5 20.4l 1 -6.3L3 9.7l 6.2 -.9z")),
        "Cloud" to listOf(Part.Fill("M7 18h10.5a3.5 3.5 0 0 0 .3-7 5.5 5.5 0 0 0-10.6-1A4 4 0 0 0 7 18z")),
        "Bulb" to listOf(
            Part.Fill("M9 15.5a6.5 6.5 0 1 1 6 0V18H9z"),
            Part.Fill("M9.5 20h5v1.4h-5z"),
        ),
        "Inbox" to listOf(
            Part.Fill("M4 8a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v6h-4.4l-1.3 2h-4.6l-1.3-2H4z", .55f),
            Part.Fill("M4 14h4.6l1.3 2h4.2l1.3-2H20v3a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3z"),
        ),
        "Mic" to listOf(
            Part.Fill(rrect(9f, 2.5f, 6f, 11f, 3f)),
            Part.Stroke("M5.5 11.5a6.5 6.5 0 0 0 13 0", w = 2f),
            Part.Stroke("M12 18v3.5", w = 2f),
        ),
        "Clipboard" to listOf(
            Part.Fill(rrect(5f, 4.5f, 14f, 17f, 2.5f)),
            Part.Fill("M9 2.2h6a1.8 1.8 0 0 1 1.8 1.8v1.4a1 1 0 0 1-1 1H8.2a1 1 0 0 1-1-1V4A1.8 1.8 0 0 1 9 2.2z"),
        ),
        "ChevronsUp" to listOf(
            Part.Stroke("M5 13l7-7 7 7M5 19l7-7 7 7", w = 2.4f),
        ),
        "ChevronsDown" to listOf(
            Part.Stroke("M5 5l7 7 7-7M5 11l7 7 7-7", w = 2.4f),
        ),
        "TrendFlat" to listOf(
            Part.Stroke("M5 9h14M5 15h14", w = 2.4f),
        ),
        "ChevronDown" to listOf(
            Part.Stroke("M6 9l6 6 6-6", w = 2.2f),
        ),
        "EditPanel" to listOf(
            Part.Fill(rrect(3f, 4f, 18f, 7.5f, 2f)),
            Part.Fill(rrect(3f, 13.5f, 18f, 7.5f, 2f)),
        ),
    )
}

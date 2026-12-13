package com.focus.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.focus.app.core.Tok

/** 单个绘制部件：填充路径或描边路径；alpha 映射原型 opacity。 */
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
    return "M${x + r} $y H${x + w - r} Q$x $y ${x + w} ${y + r} V${y + h - r} " +
        "Q$x ${y + h} ${x + w - r} ${y + h} H${x + r} Q$x ${y + h} $x ${y + h - r} V${y + r} " +
        "Q$x $y ${x + r} $y Z"
}

/** 统一渲染器：路径坐标按 24dp 视口，随 size 等比缩放；`desc` 为无障碍标签（null=装饰性）。 */
@Composable
internal fun Glyph(size: Dp, tint: Color, parts: List<Part>, desc: String? = null) {
    val mod = if (desc != null) Modifier.semantics { contentDescription = desc } else Modifier
    // path 解析只做一次，避免每帧重建（41 个图标 × 每帧）
    val paths = remember(parts) {
        parts.map { PathParser().parsePathString(it.d).toPath() }
    }
    Canvas(Modifier.size(size).then(mod)) {
        val s = size.toPx() / 24f
        scale(s, s) {
            parts.forEachIndexed { i, p ->
                when (p) {
                    is Part.Fill -> drawPath(paths[i], color = p.color ?: tint, alpha = p.alpha)
                    is Part.Stroke -> drawPath(
                        paths[i], color = p.color ?: tint, alpha = p.alpha,
                        style = Stroke(p.w, cap = p.cap, join = p.join),
                    )
                }
            }
        }
    }
}

/** 41 个图标的原始 path 数据，逐条照原型 const I（见 CONTRACT 图标表）。 */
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
            Part.Fill("M10.6 7.6 6.2 12a1 1 0 0 0 0 1.4l.7.7-1.4 1.4 1.4 1.4 1.4-1.4.7.7a1 1 0 0 0 1.4 0l4.4-4.4z", .75f),
            Part.Fill(rrect(8f, 20f, 8f, 2f, 1f)),
            Part.Fill(rrect(10.6f, 17f, 2.8f, 3.2f, .6f), .6f),
        ),
        "Coffee" to listOf(
            Part.Fill("M3 8h12v6.5A4.5 4.5 0 0 1 10.5 19h-3A4.5 4.5 0 0 1 3 14.5z"),
            Part.Fill("M16 9h2.2a2.8 2.8 0 0 1 0 5.6H16V9z", .6f),
            Part.Fill("M6 21h10v1.4H6zM8 5.4c.9-.9.9-1.6 0-2.4l1-1c1.5 1.4 1.5 3 0 4.4zM12.4 5.4c.9-.9.9-1.6 0-2.4l1-1c1.5 1.4 1.5 3 0 4.4z", .75f),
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
        "Tray" to listOf(
            Part.Stroke("M3.6 13.4 5.4 7a3.6 3.6 0 0 1 3.5-2.6h6.2A3.6 3.6 0 0 1 18.6 7l1.8 6.4v3.8a3 3 0 0 1-3 3H6.6a3 3 0 0 1-3-3z", w = 1.9f),
            Part.Stroke("M3.6 13.4h4.1l1.2 2.2h6.2l1.2-2.2h4.1", w = 1.9f),
        ),
        "CalDots" to listOf(
            Part.Stroke(rrect(3.6f, 5.4f, 16.8f, 15f, 4.4f), w = 1.9f),
            Part.Fill(circ(8.1f, 11.4f, 1.05f)), Part.Fill(circ(12f, 11.4f, 1.05f)), Part.Fill(circ(15.9f, 11.4f, 1.05f)),
            Part.Fill(circ(8.1f, 15.2f, 1.05f)), Part.Fill(circ(12f, 15.2f, 1.05f)), Part.Fill(circ(15.9f, 15.2f, 1.05f)),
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
            Part.Stroke(circ(12f, 12f, 8.2f), w = 2f),
            Part.Stroke("M6 6l12 12M18 6 6 18", w = 2f),
        ),
        "Home" to listOf(Part.Fill("M4 10.6 12 4l8 6.6V20a1 1 0 0 1-1 1h-4.6v-6h-4.8v6H5a1 1 0 0 1-1-1z")),
        "Tasks" to listOf(
            Part.Stroke(circ(12f, 6f, 2.2f), w = 2f),
            Part.Stroke("M4 11h16M4 16.5h16M4 22h10", w = 2f),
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
        "Hourglass" to listOf(Part.Stroke("M7 3h10M7 21h10M8 3v3.6c0 1.4.7 2.4 2 3.4l4 4c1.3 1 2 2 2 3.4V21M16 3v3.6c0 1.4-.7 2.4-2 3.4l-4 4c-1.3 1-2 2-2 3.4V21", w = 2f)),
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
        "Star" to listOf(Part.Fill("M12 3 2.8 5.8 6.2.9l-4.5 4.4 1 6.3L12 17.5 6.5 20.4l1-6.3L3 9.7l6.2-.9z")),
        "Cloud" to listOf(Part.Fill("M7 18h10.5a3.5 3.5 0 0 0 .3-7 5.5 5.5 0 0 0-10.6-1A4 4 0 0 0 7 18z")),
        "Bulb" to listOf(
            Part.Fill("M9 15.5a6.5 6.5 0 1 1 6 0V18H9z"),
            Part.Fill("M9.5 20h5v1.4h-5z"),
        ),
        "Inbox" to listOf(
            Part.Fill("M4 8a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v6h-4.4l-1.3 2h-4.6l-1.3-2H4z", .55f),
            Part.Fill("M4 14h4.6l1.3 2h4.2l1.3-2H20v3a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3z"),
        ),
    )
}

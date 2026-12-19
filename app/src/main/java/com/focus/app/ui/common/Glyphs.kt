package com.focus.app.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import com.focus.app.R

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

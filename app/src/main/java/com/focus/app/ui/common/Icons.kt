package com.focus.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 全部图标；Vector Drawable 几何见 res/drawable/ic_*.xml，资源映射见 [GlyphRes]，屏幕层只准调用本对象。 */
internal object Ico {
    @Composable fun User(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("User"), desc)
    @Composable fun Grid(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Grid"), desc)
    @Composable fun Bars(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Bars"), desc)
    @Composable fun Lamp(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Lamp"), desc)
    @Composable fun Coffee(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Coffee"), desc)
    @Composable fun Calendar(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Calendar"), desc)
    @Composable fun Share(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Share"), desc)
    @Composable fun Plus(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Plus"), desc)
    @Composable fun Dots(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Dots"), desc)
    @Composable fun Tray(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Tray"), desc)
    @Composable fun CalDots(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("CalDots"), desc)
    @Composable fun CheckCircle(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("CheckCircle"), desc)
    @Composable fun Check(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Check"), desc)
    @Composable fun Trash(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Trash"), desc)
    @Composable fun TrashFill(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("TrashFill"), desc)
    @Composable fun Prev(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Prev"), desc)
    @Composable fun Next(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Next"), desc)
    @Composable fun SkipPrev(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("SkipPrev"), desc)
    @Composable fun SkipNext(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("SkipNext"), desc)
    @Composable fun Play(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Play"), desc)
    @Composable fun Pause(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Pause"), desc)
    @Composable fun Search(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Search"), desc)
    @Composable fun X(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("X"), desc)
    @Composable fun XCircle(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("XCircle"), desc)
    @Composable fun Home(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Home"), desc)
    @Composable fun Tasks(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Tasks"), desc)
    @Composable fun Sort(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Sort"), desc)
    @Composable fun Pie(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Pie"), desc)
    @Composable fun Clipboard(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Clipboard"), desc)
    @Composable fun ChevronsUp(size: Dp = 16.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("ChevronsUp"), desc)
    @Composable fun ChevronsDown(size: Dp = 16.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("ChevronsDown"), desc)
    @Composable fun TrendFlat(size: Dp = 16.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("TrendFlat"), desc)
    @Composable fun ChevronDown(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("ChevronDown"), desc)
    @Composable fun EditPanel(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("EditPanel"), desc)
    @Composable fun Clock(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Clock"), desc)
    @Composable fun Book(size: Dp = 32.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Book"), desc)
    @Composable fun Hourglass(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Hourglass"), desc)
    @Composable fun HourglassPlus(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("HourglassPlus"), desc)
    @Composable fun Bell(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Bell"), desc)
    @Composable fun Speaker(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Speaker"), desc)
    @Composable fun Sun(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Sun"), desc)
    @Composable fun Realtime(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Realtime"), desc)
    @Composable fun Alarm(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Alarm"), desc)
    @Composable fun Lock(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Lock"), desc)
    @Composable fun Access(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Access"), desc)
    @Composable fun Heart(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Heart"), desc)
    @Composable fun Star(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Star"), desc)
    @Composable fun Cloud(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Cloud"), desc)
    @Composable fun Bulb(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Bulb"), desc)
    @Composable fun Inbox(size: Dp = 58.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Inbox"), desc)
    @Composable fun Mic(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Mic"), desc)
    @Composable fun Timeline(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Timeline"), desc)
    @Composable fun Sofa(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, GlyphRes.map.getValue("Sofa"), desc)
}

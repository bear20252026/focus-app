package com.focus.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 全部自绘图标；path 数据见 [Glyphs]，屏幕层只准调用本对象。 */
internal object Ico {
    @Composable fun User(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("User"), desc)
    @Composable fun Grid(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Grid"), desc)
    @Composable fun Bars(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Bars"), desc)
    @Composable fun Lamp(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Lamp"), desc)
    @Composable fun Coffee(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Coffee"), desc)
    @Composable fun Calendar(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Calendar"), desc)
    @Composable fun Share(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Share"), desc)
    @Composable fun Plus(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Plus"), desc)
    @Composable fun Dots(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Dots"), desc)
    @Composable fun Tray(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Tray"), desc)
    @Composable fun CalDots(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("CalDots"), desc)
    @Composable fun CheckCircle(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("CheckCircle"), desc)
    @Composable fun Check(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Check"), desc)
    @Composable fun Trash(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Trash"), desc)
    @Composable fun TrashFill(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("TrashFill"), desc)
    @Composable fun Prev(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Prev"), desc)
    @Composable fun Next(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Next"), desc)
    @Composable fun Play(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Play"), desc)
    @Composable fun Pause(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Pause"), desc)
    @Composable fun Search(size: Dp = 26.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Search"), desc)
    @Composable fun X(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("X"), desc)
    @Composable fun XCircle(size: Dp = 20.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("XCircle"), desc)
    @Composable fun Home(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Home"), desc)
    @Composable fun Tasks(size: Dp = 24.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Tasks"), desc)
    @Composable fun Sort(size: Dp = 22.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Sort"), desc)
    @Composable fun Pie(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Pie"), desc)
    @Composable fun Clock(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Clock"), desc)
    @Composable fun Book(size: Dp = 32.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Book"), desc)
    @Composable fun Hourglass(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Hourglass"), desc)
    @Composable fun Bell(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Bell"), desc)
    @Composable fun Speaker(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Speaker"), desc)
    @Composable fun Sun(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Sun"), desc)
    @Composable fun Realtime(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Realtime"), desc)
    @Composable fun Alarm(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Alarm"), desc)
    @Composable fun Lock(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Lock"), desc)
    @Composable fun Access(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Access"), desc)
    @Composable fun Heart(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Heart"), desc)
    @Composable fun Star(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Star"), desc)
    @Composable fun Cloud(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Cloud"), desc)
    @Composable fun Bulb(size: Dp = 18.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Bulb"), desc)
    @Composable fun Inbox(size: Dp = 58.dp, tint: Color = LocalContentColor.current, desc: String? = null) =
        Glyph(size, tint, Glyphs.parts.getValue("Inbox"), desc)
}

package com.focus.app.shot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import com.android.resources.Density
import com.focus.app.core.FocusTheme
import com.focus.app.core.Palette
import com.focus.app.core.Tok
import com.focus.app.ui.common.Ico
import java.io.File
import org.junit.Rule
import org.junit.Test

/**
 * 基础层出图：41 个自绘图标的接触表（6 列网格，每格 48dp 图标 + 名称，白底）。
 * 与 tools/proto_icons.py 渲染的原型 const I 网格并排，存 docs/shots/diff/icons-contact.png。
 */
class ShotsFoundation {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 780,
            screenHeight = 1688,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        ),
        theme = "android:Theme.Material.Light.NoActionBar",
        showSystemUi = false,
        renderingMode = SessionParams.RenderingMode.NORMAL,
    )

    private val diffDir = File("../docs/shots/diff").apply { mkdirs() }

    private val names = listOf(
        "User", "Grid", "Bars", "Lamp", "Coffee", "Calendar", "Share", "Plus", "Dots",
        "Tray", "CalDots", "CheckCircle", "Check", "Trash", "TrashFill", "Prev", "Next",
        "Play", "Pause", "Search", "X", "XCircle", "Home", "Tasks", "Sort", "Pie",
        "Clock", "Book", "Hourglass", "Bell", "Speaker", "Sun", "Realtime", "Alarm",
        "Lock", "Access", "Heart", "Star", "Cloud", "Bulb", "Inbox",
    )

    @Composable
    private fun IconFor(name: String) {
        when (name) {
            "User" -> Ico.User(48.dp)
            "Grid" -> Ico.Grid(48.dp)
            "Bars" -> Ico.Bars(48.dp)
            "Lamp" -> Ico.Lamp(48.dp)
            "Coffee" -> Ico.Coffee(48.dp)
            "Calendar" -> Ico.Calendar(48.dp)
            "Share" -> Ico.Share(48.dp)
            "Plus" -> Ico.Plus(48.dp)
            "Dots" -> Ico.Dots(48.dp)
            "Tray" -> Ico.Tray(48.dp)
            "CalDots" -> Ico.CalDots(48.dp)
            "CheckCircle" -> Ico.CheckCircle(48.dp)
            "Check" -> Ico.Check(48.dp)
            "Trash" -> Ico.Trash(48.dp)
            "TrashFill" -> Ico.TrashFill(48.dp)
            "Prev" -> Ico.Prev(48.dp)
            "Next" -> Ico.Next(48.dp)
            "Play" -> Ico.Play(48.dp)
            "Pause" -> Ico.Pause(48.dp)
            "Search" -> Ico.Search(48.dp)
            "X" -> Ico.X(48.dp)
            "XCircle" -> Ico.XCircle(48.dp)
            "Home" -> Ico.Home(48.dp)
            "Tasks" -> Ico.Tasks(48.dp)
            "Sort" -> Ico.Sort(48.dp)
            "Pie" -> Ico.Pie(48.dp)
            "Clock" -> Ico.Clock(48.dp)
            "Book" -> Ico.Book(48.dp)
            "Hourglass" -> Ico.Hourglass(48.dp)
            "Bell" -> Ico.Bell(48.dp)
            "Speaker" -> Ico.Speaker(48.dp)
            "Sun" -> Ico.Sun(48.dp)
            "Realtime" -> Ico.Realtime(48.dp)
            "Alarm" -> Ico.Alarm(48.dp)
            "Lock" -> Ico.Lock(48.dp)
            "Access" -> Ico.Access(48.dp)
            "Heart" -> Ico.Heart(48.dp)
            "Star" -> Ico.Star(48.dp)
            "Cloud" -> Ico.Cloud(48.dp)
            "Bulb" -> Ico.Bulb(48.dp)
            "Inbox" -> Ico.Inbox(48.dp)
        }
    }

    @Test
    fun iconsContact() {
        val paparazziImages = File("build/reports/paparazzi/debug/images").apply { mkdirs() }
        paparazziImages.listFiles()?.filter { it.extension == "png" }?.forEach { it.delete() }
        paparazzi.snapshot(name = "icons-impl") {
            FocusTheme(Palette.THEMES[0]) {
                Box(Modifier.fillMaxSize().background(Color.White).padding(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        names.chunked(6).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { name ->
                                    Box(
                                        Modifier.weight(1f),
                                        contentAlignment = Alignment.TopCenter,
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                                IconFor(name)
                                            }
                                            Text(
                                                name,
                                                fontSize = 9.sp,
                                                color = Tok.ink,
                                                modifier = Modifier.padding(top = 4.dp),
                                            )
                                        }
                                    }
                                }
                                repeat(6 - row.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
        val produced = paparazziImages.listFiles()?.firstOrNull { it.extension == "png" }
            ?: throw IllegalStateException("no png produced for icons-impl")
        produced.copyTo(File(diffDir, "icons-impl.png"), overwrite = true)
    }
}

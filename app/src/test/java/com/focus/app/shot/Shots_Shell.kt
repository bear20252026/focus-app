package com.focus.app.shot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import com.android.resources.Density
import com.focus.app.core.AppState
import com.focus.app.core.FocusTheme
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.ui.shell.AppShell
import java.io.File
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/**
 * 外壳层出图：路由接通、底部三件套几何、留白与转场终态。
 * 画布 = 原型 390×844 dp；Paparazzi 缩到 462×1000，几何等价。
 * 输出：docs/shots/impl/<name>.png
 */
class ShotsShell {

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

    private val implDir = File("../docs/shots/impl").apply { mkdirs() }
    private val failures = linkedMapOf<String, String>()

    private fun shot(name: String, setup: (AppState) -> Unit) {
        try {
            val st = Fixtures.state()
            setup(st)
            paparazzi.snapshot(name = name) {
                FocusTheme(st.palette) {
                    Box(Modifier.fillMaxSize().background(Tok.bg)) { AppShell(st) }
                }
            }
            val dir = File("build/reports/paparazzi/debug/images")
            val png = dir.listFiles()?.filter { it.extension == "png" }
                ?.maxByOrNull { it.lastModified() }
                ?: error("no png")
            png.copyTo(File(implDir, "$name.png"), overwrite = true)
        } catch (t: Throwable) {
            failures[name] = t.stackTraceToString()
        }
    }

    @Test
    fun shellScreens() {
        shot("dashboard") { it.setTab(Route.Dashboard) }
        shot("tasks") { it.setTab(Route.Tasks) }
        shot("activity") { it.setTab(Route.Activity) }
        shot("settings") { it.push(Route.Settings) }
        if (failures.isNotEmpty()) {
            fail(failures.entries.joinToString("\n") { "SHOT FAIL ${it.key}: ${it.value}" })
        }
    }
}

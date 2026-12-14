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
import org.junit.Rule
import org.junit.Test

/**
 * 引导页「选图标」屏出图（独立于 ShotsTest.kt，避免改动被测基线）。
 * 画布 390×844dp @2x（780×1688），输出到 docs/shots/impl/。
 */
class Shots_Launcher {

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
    private val snapshotDir = File("build/reports/paparazzi/debug/images")

    private fun clearSnapshots() {
        snapshotDir.listFiles()?.filter { it.extension == "png" }?.forEach { it.delete() }
    }

    private fun snapshotFile(): File =
        snapshotDir.listFiles()?.filter { it.extension == "png" }?.singleOrNull() ?: error("no png")

    @Test
    fun onboardingIconStep() {
        val st: AppState = Fixtures.state()
        st.setTab(Route.Onboarding)
        st.setOnboardStep(1)
        clearSnapshots()
        paparazzi.snapshot(name = "onboarding1-launcher") {
            FocusTheme(st.palette) {
                Box(Modifier.fillMaxSize().background(Tok.bg)) { AppShell(st) }
            }
        }
        snapshotFile().copyTo(File(implDir, "onboarding1_launcher.png"), overwrite = true)
    }
}

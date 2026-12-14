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
import com.focus.app.core.FixedClock
import com.focus.app.core.FocusTheme
import com.focus.app.core.epoch
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.ui.shell.AppShell
import java.io.File
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/**
 * 外壳 Chrome 出图（B4 自绘状态栏 + A3 提示行可见性）。
 * 不改动 ShotsTest.kt；本类单独产出：
 *  - docs/shots/impl/statusbar.png  任务页首屏（夜间时钟，月亮可见）
 *  - docs/shots/impl/hintbar.png    触发一条未接入提示后的可见提示行
 * 顶部 0..60dp 带状区域再由 tools/crop_pair.py 拼成 docs/shots/diff/statusbar.png。
 */
class ShotsShellChrome {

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
    private val failures = linkedMapOf<String, String>()

    private fun snapshotFile(): File =
        snapshotDir.listFiles()?.filter { it.extension == "png" }?.singleOrNull() ?: error("no png")

    private fun shot(name: String, setup: (AppState) -> Unit) {
        try {
            // 夜间 21:30：状态栏月亮可见；示例数据沿用 fixtures。
            val st = AppState(FixedClock(epoch("2026-12-13T21:30:00")), Fixtures.persisted())
            setup(st)
            snapshotDir.listFiles()?.filter { it.extension == "png" }?.forEach { it.delete() }
            paparazzi.snapshot(name = name) {
                FocusTheme(st.palette) {
                    Box(Modifier.fillMaxSize().background(Tok.bg)) { AppShell(st) }
                }
            }
            snapshotFile().copyTo(File(implDir, "$name.png"), overwrite = true)
        } catch (t: Throwable) {
            failures[name] = t.stackTraceToString()
        }
    }

    @Test
    fun shellChrome() {
        shot("statusbar") { it.setTab(Route.Tasks) }
        // 提示行：订阅入口未接入，可见 Snackbar 式提示。
        shot("hintbar") {
            it.setTab(Route.Settings)
            it.showHint("subscription")
        }
        if (failures.isNotEmpty()) {
            fail(failures.entries.joinToString("\n") { "SHOT FAIL ${it.key}: ${it.value}" })
        }
    }
}

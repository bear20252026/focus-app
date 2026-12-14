package com.focus.app.shot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import com.android.resources.Density
import com.focus.app.core.AppState
import com.focus.app.core.FixedClock
import com.focus.app.core.FocusTheme
import com.focus.app.core.Record
import com.focus.app.core.Route
import com.focus.app.core.Tok
import com.focus.app.ui.screens.ActivityAddScreen
import com.focus.app.ui.screens.AddOverlay
import java.io.File
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/**
 * 「添加活动」全屏页出图（画布 390×844 dp，Paparazzi 缩到高 1000px，几何等价）。
 * 固定时钟 2026-12-14 11:56：默认 Focus 25 分钟 → 结束 12:21；
 * 长休 20 → 12:16；短休 5 → 12:01。时长 / 结束时间全部由时钟与 kind 推导。
 */
class ShotsAddActivity {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 780, screenHeight = 1688, xdpi = 320, ydpi = 320,
            density = Density.XHIGH,
        ),
        theme = "android:Theme.Material.Light.NoActionBar",
        showSystemUi = false,
        renderingMode = SessionParams.RenderingMode.NORMAL,
    )

    private val implDir = File("../docs/shots/impl").apply { mkdirs() }
    private val failures = linkedMapOf<String, String>()
    private val snapshotDir = File("build/reports/paparazzi/debug/images")

    private fun clearSnapshots() {
        snapshotDir.listFiles()?.filter { it.extension == "png" }?.forEach { it.delete() }
    }

    private fun snapshotFile(): File =
        snapshotDir.listFiles()?.filter { it.extension == "png" }?.singleOrNull() ?: error("no png")

    private fun state() = AppState(FixedClock(com.focus.app.core.epoch("2026-12-14T11:56:00")), null)

    /** 走外壳路由：校验加号 → ActivityAdd 接线。 */
    private fun shellShot(name: String, setup: (AppState) -> Unit) {
        try {
            val st = state()
            setup(st)
            clearSnapshots()
            paparazzi.snapshot(name = name) {
                FocusTheme(st.palette) {
                    Box(Modifier.fillMaxSize().background(Tok.bg)) { com.focus.app.ui.shell.AppShell(st) }
                }
            }
            snapshotFile().copyTo(File(implDir, "$name.png"), overwrite = true)
        } catch (t: Throwable) {
            failures[name] = t.stackTraceToString()
        }
    }

    /** 直接挂载页面：预置浮层 / 类型 / 放弃态，出局部状态帧。 */
    private fun directShot(
        name: String,
        overlay: AddOverlay = AddOverlay.NONE,
        kind: String? = null,
        discard: Boolean = false,
    ) {
        try {
            val st = state()
            clearSnapshots()
            paparazzi.snapshot(name = name) {
                FocusTheme(st.palette) {
                    Box(Modifier.fillMaxSize().background(Tok.bg)) {
                        ActivityAddScreen(st, {}, overlay, kind, discard)
                    }
                }
            }
            snapshotFile().copyTo(File(implDir, "$name.png"), overwrite = true)
        } catch (t: Throwable) {
            failures[name] = t.stackTraceToString()
        }
    }

    @Test
    fun addActivityScreens() {
        // _6 默认态：Focus 25 分钟，结束 12:21
        shellShot("add-focus") { it.push(Route.ActivityAdd) }
        // _5 开始时间滚轮展开，11:56 胶囊变蓝
        directShot("add-wheel-start", AddOverlay.WHEEL_START)
        // _4 结束时间滚轮展开，12:21 胶囊变蓝
        directShot("add-wheel-end", AddOverlay.WHEEL_END)
        // _11 类型下拉菜单展开
        directShot("add-kind-menu", AddOverlay.KIND_MENU)
        // _9 长时间休息 20 分钟，结束 12:16
        directShot("add-long", kind = Record.KIND_LONG)
        // _10 休息 5 分钟，结束 12:01，时间线条最短
        directShot("add-short", kind = Record.KIND_SHORT)
        // _8 顶部「放弃更改」白胶囊，红字（背景为已切到长休的未保存态）
        directShot("add-abandon", kind = Record.KIND_LONG, discard = true)

        if (failures.isNotEmpty()) {
            fail(failures.entries.joinToString("\n") { "SHOT FAIL ${it.key}: ${it.value}" })
        }
    }
}

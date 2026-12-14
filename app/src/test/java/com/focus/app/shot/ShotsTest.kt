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
import com.focus.app.core.ActSheet
import com.focus.app.core.FixedClock
import com.focus.app.core.FocusTheme
import com.focus.app.core.Record
import com.focus.app.core.Route
import com.focus.app.core.TaskKind
import com.focus.app.core.Tok
import com.focus.app.ui.shell.AppShell
import com.focus.app.ui.screens.AllocSheet
import com.focus.app.ui.screens.DurSheet
import com.focus.app.ui.screens.DueSheet
import com.focus.app.ui.screens.TaskDetail
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/**
 * 画布 390×844dp（1 CSS px = 1dp），Paparazzi 输出缩到高 1000px（462×1000），几何等价。
 *
 * 两种出图：
 *  - `<name>.png`       首屏单帧（含底栏/胶囊），用于和设计稿首屏对比
 *  - `<name>_full.png`  整页长图：按视口高度分段渲染（captureMode 隐藏底栏）后纵向拼接，
 *                       用于活动页下半屏这类"超出视口"的内容验收，**不许再有只有源码没有图的屏**。
 */
class ShotsTest {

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
    private val pagePx = 1688          // 一屏 = 844dp @2x
    private val maxSegments = 4

    private val snapshotDir = File("build/reports/paparazzi/debug/images")

    /** 每次截图前清空目录：Paparazzi 用内容哈希命名，不清空会读到上一屏的旧文件。 */
    private fun clearSnapshots() {
        snapshotDir.listFiles()?.filter { it.extension == "png" }?.forEach { it.delete() }
    }

    private fun snapshotFile(): File =
        snapshotDir.listFiles()?.filter { it.extension == "png" }?.singleOrNull()
            ?: error("no png")

    private fun shot(name: String, setup: (AppState) -> Unit) {
        try {
            val st = Fixtures.state()
            setup(st)
            clearSnapshots()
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

    /** 空状态单帧：无持久化记录，用于空态屏对比。 */
    private fun shotEmpty(name: String, setup: (AppState) -> Unit) {
        try {
            val st = AppState(FixedClock(Fixtures.FIXTURE_MS), null)
            setup(st)
            clearSnapshots()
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

    /** 指定起始偏移的出图（非 captureMode，底栏 / 胶囊 / FAB 保留），用于验证浮层控件滚动时不随内容移动。 */
    private fun shotAt(name: String, startScroll: Int, setup: (AppState) -> Unit) {
        try {
            val st = Fixtures.state()
            setup(st)
            clearSnapshots()
            paparazzi.snapshot(name = name) {
                FocusTheme(st.palette) {
                    Box(Modifier.fillMaxSize().background(Tok.bg)) {
                        AppShell(st, startScroll = startScroll, captureMode = false)
                    }
                }
            }
            snapshotFile().copyTo(File(implDir, "$name.png"), overwrite = true)
        } catch (t: Throwable) {
            failures[name] = t.stackTraceToString()
        }
    }

    /** 弹层出图：详情底之上直接挂载三张任务弹层，遮罩/圆角/把手/头部按设计稿。 */
    private fun shotOverlay(name: String, overlay: @Composable (AppState) -> Unit) {
        try {
            val st = Fixtures.state()
            clearSnapshots()
            paparazzi.snapshot(name = name) {
                FocusTheme(st.palette) {
                    Box(Modifier.fillMaxSize().background(Tok.bg)) {
                        TaskDetail(st, Route.Detail("t1", false), Modifier)
                        overlay(st)
                    }
                }
            }
            snapshotFile().copyTo(File(implDir, "$name.png"), overwrite = true)
        } catch (t: Throwable) {
            failures[name] = t.stackTraceToString()
        }
    }

    /** 整页长图：按探针回报的真实 maxScroll 决定分段与裁剪，不靠猜。 */
    private fun shotFull(name: String, empty: Boolean = false, setup: (AppState) -> Unit) {
        try {
            val page = pagePx
            val tiles = mutableListOf<java.awt.image.BufferedImage>()
            val offsets = mutableListOf<Int>()
            for (seg in 0 until maxSegments) {
                val st = if (empty) AppState(FixedClock(Fixtures.FIXTURE_MS), null) else Fixtures.state()
                setup(st)
                clearSnapshots()
                paparazzi.snapshot(name = "${name}_seg$seg") {
                    FocusTheme(st.palette) {
                        Box(Modifier.fillMaxSize().background(Tok.bg)) {
                            AppShell(st, startScroll = seg * page, captureMode = true)
                        }
                    }
                }
                val tile = ImageIO.read(snapshotFile())
                val actual = com.focus.app.ui.shell.CaptureProbe.maxScroll
                if (offsets.isNotEmpty() && actual <= offsets.last()) break   // clamp → 到底
                offsets += actual
                tiles += tile
            }
            val stitched = ArrayList<java.awt.image.BufferedImage>()
            stitched += tiles[0]
            // 按实际滚动量切掉与上一屏重复的顶部，得到连续整页
            val scale = tiles[0].height.toDouble() / page
            for (i in 1 until tiles.size) {
                val newRows = ((offsets[i] - offsets[i - 1]) * scale).toInt().coerceIn(0, tiles[i].height)
                val cut = (tiles[i].height - newRows).coerceIn(0, tiles[i].height)
                stitched += tiles[i].getSubimage(0, cut, tiles[i].width, tiles[i].height - cut)
            }
            // 末尾若为内容到底后的空白（滚动被 clamp），按行裁掉，避免长图尾部大片空屏
            var last = stitched.last()
            var endY = last.height
            val bg = last.getRGB(4, last.height - 2)
            while (endY > 1) {
                var blank = true
                var x = 0
                while (x < last.width) { if (!close(last.getRGB(x, endY - 1), bg)) { blank = false; break }; x += 4 }
                if (!blank) break
                endY--
            }
            if (endY < last.height) {
                val keep = (endY + 40).coerceAtMost(last.height)
                stitched[stitched.size - 1] = last.getSubimage(0, 0, last.width, keep)
            }
            val outW = stitched.maxOf { it.width }
            val outH = stitched.sumOf { it.height }
            val out = java.awt.image.BufferedImage(outW, outH, java.awt.image.BufferedImage.TYPE_INT_RGB)
            val g = out.createGraphics()
            var y = 0
            stitched.forEach { img -> g.drawImage(img, 0, y, null); y += img.height }
            g.dispose()
            ImageIO.write(out, "png", File(implDir, "${name}_full.png"))
        } catch (t: Throwable) {
            failures["${name}_full"] = t.message ?: t.toString()
        }
    }

    /** next 顶部与 prev 底部的重复行数（60 行探针，6px/3px 采样，容错 8 色阶）。 */
    private fun findOverlap(prev: java.awt.image.BufferedImage, next: java.awt.image.BufferedImage): Int {
        val h = prev.height
        val probe = 60
        for (k in 0..h - probe) {
            var ok = true
            var y = 0
            while (y < probe && ok) {
                val py = h - probe + y
                var x = 0
                while (x < prev.width) {
                    if (!close(prev.getRGB(x, py), next.getRGB(x, k + y))) { ok = false; break }
                    x += 6
                }
                y += 3
            }
            if (ok) return k
        }
        return 0
    }

    private fun close(a: Int, b: Int): Boolean {
        val dr = Math.abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF))
        val dg = Math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF))
        val db = Math.abs((a and 0xFF) - (b and 0xFF))
        return dr <= 8 && dg <= 8 && db <= 8
    }

    /** 判断一屏是否全为背景（与首屏顶部同色）。 */
    private fun isBlank(tile: java.awt.image.BufferedImage, ref: java.awt.image.BufferedImage): Boolean {
        val bg = ref.getRGB(2, ref.height / 2)
        var y = 0
        while (y < tile.height) {
            var x = 0
            while (x < tile.width) { if (!close(tile.getRGB(x, y), bg)) return false; x += 8 }
            y += 8
        }
        return true
    }

    private fun sameImage(a: java.awt.image.BufferedImage, b: java.awt.image.BufferedImage): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        for (y in 0 until a.height step 7) for (x in 0 until a.width step 7)
            if (a.getRGB(x, y) != b.getRGB(x, y)) return false
        return true
    }

    @Test fun allScreens() {
        shot("onboarding0") { it.setTab(Route.Onboarding); it.setOnboardStep(0) }
        shot("onboarding1") { it.setTab(Route.Onboarding); it.setOnboardStep(1) }
        shot("onboarding2") { it.setTab(Route.Onboarding); it.setOnboardStep(2) }
        shot("dashboard") { it.setTab(Route.Dashboard) }
        shotEmpty("dashboard-empty") { it.setTab(Route.Dashboard) }
        shot("tasks") { it.setTab(Route.Tasks) }
        shot("t-all") { it.setTab(Route.Tasks); it.push(Route.TaskList(TaskKind.ALL)) }
        shot("t-today") { it.setTab(Route.Tasks); it.push(Route.TaskList(TaskKind.TODAY)) }
        shot("t-due") { it.setTab(Route.Tasks); it.push(Route.TaskList(TaskKind.DUE)) }
        shot("t-done") { it.setTab(Route.Tasks); it.push(Route.TaskList(TaskKind.DONE)) }
        shot("t-del") { it.setTab(Route.Tasks); it.push(Route.TaskList(TaskKind.DELETED)) }
        shot("activity") { it.setTab(Route.Activity) }
        shot("settings") { it.push(Route.Settings) }
        shot("search") { it.push(Route.Search) }
        shot("detail-new") { it.push(Route.Detail(null, true)) }
        shot("detail") { it.push(Route.Detail("t1", false)) }
        shotOverlay("sheet-due") { DueSheet(it, "2026-12-13", onPick = {}, onDismiss = {}) }
        shotOverlay("sheet-alloc") { AllocSheet(1, onPick = {}, onDismiss = {}) }
        shotOverlay("sheet-dur") { DurSheet(25, 5, 20, onConfirm = { _, _, _ -> }, onDismiss = {}) }
        shot("timer") { it.setTab(Route.Dashboard); it.openTimer() }
        // 滚动中帧：浮层控件（状态栏 / 底栏 / 胶囊 / FAB）钉在 overlay，不随内容滚动。
        shotAt("dashboard_scrolled", 500) { it.setTab(Route.Dashboard) }
        shotAt("tasks_scrolled", 300) { it.setTab(Route.Tasks) }
        shot("activity-add") { it.setTab(Route.Activity); it.openActSheet(ActSheet.ADD) }
        shot("activity-share") { it.setTab(Route.Activity); it.openActSheet(ActSheet.SHARE) }
        shot("year-overview") { st ->
            st.setTab(Route.Activity)
            // 跨月 focus 记录（测试 fixtures 注入）：柱高与年总计全部来自 core yearMonths 聚合。
            val base = Fixtures.FIXTURE_MS
            val months = listOf(20, 5, 0, 0, 0, 30, 0, 0, 0, 0, 0, 10)
            months.forEachIndexed { m, mins ->
                if (mins > 0) {
                    val start = base - (11 - m) * 30L * 86_400_000L
                    st.records.add(Record(
                        id = "y$m", kind = Record.KIND_FOCUS, label = null, taskId = null,
                        startMs = start, endMs = start + mins * 60_000L, sec = mins * 60,
                    ))
                }
            }
            st.push(Route.YearOverview)
        }
        // 整页长图（含超出视口的下半屏）
        shotFull("tasks") { it.setTab(Route.Tasks) }
        shotFull("dashboard") { it.setTab(Route.Dashboard) }
        shotFull("activity") { st ->
            st.setTab(Route.Activity)
            // 测试 fixtures 注入：短休 / 长休 / 读书记录，时间线按 kind 分组展示；屏幕层不写死数字。
            val base = Fixtures.FIXTURE_MS
            st.records.add(Record("r-long", Record.KIND_LONG, null, null,
                base - 90 * 60_000L, base - 70 * 60_000L, 1200))
            st.records.add(Record("r-read", Record.KIND_READING, "读书", null,
                base - 60 * 60_000L, base - 30 * 60_000L, 1800))
            st.records.add(Record("r-short", Record.KIND_SHORT, null, null,
                base - 20 * 60_000L, base - 15 * 60_000L, 300))
        }
        shotFull("activity-empty", empty = true) { it.setTab(Route.Activity) }
        shotFull("settings") { it.push(Route.Settings) }
        shotFull("t-all") { it.setTab(Route.Tasks); it.push(Route.TaskList(TaskKind.ALL)) }
        if (failures.isNotEmpty()) {
            fail(failures.entries.joinToString("\n") { "SHOT FAIL ${it.key}: ${it.value}" })
        }
    }
}

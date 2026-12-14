package com.focus.app.shot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import com.focus.app.R
import com.focus.app.core.FocusTheme
import com.focus.app.core.Palette
import com.focus.app.core.Tok
import com.focus.app.ui.common.GlassConfig
import com.focus.app.ui.common.GlassIntensity
import com.focus.app.ui.common.GlassState
import com.focus.app.ui.common.GlassSurface
import com.focus.app.ui.common.GlassTabIndicator
import com.focus.app.ui.common.GlassTier
import com.focus.app.ui.common.Ico
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * 液态玻璃材质出图 + 性能计数断言。
 *
 * 出图一律强制 [GlassTier.STATIC]：layoutlib 跑不了 AGSL RuntimeShader 与真实 RenderEffect 模糊，
 * 静态档保留半透明白 + 亮边 + 高光带 + 底色四层，便于核对层次；真机档位见 README「渐进降级」。
 *
 * 输出：
 * - `docs/shots/impl/glass-states.png`   四态静态接触表（常态/按下/选中/拖拽），3x 裁切放大
 * - `docs/shots/diff/glass-morph.png`    三 tab 连续切换 8 帧 morph 序列，可见拉伸与落定
 * - `docs/shots/diff/glass-tab-vs-design.png` 设计稿三帧底栏 vs 实现选中片并排
 */
class ShotsGlass {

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
    private val diffDir = File("../docs/shots/diff").apply { mkdirs() }
    private val protoDir = File("../docs/shots/proto/glass")

    @Before
    fun forceStaticTier() {
        // 出图 / 测试强制静态档；shader 计数清零。
        GlassConfig.forceTier = GlassTier.STATIC
        GlassConfig.resetShaderCount()
    }

    private fun snapshotDir(): File = File("build/reports/paparazzi/debug/images").apply { mkdirs() }

    private fun clearSnapshots() {
        snapshotDir().listFiles()?.filter { it.extension == "png" }?.forEach { it.delete() }
    }

    private fun lastPng(): File =
        snapshotDir().listFiles()?.filter { it.extension == "png" }?.singleOrNull()
            ?: error("no png produced")

    // ---------- 预览组合 ----------

    /** 底栏预览：导航 pill（选中片 + 三 tab）+ 62 搜索圆钮，几何对齐 VISUAL_SPEC §3b。 */
    @Composable
    private fun NavPreview(selected: Int, morph: Float, from: Int) {
        Box(Modifier.fillMaxSize().background(Tok.bg)) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 21.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(277.dp).height(62.dp)) {
                    GlassTabIndicator(
                        count = 3,
                        selected = selected,
                        morph = morph,
                        from = from,
                        mod = Modifier.fillMaxSize(),
                    )
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NavSlot(0, selected)
                        NavSlot(1, selected)
                        NavSlot(2, selected)
                    }
                }
                Box(Modifier.size(62.dp)) {
                    GlassSurface(
                        shape = CircleShape,
                        intensity = GlassIntensity.Medium,
                        base = Tok.card,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Ico.Search(tint = Tok.ink)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun NavSlot(index: Int, selected: Int) {
        val active = index == selected
        val tint = if (active) Palette.THEMES[0].accent else Color(0xFF6B7280)
        val label = when (index) {
            0 -> stringLabel(R.string.nav_dashboard)
            1 -> stringLabel(R.string.nav_tasks)
            else -> stringLabel(R.string.nav_activity)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            when (index) {
                0 -> Ico.Home(tint = tint)
                1 -> Ico.Tasks(tint = tint)
                else -> Ico.Bars(tint = tint)
            }
            Text(label, fontSize = 11.sp, color = tint, fontWeight = if (active) Tok.w600 else Tok.w400)
        }
    }

    @Composable
    private fun stringLabel(res: Int): String = androidx.compose.ui.res.stringResource(res)

    // ---------- 用例 ----------

    /** 四态静态图：每态一块 72dp 玻璃圆钮，垫彩色底以透出半透明白层次；3x 裁切放大。 */
    @Test
    fun glassStates() {
        clearSnapshots()
        paparazzi.snapshot(name = "glass-states") {
            FocusTheme(Palette.THEMES[0]) {
                Box(Modifier.fillMaxSize().background(Tok.bg).padding(18.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        StateSample(GlassState.Idle, "常态")
                        StateSample(GlassState.Pressed, "按下")
                        StateSample(GlassState.Selected, "选中")
                        StateSample(GlassState.Dragging, "拖拽")
                    }
                }
            }
        }
        val raw = ImageIO.read(lastPng())
        // 裁掉四周留白，只留四态样品行；再 3x 放大。
        val crop = raw.getSubimage(
            (raw.width * 0.06f).toInt(), (raw.height * 0.30f).toInt(),
            (raw.width * 0.88f).toInt(), (raw.height * 0.40f).toInt(),
        )
        val scaled = crop.scale(3.0)
        ImageIO.write(scaled, "png", File(implDir, "glass-states.png"))
    }

    @Composable
    private fun StateSample(state: GlassState, label: String) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(72.dp).background(Color(0xFFDCE9F7)), contentAlignment = Alignment.Center) {
                GlassSurface(
                    shape = CircleShape,
                    intensity = GlassIntensity.Medium,
                    base = Tok.card,
                    state = state,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Ico.Grid(tint = Tok.ink)
                    }
                }
            }
            Text(label, fontSize = 12.sp, color = Tok.sub, modifier = Modifier.padding(top = 8.dp))
        }
    }

    /** morph 帧序列：0 → 1.0 共 8 帧，选中片从槽位 0 拉到槽位 2；横向拼接。 */
    @Test
    fun glassMorph() {
        val frames = listOf(0f, 0.15f, 0.30f, 0.45f, 0.60f, 0.75f, 0.90f, 1.0f)
        val crops = frames.map { m ->
            clearSnapshots()
            paparazzi.snapshot(name = "glass-morph-$m") {
                FocusTheme(Palette.THEMES[0]) { NavPreview(selected = 2, morph = m, from = 0) }
            }
            val raw = ImageIO.read(lastPng())
            // 只裁底部底栏带。
            raw.getSubimage(0, (raw.height * 0.86f).toInt(), raw.width, (raw.height * 0.14f).toInt())
        }
        val stitched = crops.hStitch()
        ImageIO.write(stitched, "png", File(diffDir, "glass-morph.png"))
    }

    /** 设计稿三帧底栏 vs 实现选中片并排：上行设计，下行实现。 */
    @Test
    fun glassTabVsDesign() {
        val designFrames = listOf(0, 1, 2).map { i ->
            val f = File(protoDir, "design-frame-$i.png")
            check(f.exists()) { "design ref missing: $f" }
            val img = ImageIO.read(f)
            // 底栏带：y 2060..2532（1170×2532 @3x 设计稿）。
            img.getSubimage(0, 2060, img.width, img.height - 2060)
        }
        val implFrames = listOf(
            Triple(0, 1f, 0),
            Triple(1, 0.5f, 0),
            Triple(2, 1f, 0),
        ).map { (sel, m, from) ->
            clearSnapshots()
            paparazzi.snapshot(name = "glass-vs-$sel") {
                FocusTheme(Palette.THEMES[0]) { NavPreview(selected = sel, morph = m, from = from) }
            }
            val raw = ImageIO.read(lastPng())
            raw.getSubimage(0, (raw.height * 0.86f).toInt(), raw.width, (raw.height * 0.14f).toInt())
        }
        val rowH = maxOf(designFrames.first().height, implFrames.first().height)
        val designRow = designFrames.hStitch().fitHeight(rowH)
        val implRow = implFrames.hStitch().fitHeight(rowH)
        val out = BufferedImage(designRow.width, designRow.height + implRow.height, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.drawImage(designRow, 0, 0, null)
        g.drawImage(implRow, 0, designRow.height, null)
        g.dispose()
        ImageIO.write(out, "png", File(diffDir, "glass-tab-vs-design.png"))
    }

    /** shader 缓存断言：同一 AGSL 代码切换中只创建一次，重复取用返回同一实例。 */
    @Test
    fun shaderCreatedOnce() {
        val code = "uniform float2 size; float4 main() { return float4(1.0,1.0,1.0,0.1); }"
        val a = com.focus.app.ui.common.GlassShaders.agsl(code)
        val b = com.focus.app.ui.common.GlassShaders.agsl(code)
        assertSame("重复取用必须复用同一 shader 实例", a, b)
        assertTrue("切换过程中 shader 只创建一次，实际 ${GlassConfig.shaderCreations}", GlassConfig.shaderCreations <= 1)
    }

    // ---------- 图像处理 ----------

    private fun BufferedImage.scale(factor: Double): BufferedImage {
        val w = (width * factor).toInt()
        val h = (height * factor).toInt()
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.drawImage(this, 0, 0, w, h, null)
        g.dispose()
        return out
    }

    private fun BufferedImage.fitHeight(h: Int): BufferedImage {
        val w = (width * (h.toDouble() / height)).toInt()
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.drawImage(this, 0, 0, w, h, null)
        g.dispose()
        return out
    }

    private fun List<BufferedImage>.hStitch(): BufferedImage {
        val h = maxOf { it.height }
        val w = sumOf { it.width }
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        var x = 0
        forEach { img ->
            g.drawImage(img, x, 0, null)
            x += img.width
        }
        g.dispose()
        return out
    }
}

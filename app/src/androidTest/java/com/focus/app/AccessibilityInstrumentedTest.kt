package com.focus.app

import android.content.Context
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.w3c.dom.Element
import java.io.ByteArrayOutputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 基础无障碍回归（issue #11）：
 *  - 可点击控件必须暴露文本或 contentDescription（icon-only 按钮不得无描述）；
 *  - 触摸目标不小于 48dp。
 *
 * 走 UIAutomator 层级 dump 解析，不依赖坐标；未通过项逐项列出便于定位。
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityInstrumentedTest {

    @get:Rule
    val scenarioRule = ActivityScenarioRule(MainActivity::class.java)

    private val ctx: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun chromeControlsExposeLabelAndMeetTargetSize() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        // 等首帧 composition 与系统窗稳定，再 dump 层级。
        Thread.sleep(2500)

        val out = ByteArrayOutputStream()
        device.dumpWindowHierarchy(out)
        val doc = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = false }
            .newDocumentBuilder()
            .parse(out.toString("UTF-8").byteInputStream())

        val density = ctx.resources.displayMetrics.density
        val pkg = ctx.packageName
        val missing = mutableListOf<String>()
        val small = mutableListOf<String>()
        val nodes = doc.getElementsByTagName("node")
        for (i in 0 until nodes.length) {
            val n = nodes.item(i) as Element
            // 只统计本应用节点；系统权限弹层（permissioncontroller 等）不纳入应用 a11y 断言。
            if (n.getAttribute("package") != pkg) continue
            if (n.getAttribute("clickable") != "true") continue
            val text = n.getAttribute("text")
            val desc = n.getAttribute("content-desc")
            val label = text.ifBlank { desc }
            val id = n.getAttribute("resource-id").ifBlank { "node#$i" }
            if (label.isBlank()) missing.add(id)

            val rect = parseBounds(n.getAttribute("bounds"))
            if (rect != null) {
                val wDp = rect.width() / density
                val hDp = rect.height() / density
                if (wDp < 48f || hDp < 48f) {
                    small.add("${label.ifBlank { id }}(${wDp.toInt()}x${hDp.toInt()}dp)")
                }
            }
        }

        assertTrue("可点击控件缺少文本 / contentDescription: $missing", missing.isEmpty())
        assertTrue("触摸目标小于 48dp: $small", small.isEmpty())
    }

    private fun parseBounds(bounds: String): Rect? {
        val m = Regex("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]").matchEntire(bounds) ?: return null
        val (x1, y1, x2, y2) = m.groupValues.drop(1).map { it.toInt() }
        return Rect(x1, y1, x2, y2)
    }
}

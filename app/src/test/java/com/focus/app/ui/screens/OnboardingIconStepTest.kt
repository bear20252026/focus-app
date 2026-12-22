package com.focus.app.ui.screens

import com.focus.app.ui.feature.onboarding.onbNextEnabled
import com.focus.app.ui.feature.onboarding.launcherIconStem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R17 引导页「选择应用图标」步骤的纯逻辑与资源断言：
 *  - 未选择图标时「下一步」禁用；主动选中任一图标后才启用；
 *  - 下标 → launcher mipmap 资源名映射与越界归一化；
 *  - 三个 activity-alias 引用的位图与自适应 XML 资源在工程内真实存在。
 */
class OnboardingIconStepTest {

    @Test
    fun nextDisabledUntilAnIconChosen() {
        assertFalse(onbNextEnabled(null))
        assertTrue(onbNextEnabled(0))
        assertTrue(onbNextEnabled(1))
        assertTrue(onbNextEnabled(2))
    }

    @Test
    fun launcherStemMapsAndClamps() {
        assertEquals("ic_launcher_1", launcherIconStem(-1))
        assertEquals("ic_launcher_1", launcherIconStem(0))
        assertEquals("ic_launcher_2", launcherIconStem(1))
        assertEquals("ic_launcher_3", launcherIconStem(2))
        assertEquals("ic_launcher_3", launcherIconStem(3))
        assertEquals("ic_launcher_3", launcherIconStem(99))
    }

    @Test
    fun launcherIconAssetsExistOnDisk() {
        val res = locateResDir()
        val densities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
        for (stem in listOf("ic_launcher_1", "ic_launcher_2", "ic_launcher_3")) {
            for (density in densities) {
                assertTrue(File(res, "mipmap-$density/$stem.png").exists())
                assertTrue(File(res, "mipmap-$density/${stem}_round.png").exists())
            }
        }
        // 引导页预览位图（drawable-nodpi）必须随包存在，painterResource 只吃位图。
        for (stem in listOf("ic_onb_1", "ic_onb_2", "ic_onb_3")) {
            assertTrue(File(res, "drawable-nodpi/$stem.png").exists())
        }
    }

    /** 从测试工作目录向上定位 app/src/main/res（兼容模块目录 / 工程根两种启动位置）。 */
    private fun locateResDir(): File {
        var dir = File(".").canonicalFile
        repeat(6) {
            for (rel in listOf("app/src/main/res", "src/main/res")) {
                val candidate = File(dir, rel)
                if (candidate.isDirectory) return candidate
            }
            dir = dir.parentFile ?: error("找不到 app/src/main/res 目录")
        }
        error("找不到 app/src/main/res 目录")
    }
}

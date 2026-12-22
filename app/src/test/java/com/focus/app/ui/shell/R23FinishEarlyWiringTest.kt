package com.focus.app.ui.shell

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R23-P2 finishEarly UI 接线静态断言（纯 JVM，不跑 Compose 运行时）：
 * 计时面板的跳过入口必须接到 core 的 `finishEarly()`（提前结束当前段）。
 * 核心落库行为由 [com.focus.app.core.TimerLinkageTest] / [com.focus.app.core.TimerCoordinatorFacadeTest] 锁定；
 * 本测试只锁面板源码的接线行，防止后续重构把入口改回不落库的旧路径。
 *
 * WO-5：面板已迁入特性层 [com.focus.app.ui.feature.timer]；跳过入口经 `TimerAction.FinishEarly`
 * 路由到 TimerFeature，由它调用 `coordinator.finishEarly()`，断言对应到特性层接线行。
 */
class R23FinishEarlyWiringTest {

    @Test
    fun timerSheetSkipEntryWiresFinishEarly() {
        val src = locateTimerFeature().readText(Charsets.UTF_8)
        assertTrue("FinishEarly 动作必须映射到 coordinator.finishEarly()", src.contains("TimerAction.FinishEarly -> coordinator.finishEarly()"))
    }

    /** 从测试工作目录向上定位 app/src/main/java/.../feature/timer/TimerFeature.kt（兼容模块目录 / 工程根两种启动位置）。 */
    private fun locateTimerFeature(): File {
        var dir = File(".").canonicalFile
        val rel = "app/src/main/java/com/focus/app/ui/feature/timer/TimerFeature.kt"
        repeat(6) {
            val candidate = File(dir, rel)
            if (candidate.isFile) return candidate
            dir = dir.parentFile ?: error("找不到 TimerFeature.kt")
        }
        error("找不到 TimerFeature.kt")
    }
}

package com.focus.app.ui.shell

import com.focus.app.ui.feature.timer.sheetRingProgress
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * TimerSheet 计时态下沉（R19 P1 / R20-B）锁定：环形进度纯函数的裁剪语义。
 * 纯 JVM 单测，不依赖 Compose 运行时 / Android Context；下沉后的叶子组件只读取
 * timerTotalSec / timerLeftSec，进度折算口径由本纯函数锁定。
 */
class TimerSheetPerfTest {

    @Test
    fun progress_runningDown_completesElapsedFraction() {
        // 总 25s、剩 10s → 已走 15s，进度 0.6。
        assertEquals(0.6f, sheetRingProgress(totalSec = 25, leftSec = 10), 1e-6f)
    }

    @Test
    fun progress_finished_isFullOne() {
        assertEquals(1f, sheetRingProgress(totalSec = 25, leftSec = 0), 1e-6f)
    }

    @Test
    fun progress_leftExceedsTotal_clampsToZero() {
        // 恢复 / 跨段后剩余秒数可能大于总时长，进度裁剪到 0，不允许负弧。
        assertEquals(0f, sheetRingProgress(totalSec = 25, leftSec = 30), 1e-6f)
    }

    @Test
    fun progress_zeroTotalSec_doesNotDivideByZero() {
        // 总时长保底 1s，避免除零。
        assertEquals(0f, sheetRingProgress(totalSec = 0, leftSec = 0), 1e-6f)
    }
}

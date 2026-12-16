package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R21-B #16：TimerService 生命周期 / 通知 / FGS 兜底纯逻辑单测。
 * 通知结构、相位文案、FGS 前置判定与跨相位计数均已抽到 core 纯函数，本类固定其语义。
 */
class R21ServiceTest {

    // ---- FGS 兜底分支 ----

    @Test
    fun stopActionDoesNotRequireForeground() {
        assertFalse(ServicePolicy.shouldStartForeground(ServicePolicy.ACTION_STOP))
    }

    @Test
    fun everyOtherLaunchPathRequiresForegroundFirst() {
        // 无状态 / 异常 / 重启拉起：都必须先挂通知完成前台化，再判断是否自停。
        assertTrue(ServicePolicy.shouldStartForeground(null))
        assertTrue(ServicePolicy.shouldStartForeground("com.focus.app.action.TICK"))
    }

    // ---- 占位通知 ----

    @Test
    fun placeholderNotification_isMinimalWithoutIntentOrInfo() {
        val spec = NotifyBuilder.placeholder("Focus", "计时器")
        assertEquals(NotifyBuilder.CHANNEL_STATUS, spec.channel)
        assertEquals("Focus", spec.title)
        assertEquals("计时器", spec.text)
        assertNull(spec.contentInfo)
        assertTrue(spec.ongoing)
        assertTrue(spec.onlyAlertOnce)
        assertFalse(spec.autoCancel)
        assertNull(spec.priority)
        assertNull(spec.category)
        assertFalse(spec.opensApp)
    }

    // ---- 常驻状态通知 ----

    @Test
    fun statusNotification_titlePhase_nextLabelInBody_clockInInfo() {
        val spec = NotifyBuilder.status(
            phaseLabel = "专注",
            nextLabel = "短暂休息",
            nextTextTemplate = "下一时段：%1\$s",
            leftSec = 65,
        )
        assertEquals(NotifyBuilder.CHANNEL_STATUS, spec.channel)
        assertEquals("专注", spec.title)
        assertEquals("下一时段：短暂休息", spec.text)
        assertEquals("01:05", spec.contentInfo)
        assertTrue(spec.ongoing)
        assertTrue(spec.onlyAlertOnce)
        assertTrue(spec.opensApp)
        assertNull(spec.priority)
    }

    @Test
    fun statusNotification_clockHandlesZeroAndNegativeLeft() {
        assertEquals(
            "00:00",
            NotifyBuilder.status("专注", "休息", "下一时段：%1\$s", 0).contentInfo,
        )
        assertEquals(
            "00:00",
            NotifyBuilder.status("专注", "休息", "下一时段：%1\$s", -12).contentInfo,
        )
    }

    // ---- 相位完成通知 ----

    @Test
    fun finishNotification_highPriority_alarm_autoCancel() {
        val spec = NotifyBuilder.finish(
            phaseLabel = "专注",
            nextLabel = "短暂休息",
            titleTemplate = "%1\$s 完成",
            bodyTemplate = "下一段：%1\$s",
        )
        assertEquals(NotifyBuilder.CHANNEL_FINISH, spec.channel)
        assertEquals("专注 完成", spec.title)
        assertEquals("下一段：短暂休息", spec.text)
        assertTrue(spec.autoCancel)
        assertFalse(spec.ongoing)
        assertEquals(NotificationSpec.PRIORITY_HIGH, spec.priority)
        assertEquals(NotificationSpec.CATEGORY_ALARM, spec.category)
        assertTrue(spec.opensApp)
    }

    // ---- 相位文案表 ----

    @Test
    fun phaseLabels_mapKindToLabel() {
        val labels = PhaseLabels(focus = "Focus", short = "Short", long = "Long", breakRest = "Break")
        assertEquals("Focus", labels.label("focus"))
        assertEquals("Short", labels.label("short"))
        assertEquals("Long", labels.label("long"))
        assertEquals("Break", labels.label("break"))
        assertEquals("Break", labels.label("unknown"))
    }

    // ---- 相位变化 / 跨相位 ----

    @Test
    fun finishNotificationPostsOnlyWhenPhaseChanges() {
        assertFalse(ServicePolicy.shouldPostFinish(2, 2))
        assertTrue(ServicePolicy.shouldPostFinish(2, 3))
    }

    @Test
    fun crossedPhases_countsModuloWrap() {
        assertEquals(0, ServicePolicy.crossedPhases(1, 1, 4))
        assertEquals(1, ServicePolicy.crossedPhases(1, 2, 4))
        assertEquals(3, ServicePolicy.crossedPhases(1, 0, 4))
        assertEquals(1, ServicePolicy.crossedPhases(3, 0, 4))
    }

    @Test
    fun skippedMultiplePhases_flagsOnlyWhenCrossingMoreThanOne() {
        assertFalse(ServicePolicy.skippedMultiplePhases(1, 1, 4))
        assertFalse(ServicePolicy.skippedMultiplePhases(1, 2, 4))
        // 1 → 3 跨过 2 段（中间相位被刷新循环跳过），通知仍合并一条。
        assertTrue(ServicePolicy.skippedMultiplePhases(1, 3, 4))
        assertEquals(2, ServicePolicy.crossedPhases(1, 3, 4))
    }

    // ---- ServiceDecision 补充矩阵 ----

    @Test
    fun decision_missingState_stopsSelfWithoutJob() {
        val d = ServiceDecision.decide(statePresent = false, timerRunning = false)
        assertEquals(ServiceDecisionKind.STOP_SELF, d.kind)
        assertFalse(d.shouldReplaceJob)
    }
}

package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ServiceDecision] 纯逻辑矩阵：状态是否存在 × 计时器是否运行，四组合各归其位；
 * 并固定「重复 start 只保留一个 job」的语义——TICK 决策必须带 [ServiceDecision.shouldReplaceJob]，
 * 服务侧据此在赋新 job 前先 cancel 旧 job，避免叠加出两个刷新循环。
 */
class ServiceDecisionTest {

    @Test
    fun missingStateNotRunning_stopsSelfWithoutJob() {
        val d = ServiceDecision.decide(statePresent = false, timerRunning = false)
        assertEquals(ServiceDecisionKind.STOP_SELF, d.kind)
        assertFalse(d.shouldReplaceJob)
    }

    @Test
    fun missingStateEvenIfTimerFlaggedRunning_stopsSelfWithoutJob() {
        // 状态容器为空时运行态标志不可信，仍走停止分支，不启动刷新 job。
        val d = ServiceDecision.decide(statePresent = false, timerRunning = true)
        assertEquals(ServiceDecisionKind.STOP_SELF, d.kind)
        assertFalse(d.shouldReplaceJob)
    }

    @Test
    fun statePresentButNotRunning_stopsSelfWithoutJob() {
        val d = ServiceDecision.decide(statePresent = true, timerRunning = false)
        assertEquals(ServiceDecisionKind.STOP_SELF, d.kind)
        assertFalse(d.shouldReplaceJob)
    }

    @Test
    fun statePresentAndRunning_ticksAndReplacesExistingJob() {
        val d = ServiceDecision.decide(statePresent = true, timerRunning = true)
        assertEquals(ServiceDecisionKind.TICK, d.kind)
        assertTrue(d.shouldReplaceJob)
    }

    @Test
    fun repeatedStartStillReplacesSingleJob_notTwoConcurrentLoops() {
        // 连续两次 TICK：两次决策都要求替换旧 job；服务侧先 cancel 再 launch，
        // 因此任意时刻只存在一个刷新 job，不会叠加第二个循环。
        val first = ServiceDecision.decide(statePresent = true, timerRunning = true)
        val second = ServiceDecision.decide(statePresent = true, timerRunning = true)
        assertEquals(ServiceDecisionKind.TICK, first.kind)
        assertEquals(ServiceDecisionKind.TICK, second.kind)
        assertTrue(first.shouldReplaceJob)
        assertTrue(second.shouldReplaceJob)
    }
}

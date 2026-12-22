package com.focus.app.ui.screens

import com.focus.app.ui.feature.activity.goalAchieved
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R31 #5：目标达成纯判定回归（glow / haptic 的触发条件）。
 * 不组合 Compose，只锁定 [goalAchieved] 边界：目标为正且当日时段数达到目标。
 */
class R31GoalAchievedTest {

    @Test
    fun achievedWhenCountReachesPositiveGoal() {
        assertTrue(goalAchieved(count = 5, goal = 5))
        assertTrue(goalAchieved(count = 6, goal = 5))
    }

    @Test
    fun notAchievedWhenBelowGoal() {
        assertFalse(goalAchieved(count = 4, goal = 5))
        assertFalse(goalAchieved(count = 0, goal = 5))
    }

    @Test
    fun zeroOrNegativeGoalNeverAchieved() {
        assertFalse(goalAchieved(count = 10, goal = 0))
        assertFalse(goalAchieved(count = 10, goal = -3))
    }
}

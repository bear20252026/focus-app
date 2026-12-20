package com.focus.app.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WO-1 回归：底栏选中片 tab 滑动过渡（纯逻辑，不依赖 Compose 运行时）。
 *
 * 旧实现把 `prevIdx` 在动画开始前就对齐到 `selectedIdx`，导致过渡期间 from == selected，
 * 选中片没有从旧槽位滑向新槽位（slide 动画失效）。本用例锁定：
 * - 槽位变化瞬间 from 保持旧槽位（from != selected，sliding）；
 * - morph 落位完成后 from 才对齐到 selected（静止态）；
 * - 水平位移按 (selected - from) * slotW * eased 插值，同向为正、反向为负、同槽为 0。
 */
class BottomClusterTabSlideTest {

    @Test
    fun slotChange_keepsOldFromUntilMorphCompletes() {
        val transition = tabSlideOnChange(prev = 0, next = 1)

        // 动画进行中：起点仍是旧槽位 0，目标槽位 1，from != selected。
        assertEquals(0, transition.from)
        assertEquals(1, transition.selected)
        assertTrue(transition.sliding)

        // morph 落位完成后：起点对齐到目标槽位，进入静止态。
        val settled = tabSlideAfterMorph(transition)
        assertEquals(1, settled.from)
        assertEquals(1, settled.selected)
        assertFalse(settled.sliding)
    }

    @Test
    fun sameSlot_doesNotSlide() {
        val transition = tabSlideOnChange(prev = 2, next = 2)
        assertFalse(transition.sliding)
        assertEquals(2, transition.from)
        assertEquals(2, transition.selected)
    }

    @Test
    fun slideOffset_movesForwardBySlotDistance() {
        // 0 → 1，半程：位移半个槽宽。
        assertEquals(50f, tabSlideOffset(from = 0, selected = 1, slotWidthPx = 100f, eased = 0.5f), 0.01f)
    }

    @Test
    fun slideOffset_movesBackwardWithNegativeSign() {
        // 1 → 0，半程：位移为负（回滑）。
        assertEquals(-50f, tabSlideOffset(from = 1, selected = 0, slotWidthPx = 100f, eased = 0.5f), 0.01f)
    }

    @Test
    fun slideOffset_zeroWhenFromEqualsSelected() {
        assertEquals(0f, tabSlideOffset(from = 1, selected = 1, slotWidthPx = 100f, eased = 1f), 0.01f)
    }

    @Test
    fun slideOffset_easedProgressIsClamped() {
        // 越界进度不放大位移：eased < 0 / > 1 均按 0..1 收口。
        assertEquals(0f, tabSlideOffset(from = 0, selected = 2, slotWidthPx = 100f, eased = -0.5f), 0.01f)
        assertEquals(200f, tabSlideOffset(from = 0, selected = 2, slotWidthPx = 100f, eased = 1.5f), 0.01f)
    }
}

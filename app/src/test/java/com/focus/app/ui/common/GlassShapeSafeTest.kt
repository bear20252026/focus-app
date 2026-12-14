package com.focus.app.ui.common

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形状安全转换点 [Shape.toBackdropSafe] 防回归：纯 JVM 单测，不依赖 Compose 运行时 / Android Context。
 *
 * 锁定口径：
 * - [CircleShape] 与四角含百分比角的形状必须被换成绝对圆角，四角都不再是百分比角；
 * - 已是绝对圆角的形状保持不变（幂等）；
 * - 转换后在 Size(0,0) 与正常尺寸上求轮廓都不抛异常、半径有限；绝对圆角按 dp 换算，
 *   不像百分比角那样随短边尺寸缩放（轮廓半径会被库钳制到尺寸一半，零尺寸钳为 0，属安全行为）。
 */
class GlassShapeSafeTest {

    private val density = Density(1f)
    private val zeroSize = Size(0f, 0f)
    private val fullSize = Size(1080f, 1920f)

    /** 百分比角原型：`RoundedCornerShape(50)`（Int 实参走 percent 重载）的四角即百分比角。 */
    private val percentCornerClass = RoundedCornerShape(50).topStart.javaClass

    private fun CornerBasedShape.corners() =
        listOf(topStart, topEnd, bottomEnd, bottomStart)

    private fun hasPercentCorner(shape: CornerBasedShape): Boolean =
        shape.corners().any { it.javaClass === percentCornerClass }

    private fun minCornerRadius(outline: Outline): Float {
        if (outline !is Outline.Rounded) return 0f
        val r = outline.roundRect
        return minOf(
            r.topLeftCornerRadius.x, r.topLeftCornerRadius.y,
            r.topRightCornerRadius.x, r.topRightCornerRadius.y,
            r.bottomLeftCornerRadius.x, r.bottomLeftCornerRadius.y,
            r.bottomRightCornerRadius.x, r.bottomRightCornerRadius.y,
        )
    }

    @Test
    fun circleShape_isConvertedToAbsoluteRoundedCorner() {
        val safe = CircleShape.toBackdropSafe()
        assertTrue(safe is RoundedCornerShape)
        assertFalse("CircleShape 转换后四角不得仍是百分比角", hasPercentCorner(safe as CornerBasedShape))
        assertEquals(RoundedCornerShape(999.dp), safe)
    }

    @Test
    fun percentRoundedCornerShape_isConvertedToAbsoluteRoundedCorner() {
        val safe = RoundedCornerShape(50).toBackdropSafe()
        assertTrue(safe is RoundedCornerShape)
        assertFalse("百分比圆角转换后四角不得仍是百分比角", hasPercentCorner(safe as CornerBasedShape))
        assertEquals(RoundedCornerShape(999.dp), safe)
    }

    @Test
    fun absoluteRoundedCornerShape_isIdempotent() {
        val original = RoundedCornerShape(12.dp)
        val safe = original.toBackdropSafe()
        assertEquals("绝对圆角形状应保持不变（幂等）", original, safe)
    }

    @Test
    fun outline_doesNotThrow_onZeroAndFullSize() {
        val shapes = listOf(
            CircleShape,
            RoundedCornerShape(50),
            RoundedCornerShape(12.dp),
        )
        for (shape in shapes) {
            val safe = shape.toBackdropSafe()
            // 两个尺寸都不得抛异常；半径必须是有限值（不是 NaN / Inf）。
            // 注：轮廓半径会被库钳制到尺寸一半，零尺寸下钳为 0，属安全行为；这里只验有限、不抛。
            val r0 = minCornerRadius(safe.createOutline(zeroSize, LayoutDirection.Ltr, density))
            val r1 = minCornerRadius(safe.createOutline(fullSize, LayoutDirection.Ltr, density))
            assertTrue("零尺寸角半径必须有限，实际=$r0", r0.isFinite())
            assertTrue("正常尺寸角半径必须有限，实际=$r1", r1.isFinite())
        }
    }

    @Test
    fun absoluteCornerRadius_matchesDpToPx_atNormalSize() {
        val safe = RoundedCornerShape(12.dp).toBackdropSafe()
        val r1 = minCornerRadius(safe.createOutline(fullSize, LayoutDirection.Ltr, density))
        // density=1f：12dp = 12px；绝对圆角按 dp 换算，不随短边尺寸百分比缩放。
        assertEquals(12f, r1, 1e-4f)
    }

    @Test
    fun convertedPillCornerRadius_isFinite_atBothSizes() {
        val safe = CircleShape.toBackdropSafe()
        val r0 = minCornerRadius(safe.createOutline(zeroSize, LayoutDirection.Ltr, density))
        val r1 = minCornerRadius(safe.createOutline(fullSize, LayoutDirection.Ltr, density))
        assertTrue(r0.isFinite())
        assertTrue(r1.isFinite())
    }
}

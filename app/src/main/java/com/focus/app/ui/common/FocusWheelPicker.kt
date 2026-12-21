package com.focus.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.ui.theme.focusTokens
import kotlinx.coroutines.launch

/**
 * 滚轮选择器（两屏共用：任务时长 / 分配弹层、添加活动时间双轮）。
 *
 * 几何与动效照原型：居中选中带（可选灰底带 / 远项淡化），条目点击动画居中，停止滚动回写真实值；
 * [cyclic] 时数值列走无限循环映射（小时 23→00、分钟 59→00 首尾相接），有界列表保持非循环语义。
 *
 * @param values 条目展示文案（仅展示，不写死具体值）。
 * @param current 当前选中下标（非循环口径 0 until size）。
 * @param onSelect 停止滚动后回写真实下标。
 * @param cyclic 是否无限循环（经 [WheelCycle] 映射）。
 * @param wheelHeightDp 滚轮总高。
 * @param itemHeightDp 条目高。
 * @param itemPadDp 上下留白（contentPadding 纵向）。
 * @param centerBand 是否绘制居中灰底选中带。
 * @param dimFarItems 非居中条目是否淡化（远项浅灰 + 降透明度）。
 * @param fontSizeSp 条目字号。
 */
@Composable
internal fun FocusWheelPicker(
    values: List<String>,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cyclic: Boolean = false,
    wheelHeightDp: Float = 132f,
    itemHeightDp: Float = 36f,
    itemPadDp: Float = 48f,
    centerBand: Boolean = true,
    dimFarItems: Boolean = false,
    fontSizeSp: Float = 18f,
) {
    val count = values.size
    val total = if (cyclic) WheelCycle.total(count) else count
    fun indexOf(v: Int): Int = if (cyclic) WheelCycle.anchor(count, v) else v.coerceIn(0, count - 1)
    fun valueOf(i: Int): Int = if (cyclic) WheelCycle.valueAt(i, count) else i.coerceIn(0, count - 1)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = indexOf(current))
    val wheelHaptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    LaunchedEffect(current) {
        if (valueOf(state.firstVisibleItemIndex) != current) state.scrollToItem(indexOf(current))
    }
    LaunchedEffect(state.isScrollInProgress) {
        if (!state.isScrollInProgress) {
            val idx = valueOf(state.firstVisibleItemIndex.coerceIn(0, total - 1))
            if (idx != current) {
                wheelHaptics.tick()
                onSelect(idx)
                if (!cyclic) state.animateScrollToItem(idx)
            }
        }
    }
    Box(modifier.height(wheelHeightDp.dp)) {
        if (centerBand) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(itemHeightDp.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(focusTokens.panelDeep),
            )
        }
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(vertical = itemPadDp.dp),
        ) {
            items(total) { i ->
                val v = values[valueOf(i)]
                val center = state.firstVisibleItemIndex
                val dist = kotlin.math.abs(i - center)
                val centerItem = dist == 0
                val itemColor: Color = when {
                    !dimFarItems -> focusTokens.ink
                    centerItem -> focusTokens.ink
                    else -> focusTokens.faint
                }
                val itemWeight = when {
                    !dimFarItems -> null
                    centerItem -> focusTokens.w600
                    else -> focusTokens.w400
                }
                val itemAlpha = when {
                    !dimFarItems -> 1f
                    centerItem -> 1f
                    dist == 1 -> 0.55f
                    else -> 0.3f
                }
                Box(
                    Modifier.fillMaxWidth().height(itemHeightDp.dp)
                        .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                            scope.launch { state.animateScrollToItem(i) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        v,
                        style = tnumStyle,
                        fontSize = fontSizeSp.sp,
                        color = itemColor,
                        fontWeight = itemWeight,
                        modifier = if (dimFarItems) Modifier.alpha(itemAlpha) else Modifier,
                    )
                }
            }
        }
    }
}

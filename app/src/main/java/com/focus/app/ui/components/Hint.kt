package com.focus.app.ui.components


import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.ui.theme.focusTokens

/**
 * 业务态提示键 → 文案资源映射。键与 [AppState.showHint] 对应，文案走 string 资源（中英成对）。
 * R17：所有「功能未接入」占位入口已删，提示通道只保留真实业务态（关联任务缺失 / 分享失败）；
 * 未知键返回空串，不把内部 id 直接显示给用户。
 */
@Composable
fun hintText(key: String): String = when (key) {
    "task_missing" -> stringResource(R.string.hint_task_missing)
    "share_failed" -> stringResource(R.string.hint_share_failed)
    "record_invalid" -> stringResource(R.string.hint_record_invalid)
    "record_overlong" -> stringResource(R.string.hint_record_overlong)
    "record_overlap" -> stringResource(R.string.hint_record_overlap)
    else -> ""
}

/**
 * HintBar 布局契约（纯数据，供 JVM 单测锁定）：
 * 提示条必须按内容收缩（[wrapContentSize]），**禁止**任何 fillMaxSize / fillMaxWidth 撑满整屏；
 * 外层不挂 clickable，不拦截整屏触摸。
 */
internal object HintBarSpec {
    /** 契约常量：提示条不允许撑满屏幕。 */
    const val FILL_SCREEN: Boolean = false
}

/**
 * 全局提示行：挂在外壳最上层，[AppState.hint] 非空时可见，约 2.2s 后自动消失。
 *
 * 实现约定（R17 修复黑胶囊）：
 * - 尺寸由文案 + 内边距决定，外层 [wrapContentSize] 顶居中，不挂任何 fillMaxSize；
 * - 不依赖 backdrop 采样：自绘墨黑实心小胶囊，预览 / 单测 / 采样缺失环境下都不会画出整块黑底；
 * - 外层 Box 不消费触摸事件，只有胶囊本体大小的区域可见，其余位置点击穿透。
 */
@Composable
fun HintBar(st: AppState, modifier: Modifier = Modifier) {
    val key = st.hint ?: return
    var visible by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key) {
        kotlinx.coroutines.delay(2200)
        visible = false
        st.clearHint()
    }
    if (!visible) return
    Box(
        modifier
            .statusBarsPadding()
            .padding(top = 12.dp)
            .wrapContentSize(Alignment.TopCenter),
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(focusTokens.ink)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Text(
                hintText(key),
                fontSize = 14.sp,
                fontWeight = focusTokens.w500,
                color = focusTokens.card,
            )
        }
    }
}

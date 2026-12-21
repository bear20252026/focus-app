package com.focus.app.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.DayInfo
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.shell.UiBridge
import com.focus.app.ui.screens.parts.ActCardByKey
import com.focus.app.ui.screens.parts.ActivityFooterActions
import com.focus.app.ui.screens.parts.ActivityHeaderBand
import com.focus.app.ui.screens.parts.EditableActCard
/**
 * 活动页内容区：独立滚动卡片列。固定前景 Header（顶栏行 + 大标题 + 正序日期条 + 渐变羽化）
 * 已在 R23 #5 提升到外壳 [AppShell] 的 GlassOverlayLayer 浮层（见 [ActivityHeaderBand]），
 * 本屏不再自建屏内录制层；浮层兄弟子树直接读外壳 LocalBackdrop，不构成自引用环。
 *
 * 备注：Header 顶部状态栏 inset 由外壳浮层统一注入；内容列顶部占位由浮层测量回传的
 * [headerHeight] 给出，首屏卡片不被固定 Header 遮挡。
 */

@Composable
internal fun ActivityScreen(
    st: AppState,
    bridge: UiBridge,
    mod: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    headerHeight: Dp = 0.dp,
) {
    val editing = bridge.actEditing.value
    // R27：选中日期与标题/目标环/概要卡联动（默认跟随今天；仅会话内 UI 态）。
    val selectedMs = bridge.actSelectedMs.value ?: st.nowDate.ms
    val selectedDay = if (LocaleHelper.isoDate(selectedMs, st.clock.zone()) == st.nowDate.iso) st.nowDate
    else dayInfoAt(selectedMs, st.clock.zone())
    Box(mod.fillMaxSize()) {
        // 独立垂直滚动，卡片从 Header 下方穿过。
        Column(
            modifier = Modifier
                .verticalScroll(scroll)
                .padding(PaddingValues(
                    top = headerHeight, start = focusTokens.screenPadH,
                    end = focusTokens.screenPadH, bottom = focusTokens.screenPadBottom,
                )),
        ) {
            // 按「按天（Goal/Summary/时间线/周/时段/专注时长）」与「累计（Recent/任务活动）」
            // 两组归类呈现；组内保持用户配置的原始相对顺序。除累计组外其余键均归按天组。
            val dayKeys = st.actOrder.filter { it !in PeriodCardKeys }
            val periodKeys = st.actOrder.filter { it in PeriodCardKeys }
            if (dayKeys.isNotEmpty()) {
                GroupHeading(stringResource(R.string.act_group_day))
                dayKeys.forEachIndexed { index, key ->
                    ActCardBlock(key, index, editing, st, selectedDay)
                }
            }
            if (periodKeys.isNotEmpty()) {
                GroupHeading(stringResource(R.string.act_group_period))
                periodKeys.forEachIndexed { index, key ->
                    ActCardBlock(key, index, editing, st, selectedDay)
                }
            }
            // R27 更正：有真实活动/任务数据时恢复底部两枚大胶囊（共享 / 编辑活动）；空态不显示误导按钮。
            if (!editing && (st.records.isNotEmpty() || st.tasks.isNotEmpty())) {
                ActivityFooterActions(st, bridge)
            }
        }
    }
}

/** 累计（跨周期）卡片键；其余 goal / summary / timeline / week / slots / focusTime 均为按天卡片。 */
internal val PeriodCardKeys = setOf("recent", "task")

/** 组标题：小字号 sub 色，上下留间距。 */
@Composable
private fun GroupHeading(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = focusTokens.w600,
        color = focusTokens.sub,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
    )
}

/** 单卡块：编辑态包抖动容器，普通态直接渲染内容卡。 */
@Composable
private fun ActCardBlock(
    key: String,
    index: Int,
    editing: Boolean,
    st: AppState,
    selectedDay: DayInfo,
) {
    androidx.compose.runtime.key(key) {
        if (editing) {
            EditableActCard(key, index, st, descLabel = actCardLabelText(key)) {
                ActCardByKey(key, st, selectedDay)
            }
        } else {
            ActCardByKey(key, st, selectedDay)
        }
    }
}

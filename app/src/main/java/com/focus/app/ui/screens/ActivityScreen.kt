package com.focus.app.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.core.LocaleHelper
import com.focus.app.core.Tok
import com.focus.app.ui.shell.UiBridge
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
    scroll: ScrollState = ScrollState(0),
    headerHeight: Dp = 0.dp,
) {
    val editing = bridge.actEditing.value
    // R27：选中日期与标题/目标环/概要卡联动（默认跟随今天；仅会话内 UI 态）。
    val selectedMs = bridge.actSelectedMs.value ?: st.nowDate.ms
    val selectedDay = if (LocaleHelper.isoDate(selectedMs) == st.nowDate.iso) st.nowDate
    else dayInfoAt(selectedMs, st.clock.zone())
    Box(mod.fillMaxSize()) {
        // 独立垂直滚动，卡片从 Header 下方穿过。
        Column(
            modifier = Modifier
                .verticalScroll(scroll)
                .padding(PaddingValues(
                    top = headerHeight, start = Tok.screenPadH,
                    end = Tok.screenPadH, bottom = Tok.screenPadBottom,
                )),
        ) {
            st.actOrder.forEachIndexed { index, key ->
                if (editing) {
                    EditableActCard(key, index, st, descLabel = actCardLabelText(key)) {
                        ActCardByKey(key, st, selectedDay)
                    }
                } else {
                    ActCardByKey(key, st, selectedDay)
                }
            }
            // R27 更正：有真实活动/任务数据时恢复底部两枚大胶囊（共享 / 编辑活动）；空态不显示误导按钮。
            if (!editing && (st.records.isNotEmpty() || st.tasks.isNotEmpty())) {
                ActivityFooterActions(st, bridge)
            }
        }
    }
}

@Composable
private fun actCardLabelText(key: String): String = stringResource(
    when (key) {
        "goal" -> R.string.act_edit_card_goal
        "summary" -> R.string.act_edit_card_summary
        "recent" -> R.string.act_edit_card_recent
        "task" -> R.string.act_edit_card_task
        "week" -> R.string.act_week_title
        "slots" -> R.string.act_slots_title
        "focusTime" -> R.string.act_stat_focus_time
        else -> R.string.act_edit_card_timeline
    },
)

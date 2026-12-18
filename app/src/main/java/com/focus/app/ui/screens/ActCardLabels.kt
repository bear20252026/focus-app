package com.focus.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.focus.app.R

/**
 * 活动卡片键 → 描述文案（单点复用，A-05）。
 * 卡片键见 core `ACT_ALL_CARD_KEYS` / `ACT_DEFAULT_CARD_KEYS`；文案调整只改这一处。
 */
@Composable
internal fun actCardLabelText(key: String): String = stringResource(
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

package com.focus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.AppSans
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.tnumStyle

/**
 * 新建 / 编辑任务的共享草稿模型与表单部件。
 * 草稿只在屏幕内持有，保存时一次性写回 core（[AppState.addTask] / [AppState.updateTask]）；
 * 屏幕内不另建第二份业务状态，不直接改动 core 列表。
 *
 * @param segments 分配的 Focus 时段数（原型 segs）
 * @param minutes  预估 Focus 时长（原型 min，分钟）
 * @param plannedMinutes 计划总投入分钟（AllocSheet Time 模式直编，独立于 segments/minutes）
 */
internal data class TaskDraft(
    val title: String,
    val note: String,
    val due: String?,
    val segments: Int,
    val minutes: Int,
    val plannedMinutes: Int = 0,
)

/** 表单字段：副标题（.flabel）+ 白色圆角输入框（.field，圆角 22、padding 16/18、16sp）。 */
@Composable
internal fun DraftField(
    label: String,
    value: String,
    placeholder: String,
    multiline: Boolean,
    onChange: (String) -> Unit,
) {
    Text(
        label,
        fontSize = 15.sp,
        color = focusTokens.sub,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
    val palette = LocalPalette.current
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onChange,
        cursorBrush = SolidColor(palette.accent),
        textStyle = TextStyle(
            fontFamily = AppSans,
            fontSize = 16.sp,
            color = focusTokens.ink,
        ),
        minLines = if (multiline) 4 else 1,
        maxLines = if (multiline) 6 else 1,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(focusTokens.card)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(placeholder, fontSize = 16.sp, color = focusTokens.faint)
                }
                inner()
            }
        },
    )
}

/** 表单参数芯片（.chip）：白底描边 / 选中浅 accent 底；图标与文字均为 accent 色。 */
@Composable
internal fun DraftChip(
    label: String,
    active: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) palette.accentLight else focusTokens.card)
            .border(
                1.dp,
                if (active) palette.accentRing else focusTokens.stroke,
                RoundedCornerShape(50),
            )
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 13.dp)
            .height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        icon()
        Text(label, fontSize = 15.sp, fontWeight = focusTokens.w500, color = palette.accent)
    }
}

/**
 * 任务活动内卡（.innercard）：Focus 时段 / 专注时间两项，全部由 core 记录现算，
 * 不写死计数或时长。草稿（无 taskId）渲染全 0。
 */
@Composable
internal fun DraftActivityCard(st: AppState, taskId: String?) {
    // 新建草稿尚无任务：不展示「0 时段 / 0 分钟」假统计，给真实空态说明。
    if (taskId == null) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(focusTokens.card)
                .padding(18.dp),
        ) {
            Text(
                stringResourceTitle(),
                fontSize = 17.sp,
                fontWeight = focusTokens.w700,
                color = focusTokens.ink,
            )
            Text(
                stringResource(R.string.detail_activity_new_hint),
                fontSize = 14.sp,
                color = focusTokens.sub,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        return
    }
    val records = st.records.filter { it.taskId == taskId }
    val segCount = records.size
    val focusMin = records.sumOf { it.sec } / 60
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(focusTokens.card)
            .padding(18.dp),
    ) {
        Text(
            stringResourceTitle(),
            fontSize = 17.sp,
            fontWeight = focusTokens.w700,
            color = focusTokens.ink,
        )
        Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Box(Modifier.weight(1f)) {
                StatCol(stringResourceSeg(), stringResource(R.string.detail_stat_seg_val, segCount))
            }
            Box(Modifier.weight(1f)) {
                StatCol(stringResourceMin(), stringResource(R.string.detail_stat_min_val, focusMin))
            }
        }
    }
}

@Composable
private fun StatCol(k: String, v: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(k, fontSize = 12.sp, color = focusTokens.sub)
        Text(v, style = tnumStyle, fontSize = 20.sp, fontWeight = focusTokens.w700, color = focusTokens.ink, modifier = Modifier.padding(top = 4.dp))
    }
}

// 资源取值单独包一层，避免表单部件直接散布 R.string 调用。
@Composable
private fun stringResourceTitle(): String = androidx.compose.ui.res.stringResource(R.string.detail_activity_all)

@Composable
private fun stringResourceSeg(): String = androidx.compose.ui.res.stringResource(R.string.detail_stat_seg)

@Composable
private fun stringResourceMin(): String = androidx.compose.ui.res.stringResource(R.string.detail_stat_min)


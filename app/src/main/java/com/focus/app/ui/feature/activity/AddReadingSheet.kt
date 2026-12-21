package com.focus.app.ui.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.ui.components.PillBtn
import com.focus.app.ui.components.FocusSheetScaffold
import com.focus.app.ui.theme.AppSans
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.focusTokens

/**
 * 添加活动弹层（reading / 手动活动）：活动名 + 时长，保存即写 kind="reading" 记录并持久化。
 * 纯数据快照来自 [ActivityUiState]；保存动作经 [onAction] 上送 ActivityViewModel。
 */
@Composable
internal fun AddReadingSheet(
    state: ActivityUiState,
    onAction: (ActivityAction) -> Unit,
    onClose: () -> Unit,
) {
    FocusSheetScaffold(onClose = onClose) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.act_add_title), fontSize = 20.sp, fontWeight = focusTokens.w700, color = focusTokens.ink)
            }
        }
        FormLabel(stringResource(R.string.act_add_name))
        var name by remember { mutableStateOf("") }
        var minutes by remember { mutableStateOf("25") }
        FormField(
            value = name,
            onValueChange = { name = it },
            placeholder = stringResource(R.string.act_add_name_hint),
        )
        FormLabel(stringResource(R.string.act_add_duration))
        FormField(
            value = minutes,
            onValueChange = { input -> minutes = input.filter { it.isDigit() } },
            placeholder = stringResource(R.string.act_add_duration_hint),
            keyboardType = KeyboardType.Number,
        )
        val mins = minutes.toIntOrNull() ?: 0
        val canSave = name.isNotBlank() && mins >= 1
        PillBtn(
            text = stringResource(R.string.act_add_save),
            onClick = {
                onAction(ActivityAction.AddReadingActivity(name, mins))
                onClose()
            },
            mod = Modifier.padding(top = 22.dp),
            enabled = canSave,
        )
    }
}

@Composable
private fun FormLabel(text: String) {
    Text(
        text, fontSize = 15.sp, color = focusTokens.sub,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val palette = LocalPalette.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        cursorBrush = SolidColor(palette.accent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = TextStyle(
            fontSize = 16.sp, color = focusTokens.ink, fontFamily = AppSans,
        ),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(focusTokens.card)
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

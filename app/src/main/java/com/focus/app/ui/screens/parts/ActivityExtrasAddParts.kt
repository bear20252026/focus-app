package com.focus.app.ui.screens.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.app.R
import com.focus.app.core.AppState
import com.focus.app.ui.theme.LocalPalette
import com.focus.app.ui.theme.AppSans
import com.focus.app.core.RecordResult
import com.focus.app.ui.theme.focusTokens
import com.focus.app.ui.components.PillBtn
import com.focus.app.ui.screens.SheetScaffold
import com.focus.app.ui.screens.SheetHeadRow

/**
 * 添加活动弹层（从 [ActivityExtras.kt] 机械拆分，行为等价）。
 * 表单标签 / 输入框子件随本文件；弹层骨架见 [ActivityExtras.kt] 的 [SheetScaffold] / [SheetHeadRow]。
 */

/** 添加活动弹层：活动名 + 时长，保存即写 kind="reading" 记录并持久化。 */
@Composable
internal fun ActivityAddSheet(st: AppState, onClose: () -> Unit) {
    SheetScaffold(onClose) {
        SheetHeadRow(stringResource(R.string.act_add_title), onClose)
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
                val result = st.addReadingActivity(name, mins)
                // 闸门放行才关闭弹层；被拒（非法 / 重叠等）留在页内并经提示条反馈原因，不静默关闭。
                when (result) {
                    is RecordResult.Accepted -> onClose()
                    is RecordResult.Rejected -> st.showHint(result.reason)
                }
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

package com.focus.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import com.focus.app.core.AppState
import com.focus.app.core.FocusTheme
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.shell.AppShell

/** 入口：语言包装 → 主题挂载 → 唯一计时驱动 → 屏幕外壳。 */
class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase, LocaleHelper.readSavedLang(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val st = remember { AppState(applicationContext) }
            FocusTheme(st.palette) {
                st.TimerDriver()
                AppShell(st)
            }
        }
    }
}

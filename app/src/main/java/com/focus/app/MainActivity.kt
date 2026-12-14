package com.focus.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.focus.app.core.AppState
import com.focus.app.core.CrashLog
import com.focus.app.core.FocusTheme
import com.focus.app.core.LauncherIcon
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.shell.AppShell

/** 入口：语言覆盖 → 主题挂载（含 Noto Sans SC 排版）→ 唯一计时驱动 → 屏幕外壳。 */
class MainActivity : ComponentActivity() {

    /**
     * 语言处理绝不能把启动打死：
     * ① 不再用 createConfigurationContext 替换 baseContext（会丢 Display/主题资源关联，Android 11+ 直接崩）；
     * ② 改用 applyOverrideConfiguration，它必须在 getResources() 之前、且只能调一次，失败就静默跳过；
     * ③ 整段 runCatching 兜底，任何异常都退回原始 newBase。
     */
    override fun attachBaseContext(newBase: Context) {
        val safe = runCatching {
            val cfg = LocaleHelper.configFor(newBase, LocaleHelper.readSavedLang(newBase))
            if (cfg != null) runCatching { applyOverrideConfiguration(cfg) }
            newBase
        }.getOrElse { newBase }
        super.attachBaseContext(safe)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(applicationContext)
        CrashLog.showLastIfAny(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // 自绘状态栏替代系统栏：隐藏系统状态栏，避免真机上系统栏压内容。
        runCatching {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.statusBars())
                isAppearanceLightStatusBars = true
            }
        }
        val st = AppState(applicationContext)
        // 按持久化的 appIcon 落一次桌面图标；后续在引导页切换时即时应用。
        runCatching { LauncherIcon.apply(this, st.appIcon) }
        setContent {
            FocusTheme(st.palette) {
                st.TimerDriver()
                AppShell(st)
            }
        }
    }
}

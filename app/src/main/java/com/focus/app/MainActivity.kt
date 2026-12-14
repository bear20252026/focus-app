package com.focus.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import com.focus.app.core.AppState
import com.focus.app.core.CrashLog
import com.focus.app.core.FocusTheme
import com.focus.app.core.LauncherIcon
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.shell.AppShell

/** 入口：语言覆盖 → 主题挂载（含 Noto Sans SC 排版）→ 唯一计时驱动 → 屏幕外壳。 */
class MainActivity : ComponentActivity() {

    /** API 33+ 运行期申请通知权限；结果无需处理，拒绝时仅不发提醒。 */
    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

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
        // 真·边到边：系统状态栏 / 导航栏保留可见，浅底 + 深色图标；不再隐藏系统栏、不再自绘假状态栏。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val st = AppState(applicationContext)
        AppHolder.state = st
        requestNotificationPermissionIfNeeded()
        // 冷启动只对账：持久化图标与系统当前启用的 alias 一致则跳过，启动阶段不碰 PackageManager；
        // 不一致才走 LauncherIcon.apply（内部先启用目标、回读确认后再延迟禁用，杜绝零启用窗口）。
        runCatching {
            if (LauncherIcon.enabledAliasIndex(this) != st.appIcon) {
                LauncherIcon.apply(this, st.appIcon)
            }
        }
        // 杀进程重启恢复：持久化里计时在跑，则重启前台服务继续后台计时。
        if (st.timerRunning) TimerService.start(this)
        setContent {
            FocusTheme(st.palette) {
                st.TimerDriver()
                LaunchedEffect(st.timerRunning) {
                    if (st.timerRunning) TimerService.start(this@MainActivity)
                    else TimerService.stop(this@MainActivity)
                }
                AppShell(st)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

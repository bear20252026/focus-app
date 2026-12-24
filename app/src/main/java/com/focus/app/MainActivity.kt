package com.focus.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focus.app.core.CrashLog
import com.focus.app.ui.glass.GlassConfig
import com.focus.app.ui.shell.AppShell
import com.focus.app.ui.theme.FocusTheme
import com.focus.app.ui.theme.LocalFocusColors
import com.focus.app.ui.theme.isDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 入口：应用内语言（AppCompatDelegate）→ 主题挂载 → 唯一计时协调器 → 屏幕外壳。 */
class MainActivity : AppCompatActivity() {

    /** 外壳容器的生命周期所有者；配置变更 / recreate() 后由 ViewModelStore 原样保留。 */
    private val vm: ShellViewModel by viewModels()

    /** API 33+ 运行期申请通知权限；结果无需处理，拒绝时仅不发提醒。 */
    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 应用内语言由 AppCompatDelegate 持久化存储（Manifest autoStoreLocales + API33+ 系统 LocaleManager）
        // 自动恢复，仅在用户切换语言时显式写入；绝不在 onCreate 重复写入，避免首帧重建导致闪退。
        // 玻璃档位 / 采样摘除：进组合前一次性解析 Intent extra 与系统属性（组合期不再 per-mount 读取）。
        GlassConfig.applyTierFromIntent(intent?.extras)
        GlassConfig.applyTierFromSystemProperty()
        GlassConfig.applyBackdropFromIntent(intent?.extras)
        GlassConfig.applyBackdropFromSystemProperty()
        // 冷启首帧前按已保存 themeMode + 系统暗色解析栏图标明暗，避免深色主题首帧白闪。
        val settings = vm.container.settingsRepository.settings.value
        val sysDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val coldDark = settings.themeMode.isDark(sysDark)
        // 真·边到边：系统状态栏 / 导航栏保留可见；不再隐藏系统栏、不再自绘假状态栏。
        enableEdgeToEdge(
            statusBarStyle = if (coldDark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = if (coldDark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            // 持续观察设置与计时态：引导页/设置页切换颜色、主题、语言或开始计时后即时全局联动。
            val liveSettings by vm.container.settingsRepository.settings.collectAsStateWithLifecycle()
            val settingsLoaded by vm.container.settingsRepository.loaded.collectAsStateWithLifecycle()
            val timerState by vm.container.timerCoordinator.state.collectAsStateWithLifecycle()
            val timerRunning = timerState.running

            // 玻璃熔断检查需读 crash/last.txt 与持久化标志：放 IO 线程执行，且在挂载任何玻璃组合前完成。
            var panicChecked by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) { GlassConfig.checkPanic(applicationContext) }
                panicChecked = true
            }

            val sysDarkTheme = isSystemInDarkTheme()
            val dark = liveSettings.themeMode.isDark(sysDarkTheme)
            FocusTheme(
                mode = liveSettings.themeMode,
                systemDark = sysDarkTheme,
                accentHex = liveSettings.accentHex,
            ) {
                val ready = settingsLoaded && panicChecked
                // 首帧（启动门禁放行）后再弹上次崩溃提示 / 申请通知权限：不遮加载底色块，不抢窗口 token。
                LaunchedEffect(ready) {
                    if (ready) {
                        CrashLog.showLastIfAny(this@MainActivity)
                        requestNotificationPermissionIfNeeded()
                    }
                }
                val view = LocalView.current
                LaunchedEffect(dark, liveSettings.preventSleep) {
                    val win = (view.context as? Activity)?.window
                    if (liveSettings.preventSleep) win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                LaunchedEffect(dark) {
                    enableEdgeToEdge(
                        statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    )
                }
                LaunchedEffect(timerRunning) {
                    if (timerRunning) TimerService.start(this@MainActivity)
                    else TimerService.stop(this@MainActivity)
                }
                // 设置 DataStore 首次读盘与熔断检查都完成前只画纯色底，绝不先挂 Onboarding 再跳 Dashboard。
                // 桌面 alias 不在冷启动对账：只在用户主动在引导 / 设置里换图标时切换。
                if (!ready) {
                    Box(Modifier.fillMaxSize().background(LocalFocusColors.current.bg))
                } else {
                    AppShell(
                        container = vm.container,
                        shell = vm.shell,
                        onOnboardingRelaunch = ::relaunchMainActivityClean,
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // 持久化由领域仓库经 DataStore / Room 在后台协程完成，退后台无需主线程排空队列。
    }

    /**
     * Finish 切 alias 后走显式 .MainActivity（非 alias 组件）+ 唯一 data 新建独立任务：
     * 同亲和性下仅用 CLEAR_TASK 会复用根组件为旧 .LauncherN 的旧任务槽位，被系统按禁用组件整任务回收。
     */
    private fun relaunchMainActivityClean() {
        val intent = Intent(this, MainActivity::class.java).apply {
            data = Uri.parse("focusapp://finish/${System.currentTimeMillis()}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

}

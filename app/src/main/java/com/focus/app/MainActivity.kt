package com.focus.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.isSystemInDarkTheme
import android.view.WindowManager
import androidx.compose.ui.platform.LocalView
import com.focus.app.core.CrashLog
import com.focus.app.ui.theme.FocusTheme
import com.focus.app.ui.theme.isDark
import com.focus.app.core.LauncherIcon
import com.focus.app.ui.glass.GlassConfig
import com.focus.app.ui.shell.AppShell

/** 入口：应用内语言（AppCompatDelegate）→ 主题挂载（含 Noto Sans SC 排版）→ 唯一计时驱动 → 屏幕外壳。 */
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
        // 熔断判定必须先于任何 Compose 绘制：上次若因玻璃圆角 NaN 崩溃，本次直接跳过采样绘制，
        // 保证「至少能启动」。升级到新版本会自动解除熔断重试。
        GlassConfig.checkPanic(applicationContext)
        // 玻璃档位 / 采样摘除：进组合前一次性解析 Intent extra 与系统属性（组合期不再 per-mount 读取）。
        GlassConfig.applyTierFromIntent(intent?.extras)
        GlassConfig.applyTierFromSystemProperty()
        GlassConfig.applyBackdropFromIntent(intent?.extras)
        GlassConfig.applyBackdropFromSystemProperty()
        // 设置 / 计时态直接读容器内共享仓库与 TimerCoordinator，不再经 core 门面。
        val settings = vm.container.settingsRepository.settings.value
        val timerRunning = vm.container.timerCoordinator.state.value.running
        // 冷启首帧前按已保存 themeMode + 系统暗色解析栏图标明暗，避免深色主题首帧白闪。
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
        // 杀进程重启恢复由下方单一 LaunchedEffect(timerRunning) 统一 start/stop，
        // 此处不再重复 start，避免双次拉起前台服务。
        setContent {
            // 持续观察设置与计时态：引导页/设置页切换颜色、主题、语言或开始计时后即时全局联动。
            val liveSettings by vm.container.settingsRepository.settings.collectAsState()
            val settingsLoaded by vm.container.settingsRepository.loaded.collectAsState()
            val migrationDone by vm.container.migrationDone.collectAsState()
            val timerState by vm.container.timerCoordinator.state.collectAsState()
            val timerRunning = timerState.running
            val sysDarkTheme = isSystemInDarkTheme()
            val dark = liveSettings.themeMode.isDark(sysDarkTheme)
            FocusTheme(
                mode = liveSettings.themeMode,
                systemDark = sysDarkTheme,
                accentHex = liveSettings.accentHex,
            ) {
                // 首帧后再弹上次崩溃提示 / 申请通知权限：不在 Activity.onCreate 抢窗口 token，
                // 也不让旧 crash/last.txt 在启动链里阻塞引导页。
                LaunchedEffect(Unit) { CrashLog.showLastIfAny(this@MainActivity) }
                LaunchedEffect(Unit) { requestNotificationPermissionIfNeeded() }
                // 等 DataStore 真实读盘后再对账 alias：避免用初始默认 appIcon=0 把升级用户
                // 正在使用的 Launcher2/3 误禁用（会改掉桌面图标甚至中断当前任务）。
                LaunchedEffect(settingsLoaded, migrationDone, liveSettings.appIcon) {
                    if (settingsLoaded && migrationDone) {
                        runCatching { LauncherIcon.reconcile(this@MainActivity, liveSettings.appIcon) }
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
                AppShell(container = vm.container, shell = vm.shell)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // 持久化由领域仓库经 DataStore / Room 在后台协程完成，退后台无需主线程排空队列。
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

}

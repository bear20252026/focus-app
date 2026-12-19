package com.focus.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.isSystemInDarkTheme
import android.view.WindowManager
import androidx.compose.ui.platform.LocalView
import com.focus.app.core.CrashLog
import com.focus.app.core.FileStore
import com.focus.app.core.FocusTheme
import com.focus.app.core.AccentColors
import com.focus.app.core.isDark
import com.focus.app.core.LauncherIcon
import com.focus.app.core.LocaleHelper
import com.focus.app.ui.common.GlassConfig
import com.focus.app.ui.shell.AppShell
import com.focus.app.ui.shell.TimerDriver

/** 入口：语言覆盖 → 主题挂载（含 Noto Sans SC 排版）→ 唯一计时驱动 → 屏幕外壳。 */
class MainActivity : ComponentActivity() {

    /** 状态容器的生命周期所有者；配置变更 / recreate() 后由 ViewModelStore 原样保留。 */
    private val vm: AppStateViewModel by viewModels()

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
        AppHolder.holdActivity(this)
        CrashLog.install(applicationContext)
        CrashLog.showLastIfAny(this)
        // 熔断判定必须先于任何 Compose 绘制：上次若因玻璃圆角 NaN 崩溃，本次直接跳过采样绘制，
        // 保证「至少能启动」。升级到新版本会自动解除熔断重试。
        GlassConfig.checkPanic(applicationContext)
        // 玻璃档位 / 采样摘除：进组合前一次性解析 Intent extra 与系统属性（组合期不再 per-mount 读取）。
        GlassConfig.applyTierFromIntent(intent?.extras)
        GlassConfig.applyTierFromSystemProperty()
        GlassConfig.applyBackdropFromIntent(intent?.extras)
        GlassConfig.applyBackdropFromSystemProperty()
        // 状态容器由 ViewModel 持有；此处取同一实例，并在 setContent 之前尽早发布到只读镜像，
        // 保证前台服务（含由 START_STICKY 重建的服务）随时可读，不会拿到静默的 null。
        val st = vm.state
        // 冷启首帧前按已保存 themeMode + 系统暗色解析栏图标明暗，避免深色主题首帧白闪。
        val sysDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val coldDark = st.themeMode.isDark(sysDark)
        // 真·边到边：系统状态栏 / 导航栏保留可见；不再隐藏系统栏、不再自绘假状态栏。
        enableEdgeToEdge(
            statusBarStyle = if (coldDark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = if (coldDark) SystemBarStyle.dark(Color.TRANSPARENT)
            else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        AppHolder.publish(st)
        requestNotificationPermissionIfNeeded()
        // 冷启动对账：reconcile 在 IO 线程经单一锁串行化，不在主线程做 PackageManager IPC；
        // selected 直接取 settings 的 appIcon（单一数据源）。一致时内部短路 0 次写，
        // 仅在不一致（多余启用 / 缺失 / 遗留双启用）时才把非 selected 别名强制 DISABLED。
        runCatching { LauncherIcon.reconcile(this, st.appIcon) }
        // 杀进程重启恢复由下方单一 LaunchedEffect(st.timerRunning) 统一 start/stop，
        // 此处不再重复 start，避免双次拉起前台服务。
        setContent {
            val sysDark = isSystemInDarkTheme()
            val dark = st.themeMode.isDark(sysDark)
            FocusTheme(
                st.palette,
                st.themeMode,
                sysDark,
                accentHex = AccentColors.ALL[st.themeIndex].hex,
            ) {
                val view = LocalView.current
                LaunchedEffect(dark, st.preventSleep) {
                    val win = (view.context as? Activity)?.window
                    if (st.preventSleep) win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
                TimerDriver(st)
                LaunchedEffect(st.timerRunning) {
                    if (st.timerRunning) TimerService.start(this@MainActivity)
                    else TimerService.stop(this@MainActivity)
                }
                AppShell(st)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // R31：持久化写盘已下沉到单线程 IO 队列；退后台时把排空任务投递到 IO 线程异步执行，
        // 不在主线程 latch 阻塞等待（避免退后台卡帧 / 被 ANR）。写穿缓存已持有最新值，
        // 进程存活期内由 IO 线程串行落盘；崩溃关键路径仍走同步写，不依赖此处。
        FileStore.flushAsync()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

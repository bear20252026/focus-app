package com.focus.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.focus.app.core.AppState
import com.focus.app.core.Repo
import com.focus.app.core.ServiceDecision
import com.focus.app.core.ServiceDecisionKind
import com.focus.app.core.WarnLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 计时前台服务：
 * - 常驻通知显示当前相位 + 剩余时间；每 5 秒刷新一次（不做每秒自减，剩余仍由时间戳模型重算）；
 * - 相位到点发高优先级通知，渠道开启震动 + 默认提示音；
 * - 进程被系统回收后由 `START_STICKY` 重建，MainActivity 启动时按持久化状态恢复并重启服务。
 */
class TimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var refreshJob: kotlinx.coroutines.Job? = null
    private var lastPhase: Int = -1

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            refreshJob?.cancel()
            stopSelf()
            return START_NOT_STICKY
        }
        val st = AppHolder.state
        val decision = ServiceDecision.decide(
            statePresent = st != null,
            timerRunning = st?.timerRunning == true,
        )
        // 顺序硬要求：被 startForegroundService 拉起后，必须在 5 秒内完成前台化，
        // 否则 API 31+ 抛 ForegroundServiceDidNotStartInTimeException；
        // 因此即便状态为空，也先用最小可用通知 startForeground，之后才判断是否停止。
        startForegroundCompat(
            if (st != null) buildStatusNotification(st) else buildPlaceholderNotification(),
        )

        if (decision.kind == ServiceDecisionKind.TICK && st != null) {
            lastPhase = st.timerPhase
            // 重复 start：先取消旧 job 再赋新 job，任意时刻只保留一个刷新循环。
            refreshJob?.cancel()
            refreshJob = scope.launch {
                while (isActive) {
                    delay(REFRESH_INTERVAL_MS)
                    refresh()
                }
            }
            return START_STICKY
        }
        refreshJob?.cancel()
        stopSelf()
        return START_NOT_STICKY
    }

    /** 按目标 API 选择前台服务类型；API 34+ 声明 specialUse，低版本传 0 由 ServiceCompat 兼容处理。 */
    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIF_ID, notification, type)
    }

    /** 状态尚未就绪时的最小占位通知：保证前台化时通知内容可显示，不依赖 AppState。 */
    private fun buildPlaceholderNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_clock)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.timer_title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun refresh() {
        val st = AppHolder.state ?: run { stopSelf(); return }
        st.pulse()
        if (st.timerPhase != lastPhase) {
            postFinishNotification(st)
            lastPhase = st.timerPhase
        }
        if (!st.timerRunning) {
            stopSelf()
            return
        }
        notifyManager().notify(NOTIF_ID, buildStatusNotification(st))
    }

    // ---------- 通知构造 ----------

    private fun buildStatusNotification(st: AppState): Notification {
        val kind = st.phaseKind(st.timerPhase)
        val nextLabel = getString(phaseRes(st.phaseKind((st.timerPhase + 1) % PHASE_COUNT)))
        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_clock)
            .setContentTitle(getString(phaseRes(kind)))
            .setContentText(getString(R.string.timer_sub_next, nextLabel))
            .setContentInfo(Repo.formatClock(st.timerLeftSec))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPendingIntent())
            .build()
    }

    private fun postFinishNotification(st: AppState) {
        val kind = st.phaseKind(st.timerPhase)
        val nextLabel = getString(phaseRes(st.phaseKind((st.timerPhase + 1) % PHASE_COUNT)))
        val n = NotificationCompat.Builder(this, CHANNEL_FINISH)
            .setSmallIcon(R.drawable.ic_clock)
            .setContentTitle(getString(R.string.timer_finish_title, getString(phaseRes(kind))))
            .setContentText(getString(R.string.timer_finish_body, nextLabel))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openAppPendingIntent())
            .build()
        notifyManager().notify(FINISH_NOTIF_ID, n)
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(this, 0, intent, flags)
    }

    private fun phaseRes(kind: String): Int = when (kind) {
        "focus" -> R.string.timer_phase_focus
        "short" -> R.string.timer_phase_short
        "long" -> R.string.timer_phase_long
        else -> R.string.timer_phase_break
    }

    private fun notifyManager(): NotificationManager =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun createChannels() {
        val status = NotificationChannel(
            CHANNEL_STATUS, getString(R.string.notif_channel_status),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_status_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        val finish = NotificationChannel(
            CHANNEL_FINISH, getString(R.string.notif_channel_finish),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = getString(R.string.notif_channel_finish_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 200, 300)
            enableLights(true)
        }
        notifyManager().createNotificationChannels(listOf(status, finish))
    }

    override fun onDestroy() {
        // 先终止刷新 job，再取消自建作用域，避免销毁后协程残留泄漏。
        refreshJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    companion object {
        const val ACTION_STOP = "com.focus.app.action.STOP"
        private const val CHANNEL_STATUS = "focus_status"
        private const val CHANNEL_FINISH = "focus_finish"
        private const val NOTIF_ID = 1001
        private const val FINISH_NOTIF_ID = 1002
        private const val PHASE_COUNT = 4
        private const val REFRESH_INTERVAL_MS = 5_000L
        private const val TAG = "TimerService"

        /** 启动计时服务；API 26+ 走前台服务，低版本退回普通服务。 */
        fun start(ctx: Context) {
            val i = Intent(ctx, TimerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { ctx.startForegroundService(i) }
                    .onFailure { reportStartFailure(it) }
            } else {
                runCatching { ctx.startService(i) }
                    .onFailure { reportStartFailure(it) }
            }
        }

        private fun reportStartFailure(e: Throwable) {
            // API 31+ 后台发起前台服务可能被系统拦截抛 ForegroundServiceStartNotAllowedException；
            // 该异常类在低版本不存在，类型判定隔离在 [isFgsStartNotAllowed] 的 S 分支内，
            // 避免低版本类加载期 NoClassDefFoundError。失败只记日志，不再次抛出、不崩进程。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isFgsStartNotAllowed(e)) {
                WarnLog.w(TAG, "Foreground service start blocked: ${e.message}")
            } else {
                WarnLog.w(TAG, "Service start failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }

        @RequiresApi(Build.VERSION_CODES.S)
        private fun isFgsStartNotAllowed(e: Throwable): Boolean =
            e is android.app.ForegroundServiceStartNotAllowedException

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, TimerService::class.java))
        }
    }
}

package com.focus.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.focus.app.core.AppState
import com.focus.app.core.Repo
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
            stopSelf()
            return START_NOT_STICKY
        }
        val st = AppHolder.state
        if (st == null || !st.timerRunning) {
            stopSelf()
            return START_NOT_STICKY
        }
        lastPhase = st.timerPhase
        startForeground(NOTIF_ID, buildStatusNotification(st))
        refreshJob = scope.launch {
            while (isActive) {
                delay(REFRESH_INTERVAL_MS)
                refresh()
            }
        }
        return START_STICKY
    }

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

        /** 启动计时服务；API 26+ 走前台服务，低版本退回普通服务。 */
        fun start(ctx: Context) {
            val i = Intent(ctx, TimerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(i)
            } else {
                ctx.startService(i)
            }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, TimerService::class.java))
        }
    }
}

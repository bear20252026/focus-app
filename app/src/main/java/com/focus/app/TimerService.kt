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
import com.focus.app.core.LocaleHelper
import com.focus.app.core.NotifyBuilder
import com.focus.app.core.NotificationSpec
import com.focus.app.core.PhaseCompletion
import com.focus.app.core.ServiceDecision
import com.focus.app.core.ServiceDecisionKind
import com.focus.app.core.ServicePolicy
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
 *
 * 节奏约束（双驱动口径）：UI 侧 `TimerDriver` 每 200ms 打一次时间戳脉冲只刷新前台面板；
 * 本服务的 5 秒循环只负责常驻通知刷新与相位完成通知，两者不互相依赖、不叠加计时自减。
 */
class TimerService : Service() {

    // 通知刷新 / 脉冲都跑在主线程：Main.immediate 让首个调度在当前帧立即执行，
    // 避免跨线程读写 AppState 可观察状态；持久化仍由 FileStore 的 @Synchronized 兜底互斥。
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var refreshJob: kotlinx.coroutines.Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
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
        if (ServicePolicy.shouldStartForeground(action)) {
            startForegroundCompat(
                buildNotification(if (st != null) statusSpec(st) else placeholderSpec()),
            )
        }

        if (decision.kind == ServiceDecisionKind.TICK && st != null) {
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
        // 部分 OEM / 后台限制下 startForeground 可能抛异常；兜底吞掉只记日志，不崩进程。
        runCatching { ServiceCompat.startForeground(this, NOTIF_ID, notification, type) }
            .onFailure { WarnLog.w(TAG, "startForeground failed: ${it.javaClass.simpleName}") }
    }

    /** 状态尚未就绪时的最小占位通知：保证前台化时通知内容可显示，不依赖 AppState。 */
    private fun placeholderSpec(): NotificationSpec =
        NotifyBuilder.placeholder(
            title = getString(R.string.app_name),
            text = getString(R.string.timer_title),
        )

    private fun refresh() {
        val st = AppHolder.state ?: run { stopSelf(); return }
        st.pulse()
        // 完成通知只消费控制器抛出的自然完成事件：手动 prev/next/setPhase/reset 不产生事件。
        val completion = st.pollCompletion()
        if (completion != null) postFinishNotification(st, completion)
        if (!st.timerRunning) {
            stopSelf()
            return
        }
        notifyManager().notify(NOTIF_ID, buildNotification(statusSpec(st)))
    }

    /** 按应用语言包装的上下文：通知文案跟随应用内语言，而不是系统区域。 */
    private fun themedCtx(st: AppState): Context = LocaleHelper.wrap(this, st.lang)

    // ---------- 通知构造 ----------

    private fun statusSpec(st: AppState): NotificationSpec {
        val ctx = themedCtx(st)
        val kind = st.phaseKind(st.timerPhase)
        val nextKind = st.phaseKind((st.timerPhase + 1) % PHASE_COUNT)
        val endEpochMs = st.now + st.timerLeftSec * 1000L
        return NotifyBuilder.status(
            phaseLabel = ctx.getString(phaseRes(kind)),
            nextLabel = ctx.getString(phaseRes(nextKind)),
            nextTextTemplate = ctx.getString(R.string.timer_sub_next),
            leftSec = st.timerLeftSec,
            endEpochMs = endEpochMs,
        )
    }

    private fun finishSpec(st: AppState, completion: PhaseCompletion): NotificationSpec {
        val ctx = themedCtx(st)
        return NotifyBuilder.finish(
            phaseLabel = ctx.getString(phaseRes(completion.completedKind)),
            nextLabel = ctx.getString(phaseRes(completion.nextKind)),
            titleTemplate = ctx.getString(R.string.timer_finish_title),
            bodyTemplate = ctx.getString(R.string.timer_finish_body),
        )
    }

    /** 把纯通知描述映射到系统通知构造器；文案模板已在 spec 内完成插值。 */
    private fun buildNotification(spec: NotificationSpec): Notification {
        val builder = NotificationCompat.Builder(this, spec.channel)
            .setSmallIcon(R.drawable.ic_clock)
            .setContentTitle(spec.title)
            .setContentText(spec.text)
            .setOngoing(spec.ongoing)
            .setOnlyAlertOnce(spec.onlyAlertOnce)
            .setAutoCancel(spec.autoCancel)
        spec.subText?.let { builder.setSubText(it) }
        if (spec.usesChronometer) {
            builder.setUsesChronometer(true)
            builder.setChronometerCountDown(spec.chronometerCountDown)
            spec.whenMs?.let { builder.setWhen(it) }
        }
        spec.priority?.let { builder.setPriority(it) }
        spec.category?.let { builder.setCategory(it) }
        if (spec.opensApp) builder.setContentIntent(openAppPendingIntent())
        return builder.build()
    }

    private fun postFinishNotification(st: AppState, completion: PhaseCompletion) {
        // R29 P1-03：通知开关由设置仓真实持久化；关闭时不再发相位完成提醒弹窗。
        // 常驻状态通知属前台服务前台化必需，仍按 FGS 要求保留（见 docs/evidence/r29_entry_fixes.md）。
        if (!st.notifications) return
        notifyManager().notify(FINISH_NOTIF_ID, buildNotification(finishSpec(st, completion)))
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        // API 31+ 必须显式指定可变性；IMMUTABLE 防止外部应用改写 extras。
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
        // NotificationChannel / createNotificationChannels 为 API 26 (O) 专属；
        // SDK<O 直接返回，不在低版本解析该类，避免类加载期 NoClassDefFoundError。
        // 渠道构造整体隔离到 [createChannelsOnO]，并标注 @RequiresApi(O)。
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        createChannelsOnO()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createChannelsOnO() {
        val status = NotificationChannel(
            NotifyBuilder.CHANNEL_STATUS, getString(R.string.notif_channel_status),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_status_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        val finish = NotificationChannel(
            NotifyBuilder.CHANNEL_FINISH, getString(R.string.notif_channel_finish),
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
        const val ACTION_STOP = ServicePolicy.ACTION_STOP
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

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
import com.focus.app.core.LocaleHelper
import com.focus.app.core.NotifyBuilder
import com.focus.app.core.NotificationSpec
import com.focus.app.core.ServicePolicy
import com.focus.app.core.WarnLog
import com.focus.app.domain.timer.PhaseCompletion
import com.focus.app.domain.timer.TimerSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 计时前台服务（#13 §4.3）：
 * - `onStartCommand` 先在 5 秒 FGS 窗口内 `startForeground` 挂最小占位通知，再做状态恢复；
 * - 在 serviceScope 协程里调用 `timerCoordinator.ensureRestored()`：非运行态直接 `stopSelf()`；
 * - 运行态收集 `timerCoordinator.state` 刷新常驻通知（相位 / 暂停 / 延长变化时更新，
 *   剩余时长由系统原生 Chronometer 渲染，不做每秒通知 spam）；
 * - 收集 `timerCoordinator.completions` 发高优先级相位完成提醒（尊重通知开关）；
 * - START_STICKY 被系统重建时，无 MainActivity 也能从 checkpoint 恢复活跃倒计时。
 *
 * 计时引擎只存在于进程级 `AppContainer.timerCoordinator`，本服务只读协调器，不持有 Activity / ViewModel。
 */
class TimerService : Service() {

    // 通知刷新 / 事件收集都跑在主线程：Main.immediate 让首个调度在当前帧立即执行，
    // 避免跨线程读写协调器状态；持久化仍由 FileStore 的 @Synchronized 兜底互斥。
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    private lateinit var container: AppContainer
    private val coordinator get() = container.timerCoordinator

    override fun onCreate() {
        super.onCreate()
        container = (application as FocusApplication).container
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            collectorJob?.cancel()
            stopSelf()
            return START_NOT_STICKY
        }

        // 顺序硬要求：被 startForegroundService 拉起后，必须在 5 秒内完成前台化，
        // 否则 API 31+ 抛 ForegroundServiceDidNotStartInTimeException；
        // 因此即便尚未恢复状态，也先用最小可用通知 startForeground，之后才判断是否停止。
        if (ServicePolicy.shouldStartForeground(action)) {
            startForegroundCompat(buildNotification(placeholderSpec()))
        }

        collectorJob?.cancel()
        collectorJob = scope.launch {
            // 幂等恢复：进程被回收后由 START_STICKY 重建，无 MainActivity 也能对账 checkpoint。
            coordinator.ensureRestored()
            if (!coordinator.state.value.running) {
                stopSelf()
                return@launch
            }

            // 常驻状态通知：状态流驱动刷新；剩余时长挂原生 Chronometer，不做每秒轮询通知。
            launch {
                coordinator.state.collect { snapshot ->
                    if (!snapshot.running) {
                        stopSelf()
                        return@collect
                    }
                    notifyManager().notify(NOTIF_ID, buildNotification(statusSpec(snapshot)))
                }
            }

            // 相位完成事件：只消费协调器抛出的自然完成事件；手动 prev/next/setPhase/finishEarly 不产生事件。
            launch {
                coordinator.completions.collect { completion ->
                    postFinishNotification(completion)
                }
            }
        }
        return START_STICKY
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

    /** 状态尚未就绪时的最小占位通知：保证前台化时通知内容可显示，不依赖计时状态。 */
    private fun placeholderSpec(): NotificationSpec =
        NotifyBuilder.placeholder(
            title = getString(R.string.app_name),
            text = getString(R.string.timer_title),
        )

    /** 按应用语言包装的上下文：通知文案跟随应用内语言，而不是系统区域。 */
    private fun themedCtx(): Context = LocaleHelper.wrap(this, container.settingsRepository.lang)

    // ---------- 通知构造 ----------

    private fun statusSpec(snap: TimerSnapshot): NotificationSpec {
        val ctx = themedCtx()
        val kind = coordinator.phaseKind(snap.phaseIndex)
        val nextKind = coordinator.phaseKind((snap.phaseIndex + 1) % PHASE_COUNT)
        val endEpochMs = container.clock.nowMs() + snap.leftSec * 1000L
        return NotifyBuilder.status(
            phaseLabel = ctx.getString(phaseRes(kind)),
            nextLabel = ctx.getString(phaseRes(nextKind)),
            nextTextTemplate = ctx.getString(R.string.timer_sub_next),
            leftSec = snap.leftSec,
            endEpochMs = endEpochMs,
        )
    }

    private fun finishSpec(completion: PhaseCompletion): NotificationSpec {
        val ctx = themedCtx()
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

    private fun postFinishNotification(completion: PhaseCompletion) {
        // R29 P1-03：通知开关由设置仓真实持久化；关闭时不再发相位完成提醒弹窗。
        // 常驻状态通知属前台服务前台化必需，仍按 FGS 要求保留。
        if (!container.settingsRepository.notifications) return
        notifyManager().notify(FINISH_NOTIF_ID, buildNotification(finishSpec(completion)))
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
        // 先终止收集 job，再取消自建作用域，避免销毁后协程残留泄漏。
        collectorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    companion object {
        const val ACTION_STOP = ServicePolicy.ACTION_STOP
        private const val NOTIF_ID = 1001
        private const val FINISH_NOTIF_ID = 1002
        private const val PHASE_COUNT = 4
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

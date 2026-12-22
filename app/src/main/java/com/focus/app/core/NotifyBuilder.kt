package com.focus.app.core

import java.util.Locale

/**
 * 通知构造纯模型（不触达 Android 框架，便于 JVM 单测固定通知语义）。
 * 文案模板由服务侧从资源解析后注入；本层只决定通知结构、标志位与剩余时间格式化。
 */

/** 相位文案表；key 与 `TimerCoordinator.phaseKind` 返回值一致（focus/short/long/break）。 */
data class PhaseLabels(
    val focus: String,
    val short: String,
    val long: String,
    val breakRest: String,
) {
    fun label(kind: String): String = when (kind) {
        "focus" -> focus
        "short" -> short
        "long" -> long
        else -> breakRest
    }
}

/** 待构造通知的纯描述；服务侧据此映射 NotificationCompat.Builder。 */
data class NotificationSpec(
    val channel: String,
    val title: String,
    val text: String,
    /** 替代已弃用的 contentInfo：展示在标题右侧的辅助信息（剩余 mm:ss）。 */
    val subText: String?,
    val ongoing: Boolean,
    val onlyAlertOnce: Boolean,
    val autoCancel: Boolean,
    /** 渠道默认优先级为 null；高优先级通知显式给 [PRIORITY_HIGH]。 */
    val priority: Int?,
    val category: String?,
    val opensApp: Boolean,
    /** 是否启用系统原生倒计时 Chronometer；倒计时通知不在服务端每秒轮询刷新。 */
    val usesChronometer: Boolean,
    /** Chronometer 是否倒计；true 时 [whenMs] 为目标完成时刻（epoch 毫秒）。 */
    val chronometerCountDown: Boolean,
    /** Chronometer 目标时刻（epoch 毫秒）；null 表示不挂 Chronometer。 */
    val whenMs: Long?,
) {
    companion object {
        const val PRIORITY_HIGH = 1
        const val CATEGORY_ALARM = "alarm"
    }
}

object NotifyBuilder {
    const val CHANNEL_STATUS = "focus_status"
    const val CHANNEL_FINISH = "focus_finish"

    /** 占位通知：状态容器尚未就绪时的最小可用通知，不挂点击行为。 */
    fun placeholder(title: String, text: String): NotificationSpec =
        NotificationSpec(
            channel = CHANNEL_STATUS,
            title = title,
            text = text,
            subText = null,
            ongoing = true,
            onlyAlertOnce = true,
            autoCancel = false,
            priority = null,
            category = null,
            opensApp = false,
            usesChronometer = false,
            chronometerCountDown = false,
            whenMs = null,
        )

    /**
     * 常驻状态通知：标题=当前相位，正文=下一时段，subText=剩余 mm:ss。
     * 启用原生倒计时 Chronometer（倒计到 [endEpochMs]），由系统渲染剩余时长，无需服务端每秒刷新。
     */
    fun status(
        phaseLabel: String,
        nextLabel: String,
        nextTextTemplate: String,
        leftSec: Int,
        endEpochMs: Long? = null,
    ): NotificationSpec =
        NotificationSpec(
            channel = CHANNEL_STATUS,
            title = phaseLabel,
            text = formatTemplate(nextTextTemplate, nextLabel),
            subText = Repo.formatClock(leftSec),
            ongoing = true,
            onlyAlertOnce = true,
            autoCancel = false,
            priority = null,
            category = null,
            opensApp = true,
            usesChronometer = true,
            chronometerCountDown = true,
            whenMs = endEpochMs,
        )

    /** 相位完成通知：高优先级、告警类别、点击后自动消失。 */
    fun finish(
        phaseLabel: String,
        nextLabel: String,
        titleTemplate: String,
        bodyTemplate: String,
    ): NotificationSpec =
        NotificationSpec(
            channel = CHANNEL_FINISH,
            title = formatTemplate(titleTemplate, phaseLabel),
            text = formatTemplate(bodyTemplate, nextLabel),
            subText = null,
            ongoing = false,
            onlyAlertOnce = false,
            autoCancel = true,
            priority = NotificationSpec.PRIORITY_HIGH,
            category = NotificationSpec.CATEGORY_ALARM,
            opensApp = true,
            usesChronometer = false,
            chronometerCountDown = false,
            whenMs = null,
        )

    /** 模板插值：统一 Locale.ROOT，避免非 ASCII 数字方言下 `%1$s` / 数字格式化异常。 */
    private fun formatTemplate(template: String, arg: String): String =
        runCatching { String.format(Locale.ROOT, template, arg) }.getOrDefault(template)
}

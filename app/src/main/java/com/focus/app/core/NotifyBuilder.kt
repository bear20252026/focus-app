package com.focus.app.core

/**
 * 通知构造纯模型（不触达 Android 框架，便于 JVM 单测固定通知语义）。
 * 文案模板由服务侧从资源解析后注入；本层只决定通知结构、标志位与剩余时间格式化。
 */

/** 相位文案表；key 与 `TimerController.phaseKind` 返回值一致（focus/short/long/break）。 */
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
    val contentInfo: String?,
    val ongoing: Boolean,
    val onlyAlertOnce: Boolean,
    val autoCancel: Boolean,
    /** 渠道默认优先级为 null；高优先级通知显式给 [PRIORITY_HIGH]。 */
    val priority: Int?,
    val category: String?,
    val opensApp: Boolean,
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
            contentInfo = null,
            ongoing = true,
            onlyAlertOnce = true,
            autoCancel = false,
            priority = null,
            category = null,
            opensApp = false,
        )

    /** 常驻状态通知：标题=当前相位，正文=下一时段，信息=剩余 mm:ss。 */
    fun status(
        phaseLabel: String,
        nextLabel: String,
        nextTextTemplate: String,
        leftSec: Int,
    ): NotificationSpec =
        NotificationSpec(
            channel = CHANNEL_STATUS,
            title = phaseLabel,
            text = nextTextTemplate.format(nextLabel),
            contentInfo = Repo.formatClock(leftSec),
            ongoing = true,
            onlyAlertOnce = true,
            autoCancel = false,
            priority = null,
            category = null,
            opensApp = true,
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
            title = titleTemplate.format(phaseLabel),
            text = bodyTemplate.format(nextLabel),
            contentInfo = null,
            ongoing = false,
            onlyAlertOnce = false,
            autoCancel = true,
            priority = NotificationSpec.PRIORITY_HIGH,
            category = NotificationSpec.CATEGORY_ALARM,
            opensApp = true,
        )
}

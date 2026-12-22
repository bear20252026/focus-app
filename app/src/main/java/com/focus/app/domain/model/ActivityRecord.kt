package com.focus.app.domain.model

/**
 * 活动记录领域模型（schema v2）。
 *
 * @param id 稳定标识
 * @param kind `focus` / `short` / `long` / `reading`
 * @param label kind=reading 时为用户输入的活动名；其余为 null
 * @param taskId kind=focus 时关联任务；休息 / 读书为 null
 * @param startMs epoch 毫秒起
 * @param endMs epoch 毫秒止
 * @param sec 实际已过秒数
 * @param detail 手动补录的「工作内容」多行文本；无则 null
 */
data class ActivityRecord(
    val id: String,
    val kind: String,
    val label: String? = null,
    val taskId: String? = null,
    val startMs: Long,
    val endMs: Long,
    val sec: Int,
    val detail: String? = null,
) {
    companion object {
        const val KIND_FOCUS = "focus"
        const val KIND_SHORT = "short"
        const val KIND_LONG = "long"
        const val KIND_READING = "reading"
    }
}

/**
 * 写入闸门结果：[Accepted] 表示记录已落库并持久化；[Rejected] 携带稳定提示键，
 * 记录未入库，调用方应留在页内反馈原因。
 */
sealed class RecordResult {
    /** 闸门放行：记录已写入并持久化。 */
    data object Accepted : RecordResult()

    /** 闸门拒绝：[reason] 为稳定提示键（`record_invalid` / `record_overlong` / `record_overlap`）。 */
    data class Rejected(val reason: String) : RecordResult()
}

/** 闸门拒绝原因键（与 strings_hint.xml 一一对应；UI 经 showHint 透传）。 */
object RecordGateReason {
    /** 区间倒挂 / 空时长 / 非法秒数。 */
    const val INVALID = "record_invalid"

    /** 墙钟区间超过 24h。 */
    const val OVERLONG = "record_overlong"

    /** 与既有记录区间相交（相邻相切不算重叠）。 */
    const val OVERLAP = "record_overlap"
}

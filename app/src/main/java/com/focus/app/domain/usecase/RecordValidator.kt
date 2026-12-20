package com.focus.app.domain.usecase

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.RecordGateReason
import com.focus.app.domain.model.RecordResult

/**
 * 记录写入闸门（纯 Kotlin 领域用例，不依赖 Android / Compose / 存储层）。
 *
 * 口径与既有实现一致：
 * - 区间倒挂（`endMs <= startMs`）、空时长 / 非法秒数：拒绝；
 * - 墙钟区间超过 24h：拒绝；
 * - 与既有记录区间相交：拒绝（相邻相切，既有 end == 新 start 不算重叠）。
 */
object RecordValidator {
    /** 单条记录合法时长上界：24h（秒）。 */
    const val MAX_SEC: Int = 24 * 60 * 60

    /**
     * @param record 待写入记录
     * @param existing 既有记录（用于重叠检测）
     * @return [RecordResult.Accepted] 放行；[RecordResult.Rejected] 携带原因键
     */
    fun validate(record: ActivityRecord, existing: List<ActivityRecord>): RecordResult {
        if (record.endMs <= record.startMs) {
            return RecordResult.Rejected(RecordGateReason.INVALID)
        }
        if (record.sec !in 1..MAX_SEC) {
            return RecordResult.Rejected(RecordGateReason.INVALID)
        }
        if (record.endMs - record.startMs > MAX_SEC * 1000L) {
            return RecordResult.Rejected(RecordGateReason.OVERLONG)
        }
        val overlaps = existing.any { it.startMs < record.endMs && record.startMs < it.endMs }
        if (overlaps) {
            return RecordResult.Rejected(RecordGateReason.OVERLAP)
        }
        return RecordResult.Accepted
    }
}

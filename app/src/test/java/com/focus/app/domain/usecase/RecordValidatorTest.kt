package com.focus.app.domain.usecase

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.RecordGateReason
import com.focus.app.domain.model.RecordResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [RecordValidator] 闸门口径纯 JVM 回归。 */
class RecordValidatorTest {

    private fun record(start: Long, end: Long, sec: Int) = ActivityRecord(
        id = "r",
        kind = ActivityRecord.KIND_FOCUS,
        startMs = start,
        endMs = end,
        sec = sec,
    )

    @Test
    fun validRecord_isAccepted() {
        val result = RecordValidator.validate(record(1_000, 61_000, 60), emptyList())
        assertTrue(result is RecordResult.Accepted)
    }

    @Test
    fun invertedRange_isRejectedInvalid() {
        val result = RecordValidator.validate(record(61_000, 1_000, 60), emptyList())
        assertEquals(RecordGateReason.INVALID, (result as RecordResult.Rejected).reason)
    }

    @Test
    fun zeroSecond_isRejectedInvalid() {
        val result = RecordValidator.validate(record(1_000, 61_000, 0), emptyList())
        assertEquals(RecordGateReason.INVALID, (result as RecordResult.Rejected).reason)
    }

    @Test
    fun overTwentyFourHours_isRejectedOverlong() {
        // sec 在合法区间内（3600s），仅墙钟区间超过 24h，触发 OVERLONG 闸门。
        val result = RecordValidator.validate(record(1_000, 25L * 3_600_000, 3_600), emptyList())
        assertEquals(RecordGateReason.OVERLONG, (result as RecordResult.Rejected).reason)
    }

    @Test
    fun overlappingRecord_isRejectedOverlap() {
        val existing = listOf(record(1_000, 61_000, 60))
        val result = RecordValidator.validate(record(30_000, 90_000, 60), existing)
        assertEquals(RecordGateReason.OVERLAP, (result as RecordResult.Rejected).reason)
    }

    @Test
    fun adjacentTangent_isAccepted() {
        val existing = listOf(record(1_000, 61_000, 60))
        val result = RecordValidator.validate(record(61_000, 121_000, 60), existing)
        assertTrue(result is RecordResult.Accepted)
    }
}

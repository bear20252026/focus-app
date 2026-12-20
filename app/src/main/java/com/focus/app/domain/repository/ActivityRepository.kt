package com.focus.app.domain.repository

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.MonthTotal
import com.focus.app.domain.model.RecordResult
import kotlinx.coroutines.flow.Flow

/**
 * 活动记录领域仓库契约（#13 §4.2）。
 */
interface ActivityRepository {
    /** 起止毫秒区间内的记录可观察流（半开区间 [startMs, endMs)）。 */
    fun observeRecords(startMs: Long, endMs: Long): Flow<List<ActivityRecord>>

    /** 指定年度 12 个月的专注汇总可观察流。 */
    fun observeMonthTotals(year: Int): Flow<List<MonthTotal>>

    /** 经合法性 / 重叠闸门写入；返回 [RecordResult]。 */
    suspend fun addValidated(record: ActivityRecord): RecordResult

    /** 按 id 删除记录。 */
    suspend fun delete(id: String)
}

package com.focus.app.domain.repository

import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.MonthTotal
import com.focus.app.domain.model.RecordResult
import com.focus.app.domain.usecase.RecordValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** 内存假活动记录仓库：闸门复用 [RecordValidator]，行为对齐领域契约。 */
class FakeActivityRepository : ActivityRepository {

    private val records = MutableStateFlow<List<ActivityRecord>>(emptyList())

    override fun observeRecords(startMs: Long, endMs: Long): Flow<List<ActivityRecord>> =
        records.map { list -> list.filter { it.startMs < endMs && it.endMs > startMs } }

    override fun observeMonthTotals(year: Int): Flow<List<MonthTotal>> =
        records.map { emptyList() }

    override suspend fun addValidated(record: ActivityRecord): RecordResult {
        val result = RecordValidator.validate(record, records.value)
        if (result == RecordResult.Accepted) {
            records.value = records.value + record
        }
        return result
    }

    override suspend fun delete(id: String) {
        records.value = records.value.filterNot { it.id == id }
    }

    /** 测试辅助：当前全部记录。 */
    fun all(): List<ActivityRecord> = records.value
}

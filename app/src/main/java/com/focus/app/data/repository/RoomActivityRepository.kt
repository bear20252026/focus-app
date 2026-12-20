package com.focus.app.data.repository

import com.focus.app.data.local.ActivityDao
import com.focus.app.data.local.ActivityRecordEntity
import com.focus.app.domain.clock.Clock
import com.focus.app.domain.model.ActivityRecord
import com.focus.app.domain.model.MonthTotal
import com.focus.app.domain.model.RecordResult
import com.focus.app.domain.repository.ActivityRepository
import com.focus.app.domain.usecase.RecordValidator
import com.focus.app.domain.usecase.StatsCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Room 后端的活动记录领域仓库实现。 */
class RoomActivityRepository(
    private val dao: ActivityDao,
    private val clock: Clock,
) : ActivityRepository {

    override fun observeRecords(startMs: Long, endMs: Long): Flow<List<ActivityRecord>> =
        dao.observeRecords(startMs, endMs).map { list -> list.map(ActivityRecordEntity::toDomain) }

    override fun observeMonthTotals(year: Int): Flow<List<MonthTotal>> =
        dao.observeAll().map { list ->
            StatsCalculator.monthTotals(list.map(ActivityRecordEntity::toDomain), year, clock.zone())
        }

    override suspend fun addValidated(record: ActivityRecord): RecordResult {
        val existing = dao.observeAll().first().map(ActivityRecordEntity::toDomain)
        val result = RecordValidator.validate(record, existing)
        if (result == RecordResult.Accepted) {
            dao.upsert(record.toEntity())
        }
        return result
    }

    override suspend fun delete(id: String) = dao.delete(id)

    private fun ActivityRecord.toEntity(): ActivityRecordEntity = ActivityRecordEntity(
        id = id,
        kind = kind,
        label = label,
        taskId = taskId,
        startMs = startMs,
        endMs = endMs,
        sec = sec,
        detail = detail,
    )

    private fun ActivityRecordEntity.toDomain(): ActivityRecord = ActivityRecord(
        id = id,
        kind = kind,
        label = label,
        taskId = taskId,
        startMs = startMs,
        endMs = endMs,
        sec = sec,
        detail = detail,
    )
}

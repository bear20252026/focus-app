package com.focus.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** 活动记录 Room 数据访问。 */
@Dao
interface ActivityDao {

    /** 半开区间相交记录：[startMs, endMs) 与既有区间相交即返回。 */
    @Query("SELECT * FROM activity_records WHERE endMs > :startMs AND startMs < :endMs ORDER BY startMs ASC")
    fun observeRecords(startMs: Long, endMs: Long): Flow<List<ActivityRecordEntity>>

    /** 全部记录流（年度汇总 / 重叠检测在仓库层按时间窗过滤）。 */
    @Query("SELECT * FROM activity_records ORDER BY startMs ASC")
    fun observeAll(): Flow<List<ActivityRecordEntity>>

    /** 一次性读取全部记录（迁移断言 / 后台校验用，不依赖 Flow 首次发射时序）。 */
    @Query("SELECT * FROM activity_records ORDER BY startMs ASC")
    suspend fun getAll(): List<ActivityRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: ActivityRecordEntity)

    @Query("DELETE FROM activity_records WHERE id = :id")
    suspend fun delete(id: String)
}

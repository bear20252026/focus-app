package com.focus.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 应用唯一 Room 数据库（#13 §1.5 单一持久化源）。
 *
 * 构造只建立数据库持有者，不触发主线程磁盘读；首次查询在后台线程打开 SQLite。
 */
@Database(
    entities = [TaskEntity::class, DeletedTaskEntity::class, ActivityRecordEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class FocusDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun activityDao(): ActivityDao

    companion object {
        /** 生产入口：应用上下文 + 固定库名；不在主线程做同步打开。 */
        fun build(context: Context): FocusDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FocusDatabase::class.java,
                "focus.db",
            )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
}

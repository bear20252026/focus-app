package com.focus.app

import android.content.Context
import com.focus.app.core.ActivityRepository
import com.focus.app.core.FileStore
import com.focus.app.core.KotlinJsonCodec
import com.focus.app.core.SettingsRepository
import com.focus.app.core.Store
import com.focus.app.core.SystemClock
import com.focus.app.core.TaskRepository
import com.focus.app.core.Clock
import com.focus.app.data.local.FocusDatabase
import com.focus.app.data.local.LegacyV3Migrator
import com.focus.app.data.local.SettingsDataStore
import com.focus.app.data.repository.DataStoreSettingsRepository
import com.focus.app.data.repository.RoomActivityRepository
import com.focus.app.data.repository.RoomTaskRepository
import com.focus.app.domain.timer.TimerCoordinator
import com.focus.app.domain.repository.ActivityRepository as DomainActivityRepository
import com.focus.app.domain.repository.SettingsRepository as DomainSettingsRepository
import com.focus.app.domain.repository.TaskRepository as DomainTaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 进程级核心图（#13 §4.1）：拥有持久化、各仓库与唯一 [TimerCoordinator]。
 *
 * WO-3 装配口径：
 * - Room（任务 / 回收站 / 活动记录）+ DataStore Preferences（设置 / 检查点 / 引导态）为新单一持久化源；
 * - 旧 core 仓库作为门面兼容层暂留（WO-5 随 ViewModel / 门面退役），其协作器仍是既有计时协调器；
 * - 一次性 v3→v4 迁移在后台 IO 线程执行，冷启动构造期不做主线程同步磁盘读。
 */
class AppContainer(context: Context) {

    /** 进程级协程作用域：监督任务 + 默认调度器；内部节拍器在此之上运行。 */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 唯一时间源。 */
    val clock: Clock = SystemClock

    // ---------- WO-3 新持久化栈（Room + DataStore） ----------

    /** Room 数据库：构造只建立持有者，不在主线程打开 SQLite。 */
    val database: FocusDatabase = FocusDatabase.build(context)

    /** 设置 / 检查点 DataStore：惰性访问，构造期不读盘。 */
    val settingsDataStore: SettingsDataStore = SettingsDataStore(context)

    /** 设置领域仓库（DataStore 后端）。 */
    val domainSettingsRepository: DomainSettingsRepository =
        DataStoreSettingsRepository(settingsDataStore, appScope)

    /** 任务 / 回收站领域仓库（Room 后端）。 */
    val domainTaskRepository: DomainTaskRepository =
        RoomTaskRepository(database.taskDao(), clock)

    /** 活动记录领域仓库（Room 后端）。 */
    val domainActivityRepository: DomainActivityRepository =
        RoomActivityRepository(database.activityDao(), clock)

    /** 一次性 v3 遗留数据迁移器：含备份 + 幂等标记；后台执行。 */
    val legacyMigrator: LegacyV3Migrator =
        LegacyV3Migrator(context, database, settingsDataStore, appScope)

    // ---------- 既有门面兼容层（WO-5 退役） ----------

    private val codec = KotlinJsonCodec

    val store: Store = FileStore(context)

    val settingsRepository: SettingsRepository = SettingsRepository(store, codec)
    val taskRepository: TaskRepository = TaskRepository(store, codec, clock)
    val activityRepository: ActivityRepository = ActivityRepository(store, codec, clock, settingsRepository)

    /** 全应用唯一计时协调器；Activity / ViewModel / 服务共享本实例。 */
    val timerCoordinator: TimerCoordinator = TimerCoordinator(
        scope = appScope,
        clock = clock,
        settings = settingsRepository,
        tasks = taskRepository,
        activities = activityRepository,
        store = store,
        codec = codec,
    )

    init {
        // 迁移在后台 IO 线程执行，不阻塞冷启动；幂等标记防止重复导入。
        appScope.launch(Dispatchers.IO) {
            legacyMigrator.migrate()
        }
    }
}

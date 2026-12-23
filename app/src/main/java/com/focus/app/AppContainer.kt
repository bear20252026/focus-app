package com.focus.app

import android.content.Context
import com.focus.app.core.Clock
import com.focus.app.core.SystemClock
import com.focus.app.data.local.FocusDatabase
import com.focus.app.data.local.LegacyV3Migrator
import com.focus.app.data.local.SettingsDataStore
import com.focus.app.data.repository.DataStoreSettingsRepository
import com.focus.app.data.repository.RoomActivityRepository
import com.focus.app.data.repository.RoomTaskRepository
import com.focus.app.domain.repository.ActivityRepository
import com.focus.app.domain.repository.TaskRepository
import com.focus.app.domain.timer.TimerCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 进程级核心图（#13 §4.1）：拥有持久化、领域仓库与唯一 [TimerCoordinator]。
 *
 * 单一持久化与状态源（WO-3 / PR3 收口）：
 * - Room（任务 / 回收站 / 活动记录）+ DataStore Preferences（设置 / 检查点 / 引导态）是唯一持久化源；
 * - 对外只暴露 `domain.repository` 领域仓库（Room / DataStore 后端，Kotlin Flow / StateFlow 读侧）；
 *   不再保留 `core/*Repository` Compose 快照镜像，UI ViewModel 与 TimerCoordinator 直接依赖领域仓库；
 * - 一次性 v3→v4 迁移在后台 IO 线程执行，冷启动构造期不做主线程同步磁盘读。
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext ?: context

    /** 进程级协程作用域：监督任务 + 默认调度器；内部节拍器在此之上运行。 */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 唯一时间源（实现领域 Clock 接口）。 */
    val clock: Clock = SystemClock

    /** Room 数据库：构造只建立持有者，不在主线程打开 SQLite。 */
    val database: FocusDatabase = FocusDatabase.build(appContext)

    /** 设置 / 检查点 DataStore：惰性访问，构造期不读盘。 */
    val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)

    /** 设置领域仓库（DataStore 后端）。 */
    val settingsRepository: DataStoreSettingsRepository =
        DataStoreSettingsRepository(settingsDataStore, appScope)

    /** 任务 / 回收站领域仓库（Room 后端）。 */
    val taskRepository: TaskRepository =
        RoomTaskRepository(database.taskDao(), clock)

    /** 活动记录领域仓库（Room 后端）。 */
    val activityRepository: ActivityRepository =
        RoomActivityRepository(database.activityDao(), clock)

    /** 一次性 v3 遗留数据迁移器：含备份 + 幂等标记；后台执行。 */
    val legacyMigrator: LegacyV3Migrator =
        LegacyV3Migrator(appContext, database, settingsDataStore, appScope)

    /** 全应用唯一计时协调器；Activity / ViewModel / 服务共享本实例，直接依赖领域仓库。 */
    val timerCoordinator: TimerCoordinator = TimerCoordinator(
        scope = appScope,
        clock = clock,
        settings = settingsRepository,
        tasks = taskRepository,
        activities = activityRepository,
        checkpoint = settingsDataStore,
    )

    init {
        // 迁移在后台 IO 线程执行，不阻塞冷启动；幂等标记防止重复导入。
        appScope.launch(Dispatchers.IO) { legacyMigrator.migrate() }
    }
}

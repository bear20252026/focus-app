package com.focus.app

import android.content.Context
import com.focus.app.core.ActivityRepository
import com.focus.app.core.FileStore
import com.focus.app.core.OrgJsonCodec
import com.focus.app.core.SettingsRepository
import com.focus.app.core.Store
import com.focus.app.core.SystemClock
import com.focus.app.core.TaskRepository
import com.focus.app.core.Clock
import com.focus.app.domain.timer.TimerCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 进程级核心图（#13 §4.1）：拥有持久化、各仓库与唯一 [TimerCoordinator]。
 *
 * WO-2 过渡口径：仓库 / 持久化仍搭在既有 core 实现上；WO-3 接入 Room + DataStore 时
 * 只替换本容器内部装配，对外暴露的 `timerCoordinator` 等表面不变。
 */
class AppContainer(context: Context) {

    /** 进程级协程作用域：监督任务 + 默认调度器；内部节拍器在此之上运行。 */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 唯一时间源。 */
    val clock: Clock = SystemClock

    private val store: Store = FileStore(context)
    private val codec = OrgJsonCodec()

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
}

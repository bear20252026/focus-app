package com.focus.app.core

import com.focus.app.domain.repository.ActivityRepository as DomainActivityRepository
import com.focus.app.domain.repository.SettingsRepository as DomainSettingsRepository
import com.focus.app.domain.repository.TaskRepository as DomainTaskRepository
import kotlinx.coroutines.CoroutineScope

/**
 * 仓库组装：设置、任务、活动记录三个内存持有者。
 *
 * 计时引擎在 WO-2 起上移到进程级 [com.focus.app.domain.timer.TimerCoordinator]，
 * 由 `AppContainer` 持有；本容器不再构造第二份计时实例。
 *
 * 生产路径把领域仓库（Room / DataStore 后端）绑定给内存持有者：本地乐观更新，
 * 后台转发持久化；纯 JVM / 测试路径不传领域仓库，状态完全驻留内存。
 */
internal class FocusContainer(
    clock: Clock,
    initial: Persisted? = null,
    scope: CoroutineScope? = null,
    settings: SettingsRepository? = null,
    tasks: TaskRepository? = null,
    activities: ActivityRepository? = null,
    domainSettings: DomainSettingsRepository? = null,
    domainTasks: DomainTaskRepository? = null,
    domainActivities: DomainActivityRepository? = null,
) {
    val settings = settings ?: SettingsRepository(initial, scope, domainSettings)
    val tasks = tasks ?: TaskRepository(clock, initial, scope, domainTasks)
    val activities = activities ?: ActivityRepository(clock, this.settings, initial, scope, domainActivities)
}

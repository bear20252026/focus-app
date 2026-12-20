package com.focus.app.core

/**
 * 仓库组装：设置、任务、活动记录三个协作者。
 *
 * 计时引擎在 WO-2 起上移到进程级 [com.focus.app.domain.timer.TimerCoordinator]，
 * 由 `AppContainer` 持有；本容器不再构造第二份计时实例。
 *
 * 可选预仓库用于生产路径复用 `AppContainer` 已装配的同一组仓库（单图）；
 * 测试 / 无注入时在本容器内按既有持久化与时钟构造。
 *
 * 命名说明：本类不是 `androidx.lifecycle.ViewModel`，与根包的 `AppStateViewModel`
 * （生命周期所有者）区分开，避免混淆。
 */
internal class FocusContainer(
    store: Store,
    codec: JsonCodec,
    clock: Clock,
    initial: Persisted? = null,
    settings: SettingsRepository? = null,
    tasks: TaskRepository? = null,
    activities: ActivityRepository? = null,
) {
    val settings = settings ?: SettingsRepository(store, codec, initial)
    val tasks = tasks ?: TaskRepository(store, codec, clock, initial)
    val activities = activities ?: ActivityRepository(store, codec, clock, this.settings, initial)
}

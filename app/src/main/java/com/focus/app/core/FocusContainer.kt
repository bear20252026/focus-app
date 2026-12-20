package com.focus.app.core

/**
 * 仓库组装：设置、任务、活动记录三个协作者。
 *
 * 计时引擎在 WO-2 起上移到进程级 [com.focus.app.domain.timer.TimerCoordinator]，
 * 由 `AppContainer` 持有；本容器不再构造第二份计时实例。
 *
 * 命名说明：本类不是 `androidx.lifecycle.ViewModel`，与根包的 `AppStateViewModel`
 * （生命周期所有者）区分开，避免混淆。
 */
internal class FocusContainer(
    store: Store,
    codec: JsonCodec,
    clock: Clock,
    initial: Persisted? = null,
) {
    val settings = SettingsRepository(store, codec, initial)
    val tasks = TaskRepository(store, codec, clock, initial)
    val activities = ActivityRepository(store, codec, clock, settings, initial)
}

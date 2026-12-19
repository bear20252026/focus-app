package com.focus.app.core

/**
 * 仓库 / 控制器组装：设置、任务、活动记录、计时控制器四个协作者。
 *
 * 从原 `State.kt` god facade 迁出；[AppState] 门面经各领域 facade 委托到这里，
 * 屏幕内只面向 [AppState]，不直接持有本类。
 */
internal class AppViewModel(
    store: Store,
    codec: JsonCodec,
    clock: Clock,
    initial: Persisted? = null,
) {
    val settings = SettingsRepository(store, codec, initial)
    val tasks = TaskRepository(store, codec, clock, initial)
    val activities = ActivityRepository(store, codec, clock, settings, initial)
    val timer = TimerController(
        clock, settings, activities, tasks, store, codec, initial?.timer,
    )
}

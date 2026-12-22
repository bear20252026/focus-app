package com.focus.app.core

import com.focus.app.domain.model.TaskKind
import com.focus.app.ui.navigation.FocusRoute
import java.time.ZoneId

/** 统一任务 FAB 点击结果：总览展开花朵 / 子页直接新建（携带来源页注入的默认到期日种子）/ 其它路由无动作。 */
sealed interface TasksFabAction {
    data object ExpandFlower : TasksFabAction
    data class NewTask(val dueSeed: String?) : TasksFabAction
    data object Ignore : TasksFabAction
}

/** 统一任务 FAB 纯逻辑（供 TaskFabCluster 与单测共用）。 */
object TasksFab {
    const val SEED_TODAY = "today"
    const val SEED_TOMORROW = "tomorrow"

    fun tap(route: FocusRoute): TasksFabAction = when (route) {
        FocusRoute.Tasks -> TasksFabAction.ExpandFlower
        is FocusRoute.TaskList -> TasksFabAction.NewTask(
            when (route.kind) {
                TaskKind.TODAY -> SEED_TODAY
                TaskKind.DUE -> SEED_TOMORROW
                else -> null
            },
        )
        else -> TasksFabAction.Ignore
    }

    /** 默认到期日由来源页参数换算为 ISO；`null` 表示不预填。 */
    fun seedDue(todayIso: String, seed: String?, zone: ZoneId): String? = when (seed) {
        SEED_TODAY -> todayIso
        SEED_TOMORROW -> shiftDay(todayIso, 1, zone)
        else -> null
    }
}

package com.focus.app.ui.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import com.focus.app.AppContainer
import com.focus.app.ui.feature.activity.ActivityViewModel
import com.focus.app.ui.feature.dashboard.DashboardViewModel
import com.focus.app.ui.feature.onboarding.OnboardingViewModel
import com.focus.app.ui.feature.search.SearchViewModel
import com.focus.app.ui.feature.settings.SettingsViewModel
import com.focus.app.ui.feature.tasks.TasksViewModel
import com.focus.app.ui.feature.timer.TimerViewModel

/**
 * 特性 VM 共享工厂：按 VM 类型注入 [AppContainer] 与 [SavedStateHandle]。
 *
 * 主路径经 `viewModel(factory = FeatureViewModelFactory(container))` 创建，`CreationExtras`
 * 携带宿主的 `SavedStateRegistryOwner` / `ViewModelStoreOwner`，因此 [createSavedStateHandle]
 * 返回由 `SavedStateRegistry` 恢复/保存的 handle：TaskDetail / AddActivity 草稿可跨配置变更
 * 与进程死亡恢复。仅无 extras 的纯 JVM 构造路径才回退到空 handle。
 */
internal class FeatureViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val handle: SavedStateHandle = extras.createSavedStateHandle()
        return build(modelClass, handle) as T
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        build(modelClass, SavedStateHandle()) as T

    private fun build(modelClass: Class<out ViewModel>, handle: SavedStateHandle): ViewModel =
        when (modelClass) {
            SettingsViewModel::class.java -> SettingsViewModel(container, handle)
            SearchViewModel::class.java -> SearchViewModel(container, handle)
            OnboardingViewModel::class.java -> OnboardingViewModel(container, handle)
            TasksViewModel::class.java -> TasksViewModel(container, handle)
            ActivityViewModel::class.java -> ActivityViewModel(container, handle)
            DashboardViewModel::class.java -> DashboardViewModel(container, handle)
            TimerViewModel::class.java -> TimerViewModel(container, handle)
            else -> error("Unknown ViewModel: ${modelClass.name}")
        }
}
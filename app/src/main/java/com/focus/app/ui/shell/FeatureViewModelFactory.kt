package com.focus.app.ui.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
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
 * 注：当前 handle 由工厂裸构造；注册表（SavedStateRegistry）派生 handle 的接线随外壳
 * 收尾切片（OverlayController / 宿主 SavedStateRegistryOwner）一并补齐。各草稿 store 仍以
 * handle 为键读写，切换到注册表派生 handle 时无需改动 VM / store。
 */
internal class FeatureViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val vm: ViewModel = when (modelClass) {
            SettingsViewModel::class.java -> SettingsViewModel(container, SavedStateHandle())
            SearchViewModel::class.java -> SearchViewModel(container, SavedStateHandle())
            OnboardingViewModel::class.java -> OnboardingViewModel(container, SavedStateHandle())
            TasksViewModel::class.java -> TasksViewModel(container, SavedStateHandle())
            ActivityViewModel::class.java -> ActivityViewModel(container, SavedStateHandle())
            DashboardViewModel::class.java -> DashboardViewModel(container, SavedStateHandle())
            TimerViewModel::class.java -> TimerViewModel(container, SavedStateHandle())
            else -> error("Unknown ViewModel: ${modelClass.name}")
        }
        return vm as T
    }
}

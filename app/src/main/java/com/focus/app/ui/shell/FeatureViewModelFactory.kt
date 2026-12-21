package com.focus.app.ui.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.focus.app.AppContainer
import com.focus.app.ui.feature.onboarding.OnboardingViewModel
import com.focus.app.ui.feature.search.SearchViewModel
import com.focus.app.ui.feature.settings.SettingsViewModel
import com.focus.app.ui.feature.tasks.TasksViewModel
import com.focus.app.ui.feature.activity.ActivityViewModel

/**
 * 特性 VM 共享工厂：按 VM 类型注入 [AppContainer] 与空 [SavedStateHandle]。
 * 最终切片接入 SavedStateRegistry 后，handle 由 extras 派生；过渡期各页无草稿需经注册表恢复。
 */
internal class FeatureViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        val vm: ViewModel = when (modelClass) {
            SettingsViewModel::class.java -> SettingsViewModel(container, SavedStateHandle())
            SearchViewModel::class.java -> SearchViewModel(container, SavedStateHandle())
            OnboardingViewModel::class.java -> OnboardingViewModel(container, SavedStateHandle())
            TasksViewModel::class.java -> TasksViewModel(container, SavedStateHandle())
            ActivityViewModel::class.java -> ActivityViewModel(container, SavedStateHandle())
            else -> error("Unknown ViewModel: ${modelClass.name}")
        }
        return vm as T
    }
}

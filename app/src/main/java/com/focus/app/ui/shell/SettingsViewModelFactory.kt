package com.focus.app.ui.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.focus.app.AppContainer
import com.focus.app.ui.feature.settings.SettingsViewModel

/**
 * 设置特性 VM 工厂：注入 [AppContainer] 与空 [SavedStateHandle]。
 * 最终切片接入 SavedStateRegistry 后，handle 由 extras 派生；过渡期设置页无草稿需持久化。
 */
internal class SettingsViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return SettingsViewModel(container, SavedStateHandle()) as T
    }
}

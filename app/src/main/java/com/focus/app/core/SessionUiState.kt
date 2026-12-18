package com.focus.app.core

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf

/**
 * 会话内临时 UI 态：任务排序选择、引导步序、业务态提示。
 *
 * 这些状态不落库、不持久化（B-21：排序定位为会话态）；仅随进程存活，重启复位。
 * 持久化偏好（语言 / 主题 / 目标等）归 [SettingsRepository]，不在本类。
 */
internal class SessionUiState {

    private val _sort = mutableStateMapOf<TaskKind, SortMode>()

    init {
        _sort[TaskKind.ALL] = SortMode.MANUAL
        _sort[TaskKind.TODAY] = SortMode.EARLIEST
        _sort[TaskKind.DUE] = SortMode.EARLIEST
    }

    fun sortFor(kind: TaskKind): SortMode = _sort[kind] ?: SortMode.MANUAL

    fun setSort(kind: TaskKind, mode: SortMode) { _sort[kind] = mode }

    private val _onboardStep = mutableStateOf(0)
    val onboardStep: Int get() = _onboardStep.value

    fun setOnboardStep(i: Int) { _onboardStep.value = i }

    private val _hint = mutableStateOf<String?>(null)
    val hint: String? get() = _hint.value

    /** 触发一条业务态提示；重复点击同一键也会刷新展示。 */
    fun showHint(feature: String) { _hint.value = feature }

    /** 提示行自动消失 / 手动关闭。 */
    fun clearHint() { _hint.value = null }
}

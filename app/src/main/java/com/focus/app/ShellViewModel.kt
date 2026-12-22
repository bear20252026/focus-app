package com.focus.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.focus.app.core.AppState
import com.focus.app.ui.shell.FocusShell

/**
 * 外壳生命周期所有者（替换旧 `AppStateViewModel`）。
 *
 * 配置变更 / `recreate()` 后由 ViewModelStore 原样保留，内存进度不丢失；只有进程退出 /
 * ViewModelStore 销毁时才随宿主释放。
 *
 * 持有：
 * - [container]：进程级核心图（仓库 / TimerCoordinator），来自 [FocusApplication.container]；
 * - [shell]：外壳导航 / 瞬态持有者（路由栈、提示、编辑态、弹层开关）；
 * - [legacy]：本切片尚未迁出的遗留门面 [AppState]（导航栈方向、计时面板开关、活动弹层、
 *   提示、手工记录闸门）。这些收口到 Feature VM / [shell] 后，[legacy] 随之删除。
 *
 * 计时引擎不在本 ViewModel 内构造：复用 [container] 持有的唯一 TimerCoordinator。
 */
internal class ShellViewModel(app: Application) : AndroidViewModel(app) {

    val container: AppContainer
    val legacy: AppState
    val shell: FocusShell

    init {
        val c = (app as FocusApplication).container
        container = c
        legacy = AppState(c)
        shell = FocusShell(legacy.route)
    }

    override fun onCleared() {
        legacy.overlayBridge = null
        super.onCleared()
    }
}

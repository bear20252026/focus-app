package com.focus.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.focus.app.ui.navigation.FocusRoute
import com.focus.app.ui.shell.FocusShell

/**
 * 外壳生命周期所有者。
 *
 * 配置变更 / `recreate()` 后由 ViewModelStore 原样保留，内存进度不丢失；只有进程退出 /
 * ViewModelStore 销毁时才随宿主释放。
 *
 * 持有：
 * - [container]：进程级核心图（仓库 / TimerCoordinator），来自 [FocusApplication.container]；
 * - [shell]：外壳导航 / 瞬态 / 弹层持有者。
 *
 * 领域状态归各特性 ViewModel 与仓库；计时引擎复用 [container] 持有的唯一 TimerCoordinator。
 */
internal class ShellViewModel(app: Application) : AndroidViewModel(app) {

    val container: AppContainer
    val shell: FocusShell

    init {
        val c = (app as FocusApplication).container
        container = c
        // 不在 ViewModel 构造期同步读未就绪的 DataStore；真实起始路由由 AppShell 在
        // settingsLoaded 后一次性计算并交给 NavHost，shell 随后经 syncFromNav 镜像真实栈顶。
        shell = FocusShell(FocusRoute.Dashboard)
    }
}

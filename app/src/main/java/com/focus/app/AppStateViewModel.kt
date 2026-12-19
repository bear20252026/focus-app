package com.focus.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.focus.app.core.AppState
import com.focus.app.core.FileStore

/**
 * [AppState] 的生命周期所有者，由 MainActivity 的 ViewModelStore 托管。
 *
 * 生命周期语义：
 * - 冷启动：ViewModelProvider 首次创建本实例，在 [init] 中构造唯一业务状态容器；
 * - 配置变更（屏幕旋转、语言切换触发的 `activity.recreate()`）：同一 ViewModelStore 保留
 *   旧 ViewModel 实例，新建的 MainActivity 通过 `by viewModels()` 取回同一实例，[state]
 *   不被重建、内存进度不丢失；
 * - 只有进程退出 / ViewModelStore 销毁（[onCleared]）时，才随宿主一起释放。
 *
 * 不引入 Hilt / Koin 等 DI 框架：状态容器的创建由 AndroidViewModelFactory 按 Application
 * 构造，零额外依赖。
 */
class AppStateViewModel(app: Application) : AndroidViewModel(app) {

    /** 唯一业务状态容器：纯内存模型 + 文件存储，构造时不保留 Activity 引用。 */
    val state: AppState

    init {
        state = AppState(getApplication<Application>())
    }

    override fun onCleared() {
        // R25：排空异步落盘队列（写盘已在单线程 IO 队列），再释放引用。
        FileStore.flush()
        // 释放外壳桥接钩子与进程级只读镜像 / Activity 弱引用，避免静态持有泄漏。
        state.overlayBridge = null
        AppHolder.clear()
        super.onCleared()
    }
}

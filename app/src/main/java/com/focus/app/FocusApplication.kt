package com.focus.app

import android.app.Application
import com.focus.app.core.CrashLog

/**
 * 进程入口（#13 §1.4 / §4.1）：持有进程级核心图 [AppContainer]。
 *
 * 仓库 / 持久化 / [com.focus.app.domain.timer.TimerCoordinator] 都由本容器拥有，
 * MainActivity / ViewModel / TimerService 只经容器读取，不再自建第二份计时实例或静态镜像。
 */
class FocusApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        container = AppContainer(applicationContext)
    }
}

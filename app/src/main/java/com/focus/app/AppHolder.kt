package com.focus.app

import com.focus.app.core.AppState

/**
 * 进程级状态**只读镜像**：前台服务在独立组件里读取当前 [AppState]，
 * 用于常驻通知刷新与相位到点提醒。
 *
 * 所有权说明：
 * - [AppState] 由 MainActivity 关联的 [AppStateViewModel] 持有，本对象不拥有状态；
 * - 唯一写入点是 MainActivity.onCreate（[publish]），服务侧（TimerService 等）只读；
 * - 写入入口为 `internal`，同模块内也只有 MainActivity 应调用，跨模块 / 服务侧无法改写。
 *
 * 保留静态镜像的取舍：TimerService 不持有 Activity / ViewModel 引用，且可能在 MainActivity
 * 可见之前由 START_STICKY 重建；若彻底去掉静态桥接，服务在恢复路径上拿不到状态。因此保留
 * 这层只读镜像，并把写入路径收敛到唯一入口，避免任何静态代码随意写坏全局状态。
 */
object AppHolder {
    @Volatile
    private var mirrored: AppState? = null

    @Volatile
    private var activityRef: java.lang.ref.WeakReference<android.app.Activity>? = null

    /** 记录当前前台 Activity 弱引用，供 Compose 离屏导出等拿不到 LocalContext Activity 时兜底。 */
    internal fun holdActivity(a: android.app.Activity) {
        activityRef = java.lang.ref.WeakReference(a)
    }

    internal fun currentActivity(): android.app.Activity? = activityRef?.get()

    /** 当前状态镜像；发布前为 null。外部只读。 */
    val state: AppState? get() = mirrored

    /**
     * 唯一允许的写入入口：仅 MainActivity.onCreate 在 setContent 之前调用。
     * @param s 由 AppStateViewModel 持有的当前状态容器。
     */
    internal fun publish(s: AppState) {
        mirrored = s
    }

    /**
     * 状态容器随 ViewModelStore 销毁时释放只读镜像与 Activity 弱引用，
     * 避免静态持有泄漏已销毁的状态 / 组件。
     */
    internal fun clear() {
        mirrored = null
        activityRef = null
    }
}

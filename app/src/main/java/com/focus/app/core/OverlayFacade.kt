package com.focus.app.core

import androidx.compose.runtime.mutableStateOf

/**
 * core 内置兜底桥：未注入 shell [OverlayBridge]（纯业务 / 测试 / 预览）时承载活动弹层态。
 * 状态封装在桥实现内，门面不再自持第二份活动弹层 [MutableState]（A-03 双轨收口）。
 */
internal class LocalOverlayBridge : OverlayBridge {
    private val _actSheet = mutableStateOf(ActSheet.NONE)

    override fun hasOverlay(): Boolean = _actSheet.value != ActSheet.NONE

    override fun dismissTopmost(): Boolean {
        if (_actSheet.value == ActSheet.NONE) return false
        _actSheet.value = ActSheet.NONE
        return true
    }

    override fun actSheet(): ActSheet = _actSheet.value

    override fun openActSheet(sheet: ActSheet) { _actSheet.value = sheet }

    override fun closeActSheet() { _actSheet.value = ActSheet.NONE }
}

/**
 * 浮层域：外壳桥接钩子注入点 + 活动弹层读写。
 *
 * 线程 / 归属约束（A-04）：
 * - [overlayBridge] 只在主线程读写；由外壳在 attach 阶段一次性注入，core 不跨线程访问；
 * - 未注入时退回内部 [LocalOverlayBridge]，返回拦截判定不被空指针打断；
 * - core 不持有 shell 具体类型，浮层态仍经 [OverlayBridge] 接口只读。
 */
internal class OverlayFacade {
    private val localBridge = LocalOverlayBridge()

    /**
     * 外壳实现的桥接钩子；`null` 表示未注入（纯业务 / 测试 / 预览）。
     *
     * 线程 / 归属（A-04）：只在主线程读写；唯一写入点为外壳 attach 阶段一次性注入，
     * core 不跨线程访问，组合期之外不得回写业务容器字段。
     */
    var overlayBridge: OverlayBridge? = null

    private val bridge: OverlayBridge get() = overlayBridge ?: localBridge

    val actSheet: ActSheet get() = bridge.actSheet()

    fun openActSheet(sheet: ActSheet) = bridge.openActSheet(sheet)

    fun closeActSheet() = bridge.closeActSheet()

    /** 是否存在任一已展开浮层（含活动弹层）。 */
    fun hasOverlay(): Boolean = bridge.hasOverlay()
}

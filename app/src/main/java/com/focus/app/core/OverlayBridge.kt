package com.focus.app.core

import androidx.compose.runtime.mutableStateOf
import com.focus.app.ui.navigation.ActSheet

/**
 * 外壳桥接浮层钩子（core 定义接口，shell 侧实现并注入）。
 *
 * 分层红线：core 不得反向依赖 `com.focus.app.ui`；屏幕侧的气泡 / sheet / 滚轮 / 确认胶囊
 * 由外壳 FocusShell / OverlayController 持有。返回拦截链经这一个接口读浮层态，
 * 避免在 core 内再写一份 shell 枚举。
 */
interface OverlayBridge {
    /** 是否存在任一已展开的浮层（气泡 / sheet / 滚轮 / 确认胶囊 / 详情草稿 / 活动弹层）。 */
    fun hasOverlay(): Boolean

    /** 按层级收起当前最外层浮层；true 表示有浮层被收起，false 表示无可收浮层。 */
    fun dismissTopmost(): Boolean

    /** 活动弹层（添加 / 分享）；[ActSheet.NONE] 表示关闭。 */
    fun actSheet(): ActSheet

    /** 打开活动弹层。 */
    fun openActSheet(sheet: ActSheet)

    /** 关闭活动弹层。 */
    fun closeActSheet()
}

/**
 * core 内置兜底桥：未注入 shell [OverlayBridge]（纯业务 / 测试 / 预览）时承载活动弹层态。
 * 状态封装在桥实现内，门面不再自持第二份活动弹层 [mutableStateOf]（A-03 双轨收口）。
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

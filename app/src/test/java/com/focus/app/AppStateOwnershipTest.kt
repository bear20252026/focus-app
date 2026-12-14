package com.focus.app

import com.focus.app.core.AppState
import com.focus.app.core.FixedClock
import com.focus.app.core.epoch
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 状态所有权回归测试（JVM 可测部分）。
 *
 * 覆盖：
 * - [AppHolder.publish] 是唯一写入入口，镜像与源实例同一引用；
 * - 重复发布覆盖旧镜像；
 * - 服务侧只能通过只读 getter 读取 [AppHolder.state]。
 *
 * 说明：AppHolder 是进程级单例，「发布前为 null」只在全新进程成立；同一 JVM 测试套件内
 * 方法顺序不保证先于其它发布用例，故不在套件内断言初始 null。
 *
 * 不在 JVM 单测内覆盖的部分（需仪器化 / CI 真机验证，见 docs/evidence/state_ownership.md）：
 * - [AppStateViewModel] 构造依赖 Android [android.app.Application]，纯 JVM 环境无法实例化；
 * - 配置变更 / `recreate()` 后 ViewModelStore 是否原样保留 ViewModel、AppState 是否不重建；
 * - 语言切换后服务与界面状态是否不错位。
 */
class AppStateOwnershipTest {

    private fun newState() = AppState(FixedClock(epoch("2026-12-15T10:00:00")))

    @Test
    fun publishMirrorsSameInstanceByIdentity() {
        val st = newState()
        AppHolder.publish(st)
        // 镜像必须是同一引用，而不是拷贝；服务侧读到的就是 ViewModel 持有的容器。
        assertSame(st, AppHolder.state)
    }

    @Test
    fun republishReplacesMirrorWithLatestInstance() {
        val first = newState()
        val second = newState()
        AppHolder.publish(first)
        AppHolder.publish(second)
        assertSame(second, AppHolder.state)
    }

    @Test
    fun serviceSideReadsMirrorThroughReadOnlyGetter() {
        val st = newState()
        AppHolder.publish(st)
        // 模拟 TimerService.refresh() / onStartCommand() 的只读路径：只取 getter，不做赋值。
        val readByService = AppHolder.state
        assertSame(st, readByService)
    }
}

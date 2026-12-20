package com.focus.app

import android.content.Context
import android.os.StrictMode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focus.app.data.local.FocusDatabase
import com.focus.app.data.local.SettingsDataStore
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * WO-3 冷启动策略回归（#13 §1.8）：AppContainer 真实装配路径在主线程构造期不得做同步磁盘读 / 写。
 *
 * 本 instrumented 测试在 StrictMode 磁盘读 / 写 `penaltyDeath` 下：
 * - 仅构造 Room 持有者 + DataStore 封装，不触发首次查询 / 首次收集；
 * - 进一步装配完整 [AppContainer]（领域仓库、core 内存持有者、唯一 [TimerCoordinator]、迁移器）；
 *   首次读取在后台协程内异步发生，构造期不触碰盘面。任一主线程同步 IO 即抛 StrictMode 违规致测试失败。
 *
 * 旧 core FileStore 门面已随 WO-3 退役，不在本断言范围内。
 */
@RunWith(AndroidJUnit4::class)
class ColdStartInstrumentedTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .penaltyLog()
                .penaltyDeath()
                .build(),
        )
    }

    @After
    fun tearDown() {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.LAX)
    }

    @Test
    fun newStackConstruction_performsNoSynchronousDiskIo() {
        // 仅构造持有者：Room 延迟打开；DataStore 委托惰性访问；迁移在后台 IO 线程执行。
        val database = FocusDatabase.build(ctx)
        val settingsDataStore = SettingsDataStore(ctx)

        // 构造未抛 StrictMode 违规即通过；持有引用避免被提前回收。
        assertNotNull(database)
        assertNotNull(settingsDataStore)
    }

    @Test
    fun realAppContainerPath_performsNoSynchronousDiskIo() {
        // 真实装配路径：与 FocusApplication.onCreate 注入的同一组对象。
        val container = AppContainer(ctx)

        // 仓库 / 持久化句柄 / 协调器 / 迁移器均已就绪；构造期无主线程同步 IO。
        assertNotNull(container.database)
        assertNotNull(container.settingsDataStore)
        assertNotNull(container.settingsRepository)
        assertNotNull(container.taskRepository)
        assertNotNull(container.activityRepository)
        assertNotNull(container.legacyMigrator)
        assertNotNull(container.timerCoordinator)

        // 已由进程 Application 创建时，容器应已挂在真实 FocusApplication 上（只读属性访问，不触盘）。
        val app = ApplicationProvider.getApplicationContext() as? FocusApplication
        if (app != null) {
            assertNotNull(app.container)
        }
        assertTrue(true)
    }
}
